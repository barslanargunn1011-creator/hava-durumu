package com.barslan.maclar

import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

private const val API = "https://site.api.espn.com/apis/site/v2/sports/soccer"
private const val API2 = "https://site.api.espn.com/apis/v2/sports/soccer"
private const val WEB = "https://site.web.api.espn.com/apis/common/v3/sports/soccer"

/** "bb:nba" gibi basketbol kimlikleri için ESPN basketbol adresi, diğerleri futbol. */
fun base(slug: String) = if (slug.startsWith("bb:")) "https://site.api.espn.com/apis/site/v2/sports/basketball/${slug.removePrefix("bb:")}" else "$API/$slug"

// =====================================================================
// Türkiye yayıncıları (2026-27 sezonu yayın hakları; maç bazında kanal
// numarası veri kaynaklarında olmadığı için yarışmanın hak sahibi gösterilir)
// =====================================================================

private val TR_TV = mapOf(
    "tur.1" to "beIN Sports · TOD", "tur.2" to "beIN Sports · TRT Spor · tabii", "tur.cup" to "ATV · A Spor", "tur.super_cup" to "ATV · A Spor",
    "uefa.champions" to "TRT 1 · TRT Spor · tabii", "uefa.europa" to "TRT · tabii Spor", "uefa.europa.conf" to "TRT · tabii Spor",
    "uefa.super_cup" to "TRT · tabii", "uefa.champions_qual" to "TRT · tabii", "uefa.europa_qual" to "TRT · tabii", "uefa.europa.conf_qual" to "TRT · tabii",
    "eng.1" to "beIN Sports · TOD", "eng.fa" to "TRT Spor · tabii", "fra.1" to "beIN Sports · TOD",
    "esp.1" to "S Sport · S Sport Plus", "ita.1" to "S Sport · S Sport Plus", "ger.1" to "S Sport · S Sport Plus",
    "por.1" to "S Sport / beIN Sports", "ned.1" to "S Sport · HT Spor", "sco.1" to "S Sport Plus", "ksa.1" to "S Sport · HT Spor",
    "esp.copa_del_rey" to "HT Spor", "esp.super_cup" to "HT Spor", "bra.1" to "D-Smart", "arg.1" to "D-Smart", "afc.champions" to "D-Smart",
    "uefa.nations" to "ATV · A Spor", "fifa.world" to "TRT 1 · tabii", "fifa.worldq.uefa" to "TRT 1 · tabii", "uefa.euro" to "TRT 1 · tabii",
    "uefa.euroq" to "TRT 1 · tabii", "usa.1" to "Apple TV",
    "bb:nba" to "S Sport · S Sport 2 · TV+", "el:E" to "S Sport Plus · S Sport · TV+", "bb:wnba" to "", "bb:mens-college-basketball" to "", "bb:womens-college-basketball" to ""
)

/** Maçın Türkiye'deki yayıncısı. Türkiye milli takım hazırlık maçları da TRT'de. */
fun trTv(slug: String, home: String = "", away: String = ""): String =
    TR_TV[slug] ?: if (slug == "fifa.friendly" && (home.contains("Türk") || home.contains("Turk") || away.contains("Türk") || away.contains("Turk"))) "TRT 1 · tabii" else ""

// =====================================================================
// Günün maçları (dünyanın her yerinden)
// =====================================================================

/** Maç listesinde taranan yarışmalar; Türkiye önce, sonra Avrupa ve dünya. */
val DAY_LEAGUES = listOf(
    // Türkiye
    "tur.1", "tur.2",
    // Avrupa kupaları
    "uefa.champions", "uefa.europa", "uefa.europa.conf", "uefa.super_cup", "uefa.champions_qual", "uefa.europa_qual", "uefa.europa.conf_qual",
    // Milli takımlar
    "fifa.world", "uefa.euro", "uefa.nations", "fifa.worldq.uefa", "uefa.euroq", "fifa.friendly", "fifa.worldq.conmebol", "fifa.worldq.concacaf",
    "fifa.worldq.afc", "fifa.worldq.caf", "fifa.worldq.ofc", "conmebol.america", "caf.nations", "caf.nations_qual", "afc.asian.cup", "afc.cupq",
    "concacaf.gold", "concacaf.nations.league", "uefa.euro_u21", "uefa.euro_u21_qual", "fifa.world.u20", "fifa.world.u17", "fifa.olympics",
    // Büyük ligler ve ulusal kupalar
    "eng.1", "esp.1", "ita.1", "ger.1", "fra.1", "por.1", "ned.1", "bel.1", "sco.1", "ksa.1",
    "eng.fa", "eng.league_cup", "eng.charity", "eng.trophy", "esp.copa_del_rey", "esp.super_cup", "ita.coppa_italia", "ita.super_cup",
    "ger.dfb_pokal", "ger.super_cup", "fra.coupe_de_france", "fra.super_cup", "por.taca.portugal", "ned.cup", "sco.tennents", "sco.cis", "sco.challenge",
    // Diğer Avrupa ligleri
    "eng.2", "eng.3", "eng.4", "eng.5", "esp.2", "ita.2", "ger.2", "fra.2", "ned.2", "sco.2",
    "aut.1", "sui.1", "gre.1", "den.1", "nor.1", "swe.1", "rus.1", "ukr.1", "cyp.1",
    // Amerika
    "usa.1", "usa.open", "usa.usl.1", "usa.usl.l1", "usa.usl.l1.cup", "concacaf.leagues.cup", "concacaf.champions", "concacaf.central.american.cup",
    "mex.1", "mex.2", "crc.1", "hon.1", "gua.1", "slv.1",
    "bra.1", "bra.2", "bra.copa_do_brazil", "bra.camp.paulista", "bra.camp.carioca", "bra.camp.mineiro", "bra.camp.gaucho",
    "arg.1", "arg.2", "arg.3", "arg.copa", "col.1", "col.copa", "chi.1", "chi.copa_chi", "uru.1", "par.1", "per.1", "bol.1", "ecu.1", "ven.1",
    "conmebol.libertadores", "conmebol.sudamericana",
    // Asya, Afrika, Okyanusya
    "uae.1", "qat.1", "jpn.1", "kor.1", "chn.1", "ind.1", "aus.1", "afc.champions", "rsa.1", "caf.champions", "caf.confed",
    // Dünya kulüp turnuvaları ve hazırlık
    "fifa.cwc", "fifa.intercontinental_cup", "club.friendly",
    // Kadınlar
    "uefa.wchampions", "fifa.wwc", "uefa.weuro", "eng.w.1", "esp.w.1", "fra.w.1", "usa.nwsl"
)

/** Ulusal ve uluslararası kupalar (filtre için). */
val CUP_SLUGS = DAY_LEAGUES.filter { s -> listOf("cup", "copa", "pokal", "coppa", "coupe", "taca", "fa", "charity", "trophy", "super_cup", "tennents", "cis", "challenge", "open", "camp.")
    .any { s.substringAfter('.').contains(it) } }.toSet()

