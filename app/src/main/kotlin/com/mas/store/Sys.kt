package com.mas.store

import android.app.Notification
import android.app.Service
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.runtime.mutableStateMapOf
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

data class Dl(val progress: Float, val state: String, val message: String = "")

object Downloads {
    val map = mutableStateMapOf<String, Dl>()
    private val cancelFlags = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun isBusy(id: String): Boolean {
        val d = map[id] ?: return false
        return d.state == "downloading" || d.state == "installing" || d.state == "waiting"
    }

    /** Apps waiting for the install permission, and apks already on disk waiting for it. */
    private val want = java.util.LinkedHashMap<String, App>()
    private val ready = java.util.LinkedHashMap<String, Pair<String, File>>()

    private const val PENDING_APP = "pending_install_app"

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    /** The store came back to the front: if the permission is granted now, carry on without asking again. */
    fun resumeAfterPermission(ctx: Context) {
        val allowed = canInstall(ctx)
        val pid = Store.prefs(ctx).getString(PENDING_APP, null)
        android.util.Log.i("MasDl", "resume canInstall=" + allowed + " pending=" + pid)
        if (!allowed) return
        val pendingId = pid
        if (!pendingId.isNullOrBlank()) {
            val a = Store.byId(pendingId)
            if (a != null) {
                Store.prefs(ctx).edit().remove(PENDING_APP).apply()
                start(ctx, a)
            }
        }
        val w = want.values.toList(); want.clear()
        w.forEach { start(ctx, it) }
        val f = ready.entries.toList(); ready.clear()
        f.forEach { (id, v) -> install(ctx, id, v.first, v.second) }
    }

    fun start(ctx: Context, app: App) {
        if (isBusy(app.id)) return
        if (app.apkUrl.isBlank()) {
            map[app.id] = Dl(0f, "error", "لا يوجد ملف للتطبيق")
            return
        }
        android.util.Log.i("MasDl", "start " + app.id + " canInstall=" + canInstall(ctx))
        if (!canInstall(ctx)) {
            // asked once, up front: after it is granted the download and the install run themselves,
            // and the pending app is remembered on disk so it survives the app being restarted
            map[app.id] = Dl(0f, "need_permission", "اسمح للمتجر بتثبيت التطبيقات")
            want[app.id] = app
            Store.prefs(ctx).edit().putString(PENDING_APP, app.id).apply()
            Notify.installBlocked(ctx, app.name, app.id)
            return
        }
        Store.prefs(ctx).edit().remove(PENDING_APP).apply()
        cancelFlags.remove(app.id)
        map[app.id] = Dl(0f, "waiting")
        val i = Intent(ctx, DownloadService::class.java).apply {
            action = DownloadService.ACTION_START
            putExtra("id", app.id)
            putExtra("name", app.name)
            putExtra("url", app.apkUrl)
            putExtra("pkg", app.pkg)
            putExtra("version", app.versionCode)
        }
        runCatching { androidx.core.content.ContextCompat.startForegroundService(ctx, i) }
            .onFailure { map[app.id] = Dl(0f, "error", "تعذر بدء التحميل") }
    }

    /** The apk is on disk and waits for his tap on «اضغط للتثبيت». */
    fun markReady(id: String, name: String, file: File) {
        ready[id] = name to file
        map[id] = Dl(1f, "ready")
    }

    fun installReady(ctx: Context, id: String) {
        val v = ready[id] ?: return
        install(ctx, id, v.first, v.second)
    }

    fun cancel(ctx: Context, id: String) {
        cancelFlags[id] = true
        runCatching {
            ctx.startService(Intent(ctx, DownloadService::class.java).apply {
                action = DownloadService.ACTION_CANCEL
                putExtra("id", id)
            })
        }
        map[id] = Dl(0f, "idle", "تم إلغاء التحميل")
    }

    fun isCancelled(id: String): Boolean = cancelFlags[id] == true

    fun clearFlag(id: String) { cancelFlags.remove(id) }

    /** Starts the system package installer for a downloaded apk, and says why when it cannot. */
    fun install(ctx: Context, id: String, name: String, file: File): Boolean {
        if (!canInstall(ctx)) {
            ready[id] = name to file
            map[id] = Dl(1f, "ready")
            Notify.installBlocked(ctx, name, id)
            return false
        }
        val uri = runCatching {
            androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        }.getOrNull()
        if (uri == null) {
            map[id] = Dl(0f, "error", "تعذر تجهيز الملف للتثبيت")
            return false
        }
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        map[id] = Dl(1f, "installing")
        Store.byId(id)?.pkg?.let { Live.awaitingInstall = it }
        val started = runCatching { ctx.startActivity(i) }.isSuccess
        if (started) { ready.remove(id); map[id] = Dl(1f, "done") }
        // if the store is not in front, the system blocks that launch: the full-screen notification
        // brings the installer up over whatever app he is in
        if (!started || !Live.foreground) Notify.installReady(ctx, name, i, id)
        return true
    }

