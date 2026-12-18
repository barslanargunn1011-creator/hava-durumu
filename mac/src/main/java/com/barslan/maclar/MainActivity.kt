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
        Fav.init(this)
        openFromWidget(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = GREEN)) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) { Root { App() } }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        openFromWidget(intent)
    }

    private fun openFromWidget(i: android.content.Intent?) {
        val slug = i?.getStringExtra("slug"); val id = i?.getStringExtra("event")
        if (!slug.isNullOrBlank() && !id.isNullOrBlank()) Nav.game = slug to id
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
    var tab by remember { mutableIntStateOf(0) }
    val upcoming = list.filter { it.state != "post" && (it.state == "in" || it.time > now - 3 * 3600_000) }
    val past = list.filter { it.state == "post" }.reversed()
    val shown = if (tab == 0) upcoming else past

    Column(Modifier.fillMaxSize()) {
        // Takım başlığı
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(t.logo, 40.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(t.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(leagueName(t.league, "") + if (error) " · bağlantı hatası" else "", color = if (error) RED else MUTED, fontSize = 13.sp)
            }
            TextButton(onClick = { load() }, enabled = !loading) { Text(if (loading) "…" else "↻", color = Color.White, fontSize = 22.sp) }
            TextButton(onClick = { Nav.squad = t }) { Text("Kadro", color = Color.White, fontSize = 14.sp) }
            TextButton(onClick = { picking = true }) { Text("Değiştir", color = GREEN, fontSize = 14.sp) }
        }
        // Sekmeler
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            listOf("Fikstür", "Sonuçlar").forEachIndexed { i, title ->
                Text(
                    title, Modifier.padding(end = 8.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (tab == i) Color.White else CARD).clickable { tab = i }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    color = if (tab == i) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            if (shown.isEmpty()) item {
                Text(if (loading) "Yükleniyor…" else if (tab == 0) "Planlanmış maç yok." else "Sonuç yok.", color = MUTED, modifier = Modifier.padding(12.dp))
            }
            // Arka arkaya aynı yarışmanın maçları tek kartta toplanır
            val groups = mutableListOf<MutableList<Match>>()
            shown.take(30).forEach { m -> if (groups.lastOrNull()?.first()?.slug == m.slug) groups.last().add(m) else groups.add(mutableListOf(m)) }
            groups.forEachIndexed { gi, g ->
                item(key = "g$gi" + g.first().id) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(CARD)) {
                        Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Logo(g.first().leagueLogo, 16.dp)
                            Text(g.first().leagueName, Modifier.padding(start = 8.dp), color = MUTED, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        g.forEach { MatchLine(it, t) }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
            item { Text("Veri: ESPN", color = MUTED, fontSize = 11.sp, modifier = Modifier.padding(8.dp)) }
        }
    }
}

/** Ev sahibi solda, saat ya da skor ortada, deplasman sağda. */
@Composable
private fun MatchLine(m: Match, team: Team) {
    val me = team.short.ifBlank { team.name }
    val (homeName, homeLogo) = if (m.home) me to team.logo else m.opponent to m.opponentLogo
    val (awayName, awayLogo) = if (m.home) m.opponent to m.opponentLogo else me to team.logo
    val zone = java.time.ZoneId.systemDefault()
    val day = java.time.Instant.ofEpochMilli(m.time).atZone(zone)
    Column(Modifier.fillMaxWidth().clickable { Nav.game = m.slug to m.id }) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            day.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale("tr", "TR"))),
            Modifier.width(46.dp), color = MUTED, fontSize = 11.sp, maxLines = 1
        )
        Text(homeName, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = if (m.home) FontWeight.Bold else FontWeight.Normal,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.padding(horizontal = 6.dp)) { Logo(homeLogo, 18.dp) }
        Column(Modifier.width(62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (m.state) {
                "in" -> {
                    Text(scoreText(m), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(m.clock.ifBlank { "Canlı" }, color = RED, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                "post" -> {
                    val r = resultLetter(m)
                    Text(
                        scoreText(m),
                        Modifier.clip(RoundedCornerShape(8.dp)).background(when (r) { "G" -> GREEN.copy(alpha = 0.25f); "M" -> RED.copy(alpha = 0.25f); else -> Color(0x33FFFFFF) })
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold
                    )
                }
                else -> Text(day.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x1FFFFFFF)).padding(horizontal = 8.dp, vertical = 3.dp),
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        Box(Modifier.padding(horizontal = 6.dp)) { Logo(awayLogo, 18.dp) }
        Text(awayName, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = if (!m.home) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val tv = trTv(m.slug, team.name, m.opponent).ifBlank { m.tv }
    if (tv.isNotBlank()) Text("📺  $tv", Modifier.fillMaxWidth().padding(bottom = 6.dp), color = MUTED, fontSize = 11.sp,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Maça dokununca açılan ayrıntı: yayıncı, stadyum, goller/kartlar ve istatistikler. */
@Composable
private fun MatchDetail(m: Match, team: Team) {
    var d by remember { mutableStateOf<Detail?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(m.id) { d = runCatching { detail(m.slug, m.id, team.id) }.onFailure { failed = true }.getOrNull() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(12.dp)) {
        val x = d
        when {
            failed -> Text("Ayrıntılar alınamadı", color = MUTED, fontSize = 13.sp)
            x == null -> Text("Yükleniyor…", color = MUTED, fontSize = 13.sp)
            else -> {
                val tv = x.tv.ifBlank { m.tv }
                Text("📺  " + tv.ifBlank { "Yayıncı bilgisi yok" }, color = Color.White, fontSize = 13.sp)
                if (x.venue.isNotBlank()) Text("🏟  ${x.venue}", color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                if (x.events.isNotEmpty()) {
                    Text("Maç olayları", color = GREEN, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                    x.events.forEach { Text(it, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                }
                if (x.stats.isNotEmpty()) {
                    val me = team.short.ifBlank { team.name }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
                        Text(me, Modifier.weight(1f), color = GREEN, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("İstatistik", color = MUTED, fontSize = 12.sp)
                        Text(m.opponent, Modifier.weight(1f), color = GREEN, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    x.stats.forEach { st ->
                        val a = st.mine.filter { it.isDigit() || it == '.' }.toFloatOrNull() ?: 0f
                        val b = st.theirs.filter { it.isDigit() || it == '.' }.toFloatOrNull() ?: 0f
                        val share = if (a + b > 0f) a / (a + b) else 0.5f
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(st.mine, Modifier.width(44.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(st.label, Modifier.weight(1f), color = MUTED, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Text(st.theirs, Modifier.width(44.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 3.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x22FFFFFF))) {
                            if (share > 0f) Box(Modifier.weight(share.coerceAtLeast(0.01f)).fillMaxHeight().background(GREEN))
                            if (share < 1f) Box(Modifier.weight((1f - share).coerceAtLeast(0.01f)).fillMaxHeight().background(Color(0x55FFFFFF)))
                        }
                    }
                }
                if (x.events.isEmpty() && x.stats.isEmpty()) Text(if (m.state == "pre") "İstatistikler maç başlayınca gelir" else "Bu maç için istatistik yok",
                    color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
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
