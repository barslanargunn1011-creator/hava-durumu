package com.barslan.maclar

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val BG = Color(0xFF0E1412)
private val CARD = Color(0xFF18211D)
private val MUTED = Color(0xFF93A29A)
private val GREEN = Color(0xFF2BD46F)
private val RED = Color(0xFFE5484D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = GREEN)) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) { App() }
            }
        }
    }
}

@Composable
private fun Logo(url: String, size: Dp) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, url) { value = logo(context, url, 160) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
    }
}

@Composable
private fun App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var team by remember { mutableStateOf(savedTeam(context)) }
    var picking by remember { mutableStateOf(team == null) }
    var list by remember { mutableStateOf(savedMatches(context)) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    fun load() {
        val t = team ?: return
        loading = true
        error = false
        scope.launch {
            val fresh = runCatching { refreshLive(t, matches(t)) }.getOrNull()
            if (fresh != null && fresh.isNotEmpty()) {
                list = fresh
                saveMatches(context, fresh)
                context.getSharedPreferences("app", android.content.Context.MODE_PRIVATE).edit().putLong("full", System.currentTimeMillis()).apply()
                drawWidgets(context)
            } else if (fresh == null) error = true
            loading = false
            refreshNow(context)
        }
    }

    LaunchedEffect(team) { if (team != null) load() }

    if (picking) {
        Picker(onBack = if (team != null) ({ picking = false }) else null) { t ->
            saveTeam(context, t)
            saveMatches(context, emptyList())
            forceFull(context)
            list = emptyList()
            team = t
            picking = false
        }
        return
    }
    val t = team ?: return
    val now = System.currentTimeMillis()
    val upcoming = list.filter { it.state != "post" && (it.state == "in" || it.time > now - 3 * 3600_000) }
    val past = list.filter { it.state == "post" }.reversed()

    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(t.logo, 56.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(t.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(leagueName(t.league, ""), color = MUTED, fontSize = 14.sp)
                }
                TextButton(onClick = { picking = true }) { Text("Değiştir", color = GREEN) }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { load() }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = CARD)) {
                    Text(if (loading) "Yükleniyor…" else "↻ Yenile", color = Color.White)
                }
                if (error) Text("  Bağlantı hatası", color = RED, fontSize = 13.sp)
            }
            Text(
                "Widget eklemek için ana ekranda boş yere basılı tut → Widget'lar → Maçlar",
                Modifier.padding(top = 8.dp), color = MUTED, fontSize = 12.sp
            )
        }
        item { Section("Sıradaki maçlar") }
        if (upcoming.isEmpty()) item { Text(if (loading) "Yükleniyor…" else "Planlanmış maç bulunamadı.", color = MUTED, modifier = Modifier.padding(8.dp)) }
        items(upcoming.take(15), key = { "u" + it.id }) { MatchRow(it) }
        item { Section("Son sonuçlar") }
        if (past.isEmpty()) item { Text("Sonuç yok.", color = MUTED, modifier = Modifier.padding(8.dp)) }
        items(past.take(15), key = { "p" + it.id }) { MatchRow(it) }
        item { Text("Veri: ESPN", color = MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 16.dp)) }
    }
}

@Composable
private fun Section(title: String) =
    Text(title, Modifier.padding(top = 22.dp, bottom = 8.dp), color = GREEN, fontSize = 15.sp, fontWeight = FontWeight.Bold)

@Composable
private fun MatchRow(m: Match) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(CARD).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Logo(m.opponentLogo, 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text((if (m.home) "🏠 " else "✈️ ") + m.opponent, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.leagueName + " · " + whenText(m), color = MUTED, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when (m.state) {
            "in" -> Column(horizontalAlignment = Alignment.End) {
                Text(scoreText(m), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("● " + m.clock.ifBlank { "Canlı" }, color = RED, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            "post" -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(scoreText(m), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                val r = resultLetter(m)
                if (r.isNotEmpty()) Text(
                    r, Modifier.padding(start = 8.dp).clip(RoundedCornerShape(6.dp))
                        .background(when (r) { "G" -> GREEN; "M" -> RED; else -> Color(0xFF8A8F98) }).padding(horizontal = 7.dp, vertical = 2.dp),
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        Logo(m.leagueLogo, 26.dp)
    }
}

@Composable
private fun Picker(onBack: (() -> Unit)?, onPick: (Team) -> Unit) {
    var league by remember { mutableStateOf<Pair<String, String>?>(null) }
    var teams by remember { mutableStateOf<List<Team>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val current = league
    BackHandler(enabled = current != null || onBack != null) { if (current != null) league = null else onBack?.invoke() }
    LaunchedEffect(current) {
        teams = null; failed = false
        if (current != null) teams = runCatching { teams(current.first) }.onFailure { failed = true }.getOrNull()
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(if (current == null) "Ligini seç" else current.second, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(if (current == null) "Önce takımının ligini, sonra takımını seç" else "Takımını seç", color = MUTED, fontSize = 14.sp)
        if (current != null) BasicTextField(
            query, { query = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(GREEN),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(22.dp)).background(CARD).padding(horizontal = 18.dp, vertical = 12.dp),
            decorationBox = { inner -> if (query.isEmpty()) Text("🔍  Takım ara", color = MUTED); inner() }
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn {
            if (current == null) {
                items(LEAGUES) { l ->
                    Text(
                        l.second, Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(CARD)
                            .clickable { query = ""; league = l }.padding(16.dp),
                        color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                if (failed) item { Text("Takımlar yüklenemedi. İnternetini kontrol et.", color = RED) }
                else if (teams == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                items(teams.orEmpty().filter { query.isBlank() || it.name.contains(query, true) }, key = { it.id }) { t ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(CARD)
                            .clickable { onPick(t) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Logo(t.logo, 36.dp)
                        Text(t.name, Modifier.padding(start = 14.dp), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