/** Türkçe yarışma adları. */
val CUP_NAMES = mapOf(
    "eng.charity" to "İngiltere Community Shield", "eng.trophy" to "İngiltere EFL Trophy", "eng.league_cup" to "İngiltere Lig Kupası (Carabao)",
    "eng.fa" to "İngiltere FA Cup", "esp.copa_del_rey" to "İspanya Kral Kupası", "esp.super_cup" to "İspanya Süper Kupa", "ita.coppa_italia" to "İtalya Kupası",
    "ita.super_cup" to "İtalya Süper Kupa", "ger.dfb_pokal" to "Almanya Kupası (DFB Pokal)", "ger.super_cup" to "Almanya Süper Kupa",
    "fra.coupe_de_france" to "Fransa Kupası", "fra.super_cup" to "Fransa Süper Kupa", "por.taca.portugal" to "Portekiz Kupası", "ned.cup" to "Hollanda Kupası (KNVB Beker)",
    "sco.tennents" to "İskoçya Kupası", "sco.cis" to "İskoçya Lig Kupası", "sco.challenge" to "İskoçya Challenge Kupası", "usa.open" to "ABD Açık Kupası",
    "usa.usl.l1.cup" to "USL Kupası", "concacaf.leagues.cup" to "Leagues Cup", "concacaf.central.american.cup" to "Orta Amerika Kupası",
    "bra.copa_do_brazil" to "Brezilya Kupası", "bra.camp.paulista" to "Brezilya · Paulista", "bra.camp.carioca" to "Brezilya · Carioca",
    "bra.camp.mineiro" to "Brezilya · Mineiro", "bra.camp.gaucho" to "Brezilya · Gaúcho", "arg.copa" to "Arjantin Kupası", "col.copa" to "Kolombiya Kupası",
    "chi.copa_chi" to "Şili Kupası", "caf.confed" to "CAF Konfederasyon Kupası", "fifa.intercontinental_cup" to "FIFA Kıtalararası Kupa",
    "eng.3" to "İngiltere · League One", "eng.4" to "İngiltere · League Two", "eng.5" to "İngiltere · National League", "ned.2" to "Hollanda · 2. Lig",
    "sco.2" to "İskoçya · Championship", "mex.2" to "Meksika · 2. Lig", "usa.usl.1" to "ABD · USL Championship", "usa.usl.l1" to "ABD · USL League One",
    "crc.1" to "Kosta Rika · 1. Lig", "hon.1" to "Honduras · 1. Lig", "gua.1" to "Guatemala · 1. Lig", "slv.1" to "El Salvador · 1. Lig",
    "bra.2" to "Brezilya · Série B", "arg.2" to "Arjantin · 2. Lig", "arg.3" to "Arjantin · 3. Lig", "par.1" to "Paraguay · 1. Lig", "per.1" to "Peru · Liga 1",
    "bol.1" to "Bolivya · 1. Lig", "ecu.1" to "Ekvador · LigaPro", "ven.1" to "Venezuela · 1. Lig", "ind.1" to "Hindistan · Süper Lig",
    "fifa.worldq.conmebol" to "DK Güney Amerika Elemeleri", "fifa.worldq.concacaf" to "DK Kuzey-Orta Amerika Elemeleri", "fifa.worldq.afc" to "DK Asya Elemeleri",
    "fifa.worldq.caf" to "DK Afrika Elemeleri", "fifa.worldq.ofc" to "DK Okyanusya Elemeleri", "conmebol.america" to "Copa América", "caf.nations" to "Afrika Uluslar Kupası",
    "caf.nations_qual" to "Afrika Uluslar Kupası Elemeleri", "afc.asian.cup" to "Asya Kupası", "afc.cupq" to "Asya Kupası Elemeleri", "concacaf.gold" to "Gold Cup",
    "concacaf.nations.league" to "CONCACAF Uluslar Ligi", "uefa.euro_u21" to "U21 Avrupa Şampiyonası", "uefa.euro_u21_qual" to "U21 Avrupa Şampiyonası Elemeleri",
    "fifa.world.u20" to "U20 Dünya Kupası", "fifa.world.u17" to "U17 Dünya Kupası", "fifa.olympics" to "Olimpiyat Futbol Turnuvası", "fifa.cwc" to "Kulüpler Dünya Kupası",
    "uefa.wchampions" to "Kadınlar Şampiyonlar Ligi", "fifa.wwc" to "Kadınlar Dünya Kupası", "uefa.weuro" to "Kadınlar Avrupa Şampiyonası",
    "eng.w.1" to "İngiltere Kadınlar Süper Ligi", "esp.w.1" to "İspanya Kadınlar Ligi", "fra.w.1" to "Fransa Kadınlar Ligi", "usa.nwsl" to "ABD Kadınlar Ligi (NWSL)"
)

data class Side(val id: String, val name: String, val short: String, val logo: String, val score: String, val winner: Boolean)
data class Game(
    val id: String, val slug: String, val league: String, val leagueLogo: String, val time: Long,
    val state: String, val clock: String, val home: Side, val away: Side, val intlTv: String
) {
    val tv get() = trTv(slug, home.name, away.name)
}

internal fun time(s: String): Long = runCatching { Instant.parse(s).toEpochMilli() }
    .recoverCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
    .recoverCatching { Instant.parse(s.replace("Z", ":00Z")).toEpochMilli() }
    .getOrDefault(0L)

internal fun teamLogo(t: JSONObject?): String =
    t?.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.isNotBlank() }
        ?: t?.optString("logo")?.takeIf { it.isNotBlank() }
        ?: t?.optString("id")?.takeIf { it.isNotBlank() }?.let { "https://a.espncdn.com/i/teamlogos/soccer/500/$it.png" } ?: ""

private fun score(c: JSONObject): String = when (val v = c.opt("score")) {
    is JSONObject -> v.optString("displayValue", v.optString("value"))
    null -> ""
    else -> v.toString()
}.let { if (it.contains('.')) it.substringBefore('.') else it }

private fun side(c: JSONObject?, pre: Boolean): Side {
    val t = c?.optJSONObject("team")
    return Side(t?.optString("id").orEmpty(), t?.optString("displayName").orEmpty(),
        t?.optString("shortDisplayName")?.takeIf { it.isNotBlank() } ?: t?.optString("displayName").orEmpty(),
        teamLogo(t), if (pre || c == null) "" else score(c), c?.optBoolean("winner") == true)
}

private fun clockOf(status: JSONObject?, state: String): String {
    val type = status?.optJSONObject("type")
    val detail = type?.optString("shortDetail").orEmpty()
    return when (state) {
        "in" -> when {
            detail.contains("HT", true) || detail.contains("Half", true) -> "İY"
            else -> status?.optString("displayClock")?.takeIf { it.isNotBlank() && it != "0'" } ?: "Canlı"
        }
        "post" -> when {
            detail.contains("Pen", true) -> "Pen."
            detail.contains("AET", true) -> "UZ"
            detail.contains("Postp", true) -> "Ert."
            detail.contains("Canc", true) -> "İptal"
            else -> "MS"
        }
        else -> if (detail.contains("Postp", true)) "Ert." else ""
    }
}

internal fun parseGame(ev: JSONObject, slug: String, leagueName: String, leagueLogo: String): Game? {
    val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return null
    val cs = comp.optJSONArray("competitors") ?: return null
    val all = (0 until cs.length()).mapNotNull { cs.optJSONObject(it) }
    val status = comp.optJSONObject("status") ?: ev.optJSONObject("status")
    val state = status?.optJSONObject("type")?.optString("state", "pre") ?: "pre"
    val home = all.firstOrNull { it.optString("homeAway") == "home" } ?: all.getOrNull(0)
    val away = all.firstOrNull { it !== home }
    val tv = mutableListOf<String>()
    comp.optJSONArray("broadcasts")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.optJSONArray("names")?.let { n -> for (j in 0 until n.length()) tv.add(n.optString(j)) } }
    comp.optJSONArray("geoBroadcasts")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.optJSONObject("media")?.optString("shortName")?.let { tv.add(it) } }
    return Game(ev.optString("id"), slug, leagueName, leagueLogo, time(ev.optString("date")), state, clockOf(status, state),
        side(home, state == "pre"), side(away, state == "pre"), tv.filter { it.isNotBlank() }.distinct().joinToString(", "))
}

