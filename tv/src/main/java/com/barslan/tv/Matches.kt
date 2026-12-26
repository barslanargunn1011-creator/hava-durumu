package com.barslan.tv

import android.text.Html
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** [timeKnown]: saat açıklanmadıysa false, yalnızca gün gösterilir. */
data class Match(
    val time: Long, val home: String, val away: String, val competition: String,
    val national: Boolean = false, val timeKnown: Boolean = true,
    /** Günü kesinleşmediyse aralığın son gününün bitişi ([time] ilk gün); kesinse 0. */
    val rangeEnd: Long = 0,
) {
    val atHome get() = home.contains(if (national) "Türkiye" else "Beşiktaş")
}

/**
 * Beşiktaş'ın ve A Milli Takım'ın maçları, resmî sitelerden.
 * bjk.com.tr: lig, Türkiye Kupası ve Avrupa. uefa.com: Avrupa maçları (bjk.com.tr okunamazsa) ve milli takım.
 */
object Matches {
    private const val TAG = "Matches"
    private const val BJK = "https://bjk.com.tr/tr/fikstur/1/1"
    private const val UEFA = "https://match.uefa.com/v5/matches?limit=20&offset=0&order=DESC&teamId="
    /** Kurası çekilmiş ama resmî fikstüre girmemiş maçlar; Takvim uygulaması da bunu okur. */
    private const val EXTRA = "https://raw.githubusercontent.com/barslanargunn1011-creator/hava-durumu/main/veri/bjk-ek-maclar.json"
    private const val UEFA_BJK = "50157"
    private const val UEFA_TURKIYE = "135"
    /** Başladıktan sonra kartın kalma süresi. */
    const val LIVE_MS = 135 * 60_000L

