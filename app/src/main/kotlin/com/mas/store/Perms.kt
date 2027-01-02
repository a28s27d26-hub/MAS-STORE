package com.mas.store

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * The permissions this app needs, asked in order on the first launch: notifications, then
 * "install unknown apps". Each is asked once — after that the answer is the answer.
 */
object Perms {
    const val REQ_NOTIF = 71

    fun ensure(a: Activity) {
        Prefs.loadNotifAsked(a)
        Prefs.loadInstallAsked(a)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(a, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !Prefs.notifAsked
        ) {
            Prefs.markNotifAsked(a)
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
            return
        }
        // install-unknown-apps has no dialog of its own: it is a switch in the device settings
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls() && !Prefs.installAsked) {
            Prefs.markInstallAsked(a)
            Downloads.openInstallSettings(a)
        }
    }
}