    fun openInstallSettings(ctx: Context) {
        runCatching {
            val i = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                .setData(android.net.Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        }
    }
}

/** Downloads one app at a time in the foreground, with a real progress notification and a cancel button. */
class DownloadService : Service() {
    companion object {
        const val ACTION_START = "com.mas.store.dl.START"
        const val ACTION_CANCEL = "com.mas.store.dl.CANCEL"
        const val CHANNEL = "mas_downloads"
        private const val NOTIF_ID = 4200
        private const val READY_ID = 4201
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: kotlinx.coroutines.Job? = null
    private var current: String? = null
    private var currentName: String = ""
    private var pending: ArrayDeque<Intent> = ArrayDeque()

    override fun onBind(intent: Intent?): android.os.IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "تنزيلات المتجر", NotificationManager.IMPORTANCE_LOW)
        ch.description = "تقدم تنزيل التطبيقات"
        ch.setShowBadge(false)
        nm.createNotificationChannel(ch)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (current == null && job == null) {
                    startForeground(NOTIF_ID, build(intent.getStringExtra("id") ?: "", intent.getStringExtra("name") ?: "", 0f, "في انتظار التحميل"))
                    run(intent)
                } else {
                    pending.addLast(intent)
                }
            }
            ACTION_CANCEL -> {
                val id = intent.getStringExtra("id") ?: ""
                if (id == current) {
                    Downloads.cancel(this, id)
                    job?.cancel()
                }
            }
        }
        return START_STICKY
    }

    private fun build(id: String, name: String, p: Float, text: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        b.setSmallIcon(R.drawable.ic_stat_masa)
            .setContentTitle(name)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, (p * 100).toInt().coerceIn(0, 100), false)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 90, Intent(this, MainActivity::class.java).apply { putExtra("open", "downloads") },
                    if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
        val cancel = PendingIntent.getService(
            this, id.hashCode(), Intent(this, DownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra("id", id)
            },
            if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION") b.addAction(Notification.Action.Builder(R.drawable.ic_stat_masa, "إلغاء", cancel).build())
        val n = b.build()
        runCatching { nm.notify(NOTIF_ID, n) }
        return n
    }

    private fun run(intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val name = intent.getStringExtra("name") ?: "التطبيق"
        val url = intent.getStringExtra("url") ?: ""
        val pkg = intent.getStringExtra("pkg") ?: ""
        current = id
        currentName = name
        job = scope.launch {
            try {
                Downloads.map[id] = Dl(0f, "downloading")
                build(id, name, 0f, "٠٪")
                val dir = File(filesDir, "apk")
                dir.mkdirs()
                val file = File(dir, id + ".apk")
                if (file.exists()) file.delete()
                val c = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "MAS-STORE")
                    setRequestProperty("Accept", "*/*")
                }
                c.connect()
                if (c.responseCode !in 200..299) throw RuntimeException("HTTP " + c.responseCode)
                val total = c.contentLength.toLong()
                var lastNotif = 0L
                c.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(128 * 1024)
                        var done = 0L
                        while (true) {
                            if (Downloads.isCancelled(id)) throw RuntimeException("cancelled")
                            val r = input.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            done += r
                            if (total > 0) {
                                val p = done.toFloat() / total.toFloat()
                                withContext(Dispatchers.Main) { Downloads.map[id] = Dl(p, "downloading") }
                                val now = System.currentTimeMillis()
                                if (now - lastNotif > 700) {
                                    lastNotif = now
                                    build(id, name, p, ar((p * 100).toInt()) + "٪ · " + sizeEn(done) + " من " + sizeEn(total))
                                }
                            }
                        }
                    }
                }
                if (Downloads.isCancelled(id)) throw RuntimeException("cancelled")
                runCatching { Repo.registerDownloadById(id, Store.deviceId, intent.getIntExtra("version", 0)) }
                // the download ends here: the button becomes «اضغط للتثبيت» and he taps it himself
                withContext(Dispatchers.Main) { Downloads.markReady(id, name, file) }
                build(id, name, 1f, "خلص التحميل — اضغط للتثبيت")
            } catch (e: Exception) {
                val cancelled = Downloads.isCancelled(id) || (e.message ?: "") == "cancelled"
                withContext(Dispatchers.Main) {
                    Downloads.map[id] = if (cancelled) Dl(0f, "idle", "تم إلغاء التحميل")
                    else Dl(0f, "error", e.message ?: "فشل التحميل")
                }
                Downloads.clearFlag(id)
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.cancel(NOTIF_ID)
                }
            } finally {
                current = null
                job = null
                next()
            }
        }
    }

    private fun next() {
        val n = pending.removeFirstOrNull()
        if (n == null) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
            }
            stopSelf()
        } else {
            run(n)
        }
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }
}

