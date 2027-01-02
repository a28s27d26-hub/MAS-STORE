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
data class Route(val open: String?, val app: String?, val adminToken: String?)

class MainActivity : ComponentActivity() {
    private val route = mutableStateOf(Route(null, null, null))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Prefs.load(this)
        // Only the store app watches the catalogue; the admin app must not post store notifications.
        if (!BuildConfig.IS_ADMIN) {
            Store.boot(this)
            Background.schedule(this)
            Live.register(this)
        }
        Prefs.loadNotifAsked(this)
        // ask once, the first time the app opens; حسابي has a row that fixes it later if it is off
        if (Build.VERSION.SDK_INT >= 33 && !Prefs.notifAsked &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Prefs.markNotifAsked(this)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 71)
        }
        if (BuildConfig.DEBUG && intent?.getStringExtra("test_notify") != null) {
            Notify.test(this)
        }
        route.value = parse(intent)
        setContent {
            BzTheme {
                if (BuildConfig.IS_ADMIN) AdminApp(route) else StoreApp(route)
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
        route.value = parse(intent)
    }

    private fun parse(i: Intent?): Route {
        val open = i?.getStringExtra("open")
        val app = i?.getStringExtra("app")
        val token = if (BuildConfig.DEBUG) i?.getStringExtra("admin_token") else null
        return Route(open, app, token)
    }
}
