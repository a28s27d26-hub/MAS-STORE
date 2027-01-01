package com.mas.store

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.boot(this)
        Background.schedule(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 71)
        }
        val debugToken = if (BuildConfig.DEBUG) intent?.getStringExtra("admin_token") else null
        val open = intent?.getStringExtra("open")
        val appId = intent?.getStringExtra("app")
        setContent {
            BzTheme {
                if (BuildConfig.IS_ADMIN) AdminApp(debugToken, open) else StoreApp(open, appId)
            }
        }
    }
}
