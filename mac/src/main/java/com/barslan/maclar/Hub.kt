package com.barslan.maclar

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray

private val H_CARD = Color(0xFF18211D)
private val H_LINE = Color(0xFF243029)
private val H_MUTED = Color(0xFF93A29A)
private val H_GREEN = Color(0xFF2BD46F)
private val H_RED = Color(0xFFE5484D)
private val H_YELLOW = Color(0xFFF5C542)

// =====================================================================
// Favoriler: maçlar, takımlar ve ligler (telefonda saklanır)
// =====================================================================

object Fav {
    var version by mutableIntStateOf(0)
    private var prefs: android.content.SharedPreferences? = null
    fun init(c: Context) { if (prefs == null) prefs = c.applicationContext.getSharedPreferences("favoriler", Context.MODE_PRIVATE) }
    private fun set(k: String) = prefs?.getStringSet(k, emptySet()).orEmpty()
    private fun toggle(k: String, v: String) {
        val s = set(k).toMutableSet(); if (!s.remove(v)) s.add(v)
        prefs?.edit()?.putStringSet(k, s)?.apply(); version++
    }
    fun game(id: String) = version >= 0 && id in set("games")
    fun team(id: String) = version >= 0 && id.isNotBlank() && id in set("teams")
    fun league(slug: String) = version >= 0 && slug in set("leagues")
    fun toggleGame(id: String) = toggle("games", id)
    fun toggleTeam(id: String) = toggle("teams", id)
    fun toggleLeague(slug: String) = toggle("leagues", slug)
}

@Composable
fun Star(on: Boolean, size: Int = 20, onClick: () -> Unit) {
    Text(if (on) "★" else "☆", Modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 2.dp),
        color = if (on) H_YELLOW else H_MUTED, fontSize = size.sp)
}

/** Lig başlıklarında ülke bayrağı. */
fun flagOf(slug: String): String = when (slug.removePrefix("bb:").removePrefix("el:").substringBefore('.')) {
    "tur" -> "🇹🇷"; "eng" -> "🏴󠁧󠁢󠁥󠁮󠁧󠁿"; "esp" -> "🇪🇸"; "ita" -> "🇮🇹"; "ger" -> "🇩🇪"; "fra" -> "🇫🇷"; "por" -> "🇵🇹"; "ned" -> "🇳🇱"; "bel" -> "🇧🇪"
    "sco" -> "🏴󠁧󠁢󠁳󠁣󠁴󠁿"; "ksa" -> "🇸🇦"; "aut" -> "🇦🇹"; "sui" -> "🇨🇭"; "gre" -> "🇬🇷"; "den" -> "🇩🇰"; "nor" -> "🇳🇴"; "swe" -> "🇸🇪"; "rus" -> "🇷🇺"
    "ukr" -> "🇺🇦"; "cyp" -> "🇨🇾"; "uae" -> "🇦🇪"; "qat" -> "🇶🇦"; "jpn" -> "🇯🇵"; "kor" -> "🇰🇷"; "chn" -> "🇨🇳"; "ind" -> "🇮🇳"; "aus" -> "🇦🇺"
    "usa" -> "🇺🇸"; "mex" -> "🇲🇽"; "crc" -> "🇨🇷"; "hon" -> "🇭🇳"; "gua" -> "🇬🇹"; "slv" -> "🇸🇻"; "bra" -> "🇧🇷"; "arg" -> "🇦🇷"; "col" -> "🇨🇴"
    "chi" -> "🇨🇱"; "uru" -> "🇺🇾"; "par" -> "🇵🇾"; "per" -> "🇵🇪"; "bol" -> "🇧🇴"; "ecu" -> "🇪🇨"; "ven" -> "🇻🇪"; "rsa" -> "🇿🇦"
    "uefa", "E", "U" -> "🇪🇺"; "fifa", "club" -> "🌍"; "conmebol", "concacaf" -> "🌎"; "caf" -> "🌍"; "afc" -> "🌏"
    "nba", "wnba", "mens-college-basketball", "womens-college-basketball" -> "🇺🇸"; else -> "🏆"
}

/** Sonuç kutusu: G yeşil ✓, M kırmızı ✕, B sarı ○. */
@Composable
fun ResultBox(r: String, size: Int = 22) {
    val (bg, t) = when (r) { "G", "W" -> H_GREEN to "✓"; "M", "L" -> H_RED to "✕"; "B", "D" -> H_YELLOW to "○"; else -> H_LINE to "" }
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(5.dp)).background(bg), contentAlignment = Alignment.Center) {
        Text(t, color = if (r == "B" || r == "D") Color.Black else Color.White, fontSize = (size * 0.6).sp, fontWeight = FontWeight.Bold)
    }
}

