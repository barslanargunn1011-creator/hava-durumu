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
    val myScore: String, val oppScore: String, val state: String, val clock: String
)

private const val BASE = "https://site.api.espn.com/apis/site/v2/sports/soccer"

/** Takım seçerken gösterilen ligler. */
val LEAGUES = listOf(
    "tur.1" to "Süper Lig", "tur.2" to "1. Lig", "eng.1" to "Premier Lig", "eng.2" to "Championship",
    "esp.1" to "La Liga", "ita.1" to "Serie A", "ger.1" to "Bundesliga", "fra.1" to "Ligue 1",
    "por.1" to "Portekiz Ligi", "ned.1" to "Eredivisie", "bel.1" to "Belçika Ligi", "sco.1" to "İskoçya Ligi",
    "gre.1" to "Yunanistan Ligi", "ksa.1" to "Suudi Pro Lig", "usa.1" to "MLS", "bra.1" to "Brezilya Ligi",
    "arg.1" to "Arjantin Ligi", "mex.1" to "Meksika Ligi"
)

/** Lig dışındaki kupalar ve Avrupa maçları da taranır. */
private val CUPS = listOf(
    "uefa.champions", "uefa.europa", "uefa.europa.conf", "uefa.super_cup", "club.friendly",
    "tur.cup", "tur.super_cup", "eng.fa", "eng.league_cup", "esp.copa_del_rey", "esp.super_cup",
    "ita.coppa_italia", "ita.super_cup", "ger.dfb_pokal", "fra.coupe_de_france", "por.taca.portugal", "ned.cup"
)

private val NAMES = mapOf(
    "uefa.champions" to "Şampiyonlar Ligi", "uefa.europa" to "Avrupa Ligi", "uefa.europa.conf" to "Konferans Ligi",
    "uefa.super_cup" to "UEFA Süper Kupa", "club.friendly" to "Hazırlık maçı", "tur.cup" to "Türkiye Kupası",
    "tur.super_cup" to "Süper Kupa", "eng.fa" to "FA Cup", "eng.league_cup" to "Lig Kupası"
) + LEAGUES.toMap()

fun leagueName(slug: String, fallback: String) = NAMES[slug] ?: fallback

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
        ?: team?.optString("logo").orEmpty()

suspend fun teams(slug: String): List<Team> {
    val json = get("$BASE/$slug/teams")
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
        clock = when (state) {
            "in" -> type?.optString("shortDetail")?.takeIf { it.isNotBlank() } ?: status?.optString("displayClock").orEmpty()
            else -> type?.optString("shortDetail").orEmpty()
        }
    )
}

/** Takımın lig, kupa ve Avrupa maçlarını (geçmiş ve gelecek) toplar. */
suspend fun matches(team: Team): List<Match> = coroutineScope {
    val slugs = (listOf(team.league) + CUPS).distinct()
    val jobs = slugs.flatMap { slug ->
        listOf(true, false).map { fixture ->
            async(Dispatchers.IO) {
                runCatching {
                    val json = get("$BASE/$slug/teams/${team.id}/schedule" + if (fixture) "?fixture=true" else "")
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
            .put("ms", it.myScore).put("os", it.oppScore).put("state", it.state).put("clock", it.clock))
    }
    context.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("matches", a.toString()).apply()
}

fun savedMatches(context: Context): List<Match> = runCatching {
    val a = JSONArray(context.getSharedPreferences("app", Context.MODE_PRIVATE).getString("matches", "[]"))
    (0 until a.length()).map { a.getJSONObject(it) }.map {
        Match(it.getString("id"), it.getLong("time"), it.optString("slug"), it.optString("ln"), it.optString("ll"),
            it.optBoolean("home"), it.optString("opp"), it.optString("ol"), it.optString("ms"), it.optString("os"),
            it.optString("state"), it.optString("clock"))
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
