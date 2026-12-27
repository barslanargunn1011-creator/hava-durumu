package com.barslan.ceviri

import android.content.Intent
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
        val gelen = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        setContent {
            MaterialTheme(lightColorScheme(primary = Color(0xFF5E5CE6), surface = Color.White, background = Color.White)) {
                CeviriEkrani(gelen)
            }
        }
    }
}