private val dayCache = HashMap<String, Pair<Long, List<Game>>>()

/** Seçilen günün bütün maçları; canlı maç varsa kısa aralıkla tazelenir. */
suspend fun gamesOn(date: LocalDate, force: Boolean = false): List<Game> = coroutineScope {
    val key = date.toString()
    dayCache[key]?.let { (at, list) -> if (!force && System.currentTimeMillis() - at < 60_000) return@coroutineScope list }
    val d = date.format(DateTimeFormatter.BASIC_ISO_DATE)
    val gate = kotlinx.coroutines.sync.Semaphore(20) // aynı anda en fazla 20 istek
    val jobs = DAY_LEAGUES.map { slug ->
        async(Dispatchers.IO) {
            gate.acquire()
            try { withTimeoutOrNull(12_000) {
                runCatching {
                    val json = get("$API/$slug/scoreboard?dates=$d")
                    val lg = json.optJSONArray("leagues")?.optJSONObject(0)
                    val name = leagueName(slug, lg?.optString("name").orEmpty())
                    val logo = lg?.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.isNotBlank() }
                        ?: lg?.optString("id")?.takeIf { it.isNotBlank() }?.let { "https://a.espncdn.com/i/leaguelogos/soccer/500/$it.png" } ?: ""
                    val ev = json.optJSONArray("events") ?: JSONArray()
                    (0 until ev.length()).mapNotNull { ev.optJSONObject(it)?.let { e -> parseGame(e, slug, name, logo) } }
                }.getOrNull()
            }.orEmpty() } finally { gate.release() }
        }
    }
    val zone = java.time.ZoneId.systemDefault()
    val cup = async { cupGamesOn(date) }
    val list = (jobs.awaitAll().flatten() + cup.await()).distinctBy { it.id }
        .filter { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() == date || it.state == "in" && date == LocalDate.now() }
    if (list.isNotEmpty()) dayCache[key] = System.currentTimeMillis() to list
    list
}

// =====================================================================
// Maç merkezi: skor, olaylar, istatistik, ilk 11 ve yedekler
// =====================================================================

data class LinePlayer(val id: String, val name: String, val jersey: String, val pos: String, val starter: Boolean,
                      val place: Int, val subIn: Boolean, val subOut: Boolean, val goals: Int, val yellow: Boolean, val red: Boolean,
                      val assists: Int = 0, val stats: List<Pair<String, String>> = emptyList())
data class Lineup(val teamId: String, val formation: String, val players: List<LinePlayer>)
data class Moment(val minute: String, val kind: String, val text: String, val home: Boolean)
data class GameCenter(
    val game: Game?, val moments: List<Moment>, val stats: List<Stat>, val home: Lineup?, val away: Lineup?,
    val venue: String, val referee: String, val attendance: String, val tvAll: String, val h2h: List<String>,
    val officials: List<Pair<String, String>> = emptyList(), val homeForm: List<String> = emptyList(), val awayForm: List<String> = emptyList(),
    val round: String = "", val homeOut: List<Injury> = emptyList(), val awayOut: List<Injury> = emptyList()
)
data class Injury(val id: String, val name: String, val pos: String, val status: String)

private val STAT_TR = linkedMapOf(
    "possessionPct" to "Topla oynama %", "totalShots" to "Toplam şut", "shotsOnTarget" to "İsabetli şut", "wonCorners" to "Korner",
    "foulsCommitted" to "Faul", "offsides" to "Ofsayt", "yellowCards" to "Sarı kart", "redCards" to "Kırmızı kart", "saves" to "Kurtarış",
    "totalPasses" to "Pas", "accuratePasses" to "İsabetli pas", "passPct" to "Pas isabeti", "totalCrosses" to "Orta", "accurateCrosses" to "İsabetli orta",
    "totalLongBalls" to "Uzun top", "totalTackles" to "Top kapma", "effectiveTackles" to "Başarılı top kapma", "interceptions" to "Araya girme",
    "totalClearance" to "Uzaklaştırma", "blockedShots" to "Engellenen şut"
)

