package com.barslan.telefon

import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Kişiler uygulamasındaki profilden açılan "Arama ekranı" seçimi. */
class AramaEkraniActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kisi = contactFor(this, intent?.getStringExtra("number").orEmpty())
        if (kisi == null) { Toast.makeText(this, "Kişi açılamadı. Telefon'a rehber izni ver.", Toast.LENGTH_LONG).show(); finish(); return }
        enableEdgeToEdge()
        setContent {
            Themed(Color(0xFF2FBF71)) {
                Box(Modifier.fillMaxSize().background(Look.bg).safeDrawingPadding()) {
                    val veri by produceState<Pair<List<String>, Bitmap?>?>(null) {
                        value = withContext(Dispatchers.IO) {
                            (contactInfo(applicationContext, kisi.id).numbers.map { it.first } + kisi.number).distinct() to photoForId(applicationContext, kisi.id, true)
                        }
                    }
                    veri?.let { (numaralar, foto) -> AramaEkraniSec(kisi.name, numaralar, foto) { finish() } }
                }
            }
        }
    }
}
