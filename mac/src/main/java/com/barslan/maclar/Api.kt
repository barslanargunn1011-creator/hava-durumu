package com.barslan.maclar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class Team(val id: String, val name: String, val short: String, val logo: String, val league: String)

data class Match(
    val id: String, val time: Long, val slug: String, val leagueName: String, val leagueLogo: String,
    val home: Boolean, val opponent: String, val opponentLogo: String,
    val myScore: String, val oppScore: String, val state: String, val clock: String,
    val tv: String = ""
)

private const val BASE = "https://site.api.espn.com/apis/site/v2/sports/soccer"

/** Takım seçerken gösterilen ligler (ülke ligleri ve milli takımlar). */
val LEAGUES = listOf(
    "tur.1" to "Türkiye · Süper Lig", "tur.2" to "Türkiye · 1. Lig",
    "eng.1" to "İngiltere · Premier Lig", "eng.2" to "İngiltere · Championship", "eng.3" to "İngiltere · League One",
    "esp.1" to "İspanya · La Liga", "esp.2" to "İspanya · La Liga 2", "ita.1" to "İtalya · Serie A", "ita.2" to "İtalya · Serie B",
    "ger.1" to "Almanya · Bundesliga", "ger.2" to "Almanya · 2. Bundesliga", "fra.1" to "Fransa · Ligue 1", "fra.2" to "Fransa · Ligue 2",
    "por.1" to "Portekiz · Liga Portugal", "ned.1" to "Hollanda · Eredivisie", "bel.1" to "Belçika · Pro League", "sco.1" to "İskoçya · Premiership",
    "aut.1" to "Avusturya · Bundesliga", "sui.1" to "İsviçre · Super League", "gre.1" to "Yunanistan · Süper Lig", "den.1" to "Danimarka · Superliga",
    "nor.1" to "Norveç · Eliteserien", "swe.1" to "İsveç · Allsvenskan", "rus.1" to "Rusya · Premier Lig", "ukr.1" to "Ukrayna · Premier Lig",
    "cyp.1" to "Kıbrıs · 1. Lig", "isr.1" to "İsrail · Premier Lig", "ksa.1" to "Suudi Arabistan · Pro Lig", "uae.1" to "BAE · Pro Lig",
    "qat.1" to "Katar · Stars League", "jpn.1" to "Japonya · J1 League", "kor.1" to "Güney Kore · K League", "chn.1" to "Çin · Super League",
    "aus.1" to "Avustralya · A-League", "usa.1" to "ABD · MLS", "mex.1" to "Meksika · Liga MX", "bra.1" to "Brezilya · Série A",
    "arg.1" to "Arjantin · Liga Profesional", "col.1" to "Kolombiya · Primera A", "chi.1" to "Şili · Primera", "uru.1" to "Uruguay · Primera",
    "rsa.1" to "Güney Afrika · Premiership", "egy.1" to "Mısır · Premier Lig",
    "fifa.world" to "Milli takımlar · Dünya Kupası", "uefa.euro" to "Milli takımlar · Avrupa Şampiyonası", "uefa.nations" to "Milli takımlar · Uluslar Ligi",
    "fifa.worldq.uefa" to "Milli takımlar · DK Avrupa Elemeleri", "uefa.euroq" to "Milli takımlar · EURO Elemeleri", "fifa.friendly" to "Milli takımlar · Hazırlık"
)

/** Lig dışındaki kupalar, Avrupa ve kıta turnuvaları da taranır. */
private val CUPS = listOf(
    "uefa.champions", "uefa.europa", "uefa.europa.conf", "uefa.super_cup", "uefa.champions_qual", "uefa.europa_qual", "uefa.europa.conf_qual",
    "club.friendly", "fifa.cwc", "tur.cup", "tur.super_cup", "eng.fa", "eng.league_cup", "eng.charity", "esp.copa_del_rey", "esp.super_cup",
    "ita.coppa_italia", "ita.super_cup", "ger.dfb_pokal", "ger.super_cup", "fra.coupe_de_france", "fra.super_cup", "por.taca.portugal", "ned.cup",
    "sco.tennents", "conmebol.libertadores", "conmebol.sudamericana", "concacaf.champions", "afc.champions", "caf.champions",
    "fifa.world", "uefa.euro", "uefa.nations", "fifa.worldq.uefa", "uefa.euroq", "fifa.friendly"
)