suspend fun gameCenter(slug: String, id: String): GameCenter {
    val j = get("$API/$slug/summary?event=$id")
    val comp = j.optJSONObject("header")?.optJSONArray("competitions")?.optJSONObject(0)
    val lg = j.optJSONObject("header")?.optJSONObject("league")
    val game = comp?.let {
        val ev = JSONObject().put("id", id).put("date", it.optString("date")).put("competitions", JSONArray().put(it))
        parseGame(ev, slug, leagueName(slug, lg?.optString("name").orEmpty()),
            lg?.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty())
    }
    val homeId = game?.home?.id.orEmpty()

    val moments = mutableListOf<Moment>()
    val ke = j.optJSONArray("keyEvents") ?: JSONArray()
    for (i in 0 until ke.length()) {
        val e = ke.optJSONObject(i) ?: continue
        val type = e.optJSONObject("type")?.optString("type").orEmpty() + " " + e.optJSONObject("type")?.optString("text").orEmpty()
        val kind = when {
            type.contains("own", true) && type.contains("goal", true) -> "⚽ (k.k.)"
            type.contains("penalty", true) && type.contains("goal", true) -> "⚽ (pen.)"
            type.contains("goal", true) -> "⚽"
            type.contains("yellow", true) && type.contains("red", true) -> "🟨🟥"
            type.contains("yellow", true) -> "🟨"
            type.contains("red", true) -> "🟥"
            type.contains("substitution", true) -> "🔁"
            type.contains("var", true) -> "📺 VAR"
            else -> null
        } ?: continue
        val people = e.optJSONArray("participants")
        val names = (0 until (people?.length() ?: 0)).mapNotNull { people?.optJSONObject(it)?.optJSONObject("athlete")?.optString("displayName") }
        val text = when {
            kind == "🔁" && names.size >= 2 -> "${names[0]} ↔ ${names[1]}"
            names.isNotEmpty() -> names.joinToString(", ")
            else -> e.optString("text")
        }
        moments.add(Moment(e.optJSONObject("clock")?.optString("displayValue").orEmpty(), kind, text, e.optJSONObject("team")?.optString("id") == homeId))
    }

    val teams = j.optJSONObject("boxscore")?.optJSONArray("teams") ?: JSONArray()
    fun statsOf(teamId: String) = (0 until teams.length()).mapNotNull { teams.optJSONObject(it) }
        .firstOrNull { it.optJSONObject("team")?.optString("id") == teamId }?.optJSONArray("statistics")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.optString("name") to it.optString("displayValue") } }.orEmpty()
    val hs = statsOf(homeId); val aw = statsOf(game?.away?.id.orEmpty())
    val stats = STAT_TR.mapNotNull { (k, label) -> if (hs[k] != null || aw[k] != null) Stat(label, hs[k] ?: "-", aw[k] ?: "-") else null }

    var home: Lineup? = null; var away: Lineup? = null
    j.optJSONArray("rosters")?.let { r ->
        for (i in 0 until r.length()) {
            val t = r.optJSONObject(i) ?: continue
            val list = t.optJSONArray("roster") ?: continue
            val players = (0 until list.length()).mapNotNull { list.optJSONObject(it) }.map { p ->
                val raw = p.optJSONArray("stats")?.let { s -> (0 until s.length()).mapNotNull { s.optJSONObject(it) } }.orEmpty()
                val stats = raw.associate { it.optString("name") to it.optString("displayValue") }
                val shown = raw.mapNotNull { st -> (PSTAT_TR[st.optString("name")] ?: st.optString("displayName").takeIf { it.isNotBlank() })?.let { it to st.optString("displayValue") } }
                    .filter { it.second.isNotBlank() }.distinctBy { it.first }
                LinePlayer(p.optJSONObject("athlete")?.optString("id").orEmpty(), p.optJSONObject("athlete")?.optString("displayName").orEmpty(),
                    p.optString("jersey"), p.optJSONObject("position")?.optString("abbreviation").orEmpty(), p.optBoolean("starter"),
                    p.optString("formationPlace").toIntOrNull() ?: 0, p.optBoolean("subbedIn"), p.optBoolean("subbedOut"),
                    stats["totalGoals"]?.toIntOrNull() ?: 0, (stats["yellowCards"]?.toIntOrNull() ?: 0) > 0, (stats["redCards"]?.toIntOrNull() ?: 0) > 0,
                    stats["goalAssists"]?.toIntOrNull() ?: 0, shown)
            }
            val l = Lineup(t.optJSONObject("team")?.optString("id").orEmpty(), t.optString("formation"), players)
            if (t.optString("homeAway") == "home" || l.teamId == homeId) home = l else away = l
        }
    }

    val info = j.optJSONObject("gameInfo")
    val venue = info?.optJSONObject("venue")?.let { v -> listOf(v.optString("fullName"), v.optJSONObject("address")?.optString("city").orEmpty()).filter { it.isNotBlank() }.joinToString(", ") }.orEmpty()
    val referee = info?.optJSONArray("officials")?.optJSONObject(0)?.optString("displayName").orEmpty()
    val att = info?.optInt("attendance", 0)?.takeIf { it > 0 }?.let { "%,d".format(it).replace(',', '.') }.orEmpty()
    val tvAll = j.optJSONArray("broadcasts")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("media")?.optString("shortName") }
        .filter { it.isNotBlank() }.distinct().joinToString(", ") }.orEmpty()
    val h2h = mutableListOf<String>()
    j.optJSONArray("headToHeadGames")?.optJSONObject(0)?.optJSONArray("events")?.let { a ->
        for (i in 0 until minOf(a.length(), 8)) {
            val e = a.optJSONObject(i) ?: continue
            val d = runCatching { Instant.ofEpochMilli(time(e.optString("gameDate"))).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                .format(DateTimeFormatter.ofPattern("d.MM.yyyy")) }.getOrDefault("")
            val opp = e.optJSONObject("opponent")?.optString("displayName").orEmpty()
            h2h.add(listOf(d, (if (e.optString("atVs") == "@") "Deplasman: " else "Ev: ") + opp, e.optString("score"), e.optString("gameResult")).filter { it.isNotBlank() }.joinToString("  ·  "))
        }
    }
    // Hakem ve yardımcıları
    val officials = info?.optJSONArray("officials")?.let { o -> (0 until o.length()).mapNotNull { o.optJSONObject(it) }.map { x ->
        val role = x.optJSONObject("position")?.optString("displayName").orEmpty().let { r -> when {
            r.contains("assistant", true) -> "Yardımcı hakem"; r.contains("fourth", true) -> "Dördüncü hakem"; r.contains("var", true) -> "VAR"
            else -> "Hakem" } }
        role to x.optString("displayName").ifBlank { x.optString("fullName") }
    } }.orEmpty().filter { it.second.isNotBlank() }
    // Son 5 maç formu (G/B/M)
    fun form(teamId: String) = j.optJSONObject("boxscore")?.optJSONArray("form")?.let { f ->
        (0 until f.length()).mapNotNull { f.optJSONObject(it) }.firstOrNull { it.optJSONObject("team")?.optString("id") == teamId }
            ?.optJSONArray("events")?.let { e -> (0 until e.length()).mapNotNull { e.optJSONObject(it)?.optString("gameResult") }
                .map { r -> when (r.uppercase()) { "W" -> "G"; "L" -> "M"; "D", "T" -> "B"; else -> r } } }
    }.orEmpty().take(5).reversed()
    val round = j.optJSONObject("header")?.let { h -> h.optJSONObject("season")?.optString("name").orEmpty() + (h.optInt("week", 0).takeIf { it > 0 }?.let { " · Hafta $it" } ?: "") }.orEmpty()
    // Sakat / cezalı oyuncular
    fun out(teamId: String) = j.optJSONArray("injuries")?.let { arr ->
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.firstOrNull { it.optJSONObject("team")?.optString("id") == teamId }?.optJSONArray("injuries")?.let { l ->
            (0 until l.length()).mapNotNull { l.optJSONObject(it) }.map { x ->
                val a = x.optJSONObject("athlete")
                val st = (x.optJSONObject("details")?.optString("type") ?: "").ifBlank { x.optString("status") }
                Injury(a?.optString("id").orEmpty(), a?.optString("displayName").orEmpty(), posTr(a?.optJSONObject("position")?.optString("displayName").orEmpty()),
                    when { st.contains("suspen", true) -> "Cezalı"; st.contains("question", true) || st.contains("doubt", true) -> "Şüpheli"; st.isBlank() -> "Sakat"
                        st.contains("out", true) || st.contains("injur", true) -> "Sakat"; else -> st })
            }
        }
    }.orEmpty().filter { it.name.isNotBlank() }
    return GameCenter(game, moments, stats, home, away, venue, referee, att, tvAll, h2h, officials, form(homeId), form(game?.away?.id.orEmpty()), round.trim().trim('·').trim(),
        out(homeId), out(game?.away?.id.orEmpty()))
}

// =====================================================================
// Puan durumu
// =====================================================================

data class Standing(val rank: Int, val teamId: String, val name: String, val logo: String, val played: String, val win: String,
               val draw: String, val loss: String, val diff: String, val points: String, val note: String)
data class Table(val name: String, val rows: List<Standing>)

suspend fun standings(slug: String, season: Int? = null): List<Table> {
    if (slug.startsWith("el:")) return elStandings(slug, season)
    val bb = slug.startsWith("bb:")
    val j = get((if (bb) "https://site.api.espn.com/apis/v2/sports/basketball/${slug.removePrefix("bb:")}" else "$API2/$slug") + "/standings" + (season?.let { "?season=$it" } ?: ""))
    fun parse(node: JSONObject): Table? {
        val entries = node.optJSONObject("standings")?.optJSONArray("entries") ?: return null
        val rows = (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }.map { e ->
            val t = e.optJSONObject("team")
            val s = e.optJSONArray("stats")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.optString("name") to it.optString("displayValue") } }.orEmpty()
            if (bb) Standing(s["playoffSeed"]?.toIntOrNull() ?: 0, t?.optString("id").orEmpty(), t?.optString("shortDisplayName")?.takeIf { it.isNotBlank() } ?: t?.optString("displayName").orEmpty(),
                teamLogo(t), ((s["wins"]?.toIntOrNull() ?: 0) + (s["losses"]?.toIntOrNull() ?: 0)).toString(), s["wins"].orEmpty(), s["gamesBehind"].orEmpty(),
                s["losses"].orEmpty(), s["differential"] ?: s["pointDifferential"].orEmpty(), s["winPercent"].orEmpty(), e.optJSONObject("note")?.optString("description").orEmpty())
            else Standing(s["rank"]?.toIntOrNull() ?: 0, t?.optString("id").orEmpty(), t?.optString("shortDisplayName")?.takeIf { it.isNotBlank() } ?: t?.optString("displayName").orEmpty(),
                teamLogo(t), s["gamesPlayed"].orEmpty(), s["wins"].orEmpty(), s["ties"].orEmpty(), s["losses"].orEmpty(),
                s["pointDifferential"].orEmpty(), s["points"].orEmpty(), e.optJSONObject("note")?.optString("description").orEmpty())
        }.let { l -> if (bb) l.sortedByDescending { it.points.toDoubleOrNull() ?: 0.0 } else l.sortedBy { if (it.rank == 0) 999 else it.rank } }
        return Table(node.optString("name"), rows)
    }
    val kids = j.optJSONArray("children")
    return if (kids != null && kids.length() > 0) (0 until kids.length()).mapNotNull { kids.optJSONObject(it)?.let(::parse) } else listOfNotNull(parse(j))
}

