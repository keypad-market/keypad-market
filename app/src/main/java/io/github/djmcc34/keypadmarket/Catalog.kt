package io.github.djmcc34.keypadmarket

import android.content.Context
import android.content.pm.PackageManager
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileNotFoundException
import kotlin.concurrent.thread
import org.json.JSONException
import org.json.JSONObject

const val CATALOG_URL = "https://raw.githubusercontent.com/keypad-market/keypad-market/main/catalog/catalog.json"

data class StoreApp(
    val name: String,
    val packageName: String,
    val versionCode: Long,
    val description: String,
    val size: Long,
    val apkUrl: String,
    val sha256: String,
    /** Empty when the list doesn't say; the app then only shows under All. */
    val category: String = "",
)

enum class Action(val label: String) { INSTALL("Install"), UPDATE("Update"), OPEN("Open") }

fun actionFor(app: StoreApp, installedVersion: Long?): Action = when {
    installedVersion == null -> Action.INSTALL
    installedVersion < app.versionCode -> Action.UPDATE
    else -> Action.OPEN
}

/** Throws JSONException, naming the app, if anything is missing or unsafe. */
fun parseCatalog(text: String): List<StoreApp> {
    val array = JSONObject(text).getJSONArray("apps")
    return List(array.length()) { i ->
        val o = array.getJSONObject(i)
        val app = StoreApp(
            name = o.getString("name"),
            packageName = o.getString("packageName"),
            versionCode = o.getLong("versionCode"),
            description = o.getString("description"),
            size = o.getLong("size"),
            apkUrl = o.getString("apkUrl"),
            sha256 = o.getString("sha256").lowercase(),
            category = o.optString("category"),
        )
        fun check(ok: Boolean, problem: String) {
            if (!ok) throw JSONException("${app.name}: $problem")
        }
        check(app.packageName.isNotBlank(), "packageName is empty")
        check(app.versionCode > 0, "versionCode must be above 0")
        check(app.size > 0, "size must be above 0")
        check(app.apkUrl.startsWith("https://"), "apkUrl must start with https://")
        check(app.sha256.matches(Regex("[0-9a-f]{64}")), "sha256 must be 64 hex characters")
        app
    }
}

/** The store itself is only worth showing when it can be updated. */
fun visible(apps: List<StoreApp>, installed: Map<String, Long>, self: String): List<StoreApp> =
    apps.filter { it.packageName != self || actionFor(it, installed[self]) == Action.UPDATE }

/** Empty when everything is up to date. */
fun updateMessage(apps: List<StoreApp>, installed: Map<String, Long>): String {
    val names = apps.filter { actionFor(it, installed[it.packageName]) == Action.UPDATE }.map { it.name }
    return if (names.isEmpty()) "" else "Updates: ${names.joinToString()}"
}

const val ALL = "All"

/** All, then each category in the order the list first mentions it. */
fun categories(apps: List<StoreApp>): List<String> =
    listOf(ALL) + apps.map { it.category }.filter { it.isNotEmpty() }.distinct()

private const val DAY = 24 * 60 * 60 * 1000L

object Catalog {
    var apps by mutableStateOf(emptyList<StoreApp>())
    var installed by mutableStateOf(emptyMap<String, Long>())

    private fun file(context: Context) = AtomicFile(File(context.filesDir, "catalog.json"))

    fun loadSaved(context: Context) {
        try {
            apps = parseCatalog(file(context).readFully().decodeToString())
            reloadInstalled(context)
            Installer.message = updateMessage(apps, installed)
        } catch (e: FileNotFoundException) {
            Installer.message = "No app list saved yet. Press * to get it."
        } catch (e: Exception) {
            Installer.message = "The saved app list can't be read. Press * to get it again."
        }
    }

    fun reloadInstalled(context: Context) {
        installed = buildMap {
            for (app in apps) try {
                put(app.packageName, context.packageManager.getPackageInfo(app.packageName, 0).longVersionCode)
            } catch (e: PackageManager.NameNotFoundException) {
                // Not installed.
            }
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("list", Context.MODE_PRIVATE)

    /** For when the app opens: once a day is enough, and it doesn't bother anyone who has a list. */
    fun refreshDaily(context: Context) {
        val age = System.currentTimeMillis() - prefs(context).getLong("checked", 0)
        if (apps.isEmpty()) refresh(context) else if (age !in 0 until DAY) refresh(context, quiet = true)
    }

    fun refresh(context: Context, quiet: Boolean = false) {
        val app = context.applicationContext
        // Without a list, "not changed" would be no help.
        val etag = if (apps.isEmpty()) null else prefs(app).getString("etag", null)
        if (!quiet) {
            Installer.busy = true
            Installer.message = "Refreshing…"
        }
        thread {
            try {
                val connection = openHttps(CATALOG_URL, etag)
                val newTag = connection.getHeaderField("ETag")
                val bytes = try {
                    if (connection.responseCode == 304) null else connection.inputStream.use { it.readBytes() }
                } finally {
                    connection.disconnect()
                }
                val checked = prefs(app).edit().putLong("checked", System.currentTimeMillis())
                if (bytes == null) {
                    checked.apply()
                    if (!quiet) Installer.message = updateMessage(apps, installed).ifEmpty { "The app list is up to date." }
                    return@thread
                }
                val fresh = parseCatalog(bytes.decodeToString())
                // Saved only once it has parsed, so a bad list never replaces a good one.
                val file = file(app)
                val out = file.startWrite()
                try {
                    out.write(bytes)
                    file.finishWrite(out)
                } catch (e: Exception) {
                    file.failWrite(out)
                    throw e
                }
                checked.putString("etag", newTag).apply()
                apps = fresh
                reloadInstalled(app)
                val updates = updateMessage(apps, installed)
                if (!quiet) Installer.message = updates.ifEmpty { "App list updated." }
                else if (Installer.message.isEmpty()) Installer.message = updates
            } catch (e: Exception) {
                if (!quiet) Installer.message = "Refresh failed. ${errorMessage(e)}"
            } finally {
                if (!quiet) Installer.busy = false
            }
        }
    }
}
