package com.barslan.piyasa

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private val BG = Color(0xFF0C1218)
private val CARD = Color(0xFF16202A)
private val MUTED = Color(0xFF8D9AA8)
private val GOLDC = Color(0xFFFFD36B)
private val BLUE = Color(0xFF6FD3FF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshNow(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) { Screen() }
            }
        }
    }
}

@Composable
private fun Screen() {
    val context = LocalContext.current
    var quotes by remember { mutableStateOf(load(context).first) }
    var at by remember { mutableLongStateOf(load(context).second) }
    var tab by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    var alarmFor by remember { mutableStateOf<String?>(null) }
    var alarmTick by remember { mutableIntStateOf(0) }
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}

    // Uygulama açıkken 30 saniyede bir canlı yenileme
    LaunchedEffect(tick) {
        while (true) {
            runCatching { fetchAll() }.onSuccess { (q, s) ->
                quotes = q; at = System.currentTimeMillis(); failed = false
                save(context, q, s); History.record(context, q); draw(context)
            }.onFailure { failed = true }
            delay(30_000)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        // Başlık
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).shadow(10.dp, RoundedCornerShape(15.dp)).clip(RoundedCornerShape(15.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFFFE08A), Color(0xFFE0A526)))), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MonetizationOn, null, tint = Color(0xFF14110A), modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Altın ve Döviz", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (failed) Color(0xFFFF6B6B) else Color(0xFF34D07F)))
                    Text(
                        (if (at > 0) "Canlı · " + SimpleDateFormat("HH:mm:ss", Locale("tr", "TR")).format(Date(at)) else "Yükleniyor…") +
                            if (failed) " · bağlantı hatası" else "",
                        Modifier.padding(start = 6.dp), color = if (failed) Color(0xFFFF6B6B) else MUTED, fontSize = 12.sp
                    )
                }
            }
            Box(Modifier.size(44.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(CARD).clickable { tick++ }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Refresh, "Yenile", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
        // Öne çıkan kalem (Altın: Gram Altın, Döviz: Dolar)
        if (tab != 2) {
            val f = if (tab == 0) GOLD.first() else FX.first()
            val fq = quotes[f.name]
            GoldHero(Modifier.padding(top = 14.dp)) {
                Text(f.name + " · satış", color = Color(0xFF14110A).copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(fq?.let { money(it.sell, it.usd) } ?: "—", color = Color(0xFF14110A), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(fq?.let { changeText(it.change) } ?: "—", color = Color(0xFF14110A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        TabBar(tab) { tab = it }
        if (tab != 2) Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
            Text("", Modifier.weight(1f))
            Text("Alış", Modifier.width(92.dp), color = MUTED, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text("Satış", Modifier.width(96.dp).padding(start = 8.dp), color = MUTED, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        if (tab == 2) WalletPanel(quotes) else LazyColumn {
            items(if (tab == 0) GOLD else FX) { item ->
                val q = quotes[item.name]
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).shadow(4.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(CARD)
                    .clickable { open = if (open == item.name) null else item.name }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ItemTile(item.name)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(item.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(q?.let { changeText(it.change) } ?: "—", color = Color(changeColor(q?.change ?: 0.0)), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(q?.let { money(it.buy, it.usd) } ?: "—", Modifier.width(92.dp), color = Color(0xFFCFD6DD), fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        Text(q?.let { money(it.sell, it.usd) } ?: "—", Modifier.width(96.dp).padding(start = 8.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    val myAlarms = remember(alarmTick) { History.alarms(context).filter { it.name == item.name } }
                    if (open == item.name) {
                        PriceChart(item.name, item.usd)
                        myAlarms.forEach { a ->
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Alarm · ${if (a.above) "Üstüne çıkınca" else "Altına inince"}: ${money(a.price, item.usd)}", Modifier.weight(1f), color = Color.White, fontSize = 13.sp)
                                Text("Sil", Modifier.clickable { History.removeAlarm(context, a.id); alarmTick++ }.padding(6.dp), color = Color(0xFFFF6B6B), fontSize = 13.sp)
                            }
                        }
                        Text("+ Fiyat alarmı kur", Modifier.padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(GOLDC.copy(alpha = 0.18f))
                            .clickable {
                                if (android.os.Build.VERSION.SDK_INT >= 33) notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                alarmFor = item.name
                            }.padding(horizontal = 12.dp, vertical = 8.dp), color = GOLDC, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    } else if (myAlarms.isNotEmpty()) Text("${myAlarms.size} alarm kurulu", color = GOLDC, fontSize = 12.sp)
                }
            }
            item {
                Text(
                    "Widget'lar Android'in izin verdiği sıklıkta, yaklaşık 15 dakikada bir yenilenir. Veri: Truncgil Finans. Yatırım tavsiyesi değildir.",
                    Modifier.padding(top = 14.dp), color = MUTED, fontSize = 12.sp
                )
            }
        }
    }
    alarmFor?.let { name ->
        val q = quotes[name]
        var text by remember(name) { mutableStateOf(q?.sell?.let { String.format(Locale("tr", "TR"), "%.2f", it) }.orEmpty()) }
        var above by remember(name) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { alarmFor = null },
            title = { Text("$name alarmı") },
            text = {
                Column {
                    Text("Şu an: " + (q?.let { money(it.sell, it.usd) } ?: "—"), color = MUTED, fontSize = 13.sp)
                    Row(Modifier.padding(vertical = 10.dp)) {
                        listOf(true to "Üstüne çıkınca", false to "Altına inince").forEach { (v, t) ->
                            Text(t, Modifier.padding(end = 8.dp).clip(RoundedCornerShape(14.dp)).background(if (above == v) GOLDC.copy(alpha = 0.25f) else CARD)
                                .clickable { above = v }.padding(horizontal = 12.dp, vertical = 8.dp), color = if (above == v) GOLDC else Color.White, fontSize = 14.sp)
                        }
                    }
                    OutlinedTextField(text, { text = it }, label = { Text("Hedef fiyat") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                    Text("Kontrol yaklaşık 15 dakikada bir yapılır; hedefe ulaşınca bir kez bildirim gelir.", Modifier.padding(top = 8.dp), color = MUTED, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = parseNumber(text)
                    if (v > 0) { History.addAlarm(context, name, above, v); alarmTick++; alarmFor = null }
                }) { Text("Kur") }
            },
            dismissButton = { TextButton(onClick = { alarmFor = null }) { Text("Vazgeç") } }
        )
    }
}

/** Telefonda biriken satış fiyatlarından çizgi grafik: Gün / Hafta / Ay. */
@Composable
private fun PriceChart(name: String, usd: Boolean) {
    val context = LocalContext.current
    var range by remember { mutableIntStateOf(0) }
    val span = listOf(24L, 24L * 7, 24L * 30)[range] * 3600_000
    val now = System.currentTimeMillis()
    val pts = remember(name, range) { History.points(context, name).filter { now - it.first <= span } }
    Row(Modifier.padding(top = 12.dp)) {
        listOf("Gün", "Hafta", "Ay").forEachIndexed { i, t ->
            Text(t, Modifier.padding(end = 6.dp).clip(RoundedCornerShape(12.dp)).background(if (range == i) BLUE.copy(alpha = 0.25f) else Color.Transparent)
                .clickable { range = i }.padding(horizontal = 12.dp, vertical = 6.dp), color = if (range == i) BLUE else MUTED, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (pts.size < 2) {
        Text("Grafik için henüz yeterli veri yok. Fiyatlar telefonda biriktikçe (her ~15 dk) grafik dolacak.", Modifier.padding(vertical = 14.dp), color = MUTED, fontSize = 13.sp)
        return
    }
    val lo = pts.minOf { it.second }; val hi = pts.maxOf { it.second }
    val up = pts.last().second >= pts.first().second
    val col = if (up) Color(0xFF34D07F) else Color(0xFFFF6B6B)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("En düşük ${money(lo, usd)}", Modifier.weight(1f), color = MUTED, fontSize = 12.sp)
        Text("En yüksek ${money(hi, usd)}", color = MUTED, fontSize = 12.sp)
    }
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(130.dp).padding(vertical = 8.dp)) {
        val t0 = pts.first().first.toFloat(); val t1 = pts.last().first.toFloat()
        val r = (hi - lo).takeIf { it > 0 } ?: 1.0
        fun x(t: Long) = (t - t0) / (t1 - t0).coerceAtLeast(1f) * size.width
        fun y(v: Double) = (size.height - ((v - lo) / r * size.height)).toFloat()
        val line = androidx.compose.ui.graphics.Path().apply { pts.forEachIndexed { i, (t, v) -> if (i == 0) moveTo(x(t), y(v)) else lineTo(x(t), y(v)) } }
        val fill = androidx.compose.ui.graphics.Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(fill, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(col.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(line, col, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}