// =====================================================================
// Kadrolar (sezona göre) ve futbolcu bilgileri
// =====================================================================

data class Player(val id: String, val name: String, val jersey: String, val pos: String, val age: String, val nation: String,
                  val flag: String, val photo: String, val height: String, val weight: String, val stats: List<Pair<String, String>>)

fun headshot(id: String) = "https://a.espncdn.com/i/headshots/soccer/players/full/$id.png"

private val POS_TR = mapOf("G" to "Kaleci", "GK" to "Kaleci", "D" to "Defans", "M" to "Orta saha", "F" to "Forvet",
    "Goalkeeper" to "Kaleci", "Defender" to "Defans", "Midfielder" to "Orta saha", "Forward" to "Forvet",
    "Guard" to "Guard", "Point Guard" to "Oyun kurucu", "Shooting Guard" to "Şutör guard", "Small Forward" to "Kısa forvet",
    "Power Forward" to "Uzun forvet", "Center" to "Pivot", "PG" to "Oyun kurucu", "SG" to "Şutör guard", "SF" to "Kısa forvet", "PF" to "Uzun forvet", "C" to "Pivot")
fun posTr(p: String) = POS_TR[p] ?: p

private val PSTAT_TR = mapOf("appearances" to "Maç", "starts" to "İlk 11", "totalGoals" to "Gol", "goalAssists" to "Asist", "subIns" to "Yedekten giriş",
    "yellowCards" to "Sarı kart", "redCards" to "Kırmızı kart", "totalShots" to "Şut", "shotsOnTarget" to "İsabetli şut", "offsides" to "Ofsayt",
    "saves" to "Kurtarış", "goalsConceded" to "Yenilen gol", "shotsFaced" to "Karşılanan şut", "foulsCommitted" to "Faul", "foulsSuffered" to "Maruz kalınan faul",
    "ownGoals" to "Kendi kalesine", "penaltyKickGoals" to "Penaltı golü", "minutes" to "Dakika", "cleanSheet" to "Gol yemeden", "penaltyKicksSaved" to "Kurtarılan penaltı",
    "accuratePasses" to "İsabetli pas", "totalPasses" to "Pas", "totalTackles" to "Top kapma", "interceptions" to "Araya girme", "totalClearance" to "Uzaklaştırma",
    "totalCrosses" to "Orta", "accurateCrosses" to "İsabetli orta", "headedGoals" to "Kafa golü", "hitWoodwork" to "Direkten dönen")

/** Kariyer tablosundaki kısaltmaların Türkçesi. */
private val LABEL_TR = mapOf("APP" to "Maç", "GP" to "Maç", "STRT" to "İlk 11", "SUB" to "Yedek", "MIN" to "Dk", "G" to "Gol", "A" to "Asist",
    "SH" to "Şut", "ST" to "İsb.Şut", "FC" to "Faul", "FA" to "M.Faul", "YC" to "Sarı", "RC" to "Kırmızı", "OF" to "Ofsayt", "SV" to "Kurt.",
    "GA" to "Yenilen", "CS" to "Gol yemeden", "OG" to "K.K.", "PKG" to "Pen.Gol")

internal fun parsePlayer(a: JSONObject): Player {
    val id = a.optString("id")
    val stats = mutableListOf<Pair<String, String>>()
    a.optJSONObject("statistics")?.optJSONObject("splits")?.optJSONArray("categories")?.let { cats ->
        for (i in 0 until cats.length()) cats.optJSONObject(i)?.optJSONArray("stats")?.let { s ->
            for (k in 0 until s.length()) s.optJSONObject(k)?.let { st ->
                (PSTAT_TR[st.optString("name")] ?: st.optString("displayName").takeIf { it.isNotBlank() })?.let { stats.add(it to st.optString("displayValue")) } }
        }
    }
    val pos = a.optJSONObject("position")
    return Player(id, a.optString("displayName"), a.optString("jersey"),
        posTr(pos?.optString("displayName")?.takeIf { it.isNotBlank() } ?: pos?.optString("abbreviation").orEmpty()),
        a.optString("age").takeIf { it.isNotBlank() && it != "0" }.orEmpty(), countryTr(a.optString("citizenship")),
        a.optJSONObject("flag")?.optString("href").orEmpty(),
        a.optJSONObject("headshot")?.optString("href")?.takeIf { it.isNotBlank() } ?: headshot(id),
        a.optString("displayHeight"), a.optString("displayWeight"), stats.distinctBy { it.first })
}

/** Takım kadrosu; season verilirse o sezonun (ör. 2019 = 2019/20) kadrosu. */
suspend fun squad(slug: String, teamId: String, season: Int?): List<Player> {
    if (slug.startsWith("el:")) return elSquad(slug, teamId, season)
    val j = get("${base(slug)}/teams/$teamId/roster" + (season?.let { "?season=$it" } ?: ""))
    val arr = j.optJSONArray("athletes") ?: return emptyList()
    val out = mutableListOf<Player>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val items = o.optJSONArray("items")
        if (items != null) for (k in 0 until items.length()) items.optJSONObject(k)?.let { out.add(parsePlayer(it)) } // pozisyona göre gruplu biçim
        else out.add(parsePlayer(o))
    }
    val order = listOf("Kaleci", "Defans", "Orta saha", "Forvet", "Oyun kurucu", "Guard", "Şutör guard", "Kısa forvet", "Uzun forvet", "Pivot")
    return out.sortedWith(compareBy({ order.indexOf(it.pos).let { i -> if (i < 0) 9 else i } }, { it.jersey.toIntOrNull() ?: 99 }))
}

data class SeasonRow(val season: String, val league: String, val team: String, val teamLogo: String, val values: Map<String, String>, val kind: Int = 0)
// kind: 0 lig, 1 kupa, 2 uluslararası (kulüp), 3 milli takım

fun competitionKind(name: String): Int {
    val n = name.lowercase()
    return when {
        listOf("world cup", "nations", "euro", "friendly", "copa am", "africa cup", "asian cup", "gold cup", "qualif").any { n.contains(it) } && !n.contains("club") -> 3
        listOf("champions", "europa", "conference", "libertadores", "sudamericana", "club world", "super cup").any { n.contains(it) } -> 2
        listOf("cup", "copa", "coppa", "pokal", "coupe", "taça", "taca", "trophy", "shield", "beker", "kupa").any { n.contains(it) } -> 1
        else -> 0
    }
}
data class ClubSpell(val years: String, val club: String, val logo: String, val apps: String, val goals: String, val kind: Int) // 0 altyapı, 1 kulüp, 2 milli
data class PlayerInfo(val p: Player, val full: String, val born: String, val team: String, val teamLogo: String,
                      val columns: List<String>, val seasons: List<SeasonRow>, val totals: Map<String, String>,
                      val clubs: List<ClubSpell>, val photos: List<String>)

