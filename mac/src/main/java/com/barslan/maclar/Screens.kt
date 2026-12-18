package com.barslan.maclar

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val S_BG = Color(0xFF0E1412)
private val S_CARD = Color(0xFF18211D)
private val S_LINE = Color(0xFF243029)
private val S_MUTED = Color(0xFF93A29A)
private val S_GREEN = Color(0xFF2BD46F)
private val S_RED = Color(0xFFE5484D)
private val TR = Locale("tr", "TR")

/** Ekranlar arası geçiş: maç merkezi, kadro ve futbolcu sayfaları her sekmeden açılabilir. */
object Nav {
    var game by mutableStateOf<Pair<String, String>?>(null)
    var squad by mutableStateOf<Team?>(null)
    var player by mutableStateOf<String?>(null)
    var basket by mutableStateOf(false)
    var web by mutableStateOf<Pair<String, String>?>(null)
    var cup by mutableStateOf(false)
}

/** Açık veri akışı olmayan Türk ligleri: resmi / yayıncı sayfası uygulamanın içinde açılır. */
val TR_PAGES_FOOTBALL = listOf(
    "Nesine 2. Lig" to "https://www.tff.org/default.aspx?pageID=976",
    "Nesine 3. Lig" to "https://www.tff.org/Default.aspx?pageId=971",
    "Bölgesel Amatör Lig (BAL)" to "https://www.tff.org/default.aspx?pageID=1535"
)
val TR_PAGES_BASKET = listOf(
    "Basketbol Süper Ligi · Puan durumu" to "https://www.fanatik.com.tr/lig/turkiye-super-lig/basketbol/puan-durumu/",
    "Basketbol Süper Ligi · Fikstür" to "https://www.fanatik.com.tr/lig/turkiye-super-lig/basketbol/fikstur/",
    "Türkiye Basketbol Ligi (TBL)" to "https://www.fotomac.com.tr/turkiyebasketbolligi"
)

@Composable
fun TurkishLinks(basket: Boolean) {
    val pages = if (basket) TR_PAGES_BASKET else TR_PAGES_FOOTBALL
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(S_CARD).padding(vertical = 6.dp)) {
        Text(if (basket) "🇹🇷 Türk basketbol ligleri" else "🇹🇷 Türkiye Kupası ve alt ligler", Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(if (basket) "BSL yayını: beIN Sports · Skor ve puan durumu sayfası uygulama içinde açılır" else "Kupa yayını: ATV · A Spor · Alt ligler TFF'nin resmi sayfasından", Modifier.padding(horizontal = 14.dp),
            color = S_MUTED, fontSize = 11.sp)
        if (!basket) Row(Modifier.fillMaxWidth().clickable { Nav.cup = true }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🏆 Ziraat Türkiye Kupası · bütün turlar", Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Text("›", color = S_MUTED, fontSize = 18.sp)
        }
        pages.forEach { (t, u) ->
            Row(Modifier.fillMaxWidth().clickable { Nav.web = t to u }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t, Modifier.weight(1f), color = Color.White, fontSize = 14.sp); Text("›", color = S_MUTED, fontSize = 18.sp)
            }
        }
    }
}

/** Uygulama içi tarayıcı. */
@Composable
fun WebPage(title: String, url: String, onBack: () -> Unit) {
    var view by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    BackHandler { val v = view; if (v != null && v.canGoBack()) v.goBack() else onBack() }
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = S_GREEN)
        androidx.compose.ui.viewinterop.AndroidView(factory = { ctx ->
            android.webkit.WebView(ctx).apply {
                settings.javaScriptEnabled = true; settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true; settings.useWideViewPort = true; settings.builtInZoomControls = true; settings.displayZoomControls = false
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(v: android.webkit.WebView?, u: String?) { loading = false }
                }
                loadUrl(url); view = this
            }
        }, modifier = Modifier.weight(1f).fillMaxWidth())
    }
}

fun currentSeason(): Int { val d = LocalDate.now(); return if (d.monthValue >= 7) d.year else d.year - 1 }
fun seasonLabel(y: Int) = "$y/${(y + 1) % 100}".let { if ((y + 1) % 100 < 10) "$y/0${(y + 1) % 100}" else it }

@Composable
fun Pic(url: String, size: Dp, circle: Boolean = false, crop: Boolean = false, px: Int = 160) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, url) { value = logo(context, url, px) }
    Box(Modifier.size(size).then(if (circle) Modifier.clip(CircleShape).background(S_LINE) else Modifier), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = if (crop || circle) ContentScale.Crop else ContentScale.Fit) }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(text, Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Color.White else S_CARD).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 7.dp), color = if (on) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit, right: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 28.sp) }
        Text(title, Modifier.weight(1f), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        right()
    }
}