    private val ZONE: ZoneId = ZoneId.of("Europe/Istanbul")
    private val TR = Locale("tr", "TR")
    private val DATE = Regex("""(\d{1,2})\.(\d{1,2})\.(\d{4})(?:\s+(\d{1,2})[.:](\d{2}))?""")
    private val ROW = Regex("<tr\\b", RegexOption.IGNORE_CASE)
    private val CELL = Regex("<t[dh]\\b", RegexOption.IGNORE_CASE)
    private val CUP = Regex("""href=["'][^"']*/fikstur/1/1/(\d+)/(\d+)/?["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    /** Hiçbir resmî kaynak okunamazsa null. Tek tek okunamayanların yerine [old] listesindekiler kalır. */
    suspend fun load(old: List<Match>): List<Match>? = withContext(Dispatchers.IO) {
        fun <T> attempt(what: String, block: () -> T): T? = runCatching(block).onFailure { Log.w(TAG, "$what okunamadı", it) }.getOrNull()
        val club = attempt("bjk.com.tr") { bjk() }
        val europe = attempt("uefa.com") { uefa(UEFA_BJK, false) }
        val nation = attempt("uefa.com milli") { uefa(UEFA_TURKIYE, true) }
        if (club == null && europe == null && nation == null) return@withContext null
        val known = club ?: old.filter { !it.national && it.rangeEnd == 0L }
        // Aynı maç iki kaynakta da varsa bjk.com.tr'deki kalır.
        val extra = europe.orEmpty().filter { e -> known.none { abs(it.time - e.time) < 36 * 3_600_000L } }
        val official = known + extra
        // Aynı rakiple yakın günde resmî maç açıklandıysa elle eklenen düşer.
        val drawn = (attempt("ek maçlar") { extras() } ?: old.filter { it.rangeEnd > 0 })
            .filter { e -> official.none { abs(it.time - e.time) < 5 * 86_400_000L && rival(it) == rival(e) } }
        (official + drawn + (nation ?: old.filter { it.national })).sortedBy { it.time }
    }

    /** Rakibin ilk sözcüğünün başı: "Kasımpaşa" ve "Kasımpaşa A.Ş." aynı sayılsın. */
    private fun rival(m: Match) = shortName(if (m.home.contains("Beşiktaş", true)) m.away else m.home).lowercase(TR).take(5)

    private fun extras(): List<Match> {
        val a = JSONObject(get(EXTRA)).getJSONArray("maclar")
        return (0 until a.length()).mapNotNull { i ->
            runCatching {
                val o = a.getJSONObject(i)
                val first = LocalDate.parse(o.getString("ilkGun"))
                val last = LocalDate.parse(o.optString("sonGun", o.getString("ilkGun")))
                Match(
                    first.atTime(12, 0).atZone(ZONE).toInstant().toEpochMilli(), o.getString("ev"), o.getString("deplasman"),
                    o.optString("turnuva"), timeKnown = false, rangeEnd = last.plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli() - 1,
                )
            }.getOrNull()
        }.filter { it.rangeEnd > System.currentTimeMillis() }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) BuGok/1.0")
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun plain(html: String) = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
        .replace('\uFFFC', ' ').replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()

    /** Fikstür sayfasındaki her turnuva ayrı sayfada, bütün haftalarıyla. */
    private fun bjk(): List<Match> {
        val cups = CUP.findAll(get(BJK)).map { Triple(it.groupValues[1], it.groupValues[2], plain(it.groupValues[3])) }
            .distinctBy { it.first }.toList()
        if (cups.isEmpty()) throw IOException("turnuva bulunamadı")
        val pages = cups.mapNotNull { (a, b, name) -> runCatching { rows(get("$BJK/$a/$b"), name) }.getOrNull() }
        if (pages.isEmpty()) throw IOException("fikstür bulunamadı")
        return pages.flatten().filter { it.time > System.currentTimeMillis() - LIVE_MS }
    }

    /** Satır: tarih, saat ve stat | (boş) | ev sahibi | deplasman | skor. Tarih yalnızca Beşiktaş'ın satırında yazar. */
    private fun rows(html: String, competition: String): List<Match> = html.split(ROW).drop(1).mapNotNull { tr ->
        val cells = tr.substringBefore("</tr").split(CELL).drop(1).map { plain(it.substringAfter('>')) }
        val d = cells.firstOrNull()?.let { DATE.find(it) } ?: return@mapNotNull null
        val teams = cells.drop(1).filter { it.isNotBlank() }
        if (teams.size < 2 || teams.take(2).none { it.contains("Beşiktaş", true) || it.contains("BEŞİKTAŞ") }) return@mapNotNull null
        val (day, month, year, hour, minute) = d.destructured
        val known = hour.isNotEmpty() && !(hour.toInt() == 0 && minute.toInt() == 0)
        val at = runCatching {
            LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), if (known) hour.toInt() else 12, if (known) minute.toInt() else 0)
        }.getOrNull() ?: return@mapNotNull null
        Match(at.atZone(ZONE).toInstant().toEpochMilli(), teams[0], teams[1], competition, timeKnown = known)
    }

    private fun uefa(team: String, national: Boolean): List<Match> {
        val a = JSONArray(get(UEFA + team))
        return (0 until a.length()).mapNotNull { i ->
            runCatching {
                val m = a.getJSONObject(i)
                if (m.optString("status") !in listOf("UPCOMING", "LIVE")) return@mapNotNull null
                val t = Instant.parse(m.getJSONObject("kickOffTime").getString("dateTime")).toEpochMilli()
                Match(
                    t, name(m.getJSONObject("homeTeam"), national), name(m.getJSONObject("awayTeam"), national),
                    competition(m.optJSONObject("competition")?.optJSONObject("metaData")?.optString("name").orEmpty()), national,
                )
            }.getOrNull()
        }.filter { it.time > System.currentTimeMillis() - LIVE_MS }
    }

    private fun competition(en: String) = when {
        en.contains("Champions League") -> "Şampiyonlar Ligi"
        en.contains("Europa League") -> "UEFA Avrupa Ligi"
        en.contains("Conference") -> "Konferans Ligi"
        en.contains("Nations League") -> "Uluslar Ligi"
        en.contains("European Championship") || en.contains("EURO") -> "Avrupa Şampiyonası"
        en.contains("World Cup") -> "Dünya Kupası"
        en.contains("Friendl") -> "Hazırlık maçı"
        else -> en
    }

    /** UEFA'nın ülke kodları (GER gibi) → Türkçe ülke adı. */
    private val CODES = mapOf(
        "GER" to "DE", "NED" to "NL", "SUI" to "CH", "POR" to "PT", "CRO" to "HR", "GRE" to "GR", "BUL" to "BG",
        "DEN" to "DK", "SVN" to "SI", "LVA" to "LV", "MKD" to "MK", "KOS" to "XK",
    )
    private val HOME_NATIONS = mapOf("ENG" to "İngiltere", "SCO" to "İskoçya", "WAL" to "Galler", "NIR" to "Kuzey İrlanda")

    private fun name(t: JSONObject, national: Boolean): String {
        if (t.optBoolean("isPlaceHolder")) return "Belli değil"
        val en = t.optString("internationalName").ifBlank { return "Belli değil" }
        if (en.startsWith("Defeated") || en.startsWith("Winner") || en.length > 32) return "Belli değil"
        if (!national) return en
        val code = t.optString("countryCode")
        HOME_NATIONS[code]?.let { return it }
        val iso2 = CODES[code] ?: Locale.getISOCountries().firstOrNull { runCatching { Locale("", it).isO3Country }.getOrNull() == code }
        return iso2?.let { Locale("", it).getDisplayCountry(TR) }?.takeIf { it.isNotBlank() } ?: en
    }

    // --- Kayıt: TV açılınca internet beklemeden görünsün ---

    fun toJson(list: List<Match>): String = JSONArray().apply {
        list.take(12).forEach {
            put(JSONObject().put("t", it.time).put("h", it.home).put("a", it.away).put("c", it.competition).put("n", it.national).put("k", it.timeKnown).put("e", it.rangeEnd))
        }
    }.toString()

    fun fromJson(s: String): List<Match> = runCatching {
        val a = JSONArray(s)
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Match(it.getLong("t"), it.getString("h"), it.getString("a"), it.getString("c"), it.optBoolean("n"), it.optBoolean("k", true), it.optLong("e"))
        }
    }.getOrDefault(emptyList())

    /** Beşiktaş'ın sıradaki maçı; milli maç 30 günden yakınsa o da. */
    fun next(list: List<Match>, now: Long): List<Match> {
        val left = list.filter {
            val until = when {
                it.rangeEnd > 0 -> it.rangeEnd
                it.timeKnown -> it.time + LIVE_MS
                else -> it.time + 12 * 3_600_000L
            }
            until > now
        }
        return listOfNotNull(
            left.firstOrNull { !it.national },
            left.firstOrNull { it.national && it.time - now < 30L * 86_400_000L },
        ).sortedBy { it.time }
    }

    /** 2026-27 sezonunun yayın hakları bu tarihte biter; sonrası için eski kanal gösterilmez. */
    private val RIGHTS_END = LocalDate.of(2027, 7, 1).atStartOfDay(ZONE).toInstant().toEpochMilli()

    /** Maçın turnuvasına göre Türkiye'deki yayıncısı; bilinmiyorsa null. */
    fun channel(m: Match): String? {
        val c = m.competition
        return when {
            m.time >= RIGHTS_END -> null
            c.contains("Uluslar Ligi") || c.contains("Türkiye Kupası") -> "ATV · A Spor"
            c.contains("Süper Kupa") && !c.contains("UEFA") -> "ATV · A Spor"
            c.contains("UEFA") || c.contains("Şampiyonlar Ligi") || c.contains("Avrupa Ligi") || c.contains("Konferans Ligi") -> "TRT · tabii"
            c.contains("Süper Lig") -> "beIN Sports · TOD"
            else -> null
        }
    }

    /** Sponsorsuz, tursuz turnuva adı: "Ziraat Türkiye Kupası 5. Tur" → "Türkiye Kupası". */
    fun shortCompetition(c: String) =
        listOf("Süper Lig", "Türkiye Kupası", "Süper Kupa", "Şampiyonlar Ligi", "Avrupa Ligi", "Konferans Ligi").firstOrNull { it in c } ?: c

    /** UEFA ve FIFA adları Türkçe harfsiz veriyor ("Kasimpasa"); kulüp adları doğru yazılışına çevrilir. */
    private val TURKISH = ("Beşiktaş Kasımpaşa Başakşehir İstanbul İstanbulspor Göztepe Fenerbahçe Gençlerbirliği Karagümrük Eyüpspor Çorum Çorumspor " +
        "Çaykur Ümraniyespor Bandırmaspor Eskişehirspor Keçiörengücü Keçiören Iğdır Iğdırspor Sarıyer Muşspor Diyarbakır Diyarbakırspor " +
        "Şanlıurfaspor Şanlıurfa Kırklarelispor Kahramanmaraşspor Balıkesirspor Altınordu Ankaragücü Yeşilyurt Yeşilyurtspor Karşıyaka " +
        "Gümüşhanespor İskenderunspor İnegölspor Elazığspor Elazığ Beyoğlu Ağrı Çankaya Kırıkkalespor Kırşehir Kırşehirspor Uşakspor " +
        "Muğlaspor Aydınspor Kütahyaspor Tekirdağspor Çanakkalespor Çankırı Niğde Nevşehir Karabükspor Bartınspor Adıyaman Büyükşehir " +
        "Belediyespor Kulübü").split(" ").associateBy { plainKey(it) }

    private fun plainKey(s: String) = java.text.Normalizer.normalize(s.lowercase(TR).replace('ı', 'i'), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "")

    private fun turkish(name: String) = name.split(" ").joinToString(" ") { TURKISH[plainKey(it)] ?: it }

    /** Sponsorsuz takım adı: "Çaykur Rizespor" → "Rizespor". Takvim uygulamasındaki kuralla aynı. */
    fun shortName(full: String): String {
        val n = full.replace(Regex("\\s+(A\\.Ş\\.|AŞ|A\\.S\\.)$", RegexOption.IGNORE_CASE), "").trim().let { turkish(it) }
        if (n.contains("Başakşehir")) return "Başakşehir"
        if (n.startsWith("Amed ")) return "Amedspor"
        if (n.startsWith("Gaziantep F")) return "Gaziantep FK"
        if (n.contains("Çorum")) return "Çorum FK"
        listOf("Kasımpaşa", "Göztepe", "Gençlerbirliği", "Karagümrük", "Fenerbahçe", "Galatasaray", "Keçiörengücü", "Ankaragücü").firstOrNull { n.contains(it) }?.let { return it }
        val words = n.split(" ")
        // "...spor" ile biten sözcüğün önündekiler sponsor ya da şehirdir; "Yeni" adın parçası
        val i = words.indexOfFirst { it.length > 5 && it.endsWith("spor") }
        if (i > 0) return if (words[i - 1] == "Yeni") "Yeni ${words[i]}" else words[i]
        return n
    }

    fun whenText(m: Match, now: Long, short: Boolean = false): String {
        if (m.timeKnown && now >= m.time) return "Şimdi oynanıyor"
        val at = Instant.ofEpochMilli(m.time).atZone(ZONE)
        val end = Instant.ofEpochMilli(m.rangeEnd).atZone(ZONE)
        if (m.rangeEnd > 0 && end.toLocalDate() != at.toLocalDate()) {
            val f = DateTimeFormatter.ofPattern(if (short) "d MMM" else "d MMMM", TR)
            val days = if (at.month == end.month) "${at.dayOfMonth}–${end.format(f)}" else "${at.format(f)} – ${end.format(f)}"
            return if (short) days else "$days, günü belli değil"
        }
        val today: LocalDate = Instant.ofEpochMilli(now).atZone(ZONE).toLocalDate()
        val day = when (at.toLocalDate()) {
            today -> "Bugün"
            today.plusDays(1) -> "Yarın"
            else -> at.format(DateTimeFormatter.ofPattern(if (short) "d MMM EEE" else "d MMMM EEEE", TR))
        }
        return day + if (m.timeKnown) at.format(DateTimeFormatter.ofPattern(" HH:mm", TR)) else ""
    }
}

/**
 * Üst çubukta saat ile hava arasındaki boşlukta en yakın maç. Üstüne gelince altında turnuva ve yayınlayan
 * kanal yazar. Yalnızca bilgi verir: her turnuva ayrı kanalda olduğu için OK bir uygulama açmaz.
 */
@Composable
fun MatchPill(s: LauncherState, height: Dp, modifier: Modifier = Modifier) {
    val now = s.now
    val list = Matches.next(s.matches, now)
    val m = list.firstOrNull()
    if (!s.matchesOn || m == null) return
    TvBox(
        modifier.height(height), shape = RoundedCornerShape(24.dp), focusScale = 1.03f,
        onClick = {},
    ) { focused ->
        // Logo ve yazı tek parça olarak kutunun ortasında durur.
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), Arrangement.Center, Alignment.CenterVertically) {
            if (!m.national) {
                Image(painterResource(R.drawable.bjk), "Beşiktaş", Modifier.height(42.dp))
                Spacer(Modifier.width(9.dp))
            }
            Column(Modifier.weight(1f, fill = false)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(placeIcon(m)), if (m.atHome) "İç saha" else "Deplasman", Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    FitText(Matches.shortName(if (m.atHome) m.away else m.home), 15f, FontWeight.Bold, Color.White)
                }
                FitText("${Matches.whenText(m, now, short = true)} · ${Matches.shortCompetition(m.competition)}", 11.5f, FontWeight.Medium, Color(0xE0FFFFFF))
            }
        }
        if (focused) {
            val y = with(LocalDensity.current) { (height + 8.dp).roundToPx() }
            Popup(offset = IntOffset(0, y), properties = PopupProperties(focusable = false)) {
                TvTheme {
                    Column(
                        Modifier.glass(RoundedCornerShape(20.dp)).background(Color(0xCC302A44)).padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        list.forEach {
                            Column {
                                Text("${Matches.shortName(it.home)} – ${Matches.shortName(it.away)}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text("${Matches.whenText(it, now)} · ${it.competition}", fontSize = 12.sp, color = Dim)
                                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Image(painterResource(placeIcon(it)), null, Modifier.size(14.dp))
                                    Text(if (it.atHome) "İç saha" else "Deplasman", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp))
                                }
                                Matches.channel(it)?.let { tv ->
                                    Text("📺 $tv", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 3.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Ev: iç saha, uçak: deplasman (Takvim uygulamasıyla aynı simgeler). */
private fun placeIcon(m: Match) = if (m.atHome) R.drawable.ic_ev else R.drawable.ic_deplasman

/** Hep tam okunan tek satır: sığmazsa üç nokta koymak yerine yazı biraz küçülür. */
@Composable
private fun FitText(text: String, max: Float, weight: FontWeight, color: Color) {
    var fit by remember(text) { mutableStateOf(max) }
    Text(
        text, fontSize = fit.sp, lineHeight = (max + 3).sp, fontWeight = weight, color = color, maxLines = 1, softWrap = false,
        overflow = TextOverflow.Ellipsis, onTextLayout = { if (it.hasVisualOverflow && fit > 8f) fit -= 0.5f },
    )
}
