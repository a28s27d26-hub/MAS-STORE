package com.mas.store

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * Watches the device's package list so the store stays live: an install or an uninstall shows up the
 * moment it happens, and an app that was just installed opens by itself.
 */
object Live {
    /** the package whose installer we just opened */
    @Volatile var awaitingInstall: String? = null
    /** installed while the store was behind another app: opened as soon as the store comes back */
    @Volatile var openOnResume: String? = null
    /** whether the store window is in front right now */
    @Volatile var foreground = false
    private var registered = false

    fun register(c: Context) {
        if (registered) return
        registered = true
        val app = c.applicationContext
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val pkg = i.data?.schemeSpecificPart ?: return
                android.util.Log.i("MasLive", "event " + i.action + " " + pkg + " replacing=" + i.getBooleanExtra(Intent.EXTRA_REPLACING, false))
                val replacing = i.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                Store.rescan()
                Store.refresh()
                val a = Store.apps.firstOrNull { it.pkg == pkg } ?: return
                if (i.action == Intent.ACTION_PACKAGE_REMOVED) {
                    if (!replacing) Downloads.map[a.id] = Dl(0f, "idle")
                    return
                }
                if (i.action != Intent.ACTION_PACKAGE_ADDED || replacing) return
                Downloads.map[a.id] = Dl(1f, "done")
                awaitingInstall = null
                Notify.installed(app, a.name)
                if (!openNow(app, pkg)) openOnResume = pkg
            }
        }
        // EXPORTED: the package broadcasts come from the system, and a not-exported receiver
        // never sees them. The filter only listens for the protected PACKAGE_* broadcasts.
        runCatching { ContextCompat.registerReceiver(app, r, f, ContextCompat.RECEIVER_EXPORTED) }
    }

    private fun openNow(c: Context, pkg: String): Boolean {
        val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { c.startActivity(i) }.isSuccess
    }

    fun onResume(c: Context) {
        val pkg = openOnResume ?: return
        openOnResume = null
        openNow(c, pkg)
    }
}