private val NAMES = mapOf(
    "uefa.champions" to "Şampiyonlar Ligi", "uefa.europa" to "Avrupa Ligi", "uefa.europa.conf" to "Konferans Ligi",
    "uefa.champions_qual" to "Şampiyonlar Ligi Eleme", "uefa.europa_qual" to "Avrupa Ligi Eleme", "uefa.europa.conf_qual" to "Konferans Ligi Eleme",
    "uefa.super_cup" to "UEFA Süper Kupa", "club.friendly" to "Hazırlık maçı", "fifa.cwc" to "Kulüpler Dünya Kupası", "tur.cup" to "Türkiye Kupası",
    "tur.super_cup" to "Süper Kupa", "eng.fa" to "FA Cup", "eng.league_cup" to "Lig Kupası", "eng.charity" to "Community Shield",
    "esp.copa_del_rey" to "Kral Kupası", "esp.super_cup" to "İspanya Süper Kupa", "ita.coppa_italia" to "İtalya Kupası", "ita.super_cup" to "İtalya Süper Kupa",
    "ger.dfb_pokal" to "Almanya Kupası", "ger.super_cup" to "Almanya Süper Kupa", "fra.coupe_de_france" to "Fransa Kupası",
    "conmebol.libertadores" to "Copa Libertadores", "conmebol.sudamericana" to "Copa Sudamericana", "concacaf.champions" to "CONCACAF Şampiyonlar Kupası",
    "afc.champions" to "AFC Şampiyonlar Ligi", "caf.champions" to "CAF Şampiyonlar Ligi", "fifa.world" to "Dünya Kupası", "uefa.euro" to "Avrupa Şampiyonası",
    "uefa.nations" to "Uluslar Ligi", "fifa.worldq.uefa" to "Dünya Kupası Elemeleri", "uefa.euroq" to "EURO Elemeleri", "fifa.friendly" to "Milli hazırlık maçı"
) + LEAGUES.associate { (k, v) -> k to v.substringAfter(" · ") }

fun leagueName(slug: String, fallback: String) = NAMES[slug] ?: CUP_NAMES[slug] ?: fallback

suspend fun get(url: String): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    try {
        JSONObject(c.inputStream.bufferedReader().use { it.readText() })
    } finally {
        c.disconnect()
    }
}

private fun logoOf(team: JSONObject?): String =
    team?.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.isNotBlank() }
        ?: team?.optString("logo")?.takeIf { it.isNotBlank() }
        // Logo alanı boş gelirse takımın numarasıyla standart logo adresi denenir
        ?: team?.optString("id")?.takeIf { it.isNotBlank() }?.let { "https://a.espncdn.com/i/teamlogos/soccer/500/$it.png" }
        ?: ""

suspend fun teams(slug: String): List<Team> {
    val json = get("${base(slug)}/teams")
    val list = json.optJSONArray("sports")?.optJSONObject(0)?.optJSONArray("leagues")?.optJSONObject(0)
        ?.optJSONArray("teams") ?: JSONArray()
    return (0 until list.length()).mapNotNull { list.optJSONObject(it)?.optJSONObject("team") }.map {
        Team(it.optString("id"), it.optString("displayName"), it.optString("shortDisplayName"), logoOf(it), slug)
    }.sortedBy { it.name }
}

private fun parseTime(s: String): Long = runCatching { Instant.parse(s).toEpochMilli() }
    .recoverCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
    .recoverCatching { Instant.parse(s.replace("Z", ":00Z")).toEpochMilli() }
    .getOrDefault(0L)

private fun scoreOf(c: JSONObject): String = when (val v = c.opt("score")) {
    is JSONObject -> v.optString("displayValue", v.optString("value"))
    null -> ""
    else -> v.toString()
}.let { if (it.contains('.')) it.substringBefore('.') else it }

private fun parseEvent(ev: JSONObject, teamId: String, slug: String, rootLeague: JSONObject?): Match? {
    val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return null
    val competitors = comp.optJSONArray("competitors") ?: return null
    val all = (0 until competitors.length()).mapNotNull { competitors.optJSONObject(it) }
    val me = all.firstOrNull { it.optJSONObject("team")?.optString("id") == teamId || it.optString("id") == teamId } ?: return null
    val other = all.firstOrNull { it !== me } ?: return null
    val status = comp.optJSONObject("status") ?: ev.optJSONObject("status")
    val type = status?.optJSONObject("type")
    val league = ev.optJSONObject("league") ?: rootLeague
    val leagueLogo = league?.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.isNotBlank() }
        ?: league?.optString("id")?.takeIf { it.isNotBlank() }?.let { "https://a.espncdn.com/i/leaguelogos/soccer/500/$it.png" }
        ?: ""
    val state = type?.optString("state", "pre") ?: "pre"
    return Match(
        id = ev.optString("id"),
        time = parseTime(ev.optString("date")),
        slug = slug,
        leagueName = leagueName(slug, league?.optString("name").orEmpty()),
        leagueLogo = leagueLogo,
        home = me.optString("homeAway") == "home",
        opponent = other.optJSONObject("team")?.optString("shortDisplayName")?.takeIf { it.isNotBlank() }
            ?: other.optJSONObject("team")?.optString("displayName").orEmpty(),
        opponentLogo = logoOf(other.optJSONObject("team")),
        myScore = if (state == "pre") "" else scoreOf(me),
        oppScore = if (state == "pre") "" else scoreOf(other),
        state = state,
        tv = broadcastsOf(comp),
        clock = when (state) {
            "in" -> type?.optString("shortDetail")?.takeIf { it.isNotBlank() } ?: status?.optString("displayClock").orEmpty()
            else -> type?.optString("shortDetail").orEmpty()
        }
    )
}