/** Ülke adlarının Türkçesi. */
private val COUNTRY_TR = mapOf("Turkey" to "Türkiye", "Türkiye" to "Türkiye", "Serbia" to "Sırbistan", "Croatia" to "Hırvatistan", "Bosnia and Herzegovina" to "Bosna-Hersek",
    "Montenegro" to "Karadağ", "North Macedonia" to "Kuzey Makedonya", "Albania" to "Arnavutluk", "Kosovo" to "Kosova", "Greece" to "Yunanistan", "Bulgaria" to "Bulgaristan",
    "Romania" to "Romanya", "Hungary" to "Macaristan", "Slovakia" to "Slovakya", "Slovenia" to "Slovenya", "Czech Republic" to "Çekya", "Czechia" to "Çekya", "Poland" to "Polonya",
    "Ukraine" to "Ukrayna", "Russia" to "Rusya", "Georgia" to "Gürcistan", "Azerbaijan" to "Azerbaycan", "Armenia" to "Ermenistan", "Germany" to "Almanya", "France" to "Fransa",
    "Spain" to "İspanya", "Portugal" to "Portekiz", "Italy" to "İtalya", "England" to "İngiltere", "Scotland" to "İskoçya", "Wales" to "Galler", "Northern Ireland" to "Kuzey İrlanda",
    "Ireland" to "İrlanda", "Republic of Ireland" to "İrlanda", "Netherlands" to "Hollanda", "Belgium" to "Belçika", "Switzerland" to "İsviçre", "Austria" to "Avusturya",
    "Denmark" to "Danimarka", "Sweden" to "İsveç", "Norway" to "Norveç", "Finland" to "Finlandiya", "Iceland" to "İzlanda", "Brazil" to "Brezilya", "Argentina" to "Arjantin",
    "Uruguay" to "Uruguay", "Colombia" to "Kolombiya", "Chile" to "Şili", "Peru" to "Peru", "Ecuador" to "Ekvador", "Paraguay" to "Paraguay", "Venezuela" to "Venezuela",
    "Mexico" to "Meksika", "United States" to "ABD", "USA" to "ABD", "Canada" to "Kanada", "Nigeria" to "Nijerya", "Ghana" to "Gana", "Senegal" to "Senegal", "Morocco" to "Fas",
    "Algeria" to "Cezayir", "Tunisia" to "Tunus", "Egypt" to "Mısır", "Cameroon" to "Kamerun", "Ivory Coast" to "Fildişi Sahili", "Côte d'Ivoire" to "Fildişi Sahili",
    "Mali" to "Mali", "Guinea" to "Gine", "DR Congo" to "Kongo DC", "Congo DR" to "Kongo DC", "Gabon" to "Gabon", "South Africa" to "Güney Afrika", "Japan" to "Japonya",
    "South Korea" to "Güney Kore", "Korea Republic" to "Güney Kore", "China" to "Çin", "Australia" to "Avustralya", "Iran" to "İran", "Iraq" to "Irak", "Saudi Arabia" to "Suudi Arabistan",
    "Qatar" to "Katar", "Israel" to "İsrail", "Cyprus" to "Kıbrıs", "Jamaica" to "Jamaika", "Cape Verde" to "Yeşil Burun Adaları", "Angola" to "Angola", "Lithuania" to "Litvanya",
    "Latvia" to "Letonya", "Estonia" to "Estonya", "Belarus" to "Belarus", "Moldova" to "Moldova", "Luxembourg" to "Lüksemburg", "Uzbekistan" to "Özbekistan", "Kazakhstan" to "Kazakistan")
fun countryTr(s: String) = COUNTRY_TR[s.trim()] ?: s

/** Boy ve kiloyu metrik ve Türkçe yazar: 6' 3" → 1,91 m, 192 lbs → 87 kg. */
fun heightTr(display: String, inches: Double = 0.0): String {
    val inch = if (inches > 0) inches else Regex("""(\d+)'\s*(\d+)?""").find(display)?.let { it.groupValues[1].toInt() * 12 + (it.groupValues[2].toIntOrNull() ?: 0) }?.toDouble() ?: 0.0
    if (inch > 0) return "%.2f m".format(java.util.Locale("tr"), inch * 2.54 / 100)
    return display.replace(" cm", "").toIntOrNull()?.let { "%.2f m".format(java.util.Locale("tr"), it / 100.0) } ?: display
}
fun weightTr(display: String, lbs: Double = 0.0): String {
    val l = if (lbs > 0) lbs else Regex("""(\d+)\s*lbs""").find(display)?.groupValues?.get(1)?.toDouble() ?: 0.0
    return if (l > 0) "${Math.round(l * 0.4536)} kg" else display
}

private val CAT_LABEL = mapOf("appearances" to "Maç", "starts" to "İlk 11", "subIns" to "Yedek", "minutes" to "Dk", "totalGoals" to "Gol", "goalAssists" to "Asist",
    "totalShots" to "Şut", "shotsOnTarget" to "İsb. şut", "foulsCommitted" to "Faul", "foulsSuffered" to "M. faul", "yellowCards" to "Sarı", "redCards" to "Kırmızı",
    "offsides" to "Ofsayt", "saves" to "Kurtarış", "goalsConceded" to "Yenilen", "shotsFaced" to "Karşılanan şut", "cleanSheet" to "Gol yemeden", "ownGoals" to "K.K.",
    "points" to "Sayı", "avgPoints" to "Sayı ort.", "avgRebounds" to "Ribaund ort.", "avgAssists" to "Asist ort.", "gamesPlayed" to "Maç")
private val COL_ORDER = listOf("Maç", "İlk 11", "Yedek", "Dk", "Gol", "Asist", "Şut", "İsb. şut", "Sarı", "Kırmızı", "Faul", "M. faul", "Ofsayt", "Kurtarış", "Yenilen", "Gol yemeden")

private val WLINK = Regex("""\[\[([^\]|]*)(?:\|([^\]]*))?]]""")
private fun wplain(s: String): String {
    var t = WLINK.replace(s) { (it.groupValues[2].ifBlank { it.groupValues[1] }) }
    repeat(3) { t = Regex("""\{\{[^{}]*}}""").replace(t, "") }
    return t.replace(Regex("<ref.*?(</ref>|/>)", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("<[^>]+>"), "").replace("&nbsp;", " ")
        .replace("→", "").replace("(loan)", "(kiralık)").replace(Regex("\\s+"), " ").trim()
}

/** Vikipedi'den fotoğraf ve bütün kariyer (altyapı, kulüpler, milli takım). */
private suspend fun wikiCareer(name: String, basket: Boolean): Pair<String?, List<ClubSpell>> {
    val q = java.net.URLEncoder.encode("$name " + if (basket) "basketball" else "footballer", "UTF-8")
    val j = runCatching { JSONObject(getText("https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search&gsrsearch=$q&gsrlimit=1" +
        "&prop=pageimages%7Crevisions&rvprop=content&rvslots=main&pithumbsize=400&pilicense=any")) }.getOrNull() ?: return null to emptyList()
    val page = j.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0) ?: return null to emptyList()
    // Bulunan sayfa gerçekten bu oyuncu mu? Soyadı başlıkta geçmeli
    val last = name.substringAfterLast(' ').lowercase()
    val title = java.text.Normalizer.normalize(page.optString("title"), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
    if (last.length > 2 && !title.contains(java.text.Normalizer.normalize(last, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), ""))) return null to emptyList()
    val photo = page.optJSONObject("thumbnail")?.optString("source")
    val text = page.optJSONArray("revisions")?.optJSONObject(0)?.optJSONObject("slots")?.optJSONObject("main")?.optString("content").orEmpty()
    val box = text.substringAfter("{{Infobox", "").take(12000)
    val params = HashMap<String, String>()
    Regex("""\|\s*([a-z_]+\d*)\s*=\s*([^\n]*)""").findAll(box).forEach { m -> params.putIfAbsent(m.groupValues[1], m.groupValues[2].trim()) }
    val links = HashMap<String, String>() // kulüp adı -> sayfa başlığı (logo için)
    val out = mutableListOf<ClubSpell>()
    fun collect(prefix: String, years: String, caps: String, goals: String, kind: Int) {
        for (i in 1..40) {
            val raw = params["$prefix$i"] ?: continue
            val club = wplain(raw)
            if (club.isBlank()) continue
            WLINK.find(raw)?.groupValues?.get(1)?.let { links[club] = it }
            out.add(ClubSpell(wplain(params["$years$i"].orEmpty()).replace("-", "–"), club, "", wplain(params["$caps$i"].orEmpty()), wplain(params["$goals$i"].orEmpty()).trim('(', ')'), kind))
        }
    }
    collect("youthclubs", "youthyears", "youthcaps", "youthgoals", 0)
    collect("clubs", "years", "caps", "goals", 1)
    collect("nationalteam", "nationalyears", "nationalcaps", "nationalgoals", 2)
    // Kulüp logoları: tek istekte bütün sayfaların küçük resmi
    val titles = links.values.distinct().take(45)
    val logos = HashMap<String, String>()
    if (titles.isNotEmpty()) runCatching {
        val t = java.net.URLEncoder.encode(titles.joinToString("|"), "UTF-8")
        val r = JSONObject(getText("https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1&prop=pageimages&pithumbsize=96&pilicense=any&titles=$t")).optJSONObject("query")
        val alias = HashMap<String, String>()
        listOf("normalized", "redirects").forEach { k -> r?.optJSONArray(k)?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { alias[it.optString("from")] = it.optString("to") } } }
        r?.optJSONArray("pages")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { p -> p.optJSONObject("thumbnail")?.optString("source")?.let { logos[p.optString("title")] = it } } }
        links.forEach { (club, page) -> var p = page; repeat(2) { alias[p]?.let { p = it } }; logos[p]?.let { logos["#$club"] = it } }
    }
    return photo to out.map { it.copy(logo = logos["#${it.club}"].orEmpty()) }
}