private fun hhmm(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

// =====================================================================
// Ana iskelet: alt menü + açılan sayfalar
// =====================================================================

@Composable
fun Root(teamTab: @Composable () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val g = Nav.game; val p = Nav.player; val sq = Nav.squad
    when {
        p != null -> { BackHandler { Nav.player = null }; PlayerScreen(p) { Nav.player = null }; return }
        g != null -> { BackHandler { Nav.game = null }
            if (g.first.startsWith("bb:")) BasketGameScreen(g.first, g.second) { Nav.game = null } else GameScreen(g.first, g.second) { Nav.game = null }; return }
        sq != null -> { BackHandler { Nav.squad = null }; TeamScreen(sq) { Nav.squad = null }; return }
        Nav.cup -> { BackHandler { Nav.cup = false }; CupScreen { Nav.cup = false }; return }
        Nav.web != null -> { val w = Nav.web!!; WebPage(w.first, w.second) { Nav.web = null }; return }
    }
    BackHandler(enabled = tab != 0) { tab = 0 }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> Column {
                    Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(S_CARD).padding(4.dp)) {
                        listOf("⚽ Futbol" to false, "🏀 Basketbol" to true).forEach { (t, b) ->
                            Text(t, Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (Nav.basket == b) (if (b) Color(0xFFFF8A3D) else S_GREEN) else Color.Transparent)
                                .clickable { Nav.basket = b }.padding(vertical = 8.dp), color = if (Nav.basket == b) Color.Black else Color.White,
                                fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }
                    if (Nav.basket) BasketMatches() else MatchesTab()
                }
                1 -> StandingsTab()
                2 -> NewsTab()
                else -> teamTab()
            }
        }
        HorizontalDivider(color = S_LINE)
        Row(Modifier.fillMaxWidth().background(Color(0xFF0A0F0D)).padding(vertical = 6.dp)) {
            listOf("⚽" to "Maçlar", "▦" to "Puan durumu", "📰" to "Haberler", "★" to "Takımım").forEachIndexed { i, (icon, label) ->
                Column(Modifier.weight(1f).clickable { tab = i }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(icon, fontSize = 20.sp, color = if (tab == i) S_GREEN else S_MUTED)
                    Text(label, fontSize = 11.sp, color = if (tab == i) S_GREEN else S_MUTED, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

// =====================================================================
// Maçlar: günün bütün maçları, liglere göre
// =====================================================================

@Composable
private fun MatchesTab() {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var day by remember { mutableStateOf(today) }
    var filter by remember { mutableIntStateOf(0) }
    var games by remember { mutableStateOf<List<Game>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    val closed = remember { mutableStateListOf<String>() }
    val myTeam = remember { savedTeam(context) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(day, reload) {
        games = null; failed = false
        while (true) {
            val r = runCatching { gamesOn(day, force = reload > 0) }
            r.onSuccess { games = it }.onFailure { if (games == null) failed = true }
            if (games.orEmpty().none { it.state == "in" }) break
            delay(30_000) // canlı maç varken 30 saniyede bir tazele
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (searching) androidx.compose.foundation.text.BasicTextField(query, { query = it }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(S_CARD).padding(horizontal = 16.dp, vertical = 10.dp),
                decorationBox = { inner -> if (query.isEmpty()) Text("Takım ya da lig ara", color = S_MUTED); inner() })
            else Text("Maçlar", Modifier.weight(1f), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { searching = !searching; if (!searching) query = "" }) { Text(if (searching) "✕" else "🔍", color = Color.White, fontSize = 18.sp) }
            TextButton(onClick = {
                android.app.DatePickerDialog(context, { _, y, m, d -> day = LocalDate.of(y, m + 1, d) }, day.year, day.monthValue - 1, day.dayOfMonth).show()
            }) { Text("📅", fontSize = 18.sp) }
            TextButton(onClick = { reload++ }) { Text("↻", color = Color.White, fontSize = 22.sp) }
        }
        val strip = rememberLazyListState(initialFirstVisibleItemIndex = 4)
        LazyRow(state = strip, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            items((-7..7).toList()) { off ->
                val d = today.plusDays(off.toLong())
                val on = d == day
                Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) S_GREEN else S_CARD).clickable { day = d }.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (off) { 0 -> "Bugün"; -1 -> "Dün"; 1 -> "Yarın"; else -> d.format(DateTimeFormatter.ofPattern("EEE", TR)) },
                        color = if (on) Color.Black else S_MUTED, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(d.format(DateTimeFormatter.ofPattern("d MMM", TR)), color = if (on) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        val all = games.orEmpty()
        Row(Modifier.padding(horizontal = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Tümü", filter == 0) { filter = 0 }
            Chip("★ Favoriler", filter == 5) { filter = 5 }
            Chip("Canlı (${all.count { it.state == "in" }})", filter == 1) { filter = 1 }
            Chip("Türkiye", filter == 2) { filter = 2 }
            Chip("Kupalar", filter == 4) { filter = 4 }
            Chip("TV'de", filter == 3) { filter = 3 }
        }
        val shown = all.filter { g ->
            when (filter) { 1 -> g.state == "in"; 2 -> g.slug.startsWith("tur.") || g.home.name.startsWith("Türk") || g.away.name.startsWith("Türk")
                || g.home.name.startsWith("Turk") || g.away.name.startsWith("Turk"); 3 -> g.tv.isNotBlank(); 5 -> Fav.game(g.id) || Fav.team(g.home.id) || Fav.team(g.away.id) || Fav.league(g.slug); 4 -> g.slug in CUP_SLUGS || g.slug.startsWith("uefa.") || g.slug.startsWith("conmebol.") || g.slug.startsWith("caf.c") || g.slug == "afc.champions" || g.slug == "tur.cup"; else -> true }
        }.filter { g -> query.isBlank() || g.home.name.contains(query, true) || g.away.name.contains(query, true) || g.league.contains(query, true) }
        val v = Fav.version
        // Favori ligler en üstte
        val groups = shown.groupBy { it.slug }.toList().sortedWith(compareBy({ (slug, _) -> if (v >= 0 && Fav.league(slug)) 0 else 1 }, { (slug, _) -> DAY_LEAGUES.indexOf(slug) }))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
            when {
                games == null && !failed -> item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = S_GREEN) } }
                failed -> item { Text("Bağlantı kurulamadı. ↻ ile tekrar dene.", color = S_RED, modifier = Modifier.padding(12.dp)) }
                shown.isEmpty() -> item { Text("Bu gün için maç yok.", color = S_MUTED, modifier = Modifier.padding(12.dp)) }
            }
            // Favorilerim: yıldızlanan maçlar, takımlar ve seçili takım en üstte
            val mine = shown.filter { g -> Fav.game(g.id) || Fav.team(g.home.id) || Fav.team(g.away.id) || (myTeam != null && (g.home.id == myTeam.id || g.away.id == myTeam.id)) }
            if (mine.isNotEmpty() && filter != 5) item(key = "fav") {
                LeagueCard("Favorilerim", "", false, {}, icon = "⭐") { mine.forEach { GameRow(it) } }
            }
            groups.forEach { (slug, list) ->
                item(key = slug) {
                    val open = slug !in closed
                    LeagueCard(list.first().league, list.first().leagueLogo, !open, { if (open) closed.add(slug) else closed.remove(slug) },
                        tv = list.first().tv, live = list.count { it.state == "in" }, icon = flagOf(slug), slug = slug) {
                        if (open) list.sortedWith(compareBy({ if (it.state == "in") 0 else 1 }, { it.time })).forEach { GameRow(it) }
                    }
                }
            }
            item { TurkishLinks(basket = false) }
            item { Text("Skor verisi: ESPN · Türkiye yayıncıları: 2026/27 yayın hakları", color = S_MUTED, fontSize = 11.sp, modifier = Modifier.padding(8.dp)) }
        }
    }
}

@Composable
private fun LeagueCard(title: String, logo: String, collapsed: Boolean, onToggle: () -> Unit, tv: String = "", live: Int = 0, icon: String = "", slug: String = "",
                       content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(S_CARD)) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF0B100E)).clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon.isNotBlank()) Text(icon, fontSize = 20.sp, modifier = Modifier.padding(end = 6.dp))
            if (logo.isNotBlank()) Pic(logo, 20.dp)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tv.isNotBlank()) Text("📺 $tv", color = S_MUTED, fontSize = 11.sp, maxLines = 1)
            }
            if (live > 0) Text("$live canlı", Modifier.clip(RoundedCornerShape(8.dp)).background(S_RED).padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            if (slug.isNotBlank()) Star(Fav.league(slug)) { Fav.toggleLeague(slug) }
            Text(if (collapsed) "▾" else "▴", color = S_MUTED, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp))
        }
        content()
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun GameRow(g: Game) {
    Row(Modifier.fillMaxWidth().clickable { if (g.slug == "tur.cup" && g.id.startsWith("cup")) Nav.cup = true else Nav.game = g.slug to g.id }
        .padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(46.dp)) {
            when (g.state) {
                "in" -> Text(g.clock, color = S_RED, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                "post" -> Text(g.clock, color = S_MUTED, fontSize = 12.sp)
                else -> Text(if (g.clock.isNotBlank()) g.clock else hhmm(g.time), color = Color.White, fontSize = 13.sp)
            }
        }
        Text(g.home.short.ifBlank { g.home.name }, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, textAlign = TextAlign.End,
            fontWeight = if (g.home.winner) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.padding(start = 6.dp)) { Pic(g.home.logo, 18.dp) }
        Text(if (g.state == "pre") "v" else "${g.home.score} - ${g.away.score}", Modifier.width(56.dp), color = if (g.state == "in") S_RED else Color.White,
            fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Box(Modifier.padding(end = 6.dp)) { Pic(g.away.logo, 18.dp) }
        Text(g.away.short.ifBlank { g.away.name }, Modifier.weight(1f), color = Color.White, fontSize = 14.sp,
            fontWeight = if (g.away.winner) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (g.tv.isNotBlank()) Text("📺", fontSize = 12.sp)
        Star(Fav.game(g.id), 18) { Fav.toggleGame(g.id) }
    }
}

@Composable
private fun TeamLine(s: Side, state: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Pic(s.logo, 18.dp)
        Text(s.short.ifBlank { s.name }, Modifier.weight(1f).padding(start = 8.dp), color = if (state == "post" && !s.winner) Color(0xFFC8D0CB) else Color.White,
            fontSize = 14.sp, fontWeight = if (s.winner) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s.score, color = if (state == "in") S_RED else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

// =====================================================================
// Maç merkezi
// =====================================================================

@Composable
private fun GameScreen(slug: String, id: String, onBack: () -> Unit) {
    var c by remember { mutableStateOf<GameCenter?>(null) }
    var failed by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var side by remember { mutableIntStateOf(0) }
    var table by remember { mutableStateOf<List<Standing>>(emptyList()) }
    LaunchedEffect(id) {
        while (true) {
            runCatching { gameCenter(slug, id) }.onSuccess { c = it }.onFailure { if (c == null) failed = true }
            if (c?.game?.state != "in") break
            delay(30_000)
        }
    }
    LaunchedEffect(id) { table = runCatching { standings(slug).flatMap { it.rows } }.getOrDefault(emptyList()) }
    val x = c; val g = x?.game
    fun teamOf(s: Side) = Team(s.id, s.name, s.short, s.logo, slug)
    Column(Modifier.fillMaxSize()) {
        // Başlık: iki takım, form kutuları, tarih ya da skor
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF1E3A2B), S_BG)))) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 28.sp) }
                Spacer(Modifier.weight(1f))
                Star(Fav.game(id), 24) { Fav.toggleGame(id) }
                Spacer(Modifier.width(8.dp))
            }
            if (x == null) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { if (failed) Text("Maç bilgisi alınamadı", color = S_MUTED) else CircularProgressIndicator(color = S_GREEN) }
                return@Column
            }
            if (g != null) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.Top) {
                listOf(g.home to x.homeForm, g.away to x.awayForm).forEachIndexed { i, (s, form) ->
                    if (i == 1) GameCenterBox(g, x)
                    Column(Modifier.weight(1f).clickable { if (s.id.isNotBlank()) Nav.squad = teamOf(s) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Face(listOf(s.logo), s.name, 60.dp, round = false)
                            Box(Modifier.align(Alignment.TopEnd).offset(x = 22.dp, y = (-6).dp)) { Star(Fav.team(s.id), 18) { Fav.toggleTeam(s.id) } }
                        }
                        Text(s.short.ifBlank { s.name }.uppercase(java.util.Locale("tr")), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
                        if (form.isNotEmpty()) Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) { form.forEach { ResultBox(it, 18) } }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (x == null) return@Column
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Detay", "Kadro", "İstatistik", "Karşılaştırma").forEachIndexed { i, t -> Chip(t, tab == i) { tab = i } }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            when (tab) {
                0 -> {
                    item { Text("Maç Bilgisi", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp)) }
                    if (g != null) item {
                        InfoCard(flagOf(slug), Instant.ofEpochMilli(g.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", TR)),
                            listOf(g.league, x.round).filter { it.isNotBlank() }.distinct().joinToString(" - "))
                    }
                    if (x.venue.isNotBlank()) item { InfoCard("🏟", x.venue) }
                    val refs = x.officials.ifEmpty { if (x.referee.isNotBlank()) listOf("Hakem" to x.referee) else emptyList() }
                    refs.firstOrNull { it.first == "Hakem" }?.let { r -> item { InfoCard("🧑‍⚖️", r.second, "Hakem") } }
                    val assistants = refs.filter { it.first != "Hakem" }
                    if (assistants.isNotEmpty()) item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            assistants.take(2).forEach { (role, n) -> Box(Modifier.weight(1f)) { InfoCard("🚩", n, role) } }
                        }
                    }
                    if (g != null && g.tv.isNotBlank()) item { InfoCard("📺", g.tv, "Türkiye yayını") }
                    if (x.tvAll.isNotBlank()) item { InfoCard("🌍", x.tvAll, "Uluslararası yayın") }
                    if (x.attendance.isNotBlank()) item { InfoCard("👥", x.attendance, "Seyirci") }
                    item { Text("Maç olayları", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                    if (x.moments.isEmpty()) item { Text(if (g?.state == "pre") "Maç henüz başlamadı." else "Olay bilgisi yok.", color = S_MUTED, modifier = Modifier.padding(8.dp)) }
                    items(x.moments) { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (m.home) {
                                Text(m.minute, Modifier.width(44.dp), color = S_MUTED, fontSize = 12.sp)
                                Text("${m.kind}  ${m.text}", Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
                            } else {
                                Text("${m.text}  ${m.kind}", Modifier.weight(1f), color = Color.White, fontSize = 14.sp, textAlign = TextAlign.End)
                                Text(m.minute, Modifier.width(44.dp), color = S_MUTED, fontSize = 12.sp, textAlign = TextAlign.End)
                            }
                        }
                        HorizontalDivider(color = S_LINE)
                    }
                }
                1 -> {
                    if (g != null) item {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(24.dp)).background(S_CARD).padding(4.dp)) {
                            listOf(g.home, g.away).forEachIndexed { i, s ->
                                Row(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (side == i) Color.Black else Color.Transparent).clickable { side = i }
                                    .padding(vertical = 9.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Face(listOf(s.logo), s.name, 22.dp, round = false)
                                    Text(s.short.ifBlank { s.name }, Modifier.padding(start = 8.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                    val l = if (side == 0) x.home else x.away
                    val s = if (side == 0) g?.home else g?.away
                    if (l == null) item {
                        Text("Takım kadrosu henüz açıklanmamıştır. İlk 11 genellikle maçtan yaklaşık 1 saat önce gelir.", Modifier.fillMaxWidth().padding(vertical = 10.dp)
                            .clip(RoundedCornerShape(14.dp)).background(S_CARD).padding(14.dp), color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
                    } else item { LineupBlock(s?.name.orEmpty(), s?.logo.orEmpty(), l) }
                    val out = if (side == 0) x.homeOut else x.awayOut
                    if (out.isNotEmpty()) {
                        item { Text("Sakat ve cezalılar", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                        items(out) { p ->
                            Row(Modifier.fillMaxWidth().clickable { if (p.id.isNotBlank()) Nav.player = p.id }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Face(listOf(headshot(p.id)), p.name, 44.dp, wiki = true)
                                Text(if (p.status == "Cezalı") "🟥" else if (p.status == "Şüpheli") "❔" else "➕", Modifier.padding(horizontal = 8.dp), fontSize = 16.sp)
                                Column(Modifier.weight(1f)) {
                                    Text(listOf(p.name, p.pos).filter { it.isNotBlank() }.joinToString(" - "), color = Color.White, fontSize = 15.sp)
                                    Text(p.status, color = S_RED, fontSize = 13.sp)
                                }
                            }
                            HorizontalDivider(color = S_LINE)
                        }
                    } else item { Text("Sakat ya da cezalı oyuncu bilgisi yok.", color = S_MUTED, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp)) }
                }
                2 -> {
                    if (x.stats.isEmpty()) item { Text("İstatistikler maç başlayınca gelir.", color = S_MUTED, modifier = Modifier.padding(8.dp)) }
                    items(x.stats) { st -> StatBar(st) }
                }
                else -> {
                    if (g != null) {
                        item { Text("Son 5 maç", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp)) }
                        listOf(g.home to x.homeForm, g.away to x.awayForm).forEach { (s, f) ->
                            item {
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Face(listOf(s.logo), s.name, 24.dp, round = false)
                                    Text(s.short.ifBlank { s.name }, Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 14.sp)
                                    if (f.isEmpty()) Text("-", color = S_MUTED) else Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { f.forEach { ResultBox(it, 22) } }
                                }
                            }
                        }
                        val rows = table.filter { it.teamId == g.home.id || it.teamId == g.away.id }
                        if (rows.isNotEmpty()) {
                            item { Text("Puan durumu", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                            item {
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text("#", Modifier.width(26.dp), color = S_MUTED, fontSize = 12.sp); Text("Takım", Modifier.weight(1f), color = S_MUTED, fontSize = 12.sp)
                                    listOf("O", "G", "B", "M", "AV", "P").forEach { Text(it, Modifier.width(30.dp), color = S_MUTED, fontSize = 12.sp, textAlign = TextAlign.Center) }
                                }
                            }
                            items(rows) { r ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${r.rank}", Modifier.width(26.dp), color = Color.White, fontSize = 13.sp); Pic(r.logo, 18.dp)
                                    Text(r.name, Modifier.weight(1f).padding(start = 6.dp), color = Color.White, fontSize = 14.sp, maxLines = 1)
                                    listOf(r.played, r.win, r.draw, r.loss, r.diff, r.points).forEachIndexed { i, v ->
                                        Text(v, Modifier.width(30.dp), color = Color.White, fontSize = 13.sp, fontWeight = if (i == 5) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center) }
                                }
                            }
                        }
                    }
                    if (x.h2h.isNotEmpty()) {
                        item { Text("Son karşılaşmalar (${g?.home?.short.orEmpty()})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                        items(x.h2h) { Text(it, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(vertical = 5.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.GameCenterBox(g: Game, x: GameCenter) {
    Column(Modifier.width(130.dp).padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val zdt = Instant.ofEpochMilli(g.time).atZone(ZoneId.systemDefault())
        if (g.state == "pre") {
            Text(zdt.format(DateTimeFormatter.ofPattern("EEEE", TR)).uppercase(TR), color = Color.White, fontSize = 13.sp)
            Text(zdt.format(DateTimeFormatter.ofPattern("d MMM", TR)), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(hhmm(g.time), color = S_GREEN, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        } else {
            Text("${g.home.score} - ${g.away.score}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(g.clock, color = if (g.state == "in") S_RED else S_MUTED, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text(g.league, color = S_MUTED, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun InfoCard(icon: String, title: String, sub: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(S_CARD).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 20.sp)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2)
            if (sub.isNotBlank()) Text(sub, color = S_MUTED, fontSize = 12.sp, maxLines = 2)
        }
    }
}

@Composable
private fun StatBar(st: Stat) {
    val a = st.mine.filter { it.isDigit() || it == '.' }.toFloatOrNull() ?: 0f
    val b = st.theirs.filter { it.isDigit() || it == '.' }.toFloatOrNull() ?: 0f
    val share = if (a + b > 0f) a / (a + b) else 0.5f
    Column(Modifier.padding(vertical = 7.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(st.mine, Modifier.width(50.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(st.label, Modifier.weight(1f), color = S_MUTED, fontSize = 13.sp, textAlign = TextAlign.Center)
            Text(st.theirs, Modifier.width(50.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(5.dp).clip(RoundedCornerShape(3.dp))) {
            Box(Modifier.weight(share.coerceIn(0.01f, 0.99f)).fillMaxHeight().background(if (a >= b) S_GREEN else Color(0x66FFFFFF)))
            Spacer(Modifier.width(3.dp))
            Box(Modifier.weight((1f - share).coerceIn(0.01f, 0.99f)).fillMaxHeight().background(if (b > a) Color(0xFF4FA3E0) else Color(0x66FFFFFF)))
        }
    }
}

/** İlk 11 saha üzerinde dizilişe göre, altında yedekler. */
@Composable
private fun LineupBlock(team: String, logo: String, l: Lineup) {
    val starters = l.players.filter { it.starter }.sortedBy { if (it.place == 0) 99 else it.place }
    val bench = l.players.filter { !it.starter }
    var sheet by remember { mutableStateOf<LinePlayer?>(null) }
    sheet?.let { p ->
        AlertDialog(onDismissRequest = { sheet = null }, containerColor = S_CARD,
            title = { Row(verticalAlignment = Alignment.CenterVertically) { Face(listOf(headshot(p.id)), p.name, 44.dp, wiki = true)
                Column(Modifier.padding(start = 10.dp)) { Text(p.name, color = Color.White, fontSize = 17.sp); Text("#${p.jersey} · ${p.pos}", color = S_MUTED, fontSize = 12.sp) } } },
            text = {
                Column {
                    Text("Bu maçtaki istatistikleri", color = S_GREEN, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                    if (p.stats.isEmpty()) Text("İstatistik yok", color = S_MUTED)
                    p.stats.forEach { (k, v) -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(k, Modifier.weight(1f), color = S_MUTED, fontSize = 14.sp); Text(v, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) } }
                }
            },
            confirmButton = { TextButton(onClick = { sheet = null; Nav.player = p.id }) { Text("Futbolcu sayfası", color = S_GREEN) } },
            dismissButton = { TextButton(onClick = { sheet = null }) { Text("Kapat", color = Color.White) } })
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
            Pic(logo, 24.dp)
            Text(team, Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (l.formation.isNotBlank()) Text(l.formation, color = S_GREEN, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        // Diziliş: "4-2-3-1" → kaleci + 4 + 2 + 3 + 1
        val lines = listOf(1) + l.formation.split('-').mapNotNull { it.trim().toIntOrNull() }
        val rows = mutableListOf<List<LinePlayer>>()
        if (starters.size >= 11 && lines.sum() == 11) {
            var i = 0; lines.forEach { n -> rows.add(starters.subList(i, i + n)); i += n }
        } else if (starters.isNotEmpty()) rows.addAll(starters.chunked(4))
        if (rows.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1E6B3A), Color(0xFF15502C)))).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
            .padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.reversed().forEach { p ->
                        Column(Modifier.width(72.dp).clickable { if (p.id.isNotBlank()) sheet = p }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                Face(listOf(headshot(p.id)), p.name, 40.dp, wiki = true)
                                Text(p.jersey, Modifier.align(Alignment.BottomEnd).clip(CircleShape).background(Color.White).padding(horizontal = 4.dp),
                                    color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            Text((if (p.goals > 0) "⚽".repeat(p.goals.coerceAtMost(3)) else "") + "🅰".repeat(p.assists.coerceAtMost(3)) + (if (p.red) "🟥" else if (p.yellow) "🟨" else "") + (if (p.subOut) "🔻" else ""),
                                fontSize = 9.sp)
                            Text(p.name.substringAfterLast(' '), color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (bench.isNotEmpty()) {
            Text("Yedekler", color = S_MUTED, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            bench.forEach { p ->
                Row(Modifier.fillMaxWidth().clickable { if (p.id.isNotBlank()) sheet = p }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.jersey, Modifier.width(28.dp), color = S_MUTED, fontSize = 13.sp)
                    Face(listOf(headshot(p.id)), p.name, 28.dp, wiki = true)
                    Text(p.name, Modifier.weight(1f).padding(start = 10.dp), color = Color.White, fontSize = 14.sp)
                    Text((if (p.subIn) "🔺 " else "") + (if (p.goals > 0) "⚽ " else "") + (if (p.assists > 0) "🅰 " else "") + p.pos, color = S_MUTED, fontSize = 12.sp)
                }
            }
        }
    }
}

// =====================================================================
// Puan durumu (sezon seçilebilir)
// =====================================================================

val TABLE_LEAGUES = listOf(
    "tur.1" to "Süper Lig", "tur.2" to "1. Lig", "uefa.champions" to "Şampiyonlar Ligi", "uefa.europa" to "Avrupa Ligi", "uefa.europa.conf" to "Konferans Ligi",
    "eng.1" to "Premier Lig", "esp.1" to "La Liga", "ita.1" to "Serie A", "ger.1" to "Bundesliga", "fra.1" to "Ligue 1", "por.1" to "Portekiz",
    "ned.1" to "Hollanda", "bel.1" to "Belçika", "sco.1" to "İskoçya", "ksa.1" to "Suudi Arabistan", "eng.2" to "Championship", "esp.2" to "La Liga 2",
    "ita.2" to "Serie B", "ger.2" to "2. Bundesliga", "fra.2" to "Ligue 2", "gre.1" to "Yunanistan", "aut.1" to "Avusturya", "sui.1" to "İsviçre",
    "den.1" to "Danimarka", "rus.1" to "Rusya", "usa.1" to "MLS", "bra.1" to "Brezilya", "arg.1" to "Arjantin", "mex.1" to "Meksika", "jpn.1" to "Japonya",
    "el:E" to "🏀 EuroLeague", "el:U" to "🏀 EuroCup", "bb:nba" to "🏀 NBA", "bb:wnba" to "🏀 WNBA"
)

@Composable
private fun StandingsTab() {
    var slug by remember { mutableStateOf("tur.1") }
    var season by remember { mutableIntStateOf(currentSeason()) }
    var tables by remember { mutableStateOf<List<Table>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var seasons by remember { mutableStateOf(false) }
    var view by remember { mutableIntStateOf(0) }
    LaunchedEffect(slug, season) {
        tables = null; failed = false
        tables = runCatching { standings(slug, if (season == currentSeason()) null else season) }.onFailure { failed = true }.getOrNull()
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Puan durumu", Modifier.weight(1f), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Box {
                Chip(seasonLabel(season) + " ▾", true) { seasons = true }
                DropdownMenu(seasons, { seasons = false }) {
                    (currentSeason() downTo 2003).forEach { y -> DropdownMenuItem(text = { Text(seasonLabel(y)) }, onClick = { season = y; seasons = false }) }
                }
            }
        }
        LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TABLE_LEAGUES) { (s, n) -> Chip(n, slug == s) { slug = s } }
        }
        Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(S_CARD).padding(3.dp)) {
            listOf("Puan tablosu", "Krallıklar").forEachIndexed { i, t ->
                Text(t, Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (view == i) S_GREEN else Color.Transparent).clickable { view = i }
                    .padding(vertical = 8.dp), color = if (view == i) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
        if (view == 1) { LeadersView(slug, if (season == currentSeason()) null else season); return@Column }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            val t = tables
            when {
                failed -> item { Text("Bu lig ve sezon için tablo bulunamadı.", color = S_MUTED, modifier = Modifier.padding(8.dp)) }
                t == null -> item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = S_GREEN) } }
                t.all { it.rows.isEmpty() } -> item { Text("Bu lig ve sezon için tablo bulunamadı.", color = S_MUTED, modifier = Modifier.padding(8.dp)) }
            }
            t.orEmpty().forEach { table ->
                if (t.orEmpty().size > 1) item { Text(table.name, color = S_GREEN, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)) {
                        Text("#", Modifier.width(26.dp), color = S_MUTED, fontSize = 12.sp)
                        Text("Takım", Modifier.weight(1f), color = S_MUTED, fontSize = 12.sp)
                        (if (slug.startsWith("bb:") || slug.startsWith("el:")) listOf("O", "G", "GB", "M", "AV", "%") else listOf("O", "G", "B", "M", "AV", "P")).forEach { Text(it, Modifier.width(if (it == "AV") 34.dp else 26.dp), color = S_MUTED, fontSize = 12.sp, textAlign = TextAlign.Center) }
                    }
                }
                items(table.rows, key = { table.name + it.teamId }) { r ->
                    val zone = when {
                        r.note.contains("Champions", true) -> Color(0xFF3B82F6)
                        r.note.contains("Europa", true) -> Color(0xFFF59E0B)
                        r.note.contains("Conference", true) -> Color(0xFF22C55E)
                        r.note.contains("Releg", true) -> S_RED
                        else -> Color.Transparent
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable { Nav.squad = Team(r.teamId, r.name, r.name, r.logo, slug) }.padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(3.dp).height(20.dp).background(zone))
                        Text("${r.rank}", Modifier.width(23.dp), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
                        Pic(r.logo, 20.dp)
                        Text(r.name, Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        listOf(r.played, r.win, r.draw, r.loss, r.diff, r.points).forEachIndexed { i, v ->
                            Text(v, Modifier.width(if (i == 4) 34.dp else 26.dp), color = if (i == 5) Color.White else Color(0xFFC8D0CB), fontSize = 13.sp,
                                fontWeight = if (i == 5) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            item { Text("Takıma dokun: kadro ve futbolcular", color = S_MUTED, fontSize = 11.sp, modifier = Modifier.padding(8.dp)) }
            item { TurkishLinks(basket = slug.startsWith("bb:") || slug.startsWith("el:")) }
        }
    }
}

// =====================================================================
// Kadro: sezona göre oyuncular
// =====================================================================

@Composable
private fun SquadScreen(team: Team, onBack: () -> Unit) {
    var season by remember { mutableIntStateOf(currentSeason()) }
    var list by remember { mutableStateOf<List<Player>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(season) {
        list = null; failed = false
        list = runCatching { squad(team.league, team.id, if (season == currentSeason()) null else season) }.onFailure { failed = true }.getOrNull()
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(team.name, onBack) {
            Box {
                Chip(seasonLabel(season) + " ▾", true) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    (currentSeason() downTo 2003).forEach { y -> DropdownMenuItem(text = { Text(seasonLabel(y)) }, onClick = { season = y; menu = false }) }
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Pic(team.logo, 44.dp)
            Column(Modifier.padding(start = 12.dp)) {
                Text("${seasonLabel(season)} kadrosu", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(list?.let { "${it.size} oyuncu" } ?: "Yükleniyor…", color = S_MUTED, fontSize = 13.sp)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            val l = list
            if (failed || (l != null && l.isEmpty())) item { Text("Bu sezon için kadro bilgisi bulunamadı.", color = S_MUTED, modifier = Modifier.padding(8.dp)) }
            if (l == null && !failed) item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = S_GREEN) } }
            l.orEmpty().groupBy { it.pos }.forEach { (pos, ps) ->
                item(key = "h$pos") { Text(pos.ifBlank { "Diğer" }, color = S_GREEN, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
                items(ps, key = { it.id + pos }) { p ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { if (!team.league.startsWith("el:")) Nav.player = if (team.league.startsWith("bb:")) "${team.league}:${p.id}" else p.id }.padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(p.jersey, Modifier.width(28.dp), color = S_MUTED, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Face(listOf(p.photo), p.name, 44.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (p.flag.isNotBlank()) { Pic(p.flag, 14.dp); Spacer(Modifier.width(4.dp)) }
                                Text(listOf(p.nation, p.age.takeIf { it.isNotBlank() }?.let { "$it yaş" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                                    color = S_MUTED, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        val quick = p.stats.filter { it.first in setOf("Maç", "Gol", "Asist") }
                        if (quick.isNotEmpty()) Text(quick.joinToString("  ") { "${it.second} ${it.first.lowercase()}" }, color = Color(0xFFC8D0CB), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

// =====================================================================
// Futbolcu sayfası
// =====================================================================

@Composable
private fun PlayerScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var info by remember { mutableStateOf<PlayerInfo?>(null) }
    var failed by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(id) { info = runCatching { playerInfo(id) }.onFailure { failed = true }.getOrNull() }
    val x = info
    Column(Modifier.fillMaxSize()) {
        // Başlık: takım logosu, büyük yüz ve forma numarası
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF1E3A2B), S_BG))), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 28.sp) }
                Spacer(Modifier.weight(1f))
            }
            if (x == null) { Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                if (failed) Text("Futbolcu bilgisi alınamadı", color = S_MUTED) else CircularProgressIndicator(color = S_GREEN) }; return@Column }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { if (x.teamLogo.isNotBlank()) Face(listOf(x.teamLogo), x.team, 48.dp, round = false) }
                Box(Modifier.padding(horizontal = 18.dp)) {
                    Face(x.photos, x.p.name, 120.dp, px = 400, wiki = true)
                    if (x.p.jersey.isNotBlank()) Text("#${x.p.jersey}", Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2F80ED))
                        .padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.size(56.dp))
            }
            Text(x.full, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            Text(listOf(x.p.pos, x.team).filter { it.isNotBlank() }.joinToString(" · "), color = S_MUTED, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        if (x == null) return@Column
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Kariyer", "Profil", "İstatistik", "Haber").forEachIndexed { i, t -> Chip(t, tab == i) { tab = i } }
        }
        when (tab) {
            0 -> CareerTab(x)
            1 -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
                item {
                    val facts = listOf("Mevki" to x.p.pos, "Yaş" to x.p.age, "Doğum" to x.born, "Uyruk" to x.p.nation, "Boy" to x.p.height, "Kilo" to x.p.weight,
                        "Takım" to x.team, "Forma" to x.p.jersey).filter { it.second.isNotBlank() }
                    facts.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (k, v) ->
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(S_CARD).padding(12.dp)) {
                                    Text(k, color = S_MUTED, fontSize = 12.sp); Text(v, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(S_CARD).clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.transfermarkt.com.tr/schnellsuche/ergebnis/schnellsuche?query=" + Uri.encode(x.p.name)))) }
                    }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("💶", fontSize = 22.sp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("Güncel piyasa değeri", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Transfermarkt'ta güncel değer ve değer geçmişi", color = S_MUTED, fontSize = 12.sp)
                        }
                        Text("›", color = S_MUTED, fontSize = 22.sp)
                    }
                }
            }
            2 -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
                val now = x.seasons.filter { it.season == x.seasons.firstOrNull()?.season }
                item { Text("Bu sezon · bütün yarışmalar", color = S_GREEN, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp)) }
                item {
                    val keys = x.columns
                    keys.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { k ->
                                val sum = now.sumOf { it.values[k]?.replace(",", ".")?.toDoubleOrNull() ?: 0.0 }
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(S_CARD).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (sum % 1.0 == 0.0) sum.toInt().toString() else "%.1f".format(sum), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text(k, color = S_MUTED, fontSize = 12.sp)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                if (x.columns.isEmpty() && x.p.stats.isNotEmpty()) items(x.p.stats) { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text(k, Modifier.weight(1f), color = S_MUTED); Text(v, color = Color.White, fontWeight = FontWeight.Bold) }
                }
                if (x.columns.isEmpty() && x.p.stats.isEmpty()) item { Text("Bu sezon için istatistik yok.", color = S_MUTED) }
            }
            else -> PlayerNews(x.p.name)
        }
    }
}

private fun shortSeason(s: String): String = Regex("""(\d{4})-(\d{2,4})""").find(s)?.let { "${it.groupValues[1].takeLast(2)}/${it.groupValues[2].takeLast(2)}" }
    ?: Regex("""\d{4}""").find(s)?.value?.let { "${it.takeLast(2)}/${((it.toInt() + 1) % 100).toString().padStart(2, '0')}" } ?: s

@Composable
private fun ColumnScope.CareerTab(x: PlayerInfo) {
    var kind by remember { mutableIntStateOf(-1) } // -1 toplam
    val cols = listOf("Maç" to "👕", "İlk 11" to "⓫", "Gol" to "⚽", "Asist" to "🎯", "Sarı" to "🟨", "Kırmızı" to "🟥")
    // Seçilen türe göre satırlar; "Toplam"da sezon + takım bazında toplanır (milli takım hariç)
    val rows = remember(kind, x) {
        val base = if (kind == -1) x.seasons.filter { it.kind != 3 } else x.seasons.filter { it.kind == kind }
        base.groupBy { shortSeason(it.season) + "|" + it.team }.map { (k, list) ->
            val sums = cols.associate { (c, _) -> c to list.sumOf { it.values[c]?.toDoubleOrNull() ?: 0.0 }.toInt().toString() }
            Triple(k.substringBefore('|'), list.first(), sums)
        }.sortedByDescending { it.first }
    }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(-1 to "Toplam", 0 to "Lig", 1 to "Kupa", 2 to "Uluslararası", 3 to "Milli Takım").forEach { (k, t) -> Chip(t, kind == k) { kind = k } }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(S_CARD)) {
                Row(Modifier.fillMaxWidth().background(Color(0xFF0B100E)).padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sezon", Modifier.width(48.dp), color = S_MUTED, fontSize = 12.sp); Text("Takım", Modifier.weight(1f), color = S_MUTED, fontSize = 12.sp)
                    cols.forEach { (_, icon) -> Text(icon, Modifier.width(30.dp), fontSize = 13.sp, textAlign = TextAlign.Center) }
                }
                if (rows.isEmpty()) Text("Bu bölüm için veri yok.", Modifier.padding(12.dp), color = S_MUTED, fontSize = 13.sp)
                rows.forEach { (season, r, sums) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(season, Modifier.width(48.dp), color = Color.White, fontSize = 12.sp)
                        Face(listOf(r.teamLogo), r.team, 24.dp, round = false)
                        Text(r.team, Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        cols.forEach { (c, _) -> Text(sums[c] ?: "-", Modifier.width(30.dp), color = if (c == "Gol") S_GREEN else Color.White, fontSize = 13.sp,
                            fontWeight = if (c == "Gol") FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center) }
                    }
                    HorizontalDivider(color = S_LINE)
                }
            }
        }
        // Bütün kulüpler (Vikipedi): yıllar, maç, gol
        val clubs = x.clubs.filter { if (kind == 3) it.kind == 2 else it.kind != 2 }
        if (clubs.isNotEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(S_CARD)) {
                Row(Modifier.fillMaxWidth().background(Color(0xFF0B100E)).padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Text("Yıllar", Modifier.width(86.dp), color = S_MUTED, fontSize = 12.sp); Text("Takım", Modifier.weight(1f), color = S_MUTED, fontSize = 12.sp)
                    Text("👕", Modifier.width(40.dp), textAlign = TextAlign.Center); Text("⚽", Modifier.width(40.dp), textAlign = TextAlign.Center)
                }
                clubs.reversed().forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.years.ifBlank { "-" }.replace(Regex("""\b\d{2}(\d{2})\b"""), "$1").let { if (it.endsWith("–")) it + "Bugün" else it }, Modifier.width(86.dp), color = S_MUTED, fontSize = 12.sp, maxLines = 1)
                        Face(listOf(c.logo), c.club, 24.dp, round = false)
                        Text(c.club + if (c.kind == 0) " (altyapı)" else "", Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.apps.ifBlank { "-" }, Modifier.width(40.dp), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
                        Text(c.goals.ifBlank { "-" }, Modifier.width(40.dp), color = S_GREEN, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                    HorizontalDivider(color = S_LINE)
                }
            }
        }
        item { Text("👕 maç · ⓫ ilk 11 · ⚽ gol · 🎯 asist · 🟨 sarı · 🟥 kırmızı · Veri: ESPN, kulüp geçmişi Vikipedi", color = S_MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp)) }
    }
}

@Composable
private fun ColumnScope.PlayerNews(name: String) {
    val context = LocalContext.current
    var list by remember { mutableStateOf<List<Article>?>(null) }
    LaunchedEffect(name) {
        val last = name.substringAfterLast(' ')
        list = runCatching { (news(false) + news(true)).filter { it.title.contains(last, true) || it.summary.contains(last, true) }.distinctBy { it.title }.sortedByDescending { it.time } }.getOrDefault(emptyList())
    }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val l = list
        if (l == null) item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = S_GREEN) } }
        else if (l.isEmpty()) item { Text("Bu futbolcuyla ilgili güncel haber yok.", color = S_MUTED, modifier = Modifier.padding(8.dp)) }
        items(l.orEmpty()) { a ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(S_CARD).clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.link))) } }.padding(10.dp)) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(a.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text("${a.source} · ${ago(a.time)}", color = S_MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (a.image.isNotBlank()) Box(Modifier.size(width = 96.dp, height = 66.dp).clip(RoundedCornerShape(8.dp))) { WideImage(a.image) }
            }
        }
    }
}

// =====================================================================
// Haberler: Türkiye ve dünya basını
// =====================================================================

private fun ago(t: Long): String {
    if (t <= 0) return ""
    val m = (System.currentTimeMillis() - t) / 60000
    return when { m < 1 -> "şimdi"; m < 60 -> "$m dk önce"; m < 1440 -> "${m / 60} sa önce"; else -> "${m / 1440} gün önce" }
}

@Composable
private fun NewsTab() {
    val context = LocalContext.current
    var world by remember { mutableStateOf(false) }
    var only by remember { mutableStateOf<String?>(null) }
    var list by remember { mutableStateOf<List<Article>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(world, only, reload) { list = null; list = runCatching { news(world, only) }.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Haberler", Modifier.weight(1f), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { reload++ }) { Text("↻", color = Color.White, fontSize = 22.sp) }
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(S_CARD).padding(4.dp)) {
            listOf("🇹🇷 Türkiye basını" to false, "🌍 Dünya basını" to true).forEach { (t, w) ->
                Text(t, Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (world == w) S_GREEN else Color.Transparent)
                    .clickable { world = w; only = null }.padding(vertical = 9.dp), color = if (world == w) Color.Black else Color.White,
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip("Tümü", only == null) { only = null } }
            items(SOURCES.filter { it.world == world }) { s -> Chip(s.name + if (s.lang.isNotBlank()) " · ${s.lang}" else "", only == s.name) { only = s.name } }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val l = list
            if (l == null) item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = S_GREEN) } }
            else if (l.isEmpty()) item { Text("Haber alınamadı. İnternet bağlantını kontrol edip ↻'ye bas.", color = S_MUTED, modifier = Modifier.padding(8.dp)) }
            itemsIndexed(l.orEmpty(), key = { i, a -> a.link + i }) { i, a ->
                val open = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.link))) }; Unit }
                if (i == 0 && a.image.isNotBlank()) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(S_CARD).clickable { open() }) {
                        Box(Modifier.fillMaxWidth().height(190.dp)) { WideImage(a.image) }
                        Column(Modifier.padding(14.dp)) {
                            Text(a.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (a.summary.isNotBlank()) Text(a.summary, color = S_MUTED, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                            Text("${a.source} · ${ago(a.time)}", color = S_GREEN, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(S_CARD).clickable { open() }.padding(10.dp)) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(a.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Text("${a.source} · ${ago(a.time)}", color = S_MUTED, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        if (a.image.isNotBlank()) Box(Modifier.size(width = 104.dp, height = 74.dp).clip(RoundedCornerShape(10.dp))) { WideImage(a.image) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WideImage(url: String) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, url) { value = logo(context, url, 720) }
    Box(Modifier.fillMaxSize().background(S_LINE)) { bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

/** Gol, asist ve kart krallıkları. */
@Composable
private fun LeadersView(slug: String, season: Int?) {
    var data by remember(slug, season) { mutableStateOf<Map<String, List<Leader>>?>(null) }
    var kind by remember(slug, season) { mutableStateOf("Gol") }
    LaunchedEffect(slug, season) { data = runCatching { leaders(slug, season) }.getOrDefault(emptyMap()) }
    val d = data
    Column(Modifier.fillMaxSize()) {
        if (d == null) { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(color = S_GREEN); Text("Bütün takımların istatistikleri toplanıyor…", color = S_MUTED, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)) } }
            return@Column }
        if (d.isEmpty()) { Text("Bu lig ve sezon için oyuncu istatistiği bulunamadı.", color = S_MUTED, modifier = Modifier.padding(20.dp)); return@Column }
        val current = if (kind in d) kind else d.keys.first()
        LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(d.keys.toList()) { k -> Chip(when (k) { "Gol" -> "⚽ Gol krallığı"; "Asist" -> "🅰 Asist krallığı"; else -> k }, current == k) { kind = k } }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            itemsIndexed(d[current].orEmpty()) { i, l ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (i < 3) S_CARD else Color.Transparent)
                    .clickable { if (l.id.isNotBlank()) Nav.player = if (slug.startsWith("bb:")) "$slug:${l.id}" else l.id }.padding(horizontal = 8.dp, vertical = 8.dp).padding(bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(26.dp), color = if (i < 3) S_GREEN else S_MUTED, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Face(listOf(l.photo), l.name, 42.dp, wiki = true)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(l.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (l.teamLogo.isNotBlank()) { Pic(l.teamLogo, 14.dp); Spacer(Modifier.width(4.dp)) }
                            Text(listOf(l.team, l.sub).filter { it.isNotBlank() }.joinToString(" · "), color = S_MUTED, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    Text(if (l.value % 1.0 == 0.0) "${l.value.toInt()}" else "%.1f".format(l.value), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Fotoğraf sırayla denenir; yoksa Vikipedi'deki fotoğrafı aranır; o da yoksa baş harflerle renkli bir mini yüz çizilir. */
@Composable
fun Face(urls: List<String>, name: String, size: Dp, round: Boolean = true, px: Int = 200, wiki: Boolean = false) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, urls, name) {
        value = null
        for (u in urls.filter { it.isNotBlank() }) { val b = logo(context, u, px); if (b != null && b.width > 2) { value = b; return@produceState } }
        if (wiki) wikiFace(name).takeIf { it.isNotBlank() }?.let { u -> logo(context, u, px)?.let { value = it } }
    }
    val shape = if (round) CircleShape else RoundedCornerShape(6.dp)
    val hue = (name.hashCode() and 0xFFFFFF)
    Box(Modifier.size(size).clip(shape).background(if (bmp == null) Brush.linearGradient(listOf(Color(0xFF000000 or (hue.toLong() and 0x7F7F7F) + 0x303030), Color(0xFF1E3A2B)))
        else Brush.linearGradient(listOf(if (round) Color.White else Color.Transparent, if (round) Color(0xFFE8ECEA) else Color.Transparent))), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = if (round) ContentScale.Crop else ContentScale.Fit,
            alignment = if (round) Alignment.TopCenter else Alignment.Center)
        else Text(name.split(' ', '-').filter { it.isNotBlank() && it.first().isLetter() }.let { w -> (w.firstOrNull()?.take(1).orEmpty() + if (w.size > 1) w.last().take(1) else "") }.uppercase(),
            color = Color.White, fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.Bold)
    }
}