/** Takımın lig, kupa ve Avrupa maçlarını (geçmiş ve gelecek) toplar. */
suspend fun matches(team: Team, season: Int? = null): List<Match> = coroutineScope {
    val slugs = if (team.league.startsWith("bb:")) listOf(team.league) else (listOf(team.league) + CUPS).distinct()
    val jobs = slugs.flatMap { slug ->
        listOf(true, false).map { fixture ->
            async(Dispatchers.IO) {
                runCatching {
                    val q = listOfNotNull(if (fixture) "fixture=true" else null, season?.let { "season=$it" }).joinToString("&")
                    val json = get("${base(slug)}/teams/${team.id}/schedule" + if (q.isNotBlank()) "?$q" else "")
                    val events = json.optJSONArray("events") ?: JSONArray()
                    val rootLeague = json.optJSONArray("leagues")?.optJSONObject(0) ?: json.optJSONObject("league")
                    (0 until events.length()).mapNotNull { events.optJSONObject(it)?.let { e -> parseEvent(e, team.id, slug, rootLeague) } }
                }.getOrDefault(emptyList())
            }
        }
    }
    jobs.awaitAll().flatten().groupBy { it.id }.map { (_, same) -> same.maxBy { it.leagueLogo.length } }
        .filter { it.time > 0 }.sortedBy { it.time }
}

/** Bugün oynanan ya da süren maçların skorunu canlı skor tablosundan tazeler. */
suspend fun refreshLive(team: Team, list: List<Match>): List<Match> {
    val now = System.currentTimeMillis()
    val active = list.filter { it.state == "in" || (it.state != "post" && it.time in (now - 3 * 3600_000)..(now + 15 * 60_000)) }
    if (active.isEmpty()) return list
    val updated = active.map { it.slug }.distinct().flatMap { slug ->
        runCatching {
            val json = get("$BASE/$slug/scoreboard")
            val events = json.optJSONArray("events") ?: JSONArray()
            val league = json.optJSONArray("leagues")?.optJSONObject(0)
            (0 until events.length()).mapNotNull { events.optJSONObject(it)?.let { e -> parseEvent(e, team.id, slug, league) } }
        }.getOrDefault(emptyList())
    }.associateBy { it.id }
    return list.map { m -> updated[m.id]?.let { u -> u.copy(leagueLogo = m.leagueLogo.ifBlank { u.leagueLogo }) } ?: m }
}

// ---- Kayıt ----

fun saveTeam(context: Context, t: Team) = context.getSharedPreferences("app", Context.MODE_PRIVATE).edit()
    .putString("team", JSONObject().put("id", t.id).put("name", t.name).put("short", t.short)
        .put("logo", t.logo).put("league", t.league).toString()).apply()

fun savedTeam(context: Context): Team? = runCatching {
    val o = JSONObject(context.getSharedPreferences("app", Context.MODE_PRIVATE).getString("team", null)!!)
    Team(o.getString("id"), o.getString("name"), o.optString("short"), o.optString("logo"), o.getString("league"))
}.getOrNull()

fun saveMatches(context: Context, list: List<Match>) {
    val a = JSONArray()
    list.forEach {
        a.put(JSONObject().put("id", it.id).put("time", it.time).put("slug", it.slug).put("ln", it.leagueName)
            .put("ll", it.leagueLogo).put("home", it.home).put("opp", it.opponent).put("ol", it.opponentLogo)
            .put("ms", it.myScore).put("os", it.oppScore).put("state", it.state).put("clock", it.clock).put("tv", it.tv))
    }
    context.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("matches", a.toString()).apply()
}

fun savedMatches(context: Context): List<Match> = runCatching {
    val a = JSONArray(context.getSharedPreferences("app", Context.MODE_PRIVATE).getString("matches", "[]"))
    (0 until a.length()).map { a.getJSONObject(it) }.map {
        Match(it.getString("id"), it.getLong("time"), it.optString("slug"), it.optString("ln"), it.optString("ll"),
            it.optBoolean("home"), it.optString("opp"), it.optString("ol"), it.optString("ms"), it.optString("os"),
            it.optString("state"), it.optString("clock"), it.optString("tv"))
    }
}.getOrDefault(emptyList())

// ---- Logolar (diskte önbelleklenir) ----

