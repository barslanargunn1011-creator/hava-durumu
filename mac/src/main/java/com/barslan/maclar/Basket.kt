package com.barslan.maclar

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

// =====================================================================
// Basketbol verisi (ESPN): NBA, WNBA, NCAA
// =====================================================================

val BASKET_LEAGUES = listOf("el:E" to "EuroLeague", "el:U" to "EuroCup", "bb:nba" to "NBA", "bb:wnba" to "WNBA",
    "bb:mens-college-basketball" to "NCAA Erkek", "bb:womens-college-basketball" to "NCAA Kadın")

private fun bbClock(status: JSONObject?, state: String): String {
    val type = status?.optJSONObject("type")
    val detail = type?.optString("shortDetail").orEmpty()
    val period = status?.optInt("period", 0) ?: 0
    return when (state) {
        "in" -> when {
            detail.contains("Half", true) -> "Devre"
            detail.contains("End", true) -> "$period. çeyrek sonu"
            period > 4 -> "UZ ${status?.optString("displayClock").orEmpty()}"
            else -> "$period. Ç ${status?.optString("displayClock").orEmpty()}"
        }
        "post" -> if (detail.contains("OT", true)) "MS (UZ)" else if (detail.contains("Postp", true)) "Ert." else "MS"
        else -> if (detail.contains("Postp", true)) "Ert." else ""
    }
}

private fun parseBasket(ev: JSONObject, slug: String, name: String, logo: String): Game? {
    val g = parseGame(ev, slug, name, logo) ?: return null
    val comp = ev.optJSONArray("competitions")?.optJSONObject(0)
    return g.copy(clock = bbClock(comp?.optJSONObject("status") ?: ev.optJSONObject("status"), g.state))
}

suspend fun basketDay(date: LocalDate): List<Game> = coroutineScope {
    val d = date.format(DateTimeFormatter.BASIC_ISO_DATE)
    val euro = async(Dispatchers.IO) { runCatching { elDay(date) }.getOrDefault(emptyList()) }
    euro.await() + BASKET_LEAGUES.filter { it.first.startsWith("bb:") }.map { (slug, title) ->
        async(Dispatchers.IO) {
            withTimeoutOrNull(15_000) {
                runCatching {
                    val college = slug.contains("college")
                    val j = get("${base(slug)}/scoreboard?dates=$d" + if (college) "&groups=50&limit=400" else "")
                    val lg = j.optJSONArray("leagues")?.optJSONObject(0)
                    val logo = lg?.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
                    val ev = j.optJSONArray("events") ?: JSONArray()
                    (0 until ev.length()).mapNotNull { ev.optJSONObject(it)?.let { e -> parseBasket(e, slug, title, logo) } }
                }.getOrNull()
            }.orEmpty()
        }
    }.awaitAll().flatten()
}

data class BoxPlayer(val id: String, val name: String, val jersey: String, val pos: String, val starter: Boolean, val dnp: String, val stats: List<String>)
data class BoxTeam(val id: String, val name: String, val logo: String, val labels: List<String>, val players: List<BoxPlayer>, val totals: List<String>)
data class BasketCenter(val game: Game?, val quarters: List<Pair<String, List<String>>>, val teamStats: List<Stat>, val box: List<BoxTeam>,
                        val venue: String, val referees: String, val tvAll: String)

private val BB_STAT_TR = linkedMapOf(
    "fieldGoalsMade-fieldGoalsAttempted" to "Saha içi (isabet-deneme)", "fieldGoalPct" to "Saha içi %",
    "threePointFieldGoalsMade-threePointFieldGoalsAttempted" to "Üçlük (isabet-deneme)", "threePointFieldGoalPct" to "Üçlük %",
    "freeThrowsMade-freeThrowsAttempted" to "Serbest atış (isabet-deneme)", "freeThrowPct" to "Serbest atış %",
    "totalRebounds" to "Ribaund", "offensiveRebounds" to "Hücum ribaundu", "defensiveRebounds" to "Savunma ribaundu",
    "assists" to "Asist", "steals" to "Top çalma", "blocks" to "Blok", "turnovers" to "Top kaybı", "turnoverPoints" to "Top kaybından sayı",
    "fastBreakPoints" to "Hızlı hücum sayısı", "pointsInPaint" to "Boyalı alan sayısı", "fouls" to "Faul", "technicalFouls" to "Teknik faul",
    "largestLead" to "En büyük fark"
)
private val BOX_TR = mapOf("MIN" to "DK", "FG" to "2+3", "3PT" to "3 SAYI", "FT" to "SA", "OREB" to "HR", "DREB" to "SR", "REB" to "RIB",
    "AST" to "AS", "STL" to "TÇ", "BLK" to "BLK", "TO" to "TK", "PF" to "F", "PTS" to "SAYI")

