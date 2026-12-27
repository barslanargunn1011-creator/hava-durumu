package com.barslan.indirici

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Indirici.yukle(this)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (savedInstanceState == null) baglantiAl(intent)
        setContent {
            MaterialTheme(lightColorScheme(primary = Color(0xFF0A84FF), surface = Color.White, background = Color.White)) {
                IndiriciEkrani()
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); baglantiAl(intent) }

    /** Tarayıcıdan ya da paylaşımdan gelen bağlantıyı doğrudan indirir. */
    private fun baglantiAl(i: Intent?) {
        val adres = when (i?.action) {
            Intent.ACTION_VIEW -> i.dataString
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.split(" ", "\n")?.firstOrNull { it.startsWith("http") }
            else -> null
        } ?: return
        Indirici.ekle(this, adres)
    }
}