/** Futbolcu sayfası: kişisel bilgiler, sezon sezon istatistikler ve bütün kariyeri. */
suspend fun playerInfo(ref: String): PlayerInfo = coroutineScope {
    val parts = ref.split(':')
    val id = parts.last()
    val basket = parts.size == 3
    val web = if (basket) "https://site.web.api.espn.com/apis/common/v3/sports/basketball/${parts[1]}" else WEB
    val main = async { runCatching { get("$web/athletes/$id") }.getOrNull() }
    // Geçmiş sezonlar da ayrı ayrı istenir (ESPN varsayılan olarak yalnızca son sezonu verir)
    val statsList = (listOf<Int?>(null) + (currentSeason() - 1 downTo currentSeason() - 12)).map { y ->
        async { runCatching { get("$web/athletes/$id/stats" + (y?.let { "?season=$it" } ?: "")) }.getOrNull() }
    }
    val a = main.await()?.optJSONObject("athlete") ?: JSONObject().put("id", id)
    val p0 = parsePlayer(a)
    val wiki = async { runCatching { wikiCareer(a.optString("fullName").ifBlank { p0.name }, basket) }.getOrDefault(null to emptyList()) }
    val p = p0.copy(height = heightTr(a.optString("displayHeight"), a.optDouble("height", 0.0)), weight = weightTr(a.optString("displayWeight"), a.optDouble("weight", 0.0)),
        nation = countryTr(p0.nation))
    val born = a.optString("dateOfBirth").take(10).let { d -> runCatching { LocalDate.parse(d).format(DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale("tr"))) }.getOrDefault("") }
    val birthPlace = a.optJSONObject("birthPlace")?.let { listOf(it.optString("city"), countryTr(it.optString("country"))).filter { s -> s.isNotBlank() }.joinToString(", ") }.orEmpty()
    val team = a.optJSONObject("team")

    // ESPN'in kategorilerini (genel, hücum, savunma, kalecilik) sezon + takım bazında tek tabloda birleştir
    val merged = LinkedHashMap<String, Triple<String, String, MutableMap<String, String>>>()
    val teamInfo = HashMap<String, Pair<String, String>>()
    val totals = LinkedHashMap<String, String>()
    val allCats = statsList.awaitAll().filterNotNull().flatMap { s -> s.optJSONArray("categories")?.let { c -> (0 until c.length()).mapNotNull { c.optJSONObject(it) } }.orEmpty() }
    var first = true
    for (cat in allCats) {
        val names = cat.optJSONArray("names")?.let { l -> (0 until l.length()).map { l.optString(it) } }.orEmpty()
        val labels = cat.optJSONArray("labels")?.let { l -> (0 until l.length()).map { l.optString(it) } }.orEmpty()
        fun label(k: Int) = CAT_LABEL[names.getOrNull(k)] ?: LABEL_TR[labels.getOrNull(k)] ?: labels.getOrNull(k) ?: names.getOrNull(k).orEmpty()
        cat.optJSONArray("statistics")?.let { s ->
            for (i in 0 until s.length()) {
                val r = s.optJSONObject(i) ?: continue
                val seasonName = r.optJSONObject("season")?.optString("displayName").orEmpty()
                val slug = r.optString("teamSlug")
                val key = seasonName + "|" + slug
                val tid = r.optString("teamId")
                teamInfo[key] = (TR_CLUBS[slug.substringAfter('.')] ?: slug.substringAfter('.').split('-').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }) to
                    (if (tid.isNotBlank()) "https://a.espncdn.com/i/teamlogos/soccer/500/$tid.png" else "")
                val row = merged.getOrPut(key) { Triple(Regex("""\d{4}(-\d{2,4})?""").find(seasonName)?.value ?: seasonName,
                    seasonName.replace(Regex("""\d{4}(-\d{2,4})?"""), "").trim().let { lg -> NAMES_BY_EN[lg] ?: lg }, mutableMapOf()) }
                r.optJSONArray("stats")?.let { v -> for (k in 0 until v.length()) { val l = label(k); if (l.isNotBlank()) row.third.putIfAbsent(l, v.optString(k)) } }
            }
        }
        if (first) cat.optJSONArray("totals")?.let { t -> for (k in 0 until t.length()) { val l = label(k); if (l.isNotBlank()) totals.putIfAbsent(l, t.optString(k)) } }
    }
    first = false
    val allCols = merged.values.flatMap { it.third.keys }.distinct()
    val columns = COL_ORDER.filter { it in allCols } + allCols.filter { it !in COL_ORDER }
    val seasons = merged.map { (k, v) -> SeasonRow(v.first, v.second, teamInfo[k]?.first.orEmpty(), teamInfo[k]?.second.orEmpty(), v.third,
        competitionKind(k.substringBefore('|'))) }.sortedByDescending { it.season }
    val (wPhoto, clubs) = wiki.await()
    PlayerInfo(p, a.optString("fullName").ifBlank { p.name }, listOf(born, birthPlace).filter { it.isNotBlank() }.joinToString(" · "),
        team?.optString("displayName").orEmpty(), teamLogo(team), columns, seasons, totals, clubs,
        listOfNotNull(p.photo.takeIf { it.isNotBlank() }, wPhoto))
}

