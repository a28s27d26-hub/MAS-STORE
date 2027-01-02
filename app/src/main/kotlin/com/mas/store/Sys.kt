package com.mas.store

import android.app.Notification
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isBusy(id: String): Boolean {
        val d = map[id] ?: return false
        return d.state == "downloading" || d.state == "installing"
    }

    fun start(ctx: Context, app: App) {
        if (isBusy(app.id)) return
        if (app.apkUrl.isBlank()) {
            map[app.id] = Dl(0f, "error", "لا يوجد ملف للتطبيق")
            return
        }
        map[app.id] = Dl(0f, "downloading")
        scope.launch {
            try {
                val dir = File(ctx.filesDir, "apk")
                dir.mkdirs()
                val file = File(dir, app.id + ".apk")
                if (file.exists()) file.delete()
                val c = (URL(app.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "MAS-STORE")
                    setRequestProperty("Accept", "*/*")
                }
                c.connect()
                if (c.responseCode !in 200..299) throw RuntimeException("HTTP " + c.responseCode)
                val total = c.contentLength.toLong()
                c.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(128 * 1024)
                        var done = 0L
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            done += r
                            if (total > 0) {
                                val p = done.toFloat() / total.toFloat()
                                withContext(Dispatchers.Main) { map[app.id] = Dl(p, "downloading") }
                            }
                        }
                    }
                }
                withContext(Dispatchers.Main) { map[app.id] = Dl(1f, "installing") }
                runCatching { Repo.registerDownload(app, Store.deviceId) }
                install(ctx, app, file)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { map[app.id] = Dl(0f, "error", e.message ?: "فشل التحميل") }
            }
        }
    }

    suspend fun install(ctx: Context, app: App, file: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(app.pkg)
        val sessionId = pi.createSession(params)
        val session = pi.openSession(sessionId)
        try {
            session.openWrite("base.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(ctx, InstallReceiver::class.java)
            intent.putExtra("appId", app.id)
            intent.putExtra("appName", app.name)
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            else PendingIntent.FLAG_UPDATE_CURRENT
            val pi2 = PendingIntent.getBroadcast(ctx, sessionId, intent, flags)
            session.commit(pi2.intentSender)
        } catch (e: Exception) {
            withContext(Dispatchers.Main) { map[app.id] = Dl(0f, "error", e.message ?: "تعذر التثبيت") }
        } finally {
            session.close()
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("appId") ?: return
        val name = intent.getStringExtra("appName") ?: "التطبيق"
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirm) }
            }
            Downloads.map[id] = Dl(1f, "installing")
            return
        }
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Downloads.map[id] = Dl(1f, "done")
            Notify.installed(context, name)
            Store.refresh()
        } else {
            val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "تم الإلغاء"
            Downloads.map[id] = Dl(0f, "error", msg)
        }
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
