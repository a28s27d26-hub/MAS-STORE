package com.mas.store

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat

/** Where an external intent wants the app to open. Used by notifications and by the screenshot run. */
data class Route(
    val open: String?,
    val app: String?,
    val adminToken: String?,
    val upd: Boolean = false,
    val updDays: Int = -1
)

class MainActivity : ComponentActivity() {
    private val route = mutableStateOf(Route(null, null, null))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Prefs.load(this)
        Neo.load(this)
        // screenshot hook: this launch behaves like a dead connection until the first load fails
        if (intent?.getStringExtra("offline") != null) Store.offlineUntil = System.currentTimeMillis() + 12000
        // Only the store app watches the catalogue; the admin app must not post store notifications.
        if (!BuildConfig.IS_ADMIN) {
            Store.boot(this)
            Acc.load(this)
            Background.schedule(this)
            Live.register(this)
        }
        // first launch: notifications, then the install permission, each asked once.
        // The admin app installs nothing, so it never asks.
        if (!BuildConfig.IS_ADMIN) Perms.ensure(this)
        if (BuildConfig.DEBUG && intent?.getStringExtra("test_notify") != null) {
            Notify.test(this)
        }
        applyHooks(intent)
        route.value = parse(intent)
        setContent {
            BzTheme {
                if (BuildConfig.IS_ADMIN) AdminApp(route) else NeoRoot(route)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (BuildConfig.IS_ADMIN) return
        // live: what is installed right now, plus anything the permission was holding back
        Live.foreground = true
        Store.rescan()
        Downloads.resumeAfterPermission(this)
        Live.onResume(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // whatever he answered, carry on to the next thing the app needs
        Perms.ensure(this)
    }

    override fun onPause() {
        Live.foreground = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (BuildConfig.DEBUG && intent?.getStringExtra("test_notify") != null) {
            Notify.test(this)
        }
        applyHooks(intent)
        if (intent?.getStringExtra("offline") != null) Store.offlineUntil = System.currentTimeMillis() + 12000
        route.value = parse(intent)
    }

    /** Screenshot hooks: --es theme light|dark, --es lang en|ar. Applied on a cold start and on a new intent. */
    private fun applyHooks(i: Intent?) {
        i?.getStringExtra("theme")?.let { if (it == "light") Neo.setDark(this, false) else if (it == "dark") Neo.setDark(this, true) }
        i?.getStringExtra("lang")?.let { Neo.setLang(this, it) }
    }

    private fun parse(i: Intent?): Route {
        val open = i?.getStringExtra("open")
        val app = i?.getStringExtra("app")
        val token = if (BuildConfig.DEBUG) i?.getStringExtra("admin_token") else null
        // screenshot hook for the self-update prompt: --es upd demo --es upfdays N
        val upd = i?.getStringExtra("upd") != null
        val updDays = i?.getStringExtra("upfdays")?.toIntOrNull() ?: -1
        return Route(open, app, token, upd, updDays)
    }
}
