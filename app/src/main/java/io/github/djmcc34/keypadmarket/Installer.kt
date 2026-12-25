package io.github.djmcc34.keypadmarket

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.UserManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import java.io.BufferedInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import javax.net.ssl.SSLException
import kotlin.concurrent.thread
import org.json.JSONException

private const val MISMATCH =
    "The APK does not match the app list (size or SHA-256), so it was not installed. Press * to refresh, then try again."

fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

/** Opens an https link and checks for a 200 answer, or 304 if it still is what [etag] stands for. The caller disconnects. */
fun openHttps(url: String, etag: String? = null): HttpURLConnection {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 30_000
        if (etag != null) setRequestProperty("If-None-Match", etag)
    }
    try {
        // Redirects from https to http are not followed, so they end up here as 3xx.
        val code = connection.responseCode
        if (code != 200 && (code != 304 || etag == null)) throw IOException("The server answered with error $code.")
        return connection
    } catch (e: Exception) {
        connection.disconnect()
        throw e
    }
}

/**
 * Downloads straight into Android's install session, so no APK file is kept by this app: Android
 * deletes the session's copy after installing, and a failed or cancelled one is abandoned.
 *
 * Process-wide so a download and its result survive the activity being recreated.
 */
object Installer {
    var message by mutableStateOf("")
    var busy by mutableStateOf(false)
    var needsPermission by mutableStateOf(false)
    var confirm by mutableStateOf<Intent?>(null)
    /** Package the current message, permission request or confirmation is about. */
    var current by mutableStateOf<String?>(null)
    var sessionId = -1
    var askingUninstall = false

    fun start(context: Context, target: StoreApp) {
        current = target.packageName
        confirm = null
        val app = context.applicationContext
        val users = app.getSystemService(UserManager::class.java)
        message = when {
            users.hasUserRestriction(UserManager.DISALLOW_INSTALL_APPS) ||
                users.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES) ||
                users.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY) ->
                "Installing is blocked by a restriction on this phone. This app cannot change that."
            !app.packageManager.canRequestPackageInstalls() -> {
                needsPermission = true
                "Installs are turned off for this app.\n1. Press OK to open the setting.\n" +
                    "2. Turn on \"Allow from this source\".\n3. Press Back, then OK to install."
            }
            else -> {
                busy = true
                thread { downloadAndCommit(app, target) }
                "Connecting…"
            }
        }
    }

    fun uninstall(context: Context, target: StoreApp) {
        if (target.packageName !in Catalog.installed) {
            message = "${target.name} is not installed."
            return
        }
        askingUninstall = true
        message = "Uninstalling ${target.name} also deletes its saved data."
        // Mutable because the system adds the result extras.
        val result = PendingIntent.getBroadcast(
            context, 0, Intent(context, UninstallResultReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        try {
            context.packageManager.packageInstaller.uninstall(target.packageName, result.intentSender)
        } catch (e: Exception) {
            message = "Could not uninstall. ${e.message.orEmpty()}".take(250)
        }
    }

    private fun downloadAndCommit(app: Context, target: StoreApp) {
        val installer = app.packageManager.packageInstaller
        var connection: HttpURLConnection? = null
        try {
            sessionId = 0 // ignore results from the leftovers abandoned here
            installer.mySessions.forEach { installer.abandonSession(it.sessionId) }

            connection = openHttps(target.apkUrl)
            BufferedInputStream(connection.inputStream).use { input ->
                input.mark(2)
                if (input.read() != 'P'.code || input.read() != 'K'.code) {
                    throw IOException("The link did not return an APK file.")
                }
                input.reset()

                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setSize(target.size)
                params.setAppPackageName(target.packageName) // Android rejects any other package
                sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    session.openWrite("base.apk", 0, -1).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        val digest = MessageDigest.getInstance("SHA-256")
                        var done = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            done += n
                            if (done > target.size) throw IOException(MISMATCH)
                            output.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                            message = "Downloading ${target.name}… ${done * 100 / target.size}%"
                        }
                        // The bytes hashed are the bytes staged, so nothing can change in between.
                        if (digest.digest().toHex() != target.sha256) throw IOException(MISMATCH)
                        session.fsync(output)
                    }
                    message = "Download checked. Starting install…"
                    // Mutable because the system adds the result extras.
                    val result = PendingIntent.getBroadcast(
                        app, sessionId, Intent(app, InstallResultReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                    )
                    session.commit(result.intentSender)
                }
            }
        } catch (e: Exception) {
            if (sessionId > 0) runCatching { installer.abandonSession(sessionId) }
            message = errorMessage(e)
            busy = false
        } finally {
            connection?.disconnect()
        }
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        if (Installer.sessionId != -1 && id != Installer.sessionId) return

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        Installer.busy = false
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Android ignores this start if the app is in the background; the button then reopens it.
            Installer.confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            Installer.message = "Android is asking you to confirm. If you don't see it, press OK."
            Installer.confirm?.let { runCatching { context.startActivity(it) } }
        } else {
            Installer.confirm = null
            Catalog.reloadInstalled(context)
            Installer.message = statusMessage(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}

class UninstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(confirm)
            } catch (e: Exception) {
                Installer.message = "Uninstalling is blocked: this phone has no screen to confirm it."
            }
        } else {
            Catalog.reloadInstalled(context)
            val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            Installer.message = uninstallMessage(status, detail)
        }
    }
}

fun uninstallMessage(status: Int, detail: String?): String = when (status) {
    PackageInstaller.STATUS_SUCCESS -> "Uninstalled."
    PackageInstaller.STATUS_FAILURE_ABORTED -> "Uninstall was cancelled."
    PackageInstaller.STATUS_FAILURE_BLOCKED -> "Uninstalling was blocked by this phone."
    else -> "Uninstall failed. ${detail.orEmpty()}".trim().take(250)
}

fun errorMessage(e: Exception): String = when (e) {
    is UnknownHostException -> "Download failed: no internet, or the address was not found."
    is SocketTimeoutException -> "Download failed: the connection timed out."
    is SSLException -> "Download failed: no secure connection. Check the phone's date and time."
    is JSONException -> "The app list has a mistake: ${e.message}"
    is SecurityException -> "Installing is blocked on this phone. ${e.message.orEmpty()}"
    else -> e.message ?: e.javaClass.simpleName
}.trim().take(250)

fun statusMessage(status: Int, detail: String?): String {
    val text = when (status) {
        PackageInstaller.STATUS_SUCCESS -> return "Installed."
        PackageInstaller.STATUS_FAILURE_ABORTED -> "Install was cancelled."
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "Installing was blocked by this phone."
        PackageInstaller.STATUS_FAILURE_CONFLICT ->
            "Conflicts with an app already installed (often a different signing key)."
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This APK does not work on this phone."
        PackageInstaller.STATUS_FAILURE_INVALID -> "The APK is damaged or not signed correctly."
        PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space."
        else -> "Install failed."
    }
    return (if (detail.isNullOrBlank()) text else "$text\n($detail)").take(250)
}
