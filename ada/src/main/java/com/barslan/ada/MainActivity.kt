package com.barslan.ada

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme { AdaScreen() }
        }
        intent.getStringExtra("dene")?.let { Demo.play(applicationContext, it, 60000L) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("dene")?.let { Demo.play(applicationContext, it, 60000L) }
    }
}

private fun notificationAccess(c: Context): Boolean =
    Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")?.contains(c.packageName) == true

private fun appLabel(c: Context, pkg: String): String = runCatching {
    c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

@Composable
private fun AdaScreen() {
    val c = LocalContext.current
    val prefs = remember { AdaPrefs.prefs(c) }
    var overlay by remember { mutableStateOf(Settings.canDrawOverlays(c)) }
    var access by remember { mutableStateOf(notificationAccess(c)) }
    var on by remember { mutableStateOf(AdaPrefs.on(c)) }
    var notif by remember { mutableStateOf(AdaPrefs.notifications(c)) }
    var music by remember { mutableStateOf(AdaPrefs.music(c)) }
    var calls by remember { mutableStateOf(AdaPrefs.calls(c)) }
    var tick by remember { mutableStateOf(0) }

    // İzin ekranından dönünce durum yeniden okunur; uygulama listesi de yenilenir.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlay = Settings.canDrawOverlays(c)
                access = notificationAccess(c)
                tick++
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    fun save(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    val apps = remember(tick) { AdaPrefs.seen(c).sorted() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F17))
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Ada", color = Color.White, fontSize = 32.sp)
        Text("Kamera çentiğinde bildirim, müzik ve aramaları gösterir.", color = Color(0xFF9CA3AF), fontSize = 15.sp)
        Spacer(Modifier.height(8.dp))
        Toggle("Ada açık", on) { on = it; save("on", it) }
        Toggle("Bildirimler", notif) { notif = it; save("notif", it) }
        Toggle("Müzik ve videolar", music) { music = it; save("music", it) }
        Toggle("Aramalar", calls) { calls = it; save("calls", it) }
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")))
        }) {
            Text(if (overlay) "Üstte gösterme izni: verildi" else "Üstte gösterme izni ver")
        }
        Button(onClick = {
            c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }) {
            Text(if (access) "Bildirim erişimi: verildi" else "Bildirim erişimi ver")
        }
        Spacer(Modifier.height(8.dp))
        Text("Dene", color = Color.White, fontSize = 20.sp)
        Text("Hapın alt kenarına dokun: kart açılır. Yukarı kaydır: toplanır.", color = Color(0xFF9CA3AF), fontSize = 14.sp)
        listOf(
            listOf("muzik" to "Müzik", "bildirim" to "Bildirim", "arama" to "Arama"),
            listOf("indirme" to "İndirme", "sayac" to "Sayaç")
        ).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (id, name) ->
                    Button(onClick = { Demo.play(c.applicationContext, id) }, enabled = overlay) { Text(name) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Uygulamalar", color = Color.White, fontSize = 20.sp)
        Text(
            "Bildirim gönderen uygulamalar. Kapattığın uygulamanın bildirimi ve müziği hapta gösterilmez.",
            color = Color(0xFF9CA3AF), fontSize = 14.sp
        )
        if (apps.isEmpty()) Text("Henüz bildirim gelmedi.", color = Color(0xFF9CA3AF), fontSize = 15.sp)
        apps.forEach { pkg ->
            Toggle(appLabel(c, pkg), AdaPrefs.allowed(c, pkg)) {
                AdaPrefs.setAllowed(c, pkg, it)
                tick++
            }
        }
    }
}

@Composable
private fun Toggle(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}