suspend fun basketCenter(slug: String, id: String): BasketCenter {
    val j = get("${base(slug)}/summary?event=$id")
    val comp = j.optJSONObject("header")?.optJSONArray("competitions")?.optJSONObject(0)
    val title = BASKET_LEAGUES.firstOrNull { it.first == slug }?.second.orEmpty()
    val game = comp?.let { parseBasket(JSONObject().put("id", id).put("date", it.optString("date")).put("competitions", JSONArray().put(it)), slug, title, "") }
    val quarters = mutableListOf<Pair<String, List<String>>>()
    comp?.optJSONArray("competitors")?.let { cs ->
        val list = (0 until cs.length()).mapNotNull { cs.optJSONObject(it) }.sortedBy { if (it.optString("homeAway") == "home") 0 else 1 }
        list.forEach { c ->
            val ls = c.optJSONArray("linescores")
            quarters.add((c.optJSONObject("team")?.optString("abbreviation") ?: "") to (0 until (ls?.length() ?: 0)).map { ls!!.optJSONObject(it)?.optString("displayValue").orEmpty() })
        }
    }
    val homeId = game?.home?.id.orEmpty()
    val teams = j.optJSONObject("boxscore")?.optJSONArray("teams") ?: JSONArray()
    fun st(teamId: String) = (0 until teams.length()).mapNotNull { teams.optJSONObject(it) }.firstOrNull { it.optJSONObject("team")?.optString("id") == teamId }
        ?.optJSONArray("statistics")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.optString("name") to it.optString("displayValue") } }.orEmpty()
    val h = st(homeId); val a = st(game?.away?.id.orEmpty())
    val teamStats = BB_STAT_TR.mapNotNull { (k, label) -> if (h[k] != null || a[k] != null) Stat(label, h[k] ?: "-", a[k] ?: "-") else null }

    val box = mutableListOf<BoxTeam>()
    j.optJSONObject("boxscore")?.optJSONArray("players")?.let { arr ->
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val team = t.optJSONObject("team")
            val s = t.optJSONArray("statistics")?.optJSONObject(0) ?: continue
            val labels = (s.optJSONArray("labels") ?: s.optJSONArray("names"))?.let { l -> (0 until l.length()).map { BOX_TR[l.optString(it)] ?: l.optString(it) } }.orEmpty()
            val ath = s.optJSONArray("athletes") ?: JSONArray()
            val players = (0 until ath.length()).mapNotNull { ath.optJSONObject(it) }.map { p ->
                val at = p.optJSONObject("athlete") ?: JSONObject()
                BoxPlayer(at.optString("id"), at.optString("displayName"), at.optString("jersey"), at.optJSONObject("position")?.optString("abbreviation").orEmpty(),
                    p.optBoolean("starter"), if (p.optBoolean("didNotPlay")) p.optString("reason").ifBlank { "Oynamadı" } else "",
                    p.optJSONArray("stats")?.let { v -> (0 until v.length()).map { v.optString(it) } }.orEmpty())
            }
            val totals = s.optJSONArray("totals")?.let { v -> (0 until v.length()).map { v.optString(it) } }.orEmpty()
            box.add(BoxTeam(team?.optString("id").orEmpty(), team?.optString("displayName").orEmpty(), teamLogo(team), labels, players, totals))
        }
    }
    box.sortBy { if (it.id == homeId) 0 else 1 }
    val info = j.optJSONObject("gameInfo")
    val venue = info?.optJSONObject("venue")?.let { v -> listOf(v.optString("fullName"), v.optJSONObject("address")?.optString("city").orEmpty()).filter { it.isNotBlank() }.joinToString(", ") }.orEmpty()
    val refs = info?.optJSONArray("officials")?.let { o -> (0 until o.length()).mapNotNull { o.optJSONObject(it)?.optString("displayName") }.joinToString(", ") }.orEmpty()
    val tv = j.optJSONArray("broadcasts")?.let { b -> (0 until b.length()).mapNotNull { b.optJSONObject(it)?.optJSONObject("media")?.optString("shortName") }.filter { it.isNotBlank() }.distinct().joinToString(", ") }.orEmpty()
    return BasketCenter(game, quarters, teamStats, box, venue, refs, tv)
}