/** ESPN'in İngilizce lig adlarının Türkçesi. */
private val NAMES_BY_EN = mapOf("Turkish Super Lig" to "Süper Lig", "Turkish 1. Lig" to "1. Lig", "English Premier League" to "Premier Lig", "Spanish LALIGA" to "La Liga",
    "Spanish LaLiga" to "La Liga", "Italian Serie A" to "Serie A", "German Bundesliga" to "Bundesliga", "French Ligue 1" to "Ligue 1", "Portuguese Primeira Liga" to "Portekiz Ligi",
    "Dutch Eredivisie" to "Eredivisie", "UEFA Champions League" to "Şampiyonlar Ligi", "UEFA Europa League" to "Avrupa Ligi", "UEFA Conference League" to "Konferans Ligi",
    "Saudi Pro League" to "Suudi Pro Lig", "Belgian Pro League" to "Belçika Ligi", "Scottish Premiership" to "İskoçya Ligi", "Coppa Italia" to "İtalya Kupası",
    "Spanish Copa del Rey" to "Kral Kupası", "German Cup" to "Almanya Kupası", "English FA Cup" to "FA Cup", "English Carabao Cup" to "Lig Kupası",
    "FIFA World Cup" to "Dünya Kupası", "UEFA Nations League" to "Uluslar Ligi", "International Friendly" to "Hazırlık")

// =====================================================================
// Ham metin indirme (haber akışları için)
// =====================================================================

suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10000; c.readTimeout = 12000; c.instanceFollowRedirects = true
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Maclar/1.0")
    try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
}

// =====================================================================
// Krallıklar: gol, asist, kart liderleri
// =====================================================================

data class Leader(val id: String, val name: String, val team: String, val teamLogo: String, val photo: String, val value: Double, val sub: String)

private val LEADER_TR = mapOf("goals" to "Gol", "assists" to "Asist", "yellow" to "Sarı kart", "red" to "Kırmızı kart", "shots" to "Şut", "saves" to "Kurtarış",
    "appear" to "Maç")

/** Ligin istatistik liderleri. Önce ESPN'in hazır listesi, yoksa bütün takım kadrolarından hesaplanır. */
suspend fun leaders(slug: String, season: Int?): Map<String, List<Leader>> = coroutineScope {
    if (slug.startsWith("el:")) return@coroutineScope runCatching { elLeaders(slug, season) }.getOrDefault(emptyMap())
    val q = season?.let { "?season=$it" } ?: ""
    val ready = runCatching {
        val j = get("${base(slug)}/statistics$q")
        val out = LinkedHashMap<String, List<Leader>>()
        val stats = j.optJSONArray("stats") ?: j.optJSONArray("leaders") ?: JSONArray()
        for (i in 0 until stats.length()) {
            val s = stats.optJSONObject(i) ?: continue
            val key = (s.optString("name") + " " + s.optString("displayName")).lowercase()
            val title = LEADER_TR.entries.firstOrNull { key.contains(it.key) }?.value ?: s.optString("displayName")
            val arr = s.optJSONArray("leaders") ?: continue
            out[title] = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { l ->
                val a = l.optJSONObject("athlete") ?: JSONObject()
                val t = a.optJSONObject("team") ?: l.optJSONObject("team")
                Leader(a.optString("id"), a.optString("displayName"), t?.optString("displayName").orEmpty(), teamLogo(t),
                    a.optJSONObject("headshot")?.optString("href")?.takeIf { it.isNotBlank() } ?: headshot(a.optString("id")),
                    l.optDouble("value", l.optString("displayValue").toDoubleOrNull() ?: 0.0), l.optString("shortDisplayValue"))
            }.filter { it.name.isNotBlank() }
        }
        out.filterValues { it.isNotEmpty() }
    }.getOrNull()
    if (!ready.isNullOrEmpty()) return@coroutineScope ready

    // Yedek yol: ligdeki her takımın kadrosu paralel indirilip toplanır
    val teamList = runCatching { teams(slug) }.getOrDefault(emptyList())
    val all = teamList.map { t -> async { runCatching { squad(slug, t.id, season).map { it to t } }.getOrDefault(emptyList()) } }.awaitAll().flatten()
    fun top(label: String) = all.mapNotNull { (p, t) ->
        p.stats.firstOrNull { it.first == label }?.second?.replace(",", ".")?.toDoubleOrNull()?.takeIf { it > 0 }?.let { v ->
            Leader(p.id, p.name, t.name, t.logo, p.photo, v, p.stats.firstOrNull { it.first == "Maç" }?.second?.let { "$it maç" }.orEmpty())
        }
    }.sortedByDescending { it.value }.take(30)
    if (slug.startsWith("bb:")) {
        val labels = all.flatMap { it.first.stats.map { s -> s.first } }.distinct()
        fun find(vararg keys: String) = labels.firstOrNull { l -> keys.any { l.contains(it, true) } }
        return@coroutineScope linkedMapOf("Sayı" to find("Point", "Sayı"), "Ribaund" to find("Rebound"), "Asist" to find("Assist", "Asist"),
            "Top çalma" to find("Steal"), "Blok" to find("Block")).mapNotNull { (k, v) -> v?.let { k to top(it) } }.toMap().filterValues { it.isNotEmpty() }
    }
    linkedMapOf("Gol" to top("Gol"), "Asist" to top("Asist"), "Sarı kart" to top("Sarı kart"), "Kırmızı kart" to top("Kırmızı kart"),
        "Maç" to top("Maç")).filterValues { it.isNotEmpty() }
}

private val TR_CLUBS = mapOf("besiktas" to "Beşiktaş", "fenerbahce" to "Fenerbahçe", "galatasaray" to "Galatasaray", "trabzonspor" to "Trabzonspor",
    "istanbul-basaksehir" to "Başakşehir", "basaksehir" to "Başakşehir", "goztepe" to "Göztepe", "kasimpasa" to "Kasımpaşa", "genclerbirligi" to "Gençlerbirliği",
    "eyupspor" to "Eyüpspor", "fatih-karagumruk" to "Karagümrük", "karagumruk" to "Karagümrük", "samsunspor" to "Samsunspor", "rizespor" to "Ç. Rizespor",
    "caykur-rizespor" to "Ç. Rizespor", "antalyaspor" to "Antalyaspor", "alanyaspor" to "Alanyaspor", "konyaspor" to "Konyaspor", "kayserispor" to "Kayserispor",
    "gaziantep-fk" to "Gaziantep FK", "kocaelispor" to "Kocaelispor", "sivasspor" to "Sivasspor", "bodrum-fk" to "Bodrum FK", "hatayspor" to "Hatayspor",
    "adana-demirspor" to "Adana Demirspor", "ankaragucu" to "Ankaragücü", "bursaspor" to "Bursaspor", "erzurumspor" to "Erzurumspor FK", "amedspor" to "Amed SK",
    "corum-fk" to "Çorum FK", "umraniyespor" to "Ümraniyespor", "pendikspor" to "Pendikspor", "sakaryaspor" to "Sakaryaspor", "manisa-fk" to "Manisa FK")

private val faceCache = HashMap<String, String>()
private val faceGate = kotlinx.coroutines.sync.Semaphore(4)

/** Fotoğrafı olmayan oyuncu için Vikipedi'deki güncel fotoğrafın adresi (önbellekli). */
suspend fun wikiFace(name: String, basket: Boolean = false): String {
    if (name.isBlank()) return ""
    faceCache[name]?.let { return it }
    val url = faceGate.withPermit {
        runCatching {
            val q = java.net.URLEncoder.encode("$name " + if (basket) "basketball" else "footballer", "UTF-8")
            val p = JSONObject(getText("https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search&gsrsearch=$q&gsrlimit=1&prop=pageimages&pithumbsize=300"))
                .optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0)
            val last = java.text.Normalizer.normalize(name.substringAfterLast(' '), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
            val title = java.text.Normalizer.normalize(p?.optString("title").orEmpty(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()
            if (last.length > 2 && title.contains(last)) p?.optJSONObject("thumbnail")?.optString("source").orEmpty() else ""
        }.getOrDefault("")
    }
    faceCache[name] = url
    return url
}