suspend fun logo(context: Context, url: String, size: Int = 128): Bitmap? = withContext(Dispatchers.IO) {
    if (url.isBlank()) return@withContext null
    val dir = File(context.cacheDir, "logos").apply { mkdirs() }
    val file = File(dir, url.hashCode().toString() + ".png")
    runCatching {
        if (!file.exists() || System.currentTimeMillis() - file.lastModified() > 7 * 86400_000L) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10000
            c.readTimeout = 10000
            c.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
            c.disconnect()
        }
        val raw = BitmapFactory.decodeFile(file.path) ?: return@runCatching null
        val scale = size.toFloat() / maxOf(raw.width, raw.height)
        if (scale < 1f) Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1), true) else raw
    }.getOrNull()
}

/** Maçı yayınlayan kanallar (veri kaynağında varsa). */
private fun broadcastsOf(comp: JSONObject): String {
    val names = mutableListOf<String>()
    comp.optJSONArray("broadcasts")?.let { a ->
        for (i in 0 until a.length()) a.optJSONObject(i)?.optJSONArray("names")?.let { n -> for (j in 0 until n.length()) names.add(n.optString(j)) }
    }
    comp.optJSONArray("geoBroadcasts")?.let { a ->
        for (i in 0 until a.length()) a.optJSONObject(i)?.optJSONObject("media")?.optString("shortName")?.let { names.add(it) }
    }
    return names.filter { it.isNotBlank() }.distinct().joinToString(", ")
}

data class Stat(val label: String, val mine: String, val theirs: String)
data class Detail(val stats: List<Stat>, val events: List<String>, val venue: String, val tv: String)

private val STAT_NAMES = mapOf(
    "possessionPct" to "Topla oynama %", "totalShots" to "Şut", "shotsOnTarget" to "İsabetli şut", "wonCorners" to "Korner",
    "foulsCommitted" to "Faul", "yellowCards" to "Sarı kart", "redCards" to "Kırmızı kart", "offsides" to "Ofsayt",
    "saves" to "Kurtarış", "accuratePasses" to "İsabetli pas", "totalPasses" to "Pas", "passPct" to "Pas isabeti",
    "totalTackles" to "Top kapma", "effectiveTackles" to "Başarılı top kapma", "interceptions" to "Araya girme", "totalCrosses" to "Orta"
)

/** Maç ayrıntısı: istatistikler, goller/kartlar, stadyum ve yayıncı. */
suspend fun detail(slug: String, eventId: String, teamId: String): Detail {
    val json = get("$BASE/$slug/summary?event=$eventId")
    val teams = json.optJSONObject("boxscore")?.optJSONArray("teams") ?: JSONArray()
    val mine = (0 until teams.length()).mapNotNull { teams.optJSONObject(it) }.firstOrNull { it.optJSONObject("team")?.optString("id") == teamId }
    val other = (0 until teams.length()).mapNotNull { teams.optJSONObject(it) }.firstOrNull { it !== mine }
    fun stats(t: JSONObject?) = t?.optJSONArray("statistics")?.let { a ->
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.optString("name") to it.optString("displayValue") }
    }.orEmpty()
    val a = stats(mine); val b = stats(other)
    val list = STAT_NAMES.mapNotNull { (k, label) -> if (a[k] != null || b[k] != null) Stat(label, a[k] ?: "-", b[k] ?: "-") else null }
    val events = mutableListOf<String>()
    json.optJSONArray("keyEvents")?.let { k ->
        for (i in 0 until k.length()) {
            val e = k.optJSONObject(i) ?: continue
            val type = e.optJSONObject("type")?.optString("type").orEmpty()
            val icon = when {
                type.contains("goal", true) -> "⚽"
                type.contains("yellow", true) -> "🟨"
                type.contains("red", true) -> "🟥"
                type.contains("substitution", true) -> "🔁"
                else -> null
            } ?: continue
            val clock = e.optJSONObject("clock")?.optString("displayValue").orEmpty()
            val who = e.optJSONArray("participants")?.optJSONObject(0)?.optJSONObject("athlete")?.optString("displayName").orEmpty()
            val team = e.optJSONObject("team")?.optString("displayName").orEmpty()
            events.add("$clock  $icon  $who".trim() + if (team.isNotBlank()) "  ($team)" else "")
        }
    }
    val info = json.optJSONObject("gameInfo")
    val venue = info?.optJSONObject("venue")?.let { v -> listOf(v.optString("fullName"), v.optJSONObject("address")?.optString("city").orEmpty()).filter { it.isNotBlank() }.joinToString(", ") }.orEmpty()
    val tv = json.optJSONArray("broadcasts")?.let { arr ->
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optJSONObject("media")?.optString("shortName") }.filter { it.isNotBlank() }.distinct().joinToString(", ")
    }.orEmpty()
    return Detail(list, events, venue, tv)
}