// =====================================================================
// Basketbol ekranları
// =====================================================================

private val B_CARD = Color(0xFF18211D)
private val B_MUTED = Color(0xFF93A29A)
private val B_ORANGE = Color(0xFFFF8A3D)
private val B_RED = Color(0xFFE5484D)
private val B_LINE = Color(0xFF243029)

@Composable
fun BasketMatches() {
    val today = remember { LocalDate.now() }
    var day by remember { mutableStateOf(today) }
    var games by remember { mutableStateOf<List<Game>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(day, reload) {
        games = null
        while (true) {
            games = runCatching { basketDay(day) }.getOrDefault(emptyList())
            if (games.orEmpty().none { it.state == "in" }) break
            delay(30_000)
        }
    }
    Column(Modifier.fillMaxSize()) {
        val strip = rememberLazyListState(initialFirstVisibleItemIndex = 4)
        LazyRow(state = strip, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            items((-7..7).toList()) { off ->
                val d = today.plusDays(off.toLong()); val on = d == day
                Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) B_ORANGE else B_CARD).clickable { day = d }.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (off) { 0 -> "Bugün"; -1 -> "Dün"; 1 -> "Yarın"; else -> d.format(DateTimeFormatter.ofPattern("EEE", Locale("tr"))) },
                        color = if (on) Color.Black else B_MUTED, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(d.format(DateTimeFormatter.ofPattern("d MMM", Locale("tr"))), color = if (on) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        val g = games
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
            if (g == null) item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = B_ORANGE) } }
            else if (g.isEmpty()) item { Text("Bu gün için basketbol maçı yok.", color = B_MUTED, modifier = Modifier.padding(12.dp)) }
            item { TurkishLinks(basket = true) }
            g.orEmpty().groupBy { it.slug }.toList().sortedBy { (s, _) -> BASKET_LEAGUES.indexOfFirst { it.first == s } }.forEach { (slug, list) ->
                item(key = slug) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(B_CARD)) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Pic(list.first().leagueLogo, 20.dp)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text("🏀 " + (BASKET_LEAGUES.firstOrNull { it.first == slug }?.second ?: list.first().league), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                if (list.first().tv.isNotBlank()) Text("📺 ${list.first().tv}", color = B_MUTED, fontSize = 11.sp)
                            }
                            val live = list.count { it.state == "in" }
                            if (live > 0) Text("$live canlı", Modifier.clip(RoundedCornerShape(8.dp)).background(B_RED).padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, fontSize = 10.sp)
                        }
                        list.sortedWith(compareBy({ if (it.state == "in") 0 else 1 }, { it.time })).forEach { GameRow(it) }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
            item { Text("Veri: EuroLeague, ESPN", color = B_MUTED, fontSize = 11.sp, modifier = Modifier.padding(8.dp)) }
        }
    }
}

