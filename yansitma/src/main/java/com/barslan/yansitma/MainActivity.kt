package com.barslan.yansitma

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Screen() }
    }
}

private val BLUE = Color(0xFF3D7BF0)
private val INK = Color(0xFF16192B)
private val MUTED = Color(0xFF66708A)

/** Sırayla dener; ilk açılabilen ayar ekranı kullanılır. */
private fun openFirst(context: Context, intents: List<Intent>): Boolean {
    for (i in intents) {
        val ok = runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (ok) return true
    }
    return false
}

/** Android'in yayın (Chromecast) ve kablosuz ekran listesi. */
private fun castIntents(): List<Intent> = listOf(
    Intent(Settings.ACTION_CAST_SETTINGS),
    Intent("android.settings.WIFI_DISPLAY_SETTINGS")
)

/** Google Home kuruluysa onu açar, yoksa Play Store'daki sayfasına götürür. */
private fun googleHome(context: Context): Intent =
    context.packageManager.getLaunchIntentForPackage("com.google.android.apps.chromecast.app")
        ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.chromecast.app"))

@Composable
private fun Screen() {
    val c = LocalContext.current
    fun go(intents: List<Intent>) {
        if (!openFirst(c, intents)) Toast.makeText(c, "Bu telefonda ayar ekranı bulunamadı", Toast.LENGTH_SHORT).show()
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFE6ECFF), Color(0xFFF3EEFF), Color(0xFFF7F8FC))))
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text("Telefon Yansıtma", color = INK, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("TV'ye yansıt ve Chromecast'i bağla", color = MUTED, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(BLUE, Color(0xFF8B5CF6), Color(0xFFEC4899))))
                .padding(20.dp)
        ) {
            Icon(Icons.Rounded.Cast, null, tint = Color.White, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(12.dp))
            Text("Ekran yansıtma", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Telefon ekranını TV veya Chromecast'e gönder", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { go(castIntents()) },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = BLUE)
            ) { Text("Yansıtmayı başlat", fontWeight = FontWeight.Bold) }
        }

        Spacer(Modifier.height(20.dp))
        Text("Bağlantı", color = INK, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(10.dp))
        ActionRow(Icons.Rounded.Cast, BLUE, "Chromecast'e bağlan", "Cihaz listesinden TV'yi seç") { go(castIntents()) }
        Spacer(Modifier.height(10.dp))
        ActionRow(Icons.Rounded.ScreenShare, Color(0xFF14B8A6), "Kablosuz ekran", "Miracast ile TV'ye yansıt") {
            go(listOf(Intent("android.settings.WIFI_DISPLAY_SETTINGS")))
        }
        Spacer(Modifier.height(10.dp))
        ActionRow(Icons.Rounded.Home, Color(0xFF8B5CF6), "Google Home", "Chromecast kurulumu ve adı") { go(listOf(googleHome(c))) }
        Spacer(Modifier.height(10.dp))
        ActionRow(Icons.Rounded.Wifi, Color(0xFFFF9F1C), "Wi-Fi ayarları", "Telefon ve TV aynı ağda olmalı") {
            go(listOf(Intent(Settings.ACTION_WIFI_SETTINGS)))
        }

        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.8f)).padding(16.dp)) {
            Text("TV ile birlikte kullanım", color = INK, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "TV'de BuGök Ana Ekran'daki Ekran yansıtma kısayolunu açın, sonra bu telefonda TV'yi seçin.",
                color = MUTED, fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, color: Color, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.8f))
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.72f)))),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = INK, fontWeight = FontWeight.SemiBold)
            Text(sub, color = MUTED, fontSize = 12.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MUTED)
    }
}
