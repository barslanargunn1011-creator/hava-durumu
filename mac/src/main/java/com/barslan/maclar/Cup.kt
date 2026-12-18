package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

// =====================================================================
// Ziraat Türkiye Kupası: bütün turlar (elemeler dahil) Vikipedi'nin açık
// sayfasından okunur; takım logoları Süper Lig / 1. Lig listesinden eşlenir.
// =====================================================================

data class CupMatch(val round: String, val date: LocalDate?, val time: String, val home: String, val away: String, val score: String,
                    val homeLogo: String = "", val awayLogo: String = "", val note: String = "")

private val LINK = Regex("""\[\[(?:[^\]|]*\|)?([^\]]*)]]""")
private val TEMPLATE = Regex("""\{\{[^{}]*}}""")
private val SCORE = Regex("""^\s*(\d+)\s*[–\-:]\s*(\d+)""")
private val MONTHS = mapOf("january" to 1, "february" to 2, "march" to 3, "april" to 4, "may" to 5, "june" to 6, "july" to 7, "august" to 8,
    "september" to 9, "october" to 10, "november" to 11, "december" to 12, "ocak" to 1, "şubat" to 2, "mart" to 3, "nisan" to 4, "mayıs" to 5,
    "haziran" to 6, "temmuz" to 7, "ağustos" to 8, "eylül" to 9, "ekim" to 10, "kasım" to 11, "aralık" to 12)

/** Vikipedi metnindeki bağlantı ve şablonları sade yazıya çevirir. */
private fun plain(s: String): String {
    var t = s
    // Bayrak / takım şablonları: {{fbaicon|...|Galatasaray}} gibi son parametre isimdir
    t = Regex("""\{\{\s*(?:fb|fbw|fbaicon|flagicon|fbicon)[^{}|]*\|([^{}]*)}}""", RegexOption.IGNORE_CASE).replace(t) { m -> m.groupValues[1].split('|').lastOrNull { !it.contains('=') }.orEmpty() }
    t = LINK.replace(t) { it.groupValues[1] }
    repeat(3) { t = TEMPLATE.replace(t, "") }
    t = t.replace(Regex("<ref[^>]*/>"), "").replace(Regex("<ref.*?</ref>", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("<[^>]+>"), " ")
        .replace("'''", "").replace("''", "").replace("&nbsp;", " ")
    return t.replace(Regex("\\s+"), " ").trim().trim('|').trim()
}

private fun parseDate(raw: String, year: Int): LocalDate? {
    Regex("""\{\{\s*(?:start date|dts|tarih)[^|]*\|\s*(\d{4})\s*\|\s*(\d{1,2})\s*\|\s*(\d{1,2})""", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
        return runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
    }
    val t = plain(raw).lowercase(Locale("tr"))
    Regex("""(\d{1,2})\s+([a-zçğıöşü]+)\s*(\d{4})?""").find(t)?.let { m ->
        val mon = MONTHS[m.groupValues[2]] ?: return@let
        val y = m.groupValues[3].toIntOrNull() ?: if (mon >= 7) year else year + 1
        return runCatching { LocalDate.of(y, mon, m.groupValues[1].toInt()) }.getOrNull()
    }
    Regex("""([a-z]+)\s+(\d{1,2}),?\s*(\d{4})?""").find(t)?.let { m ->
        val mon = MONTHS[m.groupValues[1]] ?: return@let
        val y = m.groupValues[3].toIntOrNull() ?: if (mon >= 7) year else year + 1
        return runCatching { LocalDate.of(y, mon, m.groupValues[2].toInt()) }.getOrNull()
    }
    return null
}

private fun heading(line: String) = Regex("""^=+\s*(.*?)\s*=+\s*$""").find(line.trim())?.groupValues?.get(1)?.let(::plain)

private fun roundTr(r: String): String = r
    .replace("First round", "1. Tur").replace("Second round", "2. Tur").replace("Third round", "3. Tur").replace("Fourth round", "4. Tur")
    .replace("Fifth round", "5. Tur").replace("Preliminary round", "Ön eleme").replace("Play-off round", "Play-off").replace("Group stage", "Grup aşaması")
    .replace("Round of 16", "Son 16").replace("Quarter-finals", "Çeyrek final").replace("Quarter-final", "Çeyrek final")
    .replace("Semi-finals", "Yarı final").replace("Semi-final", "Yarı final").replace("Final", "Final").replace("Group", "Grup")

/** Bir Vikipedi sayfasındaki maç kutularını ve maç tablolarını okur. */
fun parseCupWikitext(text: String, year: Int): List<CupMatch> {
    val out = mutableListOf<CupMatch>()
    var round = ""; var sub = ""
    val lines = text.lines()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        heading(line)?.let { h ->
            val level = line.trim().takeWhile { it == '=' }.length
            if (level <= 3) { round = roundTr(h); sub = "" } else sub = roundTr(h)
        }
        val low = line.lowercase()
        if (low.contains("{{football box") || low.contains("{{footballbox") || low.contains("{{futbol kutusu") || low.contains("{{fbbox")) {
            // Şablon kapanana kadar parametreleri topla
            val params = HashMap<String, String>()
            var depth = 0; var buf = StringBuilder()
            while (i < lines.size) {
                val l = lines[i]
                depth += Regex("\\{\\{").findAll(l).count() - Regex("}}").findAll(l).count()
                buf.append(l).append('\n')
                if (depth <= 0) break
                i++
            }
            Regex("""\|\s*([a-zA-Zçğıöşü0-9_]+)\s*=\s*(.*)""").findAll(buf.toString()).forEach { m -> params.putIfAbsent(m.groupValues[1].lowercase(), m.groupValues[2].trim()) }
            val home = plain(params["team1"] ?: params["takım1"] ?: params["ev"] ?: "")
            val away = plain(params["team2"] ?: params["takım2"] ?: params["deplasman"] ?: "")
            val score = plain(params["score"] ?: params["skor"] ?: "")
            if (home.isNotBlank() && away.isNotBlank()) out.add(CupMatch(listOf(round, sub).filter { it.isNotBlank() }.joinToString(" · "),
                parseDate(params["date"] ?: params["tarih"] ?: "", year), plain(params["time"] ?: params["saat"] ?: "").take(5),
                home, away, if (SCORE.containsMatchIn(score)) SCORE.find(score)!!.value.replace("-", "–").replace(" ", "") else "",
                note = listOf(plain(params["penaltyscore"] ?: params["penaltı"] ?: "").takeIf { it.isNotBlank() }?.let { "Pen. $it" },
                    if (score.contains("a.e.t", true) || score.contains("uzatma", true)) "Uzatmalarda" else null).filterNotNull().joinToString(" · ")))
        } else if (line.startsWith("|") && !line.startsWith("|-") && !line.startsWith("|}") && !line.startsWith("|+") && line.contains("||")) {
            // Tablo satırı: Ev || skor || Deplasman (bazı tablolarda başta tarih var)
            val cells = line.removePrefix("|").split("||").map { cell -> val p = cell.indexOf('|'); val head = if (p > 0) cell.substring(0, p) else ""
                if (head.contains('=') && !head.contains("[[") && !head.contains("{{")) cell.substring(p + 1) else cell }.map(::plain)
            val idx = cells.indexOfFirst { SCORE.matches(it.substringBefore("(").trim()) || it.equals("v", true) || it == "–" || it == "-" }
            if (idx in 1 until cells.lastIndex) {
                val home = cells[idx - 1]; val away = cells[idx + 1]
                if (home.isNotBlank() && away.isNotBlank() && home.any(Char::isLetter) && away.any(Char::isLetter)) {
                    val date = if (idx >= 2) parseDate(cells[idx - 2], year) else null
                    out.add(CupMatch(listOf(round, sub).filter { it.isNotBlank() }.joinToString(" · "), date, "", home, away,
                        SCORE.find(cells[idx])?.value?.replace("-", "–")?.replace(" ", "").orEmpty(), note = cells.getOrNull(idx + 2)?.takeIf { it.contains("pen", true) }.orEmpty()))
                }
            }
        }
        i++
    }
    return out
}

