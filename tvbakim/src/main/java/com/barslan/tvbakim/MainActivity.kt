package com.barslan.tvbakim

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private var tik by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(lightColorScheme(primary = Yesil)) { Ekran(tik) } }
    }
    override fun onResume() { super.onResume(); tik++ }
}

private fun ac(c: Context, vararg l: Intent) = l.any { runCatching { c.startActivity(it) }.isSuccess }

@Composable
private fun Ekran(tik: Int) {
    val c = LocalContext.current
    val kapsam = rememberCoroutineScope()
    var d by remember { mutableStateOf<Durum?>(null) }
    var mesaj by remember { mutableStateOf("") }
    var calisiyor by remember { mutableStateOf(false) }
    val odak = remember { FocusRequester() }
    LaunchedEffect(tik) { d = withContext(Dispatchers.IO) { olc(c) } }
    LaunchedEffect(Unit) { runCatching { odak.requestFocus() } }
    val cam = Modifier.clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.7f)).border(1.dp, Color.White, RoundedCornerShape(26.dp))

    Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFC2EAED), Color(0xFFE9F0F3), Color(0xFFD3DDFB)))).padding(horizontal = 44.dp, vertical = 28.dp)) {
        Text("TV Bakımı", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(top = 16.dp).fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Column(Modifier.width(300.dp).fillMaxHeight().then(cam).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val v = d
                val oran = if (v == null) 0f else 1f - v.diskBos.toFloat() / v.disk
                Box(Modifier.size(138.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val s = 13.dp.toPx(); val a = Offset(s / 2, s / 2); val b = Size(size.width - s, size.height - s)
                        drawArc(Color(0xFFCFDCE1), 0f, 360f, false, a, b, style = Stroke(s))
                        drawArc(if (oran > 0.9f) Color(0xFFC4481C) else Color(0xFF0A7A86), -90f, 360f * oran, false, a, b, style = Stroke(s, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (v == null) "…" else "%${(oran * 100).roundToInt()}", color = Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Text("dolu", color = Muted, fontSize = 14.sp)
                    }
                }
                if (v != null) {
                    Text("${boyut(v.diskBos)} boş, toplam ${boyut(v.disk)}", Modifier.padding(top = 10.dp), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Bellek: ${boyut(v.ram - v.ramBos)} / ${boyut(v.ram)}", Modifier.padding(top = 4.dp), color = Muted, fontSize = 14.sp)
                }
                Spacer(Modifier.weight(1f))
                if (mesaj.isNotBlank()) Text(mesaj, Modifier.padding(bottom = 10.dp), color = Yesil, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Dugme(if (calisiyor) "Temizleniyor" else "Belleği boşalt", true, Modifier.fillMaxWidth().focusRequester(odak)) {
                    if (!calisiyor) { calisiyor = true; kapsam.launch {
                        val a = withContext(Dispatchers.IO) { bellekAc(c) }
                        mesaj = if (a > 5_000_000) "${boyut(a)} bellek açıldı" else "Bellek zaten temiz"
                        d = withContext(Dispatchers.IO) { olc(c) }; calisiyor = false
                    } }
                }
                Spacer(Modifier.height(10.dp))
                Dugme(if (v != null && v.onbellek > 0) "Önbellek: ${boyut(v.onbellek)}" else "Depolama ayarları", false, Modifier.fillMaxWidth()) {
                    if (!ac(c, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), Intent(Settings.ACTION_SETTINGS))) mesaj = "TV bu sayfayı açmadı"
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().then(cam).padding(horizontal = 18.dp, vertical = 16.dp)) {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Yer kaplayan uygulamalar", Modifier.weight(1f), color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (d?.izin == false) Dugme("Son kullanımı göster", false, Modifier) {
                        if (!ac(c, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))) mesaj = "Bu TV kullanım erişimi vermiyor"
                    }
                }
                LazyColumn(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(6.dp)) {
                    items(d?.liste.orEmpty(), key = { it.pkg }) { u -> Satir(u, d?.izin == true) { ac(c, Intent(Intent.ACTION_DELETE, Uri.parse("package:${u.pkg}")), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${u.pkg}"))) } }
                }
                Text("Uygulamaya basınca TV kaldırmak isteyip istemediğini sorar.", Modifier.padding(start = 12.dp, top = 6.dp), color = Muted, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun Satir(u: Uygulama, izin: Boolean, tikla: () -> Unit) {
    val s = remember { MutableInteractionSource() }
    val on by s.collectIsFocusedAsState()
    Row(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(18.dp)).background(if (on) Color.White else Color.Transparent).border(3.dp, if (on) Yesil else Color.Transparent, RoundedCornerShape(18.dp))
        .clickable(s, null, onClick = tikla).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        u.simge?.let { Image(it.asImageBitmap(), null, Modifier.size(38.dp).clip(RoundedCornerShape(11.dp))) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(u.ad, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(boyut(u.boyut), color = Muted, fontSize = 14.sp)
        }
        if (on) Text("Kaldır", color = Color(0xFF8C2F12), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        else if (izin) Text(once(u.son), color = if (eski(u.son)) Color(0xFF8C2F12) else Muted, fontSize = 15.sp)
    }
}

@Composable
private fun Dugme(t: String, ana: Boolean, m: Modifier, tikla: () -> Unit) {
    val s = remember { MutableInteractionSource() }
    val on by s.collectIsFocusedAsState()
    Box(m.scale(if (on) 1.04f else 1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (ana) Yesil else Color(0xFFDBE6EA)).border(3.dp, if (on) Ink else Color.Transparent, RoundedCornerShape(24.dp))
        .clickable(s, null, onClick = tikla).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Text(t, color = if (ana) Color.White else Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}
