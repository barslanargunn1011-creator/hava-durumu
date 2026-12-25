package com.barslan.takvim

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Beşiktaş fikstürü resmi kaynaklardan:
 *  - bjk.com.tr (kulübün fikstürü – lig, kupa ve Avrupa maçları, skorlar buradan)
 *  - TFF   (tff.org, Süper Lig haftalık fikstür – resmi gün/saat)
 *  - UEFA  (match.uefa.com – Şampiyonlar / Avrupa / Konferans Ligi)
 *  - FIFA  (api.fifa.com – kupa dahil tüm resmi maçlar, boşlukları doldurur)
 */
object Fixtures {
    private const val TFF_ID = "3590"
    private const val UEFA_ID = "50157"
    private const val FIFA_ID = "44163"
    private val istanbul = ZoneId.of("Europe/Istanbul")

    class Result(val tff: Int, val uefa: Int, val fifa: Int, val total: Int, val error: String?)

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Takvim/1.0")
        c.setRequestProperty("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.8")
        try {
            if (c.responseCode !in 200..299) throw RuntimeException("HTTP ${c.responseCode}")
            val bytes = c.inputStream.use { it.readBytes() }
            val ct = c.contentType ?: ""
            var cs = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(ct)?.groupValues?.get(1)
            if (cs == null) {
                val head = String(bytes, 0, minOf(bytes.size, 3000), Charsets.ISO_8859_1)
                cs = Regex("charset=[\"']?([\\w-]+)", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)
            }
            return String(bytes, runCatching { Charset.forName(cs ?: "UTF-8") }.getOrDefault(Charsets.UTF_8))
        } finally { c.disconnect() }
    }

    /** Sezon (ör. 2026-27 sezonu için 2027). */
    private fun seasonYear(): Int { val d = LocalDate.now(); return if (d.monthValue >= 7) d.year + 1 else d.year }

    // ---------------- TFF ----------------
    private val token = Regex(
        "(\\d{2}\\.\\d{2}\\.\\d{4})(?:\\s|&nbsp;)*(\\d{2}:\\d{2})?" +
            "|kulupI[Dd]=(\\d+)[^>]*>\\s*([^<]+?)\\s*</a>" +
            "|macId=(\\d+)[^>]*>(.*?)</a>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    fun parseTff(html: String): List<Match> {
        val end = html.indexOf("Sezonu Puan Cetveli").let { if (it < 0) html.length else it }
        val fixtures = html.substring(0, end)
        val out = mutableListOf<Match>()
        var date: LocalDate? = null; var time: LocalTime? = null
        val teams = mutableListOf<Pair<String, String>>()
        var score = ""
        val df = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        for (m in token.findAll(fixtures)) {
            val g = m.groupValues
            when {
                g[1].isNotEmpty() -> {
                    date = runCatching { LocalDate.parse(g[1], df) }.getOrNull()
                    time = g[2].takeIf { it.isNotEmpty() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                    teams.clear(); score = ""
                }
                g[3].isNotEmpty() -> {
                    teams += g[3] to decode(g[4])
                    if (teams.size == 2) {
                        val (h, a) = teams
                        val d = date
                        if (d != null && (h.first == TFF_ID || a.first == TFF_ID)) {
                            val bjkHome = h.first == TFF_ID
                            val kick = LocalDateTime.of(d, time ?: LocalTime.MIDNIGHT).atZone(istanbul).toInstant().toEpochMilli()
                            out += Match(kick, time != null, h.second, a.second, bjkHome, "Süper Lig", score, "TFF")
                        }
                        teams.clear(); score = ""
                    }
                }
                g[5].isNotEmpty() -> {
                    val txt = decode(g[6].replace(Regex("<[^>]+>"), " "))
                    if (Regex("\\d+\\s*-\\s*\\d+").containsMatchIn(txt)) score = txt.replace(Regex("\\s+"), "")
                }
            }
        }
        return out
    }

    private fun decode(s: String) = s.replace("&amp;", "&").replace("&nbsp;", " ").replace("&#39;", "'")
        .replace("&quot;", "\"").replace(Regex("\\s+"), " ").trim()

    private fun fetchTff(): List<Match> {
        val out = mutableListOf<Match>()
        var failures = 0
        for (week in 1..38) {
            val html = runCatching { get("https://www.tff.org/Default.aspx?pageID=198&hafta=$week") }.getOrNull()
            if (html == null) { if (++failures >= 4) break; continue }
            val found = parseTff(html)
            if (found.isEmpty() && week > 34) break
            out += found
        }
        if (out.isEmpty() && failures > 0) throw RuntimeException("bağlanılamadı")
        return out.distinctBy { it.date }
    }

    // ---------------- bjk.com.tr ----------------
    private const val BJK_URL = "https://bjk.com.tr/tr/fikstur/1/1"
    private val bjkCup = Regex("""href=["'][^"']*/fikstur/1/1/(\d+)/(\d+)/?["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val bjkDate = Regex("""(\d{1,2})\.(\d{1,2})\.(\d{4})(?:\s+(\d{1,2})[.:](\d{2}))?""")
    private val bjkScore = Regex("""^(\d{1,2})\s*-\s*(\d{1,2})""")

    private fun plain(html: String) = android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_LEGACY).toString()
        .replace('\uFFFC', ' ').replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()

    /** Her turnuva ayrı sayfada, bütün haftalarıyla. */
    private fun fetchBjk(): List<Match> {
        val cups = bjkCup.findAll(get(BJK_URL)).map { Triple(it.groupValues[1], it.groupValues[2], plain(it.groupValues[3])) }
            .distinctBy { it.first }.toList()
        if (cups.isEmpty()) throw RuntimeException("turnuva bulunamadı")
        return cups.flatMap { (a, b, name) -> runCatching { parseBjk(get("$BJK_URL/$a/$b"), name) }.getOrDefault(emptyList()) }
    }

    /** Satır: tarih, saat ve stat | (boş) | ev sahibi | deplasman | skor. Tarih yalnızca Beşiktaş'ın satırında yazar. */
    fun parseBjk(html: String, competition: String): List<Match> = html.split(Regex("<tr\\b", RegexOption.IGNORE_CASE)).drop(1).mapNotNull { tr ->
        val cells = tr.substringBefore("</tr").split(Regex("<t[dh]\\b", RegexOption.IGNORE_CASE)).drop(1).map { plain(it.substringAfter('>')) }
        val d = cells.firstOrNull()?.let { bjkDate.find(it) } ?: return@mapNotNull null
        val rest = cells.drop(1).filter { it.isNotBlank() }
        if (rest.size < 2) return@mapNotNull null
        fun bjk(s: String) = s.contains("Beşiktaş", true) || s.contains("BEŞİKTAŞ")
        if (!bjk(rest[0]) && !bjk(rest[1])) return@mapNotNull null
        val (day, month, year, hour, minute) = d.destructured
        val known = hour.isNotEmpty() && !(hour.toInt() == 0 && minute.toInt() == 0)
        val at = runCatching {
            LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), if (known) hour.toInt() else 0, if (known) minute.toInt() else 0)
        }.getOrNull() ?: return@mapNotNull null
        val kick = at.atZone(istanbul).toInstant().toEpochMilli()
        // Başlamamış maçta skor yazmasın
        val score = if (kick > System.currentTimeMillis()) "" else rest.drop(2).firstNotNullOfOrNull { bjkScore.find(it) }
            ?.let { "${it.groupValues[1]}-${it.groupValues[2]}" }.orEmpty()
        Match(kick, known, rest[0], rest[1], bjk(rest[0]), trComp(competition), score, "BJK")
    }

    // ---------------- Elle eklenenler ----------------
    /** Kurası çekilmiş ama resmî fikstüre girmemiş maçlar (depodaki veri/bjk-ek-maclar.json). */
    private fun fetchExtra(): List<Match> {
        val a = JSONObject(get("https://raw.githubusercontent.com/barslanargunn1011-creator/hava-durumu/main/veri/bjk-ek-maclar.json")).getJSONArray("maclar")
        val fmt = DateTimeFormatter.ofPattern("d MMM", TR)
        return (0 until a.length()).mapNotNull { i ->
            runCatching {
                val o = a.getJSONObject(i)
                val first = LocalDate.parse(o.getString("ilkGun")); val last = LocalDate.parse(o.optString("sonGun", o.getString("ilkGun")))
                if (last.isBefore(LocalDate.now())) return@mapNotNull null
                // Aralığın içindeyken geçmişe düşmesin
                val day = maxOf(first, minOf(LocalDate.now(), last))
                val range = when {
                    first == last -> ""
                    first.month == last.month -> "${first.dayOfMonth}–${last.format(fmt)}"
                    else -> "${first.format(fmt)} – ${last.format(fmt)}"
                }
                val home = o.getString("ev")
                Match(day.atStartOfDay(istanbul).toInstant().toEpochMilli(), false, home, o.getString("deplasman"),
                    home.contains("Beşiktaş"), o.optString("turnuva"), "", "EK", range)
            }.getOrNull()
        }
    }

    // ---------------- UEFA ----------------
    private fun fetchUefa(): List<Match> {
        val out = mutableListOf<Match>()
        val year = seasonYear()
        for (comp in listOf("1", "14", "2019")) {
            val body = runCatching {
                get("https://match.uefa.com/v5/matches?competitionId=$comp&teamId=$UEFA_ID&seasonYear=$year&order=ASC&offset=0&limit=60")
            }.getOrNull() ?: continue
            val arr = runCatching { JSONArray(body) }.getOrNull() ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val home = o.optJSONObject("homeTeam") ?: continue
                val away = o.optJSONObject("awayTeam") ?: continue
                val ko = o.optJSONObject("kickOffTime") ?: continue
                val dt = ko.optString("dateTime")
                val instant = runCatching { Instant.parse(dt) }.getOrNull()
                val kick: Long; val known: Boolean
                if (instant != null) { kick = instant.toEpochMilli(); known = true }
                else {
                    val d = runCatching { LocalDate.parse(ko.optString("date")) }.getOrNull() ?: continue
                    kick = d.atStartOfDay(istanbul).toInstant().toEpochMilli(); known = false
                }
                val bjkHome = home.optString("id") == UEFA_ID
                val comp = o.optJSONObject("competition")?.optJSONObject("metaData")?.optString("name")
                    ?.replace("UEFA ", "")?.let { trComp(it) } ?: "UEFA"
                val score = o.optJSONObject("score")?.optJSONObject("total")?.let {
                    if (it.has("home") && it.has("away")) "${it.optInt("home")}-${it.optInt("away")}" else ""
                } ?: ""
                out += Match(kick, known, teamName(home), teamName(away), bjkHome, comp,
                    if (o.optString("status") == "FINISHED") score else "", "UEFA")
            }
        }
        return out
    }

    private fun teamName(t: JSONObject): String =
        t.optJSONObject("translations")?.optJSONObject("displayName")?.optString("EN")?.takeIf { it.isNotBlank() }
            ?: t.optString("internationalName")

    private fun trComp(n: String) = when {
        n.contains("Champions", true) -> "Şampiyonlar Ligi"
        n.contains("Conference", true) -> "Konferans Ligi"
        n.contains("Europa", true) -> "Avrupa Ligi"
        n.contains("Süper Lig", true) || n.contains("Super Lig", true) -> "Süper Lig"
        n.contains("Cup", true) || n.contains("Kupa", true) -> "Türkiye Kupası"
        else -> n
    }

    // ---------------- FIFA ----------------
    private fun fetchFifa(): List<Match> {
        val from = LocalDate.now().minusDays(120)
        val to = LocalDate.now().plusDays(300)
        val body = get("https://api.fifa.com/api/v3/calendar/matches?idTeam=$FIFA_ID&from=${from}T00:00:00Z&to=${to}T00:00:00Z&count=300&language=en")
        val arr = JSONObject(body).optJSONArray("Results") ?: return emptyList()
        val out = mutableListOf<Match>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val home = o.optJSONObject("Home") ?: continue
            val away = o.optJSONObject("Away") ?: continue
            val instant = runCatching { Instant.parse(o.optString("Date")) }.getOrNull() ?: continue
            fun name(t: JSONObject) = t.optJSONArray("TeamName")?.optJSONObject(0)?.optString("Description")
                ?.takeIf { it.isNotBlank() } ?: t.optString("ShortClubName")
            val comp = o.optJSONArray("CompetitionName")?.optJSONObject(0)?.optString("Description") ?: ""
            val known = o.optBoolean("TimeDefined", true)
            val past = instant.toEpochMilli() < System.currentTimeMillis() - 3 * 3600_000
            val hs = o.opt("HomeTeamScore"); val asc = o.opt("AwayTeamScore")
            val score = if (past && hs is Number && asc is Number) "${hs.toInt()}-${asc.toInt()}" else ""
            out += Match(instant.toEpochMilli(), known, name(home), name(away), home.optString("IdTeam") == FIFA_ID,
                trComp(comp.replace("UEFA ", "")), score, "FIFA")
        }
        return out
    }

    // ---------------- Birleştirme ----------------
    private fun words(s: String): Set<String> {
        val n = Normalizer.normalize(s.lowercase(TR).replace('ı', 'i'), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        val skip = setOf("fk", "sk", "jk", "fc", "as", "a.s.", "kulubu", "futbol", "spor", "the", "club", "corendon", "caykur", "tumosan", "aytemiz", "arca")
        return n.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 && it !in skip }.toSet()
    }

    private fun sameOpponent(a: Match, b: Match): Boolean {
        val wa = words(a.opponent); val wb = words(b.opponent)
        if (wa.isEmpty() || wb.isEmpty()) return false
        return wa.any { x -> wb.any { y -> x == y || (x.length >= 5 && y.startsWith(x.take(5))) } }
    }

    fun merge(bjk: List<Match>, tff: List<Match>, uefa: List<Match>, fifa: List<Match>, extra: List<Match> = emptyList()): List<Match> {
        val out = tff.toMutableList()
        fun absorb(list: List<Match>) {
            for (m in list) {
                val dup = out.indexOfFirst { o ->
                    o.date == m.date || (abs(o.kickoff - m.kickoff) < 5L * 86400_000 && sameOpponent(o, m))
                }
                if (dup < 0) { out += m; continue }
                val o = out[dup]
                // Eksik bilgileri tamamla (saat ya da skor)
                var merged = o
                if (!o.timeKnown && m.timeKnown && o.date == m.date) merged = merged.copy(kickoff = m.kickoff, timeKnown = true)
                if (m.score.isNotEmpty() && (o.score.isEmpty() || m.source == "BJK")) merged = merged.copy(score = m.score)
                out[dup] = merged
            }
        }
        absorb(bjk)
        absorb(uefa)
        absorb(fifa)
        // Aynı rakiple yakın günde resmî maç varsa elle eklenen düşer
        extra.forEach { e -> if (out.none { it.date == e.date || (abs(it.kickoff - e.kickoff) < 5L * 86400_000 && sameOpponent(it, e)) }) out += e }
        return out.sortedBy { it.kickoff }.distinctBy { it.date }
    }

    fun sync(c: Context): Result {
        var err: String? = null
        val bjk = runCatching { fetchBjk() }.onFailure { err = "bjk.com.tr: ${it.message}" }.getOrDefault(emptyList())
        val tff = runCatching { fetchTff() }.onFailure { err = "TFF: ${it.message}" }.getOrDefault(emptyList())
        val uefa = runCatching { fetchUefa() }.onFailure { err = "UEFA: ${it.message}" }.getOrDefault(emptyList())
        val fifa = runCatching { fetchFifa() }.onFailure { err = "FIFA: ${it.message}" }.getOrDefault(emptyList())
        val extra = runCatching { fetchExtra() }.getOrElse { Store.matches(c).filter { it.source == "EK" && !it.date.isBefore(LocalDate.now()) } }
        val merged = merge(bjk, tff, uefa, fifa, extra)
        if (merged.isNotEmpty()) {
            Store.saveMatches(c, merged)
            Store.setLong(c, "synced", System.currentTimeMillis())
        }
        Store.setString(c, "sync_info", "BJK ${bjk.size} · TFF ${tff.size} · UEFA ${uefa.size} · FIFA ${fifa.size}")
        runCatching { ensureLogo(c) }
        return Result(tff.size, uefa.size, fifa.size, merged.size, if (merged.isEmpty()) err ?: "Maç bulunamadı" else null)
    }

    // ---------------- Logo ----------------
    private fun logoFile(c: Context) = File(c.filesDir, "bjk_logo_resmi.png")
    /** Önceki sürümün UEFA/FIFA'dan indirdiği logo; resmî logo inene kadar kullanılır. */
    private fun oldLogoFile(c: Context) = File(c.filesDir, "bjk_logo.png")

    /** Logo henüz yoksa arka planda indirir, inince widget'ları yeniler. */
    fun logoHazirla(c: Context) {
        if (hasLogo(c)) return
        Thread { runCatching { ensureLogo(c); if (hasLogo(c)) refreshWidgets(c) } }.start()
    }

    @Synchronized
    private fun ensureLogo(c: Context) {
        val f = logoFile(c)
        if (f.exists() && f.length() > 500 && System.currentTimeMillis() - f.lastModified() < 30L * 86400_000) return
        val urls = listOf(
            "https://bjk.com.tr/img/favicon/favicon-144.png", // kulübün kendi sitesi; diğerleri yedek
            "https://img.uefa.com/imgml/TP/teams/logos/240x240/$UEFA_ID.png",
            "https://api.fifa.com/api/v3/picture/teams-sq-4/$FIFA_ID"
        )
        for (u in urls) {
            val bytes = runCatching {
                val con = URL(u).openConnection() as HttpURLConnection
                con.connectTimeout = 15000; con.readTimeout = 20000
                con.setRequestProperty("User-Agent", "Mozilla/5.0 Takvim/1.0")
                try { if (con.responseCode in 200..299) con.inputStream.use { it.readBytes() } else null } finally { con.disconnect() }
            }.getOrNull() ?: continue
            if (BitmapFactory.decodeByteArray(bytes, 0, bytes.size) != null) {
                f.writeBytes(bytes); oldLogoFile(c).delete(); logoCache = null; return
            }
        }
    }

    @Volatile private var logoCache: Bitmap? = null

    /** Resmi logo (UEFA/FIFA'dan indirilir); yoksa siyah-beyaz "BJK" rozeti. */
    fun logo(c: Context, px: Int = 96): Bitmap {
        val base = logoCache ?: (logoFile(c).takeIf { it.exists() } ?: oldLogoFile(c).takeIf { it.exists() })?.let { BitmapFactory.decodeFile(it.path) }?.also { logoCache = it }
        if (base != null) return Bitmap.createScaledBitmap(base, px, px * base.height / base.width.coerceAtLeast(1), true)
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.BLACK; cv.drawCircle(px / 2f, px / 2f, px / 2f, p)
        p.color = Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = px * 0.06f
        cv.drawCircle(px / 2f, px / 2f, px * 0.40f, p)
        p.style = Paint.Style.FILL; p.typeface = Typeface.DEFAULT_BOLD; p.textAlign = Paint.Align.CENTER; p.textSize = px * 0.30f
        cv.drawText("BJK", px / 2f, px / 2f + px * 0.105f, p)
        return b
    }

    fun hasLogo(c: Context) = logoFile(c).exists()
}