private var cupCache: Pair<Long, List<CupMatch>>? = null

/** Bu sezonun bütün Türkiye Kupası maçları (önce Türkçe, sonra İngilizce Vikipedi). */
suspend fun turkishCup(force: Boolean = false): List<CupMatch> {
    cupCache?.let { (at, l) -> if (!force && System.currentTimeMillis() - at < 30 * 60_000) return l }
    val y = currentSeason(); val y2 = (y + 1) % 100
    val pages = listOf("tr" to "$y-${"%02d".format(y2)} Türkiye Kupası", "tr" to "$y-${"%02d".format(y2)} Ziraat Türkiye Kupası",
        "en" to "$y–${"%02d".format(y2)} Turkish Cup")
    var best = emptyList<CupMatch>()
    for ((lang, title) in pages) {
        val text = runCatching {
            val url = "https://$lang.wikipedia.org/w/api.php?action=parse&format=json&formatversion=2&redirects=1&prop=wikitext&page=" +
                URLEncoder.encode(title, "UTF-8").replace("+", "%20")
            JSONObject(getText(url)).optJSONObject("parse")?.optString("wikitext")
        }.getOrNull() ?: continue
        val list = parseCupWikitext(text, y)
        if (list.size > best.size) best = list
    }
    // Logolar: Süper Lig ve 1. Lig takımlarıyla ada göre eşleştir
    val teamsAll = runCatching { teams("tur.1") + teams("tur.2") }.getOrDefault(emptyList())
    fun key(s: String) = s.lowercase(Locale("tr")).replace(Regex("[^a-zçğıöşü0-9 ]"), "").replace(" a.ş", "").replace(" fk", "").replace(" sk", "").trim()
    fun logoFor(name: String): String {
        val k = key(name); if (k.isBlank()) return ""
        return teamsAll.firstOrNull { key(it.name) == k || key(it.short) == k }?.logo
            ?: teamsAll.firstOrNull { val t = key(it.short).ifBlank { key(it.name) }; t.length >= 4 && (k.contains(t) || t.contains(k.substringBefore(' '))) }?.logo ?: ""
    }
    val withLogos = best.map { it.copy(homeLogo = logoFor(it.home), awayLogo = logoFor(it.away)) }
    if (withLogos.isNotEmpty()) cupCache = System.currentTimeMillis() to withLogos
    return withLogos
}

