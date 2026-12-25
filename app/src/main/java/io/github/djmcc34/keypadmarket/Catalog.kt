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

const val ALL = "All"

/** All, then each category in the order the list first mentions it. */
fun categories(apps: List<StoreApp>): List<String> =
    listOf(ALL) + apps.map { it.category }.filter { it.isNotEmpty() }.distinct()

object Catalog {
    var apps by mutableStateOf(emptyList<StoreApp>())
    var installed by mutableStateOf(emptyMap<String, Long>())

    private fun file(context: Context) = AtomicFile(File(context.filesDir, "catalog.json"))

    fun loadSaved(context: Context) {
        try {
            apps = parseCatalog(file(context).readFully().decodeToString())
        } catch (e: FileNotFoundException) {
            Installer.message = "No app list saved yet. Press 5 to get it."
        } catch (e: Exception) {
            Installer.message = "The saved app list can't be read. Press 5 to get it again."
        }
        reloadInstalled(context)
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

    fun refresh(context: Context) {
        val app = context.applicationContext
        Installer.busy = true
        Installer.message = "Refreshing…"
        thread {
            try {
                val connection = openHttps(CATALOG_URL)
                val bytes = try {
                    connection.inputStream.use { it.readBytes() }
                } finally {
                    connection.disconnect()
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
                apps = fresh
                reloadInstalled(app)
                Installer.message = "App list updated."
            } catch (e: Exception) {
                Installer.message = "Refresh failed. ${errorMessage(e)}"
            } finally {
                Installer.busy = false
            }
        }
    }
}