object Notifications {
    fun permissionGranted(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun areOn(c: Context): Boolean {
        if (!permissionGranted(c)) return false
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = nm.getNotificationChannel(Notify.CHANNEL)
            if (ch != null && ch.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }
}

object Notify {
    const val CHANNEL = "mas_store"
    private const val UPDATE_ID = 4101
    private const val NEW_ID = 4102

    fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "تنبيهات المتجر", NotificationManager.IMPORTANCE_DEFAULT)
        ch.description = "تطبيقات جديدة وتحديثات"
        ch.enableLights(true)
        nm.createNotificationChannel(ch)
    }

    private fun pending(c: Context, open: String): PendingIntent {
        val i = Intent(c, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("open", open)
        }
        val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        else PendingIntent.FLAG_UPDATE_CURRENT
        return PendingIntent.getActivity(c, open.hashCode(), i, flags)
    }

    fun canPost(c: Context): Boolean {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return if (Build.VERSION.SDK_INT >= 24) nm.areNotificationsEnabled() else true
    }

    private fun post(c: Context, id: Int, title: String, body: String, open: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(c)
        val n = b.setSmallIcon(R.drawable.ic_stat_masa)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending(c, open))
            .build()
        runCatching { nm.notify(id, n) }.onFailure {
            android.util.Log.e("MasNotify", "notify failed for " + id + ": " + it)
        }.also {
            android.util.Log.i("MasNotify", "posted " + id + " enabled=" + nm.areNotificationsEnabled())
        }
    }

    fun test(c: Context) {
        android.util.Log.i("MasNotify", "test notify, enabled=" + canPost(c))
        post(c, 4999, "إشعار تجربة", "لو وصلت دي يبقى الإشعارات شغالة", "home")
    }

    fun installed(c: Context, name: String) {
        post(c, 4103, "تم تثبيت " + name, "التطبيق جاهز للفتح من المتجر", "downloads")
    }

    fun onCatalog(c: Context, apps: List<App>, installed: Map<String, Long>) {
        val p = Store.prefs(c)
        val seen = p.getStringSet("seen_apps", emptySet()) ?: emptySet()
        val ids = apps.map { it.id }.toSet()
        val fresh = apps.filter { it.id !in seen }
        if (seen.isNotEmpty() && fresh.isNotEmpty()) {
            val a = fresh.first()
            post(c, NEW_ID, "تطبيق جديد على برونز", a.name + " · " + a.category + " — نزّله الآن", "new:" + a.id)
        }
        p.edit().putStringSet("seen_apps", ids).apply()

        val upd = apps.filter { installed[it.pkg] != null && (installed[it.pkg] ?: 0L) < it.versionCode }
        val lastCount = p.getInt("last_update_count", -1)
        if (upd.isNotEmpty() && upd.size != lastCount) {
            val names = upd.take(3).joinToString("، ") { it.name }
            val title = if (upd.size == 1) "تحديث متاح" else ar(upd.size) + " تطبيقات تحتاج تحديث"
            post(c, UPDATE_ID, title, names, "updates")
        }
        p.edit().putInt("last_update_count", upd.size).apply()
    }

    fun installBlocked(c: Context, name: String, appId: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(c)
        val i = Intent(c, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("open", "permission")
            putExtra("app", appId)
        }
        val pi = PendingIntent.getActivity(
            c, 4310, i,
            if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = b.setSmallIcon(R.drawable.ic_stat_masa)
            .setContentTitle("محتاج إذن التثبيت")
            .setContentText("اسمح للمتجر بتثبيت " + name + " — اضغط هنا")
            .setStyle(Notification.BigTextStyle().bigText("اسمح للمتجر بتثبيت " + name + " من إعدادات الجهاز، وبعدها التثبيت هيكمل لوحده."))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(4310, n) }
    }

    const val INSTALL_CHANNEL = "mas_install"

    fun ensureInstallChannel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(INSTALL_CHANNEL) != null) return
        val ch = NotificationChannel(INSTALL_CHANNEL, "التثبيت", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "يفتح المثبّت لما التحميل يخلص، حتى لو انت في تطبيق تاني"
        ch.setShowBadge(true)
        nm.createNotificationChannel(ch)
    }

    fun installReady(c: Context, name: String, view: Intent, appId: String) {
        ensureInstallChannel(c)
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, INSTALL_CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(c)
        val pi = PendingIntent.getActivity(
            c, 4311, view,
            if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = b.setSmallIcon(R.drawable.ic_stat_masa)
            .setContentTitle("اضغط لتثبيت " + name)
            .setContentText("التحميل خلص — اضغط هنا لبدء التثبيت")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(Notification.PRIORITY_HIGH)
            .setFullScreenIntent(pi, true)   // brings the installer up over whatever app is open
            .build()
        runCatching { nm.notify(4311, n) }
    }

    fun clearUpdates(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(UPDATE_ID)
    }
}

class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        return try {
            val list = Repo.catalog()
            val inst = Store.scanInstalled(applicationContext, list)
            Notify.onCatalog(applicationContext, list, inst)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

object Background {
    fun schedule(c: Context) {
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(15, TimeUnit.MINUTES).build()
        runCatching {
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("mas-store-updates", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