@Composable
fun BasketGameScreen(slug: String, id: String, onBack: () -> Unit) {
    var c by remember { mutableStateOf<BasketCenter?>(null) }
    var failed by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(id) {
        while (true) {
            runCatching { if (slug.startsWith("el:")) elCenter(slug, id) else basketCenter(slug, id) }.onSuccess { c = it }.onFailure { if (c == null) failed = true }
            if (c?.game?.state != "in") break
            delay(20_000)
        }
    }
    val x = c; val g = x?.game
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 28.sp) }
            Text("🏀 " + (g?.league ?: "Maç"), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        if (x == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { if (failed) Text("Maç bilgisi alınamadı", color = B_MUTED) else CircularProgressIndicator(color = B_ORANGE) }; return@Column }
        if (g != null) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Pic(g.home.logo, 56.dp); Text(g.home.name, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 2) }
                Column(Modifier.width(130.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (g.state == "pre") Text(Instant.ofEpochMilli(g.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    else Text("${g.home.score} - ${g.away.score}", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Text(g.clock, color = if (g.state == "in") B_RED else B_MUTED, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Pic(g.away.logo, 56.dp); Text(g.away.name, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 2) }
            }
            if (g.tv.isNotBlank()) Text("📺 Türkiye: ${g.tv}", Modifier.fillMaxWidth(), color = B_ORANGE, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Kutu skor", "Takım istatistikleri", "Bilgi").forEachIndexed { i, t ->
                Text(t, Modifier.clip(RoundedCornerShape(18.dp)).background(if (tab == i) Color.White else B_CARD).clickable { tab = i }.padding(horizontal = 14.dp, vertical = 7.dp),
                    color = if (tab == i) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            when (tab) {
                0 -> {
                    if (x.quarters.any { it.second.isNotEmpty() }) item {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(B_CARD).padding(10.dp)) {
                            val n = x.quarters.maxOf { it.second.size }
                            Row { Text("", Modifier.width(60.dp)); (1..n).forEach { Text(if (it > 4) "UZ${it - 4}" else "$it. Ç", Modifier.width(48.dp), color = B_MUTED, fontSize = 12.sp, textAlign = TextAlign.Center) } }
                            x.quarters.forEach { (t, q) -> Row(Modifier.padding(top = 4.dp)) { Text(t, Modifier.width(60.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                q.forEach { Text(it, Modifier.width(48.dp), color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center) } } }
                        }
                    }
                    if (x.box.isEmpty()) item { Text("Kutu skor maç başlayınca gelir.", color = B_MUTED, modifier = Modifier.padding(8.dp)) }
                    x.box.forEach { t -> item(key = t.id) { BoxTable(t, slug) } }
                }
                1 -> {
                    if (x.teamStats.isEmpty()) item { Text("İstatistikler maç başlayınca gelir.", color = B_MUTED, modifier = Modifier.padding(8.dp)) }
                    items(x.teamStats) { st ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                            Text(st.mine, Modifier.width(70.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(st.label, Modifier.weight(1f), color = B_MUTED, fontSize = 13.sp, textAlign = TextAlign.Center)
                            Text(st.theirs, Modifier.width(70.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                        }
                        HorizontalDivider(color = B_LINE)
                    }
                }
                else -> items(listOf("📺 Türkiye yayını" to g?.tv.orEmpty(), "🌍 Yayın" to x.tvAll, "🏟 Salon" to x.venue, "🧑‍⚖️ Hakemler" to x.referees).filter { it.second.isNotBlank() }) { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) { Text(k, Modifier.width(150.dp), color = B_MUTED, fontSize = 14.sp); Text(v, color = Color.White, fontSize = 14.sp) }
                    HorizontalDivider(color = B_LINE)
                }
            }
        }
    }
}

@Composable
private fun BoxTable(t: BoxTeam, slug: String) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Pic(t.logo, 24.dp); Text(t.name, Modifier.padding(start = 8.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(B_CARD).padding(8.dp)) {
            Column {
                Text("Oyuncu", Modifier.height(26.dp).width(130.dp), color = B_MUTED, fontSize = 12.sp)
                t.players.forEachIndexed { i, p ->
                    if (i == 5) HorizontalDivider(Modifier.width(130.dp), color = B_LINE)
                    Text((if (p.starter) "● " else "") + p.name, Modifier.height(30.dp).width(130.dp).clickable { if (p.id.isNotBlank() && slug.startsWith("bb:")) Nav.player = "$slug:${p.id}" }.padding(top = 6.dp),
                        color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("Toplam", Modifier.height(30.dp).padding(top = 6.dp), color = B_ORANGE, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row(Modifier.height(26.dp)) { t.labels.forEach { Text(it, Modifier.width(if (it.length > 3) 58.dp else 44.dp), color = B_MUTED, fontSize = 12.sp, textAlign = TextAlign.Center) } }
                t.players.forEachIndexed { i, p ->
                    if (i == 5) HorizontalDivider(color = B_LINE)
                    Row(Modifier.height(30.dp).padding(top = 6.dp)) {
                        if (p.dnp.isNotBlank() || p.stats.isEmpty()) Text(p.dnp.ifBlank { "—" }, color = B_MUTED, fontSize = 12.sp, maxLines = 1)
                        else p.stats.forEachIndexed { k, v -> Text(v, Modifier.width(if ((t.labels.getOrNull(k)?.length ?: 0) > 3) 58.dp else 44.dp), color = if (t.labels.getOrNull(k) == "SAYI") B_ORANGE else Color.White,
                            fontSize = 13.sp, textAlign = TextAlign.Center, fontWeight = if (t.labels.getOrNull(k) == "SAYI") FontWeight.Bold else FontWeight.Normal) }
                    }
                }
                Row(Modifier.height(30.dp).padding(top = 6.dp)) { t.totals.forEachIndexed { k, v -> Text(v, Modifier.width(if ((t.labels.getOrNull(k)?.length ?: 0) > 3) 58.dp else 44.dp), color = B_ORANGE, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) } }
            }
        }
        Text("● ilk 5 · İsme dokun: oyuncu sayfası", color = B_MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
