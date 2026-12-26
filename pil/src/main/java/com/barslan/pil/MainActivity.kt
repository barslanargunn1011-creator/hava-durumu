package com.barslan.pil

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private var tik by mutableIntStateOf(0)
    private var pil by mutableStateOf<Pil?>(null)
    private val alici = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { pil = pilOku(c, i) } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PilServis.ayarla(this)
        setContent { MaterialTheme(lightColorScheme(primary = Yesil)) { pil?.let { Ekran(it, tik) } } }
    }
    override fun onStart() { super.onStart(); registerReceiver(alici, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    override fun onStop() { super.onStop(); unregisterReceiver(alici) }
    override fun onResume() { super.onResume(); tik++; widgetYenile(this) }
}

@Composable
private fun Ekran(p: Pil, tik: Int) {
    val c = LocalContext.current
    var uyari by remember { mutableStateOf(Ayar.uyari(c)) }
    var sinir by remember { mutableIntStateOf(Ayar.sinir(c)) }
    val izin = remember(tik) { kullanimIzni(c) }
    val k by produceState<Kullanim?>(null, tik, izin) { value = if (izin) withContext(Dispatchers.IO) { runCatching { kullanim(c) }.getOrNull() } else null }
    val saglik = remember(p.yuzde) { Gecmis.saglik(c, p) }
    val iste = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { PilServis.ayarla(c) }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) iste.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun izinAc() {
        if (runCatching { c.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${c.packageName}"))) }.isFailure)
            runCatching { c.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFC6F0DA), Color(0xFFE3F1EF), Color(0xFFEAF1FA))))
        .verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Pil Bakımı", color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Kart {
            Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                    val renk = if (p.yuzde <= 20 && !p.takili) Color(0xFFD0561B) else Color(0xFF12855A)
                    Canvas(Modifier.fillMaxSize()) {
                        val s = 13.dp.toPx(); val a = Offset(s / 2, s / 2); val b = Size(size.width - s, size.height - s)
                        drawArc(Color(0xFFD3DDD9), 0f, 360f, false, a, b, style = Stroke(s))
                        drawArc(renk, -90f, 3.6f * p.yuzde, false, a, b, style = Stroke(s, cap = StrokeCap.Round))
                    }
                    Text("%${p.yuzde}", color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f).padding(start = 20.dp)) {
                    Text(if (p.takili) "Dolmasına" else "Kalan süre", color = Muted, fontSize = 15.sp)
                    Text(p.kalan, color = Ink, fontSize = if (p.kalanDk > 0) 25.sp else 20.sp, fontWeight = FontWeight.Bold)
                    Text("Sıcaklık", Modifier.padding(top = 10.dp), color = Muted, fontSize = 15.sp)
                    Text("${p.derece.roundToInt()} °C, ${p.isi}", color = if (p.derece >= 39) Color(0xFFB3400F) else Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Kutu("Pil sağlığı", saglik?.let { "%$it" } ?: "Bilinmiyor", when {
                saglik == null -> "Telefon veri vermedi"
                saglik >= 85 -> "İyi, tahmini"; saglik >= 70 -> "Orta, tahmini"; else -> "Zayıf, tahmini"
            } + if (p.dongu > 0) ", ${p.dongu} döngü" else "", Modifier.weight(1f)) {}
            Kutu("Bugün ekran", if (izin) k?.let { sure(it.bugunDk) } ?: "…" else "İzin ver", if (izin) k?.let { "Dün ${sure(it.dunDk)}" } ?: "" else "Kullanım erişimi gerekir", Modifier.weight(1f)) { if (!izin) izinAc() }
        }
        Kart {
            Anahtar("%$sinir olunca haber ver", "Pil daha geç eskir", uyari) { uyari = it; Ayar.p(c).edit().putBoolean("uyari", it).apply(); PilServis.ayarla(c) }
            if (uyari) Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(80, 85, 90, 100).forEach { s ->
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (s == sinir) Yesil else Color.White)
                        .clickable(role = Role.RadioButton) { sinir = s; Ayar.p(c).edit().putInt("sinir", s).apply() }, contentAlignment = Alignment.Center) {
                        Text("%$s", color = if (s == sinir) Color.White else Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Kart {
            Text("Ekranda en çok kalanlar", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            val l = k?.uygulamalar.orEmpty()
            if (!izin) Izin("Kullanım erişimi", "Hangi uygulamanın ne kadar açık kaldığını görmek için", false) { izinAc() }
            else if (l.isEmpty()) Text("Bugün henüz veri yok", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 10.dp))
            l.forEach { (ad, dk) ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Row { Text(ad, Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(sure(dk), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                    Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFD3DDD9))) {
                        Box(Modifier.fillMaxWidth(dk.toFloat() / l.first().second.coerceAtLeast(1)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Color(0xFF12855A)))
                    }
                }
            }
            Izin("Kim ne kadar pil harcadı", "Telefonun kendi pil sayfasını açar", null) { runCatching { c.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) } }
        }
    }
}

@Composable
private fun Kutu(ad: String, deger: String, alt: String, m: Modifier, tikla: () -> Unit) =
    Box(m.fillMaxHeight().clickable(onClick = tikla)) { Kart {
        Text(ad, color = Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp))
        Text(deger, color = Ink, fontSize = if (deger.length > 9) 21.sp else 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(alt, color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
    } }