// =====================================================================
// Takım sayfası: Maçlar · Kadro · Puan durumu · İstatistik · Haberler
// =====================================================================

data class TeamGame(val id: String, val slug: String, val league: String, val leagueLogo: String, val time: Long, val home: String, val away: String,
                    val homeLogo: String, val awayLogo: String, val hs: String, val aw: String, val state: String, val result: String, val teamHome: Boolean)

private fun Match.toTeamGame(t: Team) = TeamGame(id, slug, leagueName, leagueLogo, time,
    if (home) t.short.ifBlank { t.name } else opponent, if (home) opponent else t.short.ifBlank { t.name },
    if (home) t.logo else opponentLogo, if (home) opponentLogo else t.logo,
    if (home) myScore else oppScore, if (home) oppScore else myScore, state, if (state == "post") resultLetter(this) else "", home)

suspend fun teamGames(t: Team, season: Int?): List<TeamGame> {
    if (t.league.startsWith("el:")) return elGames(t.league).filter { it.home.id == t.id || it.away.id == t.id }.map { g ->
        val home = g.home.id == t.id
        val r = if (g.state != "post") "" else { val a = g.home.score.toIntOrNull() ?: 0; val b = g.away.score.toIntOrNull() ?: 0
            if (a == b) "B" else if ((a > b) == home) "G" else "M" }
        TeamGame(g.id, g.slug, g.league, g.leagueLogo, g.time, g.home.short, g.away.short, g.home.logo, g.away.logo, g.home.score, g.away.score, g.state, r, home)
    }.sortedBy { it.time }
    return matches(t, season).map { it.toTeamGame(t) }
}

data class TeamNews(val title: String, val link: String, val image: String, val time: Long, val source: String)

/** Takımla ilgili haberler: Türk basını (adına göre süzülür) ve ESPN. */
suspend fun teamNews(t: Team): List<TeamNews> = coroutineScope {
    val words = listOf(t.short, t.name).map { it.trim() }.filter { it.length >= 3 }.distinct()
    val tr = async { runCatching { news(false) }.getOrDefault(emptyList()).filter { a -> words.any { w -> a.title.contains(w, true) || a.summary.contains(w, true) } }
        .map { TeamNews(it.title, it.link, it.image, it.time, it.source) } }
    val espn = async { runCatching {
        val j = get("${base(t.league)}/news?team=${t.id}&limit=20")
        val arr = j.optJSONArray("articles") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { a ->
            TeamNews(a.optString("headline"), a.optJSONObject("links")?.optJSONObject("web")?.optString("href").orEmpty(),
                a.optJSONArray("images")?.optJSONObject(0)?.optString("url").orEmpty(),
                runCatching { Instant.parse(a.optString("published")).toEpochMilli() }.getOrDefault(0L), "ESPN")
        }.filter { it.link.isNotBlank() }
    }.getOrDefault(emptyList()) }
    listOf(tr, espn).awaitAll().flatten().distinctBy { it.title }.sortedByDescending { it.time }
}

suspend fun coachOf(t: Team): String = runCatching {
    val j = get("${base(t.league)}/teams/${t.id}")
    val c = j.optJSONObject("team")?.optJSONArray("coaches")?.optJSONObject(0) ?: j.optJSONArray("coaches")?.optJSONObject(0)
    listOf(c?.optString("firstName").orEmpty(), c?.optString("lastName").orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
}.getOrDefault("")

@Composable
fun TeamScreen(team: Team, onBack: () -> Unit) {
    val context = LocalContext.current
    var season by remember { mutableIntStateOf(currentSeason()) }
    var tab by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var coach by remember { mutableStateOf("") }
    LaunchedEffect(team.id) { coach = coachOf(team) }
    val bb = team.league.startsWith("bb:") || team.league.startsWith("el:")
    Column(Modifier.fillMaxSize()) {
        // Başlık
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF1E3A2B), Color(0xFF0E1412))))) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 28.sp) }
                    Spacer(Modifier.weight(1f))
                    Star(Fav.team(team.id), 24) { Fav.toggleTeam(team.id) }
                    Box {
                        Text(seasonLabel(season) + " ▾", Modifier.padding(end = 12.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF))
                            .clickable { menu = true }.padding(horizontal = 12.dp, vertical = 7.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        DropdownMenu(menu, { menu = false }) {
                            (currentSeason() downTo 2003).forEach { y -> DropdownMenuItem(text = { Text(seasonLabel(y)) }, onClick = { season = y; menu = false }) }
                        }
                    }
                }
                Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(68.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { Face(listOf(team.logo), team.name, 52.dp, round = false) }
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(team.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (coach.isNotBlank()) Text("Teknik direktör: $coach", color = H_MUTED, fontSize = 13.sp)
                        Text(flagOf(team.league) + " " + leagueName(team.league, BASKET_LEAGUES.firstOrNull { it.first == team.league }?.second ?: ""), color = H_MUTED, fontSize = 12.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Maçlar", "Kadro", "Puan Durumu", "İstatistik", "Haberler").forEachIndexed { i, t ->
                Text(t, Modifier.clip(RoundedCornerShape(18.dp)).background(if (tab == i) Color.White else Color.Transparent).clickable { tab = i }
                    .padding(horizontal = 14.dp, vertical = 7.dp), color = if (tab == i) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> TeamGames(team, season)
                1 -> SquadList(team, season)
                2 -> TeamTable(team, season)
                3 -> TeamStats(team, season)
                else -> TeamNewsList(team)
            }
        }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = H_GREEN) }

