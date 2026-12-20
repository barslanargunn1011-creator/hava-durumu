package com.barslan.klavye

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner

private val Blue = Color(0xFF0B57D0)

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFFA8C7FA)) else lightColorScheme(primary = Blue)) { Screen(dark) }
        }
    }
}

@Composable
private fun Screen(dark: Boolean) {
    val c = LocalContext.current
    val p = remember { Prefs(c) }
    val bg = if (dark) Color(0xFF131314) else Color(0xFFF0F4F9)
    val card = if (dark) Color(0xFF1E1F20) else Color.White
    val ink = if (dark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F)
    val muted = if (dark) Color(0xFFA8A8A8) else Color(0xFF5E5E5E)
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val imm = c.getSystemService(InputMethodManager::class.java)
    val enabled = remember(tick) { imm?.enabledInputMethodList?.any { it.packageName == c.packageName } == true }
    val selected = remember(tick) { Settings.Secure.getString(c.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith(c.packageName) == true }

    Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).systemBarsPadding().padding(16.dp)) {
        Text("Klavye", color = ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))

        if (!enabled || !selected) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(card).padding(16.dp)) {
                Text("Kurulum", color = ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.height(8.dp))
                Step("1. Klavyeyi etkinleştir", done = enabled) { c.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                Step("2. Varsayılan klavye olarak seç", done = selected) { imm?.showInputMethodPicker() }
            }
            Spacer(Modifier.height(12.dp))
        }

        var test by remember { mutableStateOf("") }
        OutlinedTextField(test, { test = it }, placeholder = { Text("Burada dene…") }, modifier = Modifier.fillMaxWidth())

        key(tick) {
        Group("Görünüm", card, ink) {
            Choice("Tema", listOf("Sistem", "Açık", "Koyu"), p.theme, ink, muted) { p.theme = it; tick++ }
            if (Build.VERSION.SDK_INT >= 31) Toggle("Duvar kâğıdı renkleri (Material You)", p.dynamic, ink) { p.dynamic = it; tick++ }
            Toggle("Sayı satırı", p.numberRow, ink) { p.numberRow = it; tick++ }
            Toggle("Uzun basma ipuçları (tuşlardaki rakamlar)", p.hints, ink) { p.hints = it; tick++ }
            Toggle("Tuşa basınca büyük önizleme", p.preview, ink) { p.preview = it; tick++ }
            Slide("Tuş yüksekliği", p.keyHeight.toFloat(), 44f..66f, "${p.keyHeight} dp", ink, muted) { p.keyHeight = it.toInt(); tick++ }
        }
        Group("Yazma", card, ink) {
            Toggle("Öneri şeridi", p.suggestions, ink) { p.suggestions = it; tick++ }
            Toggle("Otomatik düzeltme", p.autocorrect, ink) { p.autocorrect = it; tick++ }
            Toggle("Otomatik büyük harf", p.autocap, ink) { p.autocap = it; tick++ }
            Toggle("Çift boşlukla nokta", p.doubleSpace, ink) { p.doubleSpace = it; tick++ }
            Toggle("Yazdığım kelimeleri öğren", p.learn, ink) { p.learn = it; tick++ }
            Slide("Uzun basma süresi", p.longPressMs.toFloat(), 200f..600f, "${p.longPressMs} ms", ink, muted) { p.longPressMs = it.toInt(); tick++ }
        }
        Group("Kaydırarak yazma", card, ink) {
            Toggle("Kaydırarak yazmayı aç", p.gesture, ink) { p.gesture = it; tick++ }
            Toggle("Parmak izini göster", p.trail, ink) { p.trail = it; tick++ }
        }
        Group("Ses ve titreşim", card, ink) {
            Toggle("Tuş titreşimi", p.vibrate, ink) { p.vibrate = it; tick++ }
            if (p.vibrate) Slide("Titreşim gücü", p.vibMs.toFloat(), 3f..40f, "${p.vibMs} ms", ink, muted) { p.vibMs = it.toInt(); tick++ }
            Toggle("Tuş sesi", p.sound, ink) { p.sound = it; tick++ }
        }
        Group("Pano", card, ink) {
            Toggle("Kopyaladıklarımı hatırla", p.clipboard, ink) { p.clipboard = it; tick++ }
        }
        }
        Spacer(Modifier.height(16.dp))
        Text("İpuçları: Boşluk tuşunda sağa-sola kaydırarak imleci taşı. Sil tuşundan sola kaydırarak kelime kelime sil. Boşluğa uzun basınca klavye değiştir. Önerinin üstüne uzun basınca o kelime unutulur.",
            color = muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Text("Kelime listesi: Hermit Dave FrequencyWords (CC BY-SA 4.0). İnternet izni yok; yazdıkların telefondan çıkmaz.", color = muted, fontSize = 12.sp)
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun Step(t: String, done: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !done, onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(if (done) "✓" else "○", color = if (done) Color(0xFF1E8E3E) else Blue, fontSize = 18.sp, modifier = Modifier.width(30.dp))
        Text(t, fontSize = 16.sp, modifier = Modifier.weight(1f), color = if (done) Color.Gray else MaterialTheme.colorScheme.onSurface)
        if (!done) Text("Aç ›", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Group(title: String, card: Color, ink: Color, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(card).padding(vertical = 4.dp), content = content)
}

@Composable
private fun Toggle(t: String, v: Boolean, ink: Color, on: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { on(!v) }.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(v, on)
    }
}

@Composable
private fun Choice(t: String, opts: List<String>, sel: Int, ink: Color, muted: Color, on: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(t, color = ink, fontSize = 16.sp)
        Row(Modifier.padding(top = 6.dp)) {
            opts.forEachIndexed { i, o ->
                FilterChip(selected = sel == i, onClick = { on(i) }, label = { Text(o) }, modifier = Modifier.padding(end = 8.dp))
            }
        }
    }
}

@Composable
private fun Slide(t: String, v: Float, range: ClosedFloatingPointRange<Float>, label: String, ink: Color, muted: Color, on: (Float) -> Unit) {
    var cur by remember(v) { mutableFloatStateOf(v) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row { Text(t, color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f)); Text(label, color = muted, fontSize = 14.sp) }
        Slider(cur, { cur = it }, valueRange = range, onValueChangeFinished = { on(cur) })
    }
}
