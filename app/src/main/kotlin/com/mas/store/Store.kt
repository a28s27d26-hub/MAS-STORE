package com.mas.store

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** One published release of the store itself. */
data class Release(val versionName: String, val versionCode: Int, val apkUrl: String, val notes: String)

object Store {
    var apps by mutableStateOf<List<App>>(emptyList())
    var installed by mutableStateOf<Map<String, Long>>(emptyMap())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var deviceId by mutableStateOf("")
    var lastSync by mutableStateOf(0L)
    var refreshing by mutableStateOf(false)
    /** The store's own newest release, read from store_release; drives the self-update prompt. */
    var selfRelease by mutableStateOf<Release?>(null)
    /** Screenshot hook: until this instant every catalogue load behaves like a dead connection. */
    var offlineUntil = 0L
    /** Screenshot hook: the update prompt is shown on demand. */
    var demoUpdate = false

    private var ctx: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var polling = false

    fun prefs(c: Context) = c.getSharedPreferences("mas_store", Context.MODE_PRIVATE)

    fun boot(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        val p = prefs(c)
        // ANDROID_ID is stable for this app on this device and survives uninstall,
        // so reinstalling the same app on the same phone does not count as a new download.
        val androidId = runCatching {
            android.provider.Settings.Secure.getString(c.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
        }.getOrNull()
        deviceId = if (!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") "a-" + androidId
        else (p.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            p.edit().putString("device_id", it).apply()
        })
        Notify.ensureChannel(c)
        refresh()
        if (!polling) {
            polling = true
            scope.launch {
                while (true) {
                    delay(6000)
                    runCatching { fetch() }
                }
            }
        }
    }

    /** Holds every load until the offline window closes, then fails it: the UI shows its error. */
    private fun offlineGate() {
        if (offlineUntil <= 0L) return
        val wait = offlineUntil - System.currentTimeMillis()
        if (wait > 0) Thread.sleep(wait)
        offlineUntil = 0L
        throw java.io.IOException("offline")
    }

    private fun fetch() {
        offlineGate()
        val list = Repo.catalog()
        val c = ctx ?: return
        val inst = scanInstalled(c, list)
        Notify.onCatalog(c, list, inst)
        kotlinx.coroutines.runBlocking(Dispatchers.Main) {
            apps = list
            installed = inst
            loading = false
            error = null
            lastSync = System.currentTimeMillis()
        }
    }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            try {
                offlineGate()
                val list = Repo.catalog()
                val c = ctx
                val inst = if (c != null) scanInstalled(c, list) else emptyMap()
                if (c != null) Notify.onCatalog(c, list, inst)
                withContext(Dispatchers.Main) {
                    apps = list
                    installed = inst
                    loading = false
                    error = null
                    lastSync = System.currentTimeMillis()
                }
                c?.let { runCatching { Downloads.resumeAfterPermission(it) } }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    loading = false
                    if (apps.isEmpty()) error = e.message ?: "تعذر الاتصال بالمتجر"
                }
            } finally {
                refreshing = false
            }
        }
    }

    /** Re-read what is installed on the device right now — no network, no waiting for the poll. */
    fun rescan() {
        val c = ctx ?: return
        val list = apps
        if (list.isEmpty()) return
        installed = scanInstalled(c, list)
    }

    fun scanInstalled(c: Context, apps: List<App>): Map<String, Long> {
        val pm = c.packageManager
        val out = HashMap<String, Long>()
        for (a in apps) {
            try {
                val info = pm.getPackageInfo(a.pkg, 0)
                @Suppress("DEPRECATION")
                val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
                out[a.pkg] = code
            } catch (e: Exception) {
                android.util.Log.i("MasLive", "not visible: " + a.pkg + " " + e.javaClass.simpleName)
            }
        }
        return out
    }

    fun installedCode(pkg: String): Long? = installed[pkg]

    val updates: List<App>
        get() = apps.filter { a -> (installed[a.pkg] ?: Long.MAX_VALUE) < a.versionCode && installed.containsKey(a.pkg) }

    /** The catalogue's newest releases, newest first: what «آخر التحديثات» lists. */
    val recentReleases: List<App>
        get() = apps.sortedByDescending { it.updatedAt }.take(3)

    val featured: App?
        get() = apps.firstOrNull { it.featured } ?: apps.firstOrNull()

    fun byId(id: String): App? = apps.firstOrNull { it.id == id }

    /** Reads the store's own newest release once per launch. */
    fun checkSelfUpdate() {
        if (demoUpdate) return
        scope.launch {
            runCatching {
                val rows = org.json.JSONArray(
                    Net.get("/rest/v1/store_release?select=version_name,version_code,apk_url,notes&order=version_code.desc&limit=1")
                )
                if (rows.length() > 0) {
                    val r = rows.getJSONObject(0)
                    selfRelease = Release(
                        r.optString("version_name"), r.optInt("version_code"),
                        r.optString("apk_url"), r.optString("notes")
                    )
                }
            }.onFailure { android.util.Log.i("MasStore", "self update check: " + it.message) }
        }
    }

    /** The release dressed as an app, so the same download and installer handle the store itself. */
    fun selfApp(r: Release): App = App(
        id = "self-store", name = "MAS STORE", pkg = "com.mas.store", developer = "MAS",
        category = "", description = r.notes, iconUrl = "", versionName = r.versionName,
        versionCode = r.versionCode, apkUrl = r.apkUrl, apkSize = 0, minAndroid = "",
        changelog = r.notes, rating = 0.0, downloads = 0, published = true, featured = false,
        screenshots = emptyList(), createdAt = "", updatedAt = ""
    )
}