@Composable
private fun TeamGames(team: Team, season: Int) {
    var list by remember(season) { mutableStateOf<List<TeamGame>?>(null) }
    var byLeague by remember { mutableStateOf(false) }
    LaunchedEffect(season) { list = runCatching { teamGames(team, if (season == currentSeason()) null else season) }.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Tarihe göre" to false, "Lige göre" to true).forEach { (t, v) ->
                Text(t, Modifier.clip(RoundedCornerShape(18.dp)).background(if (byLeague == v) H_CARD else Color.Transparent).clickable { byLeague = v }
                    .padding(horizontal = 14.dp, vertical = 7.dp), color = Color.White, fontSize = 13.sp)
            }
        }
        val l = list
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
            if (l == null) item { Loading() } else if (l.isEmpty()) item { Text("Bu sezon için maç bulunamadı.", color = H_MUTED, modifier = Modifier.padding(8.dp)) }
            val groups = if (byLeague) l.orEmpty().groupBy { it.league }.toList() else listOf("" to l.orEmpty())
            groups.forEach { (league, games) ->
                item(key = "h$league") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(14.dp)).background(H_CARD)) {
                        if (league.isNotBlank()) Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(flagOf(games.first().slug), fontSize = 16.sp); Pic(games.first().leagueLogo, 18.dp)
                            Text(league, Modifier.padding(start = 6.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        games.forEach { g ->
                            Row(Modifier.fillMaxWidth().clickable { if (!g.id.startsWith("cup")) Nav.game = g.slug to g.id }.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(Instant.ofEpochMilli(g.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM")), Modifier.width(44.dp), color = H_MUTED, fontSize = 12.sp)
                                val homeWin = g.state == "post" && (g.hs.toIntOrNull() ?: 0) > (g.aw.toIntOrNull() ?: 0)
                                val awayWin = g.state == "post" && (g.aw.toIntOrNull() ?: 0) > (g.hs.toIntOrNull() ?: 0)
                                Text(g.home, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = if (homeWin) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (g.state == "pre") "v" else "${g.hs} - ${g.aw}", Modifier.width(62.dp), color = if (g.state == "in") H_RED else Color.White,
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Text(g.away, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = if (awayWin) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Box(Modifier.width(28.dp), contentAlignment = Alignment.CenterEnd) { if (g.result.isNotBlank()) ResultBox(g.result) }
                            }
                            HorizontalDivider(color = H_LINE)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SquadList(team: Team, season: Int) {
    var list by remember(season) { mutableStateOf<List<Player>?>(null) }
    var failed by remember(season) { mutableStateOf(false) }
    LaunchedEffect(season) { list = runCatching { squad(team.league, team.id, if (season == currentSeason()) null else season) }.onFailure { failed = true }.getOrNull() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
        val l = list
        if (failed || (l != null && l.isEmpty())) item { Text("Bu sezon için kadro bilgisi bulunamadı.", color = H_MUTED, modifier = Modifier.padding(8.dp)) }
        if (l == null && !failed) item { Loading() }
        l.orEmpty().groupBy { it.pos }.forEach { (pos, ps) ->
            item(key = "h$pos") { Text(pos.ifBlank { "Diğer" }, color = H_GREEN, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
            items(ps, key = { it.id + pos }) { p ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickable { if (!team.league.startsWith("el:")) Nav.player = if (team.league.startsWith("bb:")) "${team.league}:${p.id}" else p.id }
                    .padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.jersey, Modifier.width(28.dp), color = H_MUTED, fontSize = 14.sp, textAlign = TextAlign.Center)
                    Face(listOf(p.photo), p.name, 44.dp, wiki = !team.league.startsWith("el:"))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (p.flag.isNotBlank()) { Pic(p.flag, 14.dp); Spacer(Modifier.width(4.dp)) }
                            Text(listOf(p.nation, p.age.takeIf { it.isNotBlank() }?.let { "$it yaş" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), color = H_MUTED, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    val quick = p.stats.filter { it.first in setOf("Maç", "Gol", "Asist") }
                    if (quick.isNotEmpty()) Text(quick.joinToString("  ") { "${it.second} ${it.first.lowercase()}" }, color = Color(0xFFC8D0CB), fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun TeamTable(team: Team, season: Int) {
    var tables by remember(season) { mutableStateOf<List<Table>?>(null) }
    LaunchedEffect(season) { tables = runCatching { standings(team.league, if (season == currentSeason()) null else season) }.getOrDefault(emptyList()) }
    val bb = team.league.startsWith("bb:") || team.league.startsWith("el:")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        val t = tables
        if (t == null) item { Loading() } else if (t.all { it.rows.isEmpty() }) item { Text("Bu yarışma için puan tablosu yok.", color = H_MUTED, modifier = Modifier.padding(8.dp)) }
        t.orEmpty().filter { tb -> tb.rows.any { it.teamId == team.id } || t.orEmpty().size == 1 }.forEach { table ->
            if (t.orEmpty().size > 1) item { Text(table.name, color = H_GREEN, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp)) }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)) {
                    Text("#", Modifier.width(26.dp), color = H_MUTED, fontSize = 12.sp); Text("Takım", Modifier.weight(1f), color = H_MUTED, fontSize = 12.sp)
                    (if (bb) listOf("O", "G", "GB", "M", "AV", "%") else listOf("O", "G", "B", "M", "AV", "P")).forEach {
                        Text(it, Modifier.width(if (it == "AV") 34.dp else 26.dp), color = H_MUTED, fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
            }
            items(table.rows) { r ->
                val me = r.teamId == team.id
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (me) Color(0x332BD46F) else Color.Transparent)
                    .clickable { if (!me) Nav.squad = Team(r.teamId, r.name, r.name, r.logo, team.league) }.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.rank}", Modifier.width(26.dp), color = Color.White, fontSize = 13.sp)
                    Pic(r.logo, 20.dp)
                    Text(r.name, Modifier.weight(1f).padding(start = 8.dp), color = Color.White, fontSize = 14.sp, fontWeight = if (me) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    listOf(r.played, r.win, r.draw, r.loss, r.diff, r.points).forEachIndexed { i, v ->
                        Text(v, Modifier.width(if (i == 4) 34.dp else 26.dp), color = Color.White, fontSize = 13.sp, fontWeight = if (i == 5) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** Takım içi krallıklar: gol, asist, maç, kart. */
@Composable
private fun TeamStats(team: Team, season: Int) {
    var list by remember(season) { mutableStateOf<List<Player>?>(null) }
    LaunchedEffect(season) { list = runCatching { squad(team.league, team.id, if (season == currentSeason()) null else season) }.getOrDefault(emptyList()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        val l = list
        if (l == null) { item { Loading() }; return@LazyColumn }
        val cats = listOf("Gol", "Asist", "Maç", "İlk 11", "Sarı kart", "Kırmızı kart", "Kurtarış")
        var any = false
        cats.forEach { c ->
            val top = l.mapNotNull { p -> p.stats.firstOrNull { it.first == c }?.second?.toDoubleOrNull()?.takeIf { it > 0 }?.let { p to it } }.sortedByDescending { it.second }.take(5)
            if (top.isNotEmpty()) {
                any = true
                item { Text(c, color = H_GREEN, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
                items(top) { (p, v) ->
                    Row(Modifier.fillMaxWidth().clickable { if (!team.league.startsWith("el:")) Nav.player = if (team.league.startsWith("bb:")) "${team.league}:${p.id}" else p.id }
                        .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Face(listOf(p.photo), p.name, 36.dp, wiki = true)
                        Text(p.name, Modifier.weight(1f).padding(start = 10.dp), color = Color.White, fontSize = 14.sp)
                        Text(if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (!any) item { Text("Bu sezon için oyuncu istatistiği yok.", color = H_MUTED, modifier = Modifier.padding(8.dp)) }
    }
}

@Composable
private fun TeamNewsList(team: Team) {
    val context = LocalContext.current
    var list by remember { mutableStateOf<List<TeamNews>?>(null) }
    LaunchedEffect(team.id) { list = teamNews(team) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val l = list
        if (l == null) item { Loading() } else if (l.isEmpty()) item { Text("Bu takımla ilgili güncel haber bulunamadı.", color = H_MUTED, modifier = Modifier.padding(8.dp)) }
        items(l.orEmpty()) { a ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(H_CARD)
                .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.link))) } }.padding(10.dp)) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(a.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(a.source, color = H_MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (a.image.isNotBlank()) Box(Modifier.size(width = 96.dp, height = 66.dp).clip(RoundedCornerShape(8.dp))) { Pic(a.image, 96.dp, crop = true, px = 400) }
            }
        }
    }
}
