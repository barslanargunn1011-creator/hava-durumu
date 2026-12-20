package com.barslan.piyasa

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

    // Uygulama açıkken 30 saniyede bir canlı yenileme
    LaunchedEffect(tick) {
        while (true) {
            runCatching { fetchAll() }.onSuccess { (q, s) ->
                quotes = q; at = System.currentTimeMillis(); failed = false
                save(context, q, s); draw(context)
            }.onFailure { failed = true }
            delay(30_000)
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Altın ve Döviz", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            (if (at > 0) "Son güncelleme " + SimpleDateFormat("HH:mm:ss", Locale("tr", "TR")).format(Date(at)) else "Yükleniyor…") +
                " · her 30 sn yenilenir" + if (failed) " · bağlantı hatası" else "",
            color = if (failed) Color(0xFFFF6B6B) else MUTED, fontSize = 13.sp
        )
        Row(Modifier.padding(vertical = 14.dp)) {
            listOf("Altın" to GOLDC, "Döviz" to BLUE).forEachIndexed { i, (t, c) ->
                Text(
                    t, Modifier.padding(end = 10.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (tab == i) c.copy(alpha = 0.2f) else CARD).clickable { tab = i }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    color = if (tab == i) c else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { tick++ }) { Text("↻", color = Color.White, fontSize = 22.sp) }
        }
        Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            Text("", Modifier.weight(1f))
            Text("Alış", Modifier.width(96.dp), color = MUTED, fontSize = 12.sp)
            Text("Satış", Modifier.width(96.dp), color = MUTED, fontSize = 12.sp)
        }
        LazyColumn {
            items(if (tab == 0) GOLD else FX) { item ->
                val q = quotes[item.name]
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(CARD).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(q?.let { changeText(it.change) } ?: "—", color = Color(changeColor(q?.change ?: 0.0)), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(q?.let { money(it.buy, it.usd) } ?: "—", Modifier.width(96.dp), color = Color(0xFFCFD6DD), fontSize = 14.sp)
                    Text(q?.let { money(it.sell, it.usd) } ?: "—", Modifier.width(96.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
}