/** Günün listesine eklenmek üzere seçilen tarihteki kupa maçları. */
suspend fun cupGamesOn(date: LocalDate): List<Game> = runCatching { turkishCup() }.getOrDefault(emptyList()).filter { it.date == date }.mapIndexed { i, m ->
    val t = runCatching { LocalTime.parse(m.time.padStart(5, '0')) }.getOrDefault(LocalTime.of(20, 0))
    val played = m.score.isNotBlank()
    val (a, b) = m.score.split('–').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
    Game("cup$date$i", "tur.cup", "Ziraat Türkiye Kupası · ${m.round}", "", date.atTime(t).atZone(ZoneId.of("Europe/Istanbul")).toInstant().toEpochMilli(),
        if (played) "post" else "pre", if (played) "MS" else "",
        Side("", m.home, m.home, m.homeLogo, a, played && (a.toIntOrNull() ?: 0) > (b.toIntOrNull() ?: 0)),
        Side("", m.away, m.away, m.awayLogo, b, played && (b.toIntOrNull() ?: 0) > (a.toIntOrNull() ?: 0)), "")
}

// ---------- Ekran ----------

private val C_CARD = Color(0xFF18211D)
private val C_MUTED = Color(0xFF93A29A)
private val C_GREEN = Color(0xFF2BD46F)

@Composable
fun CupScreen(onBack: () -> Unit) {
    var list by remember { mutableStateOf<List<CupMatch>?>(null) }
    var round by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { list = null; list = runCatching { turkishCup(force = reload > 0) }.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 28.sp) }
            Text("🏆 Ziraat Türkiye Kupası", Modifier.weight(1f), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { reload++ }) { Text("↻", color = Color.White, fontSize = 20.sp) }
        }
        Text("${seasonLabel(currentSeason())} · Yayın: ATV · A Spor", Modifier.padding(horizontal = 16.dp), color = C_GREEN, fontSize = 13.sp)
        val l = list
        val rounds = l.orEmpty().map { it.round.substringBefore(" · ") }.filter { it.isNotBlank() }.distinct()
        val current = round ?: l.orEmpty().lastOrNull { it.score.isNotBlank() }?.round?.substringBefore(" · ") ?: rounds.firstOrNull()
        if (rounds.isNotEmpty()) LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rounds) { r ->
                Text(r, Modifier.clip(RoundedCornerShape(18.dp)).background(if (r == current) Color.White else C_CARD).clickable { round = r }
                    .padding(horizontal = 14.dp, vertical = 7.dp), color = if (r == current) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            when {
                l == null -> item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C_GREEN) } }
                l.isEmpty() -> item {
                    Column(Modifier.padding(8.dp)) {
                        Text("Kupa maçları alınamadı.", color = C_MUTED)
                        TextButton(onClick = { Nav.web = "Ziraat Türkiye Kupası" to "https://www.tff.org/Default.aspx?pageId=1771" }) { Text("TFF resmi sayfasını aç", color = C_GREEN) }
                    }
                }
            }
            val shown = l.orEmpty().filter { current == null || it.round.substringBefore(" · ") == current }
            shown.groupBy { it.round.substringAfter(" · ", "") }.forEach { (group, ms) ->
                if (group.isNotBlank()) item { Text(group, color = C_GREEN, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                items(ms) { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(C_CARD).padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(56.dp)) {
                            Text(m.date?.format(DateTimeFormatter.ofPattern("d MMM", Locale("tr"))) ?: "", color = C_MUTED, fontSize = 11.sp)
                            if (m.time.isNotBlank()) Text(m.time, color = C_MUTED, fontSize = 11.sp)
                        }
                        Text(m.home, Modifier.weight(1f), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.padding(horizontal = 4.dp)) { Pic(m.homeLogo, 18.dp) }
                        Column(Modifier.width(54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(m.score.ifBlank { "-" }, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            if (m.note.isNotBlank()) Text(m.note, color = C_MUTED, fontSize = 9.sp, maxLines = 1)
                        }
                        Box(Modifier.padding(horizontal = 4.dp)) { Pic(m.awayLogo, 18.dp) }
                        Text(m.away, Modifier.weight(1f), color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (!l.isNullOrEmpty()) item { Text("Kaynak: Vikipedi (açık lisans). Sonuçlar sayfa güncellendikçe gelir.", color = C_MUTED, fontSize = 11.sp, modifier = Modifier.padding(8.dp)) }
        }
    }
}
