package com.barslan.maclar

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

// =====================================================================
// EuroLeague ve EuroCup: EuroLeague'in kendi sitesini besleyen veri akışı
// Kimlikler: lig "el:E" (EuroLeague) / "el:U" (EuroCup), maç "E2026:123"
// =====================================================================

private const val FEED = "https://feeds.incrowdsports.com/provider/euroleague-feeds"
private const val LIVE = "https://live.euroleague.net/api"

fun elCode(slug: String) = slug.removePrefix("el:")
fun elSeason(slug: String, year: Int = currentSeason()) = elCode(slug) + year

/** Yanıtın kök dizisi: { data: [...] } , { teams: [...] } ya da doğrudan dizi. */
private fun jsonList(text: String, vararg keys: String): JSONArray {
    val t = text.trim()
    if (t.startsWith("[")) return JSONArray(t)
    val o = JSONObject(t)
    keys.forEach { k -> o.optJSONArray(k)?.let { return it } }
    return JSONArray()
}

private fun crest(club: JSONObject?) = club?.optJSONObject("images")?.optString("crest")?.takeIf { it.isNotBlank() }
    ?: club?.optString("crest").orEmpty()

private fun elTime(g: JSONObject): Long {
    val s = g.optString("utcDate").ifBlank { g.optString("date") }
    return runCatching { Instant.parse(s).toEpochMilli() }
        .recoverCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        .recoverCatching { LocalDateTime.parse(s.take(19)).atZone(if (g.has("utcDate")) ZoneId.of("UTC") else ZoneId.of("Europe/Madrid")).toInstant().toEpochMilli() }
        .getOrDefault(0L)
}

private fun elSide(o: JSONObject?, played: Boolean, winner: Boolean): Side {
    val club = o?.optJSONObject("club")
    return Side(club?.optString("code").orEmpty(), club?.optString("name").orEmpty(),
        club?.optString("abbreviatedName")?.takeIf { it.isNotBlank() } ?: club?.optString("name").orEmpty(),
        crest(club), if (o == null || (!played && o.optInt("score", 0) == 0)) "" else o.optInt("score").toString(), winner)
}

private val seasonGames = HashMap<String, Pair<Long, List<Game>>>()

/** Sezonun bütün maçları (10 dakika önbellekli; canlı maç varken 1 dakika). */
suspend fun elGames(slug: String): List<Game> {
    val key = elSeason(slug)
    seasonGames[key]?.let { (at, list) ->
        val ttl = if (list.any { it.state == "in" }) 60_000 else 600_000
        if (System.currentTimeMillis() - at < ttl) return list
    }
    val text = getText("$FEED/v2/competitions/${elCode(slug)}/seasons/$key/games")
    val arr = jsonList(text, "data", "games")
    val name = if (elCode(slug) == "E") "EuroLeague" else "EuroCup"
    val now = System.currentTimeMillis()
    val list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.mapNotNull { g ->
        val home = g.optJSONObject("local") ?: g.optJSONObject("home")
        val away = g.optJSONObject("road") ?: g.optJSONObject("away")
        val played = g.optBoolean("played")
        val t = elTime(g)
        val hs = home?.optInt("score") ?: 0; val aw = away?.optInt("score") ?: 0
        val state = when { played -> "post"; t in (now - 3 * 3600_000)..now -> "in"; else -> "pre" }
        val code = g.optString("gameCode").ifBlank { g.optString("code") }.ifBlank { return@mapNotNull null }
        Game("$key:$code", slug, name + (g.optJSONObject("round")?.optString("name")?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
            "", t, state, if (played) "MS" else if (state == "in") "Canlı" else "",
            elSide(home, played || state == "in", played && hs > aw), elSide(away, played || state == "in", played && aw > hs), "")
    }
    seasonGames[key] = System.currentTimeMillis() to list
    return list
}

suspend fun elDay(date: LocalDate): List<Game> = coroutineScope {
    listOf("el:E", "el:U").map { s -> async { runCatching { elGames(s) }.getOrDefault(emptyList()) } }.awaitAll().flatten()
        .filter { Instant.ofEpochMilli(it.time).atZone(ZoneId.systemDefault()).toLocalDate() == date }
        .map { g -> if (g.state == "in") liveScore(g) else g }
}

/** Canlı maçın skorunu maç sayfası akışından günceller. */
private suspend fun liveScore(g: Game): Game = runCatching {
    val (season, code) = g.id.split(':')
    val h = JSONObject(getText("$LIVE/Header?gamecode=$code&seasoncode=$season"))
    val a = h.optString("ScoreA"); val b = h.optString("ScoreB")
    val q = h.optString("Quarter"); val clock = h.optString("RemainingPartialTime")
    val live = h.optBoolean("Live", true)
    g.copy(home = g.home.copy(score = a), away = g.away.copy(score = b),
        clock = if (live) listOf(q.takeIf { it.isNotBlank() }?.let { "$it. Ç" }, clock).filterNotNull().joinToString(" ").ifBlank { "Canlı" } else g.clock,
        state = if (live) "in" else g.state)
}.getOrDefault(g)

private val BOX_FIELDS = listOf("Minutes" to "DK", "Points" to "SAYI", "2" to "2 SAYI", "3" to "3 SAYI", "FT" to "SA", "TotalRebounds" to "RIB",
    "Assistances" to "AS", "Steals" to "TÇ", "Turnovers" to "TK", "BlocksFavour" to "BLK", "FoulsCommited" to "F", "Valuation" to "PIR")

private fun boxRow(p: JSONObject): List<String> = BOX_FIELDS.map { (k, _) ->
    when (k) {
        "2" -> "${p.optInt("FieldGoalsMade2")}/${p.optInt("FieldGoalsAttempted2")}"
        "3" -> "${p.optInt("FieldGoalsMade3")}/${p.optInt("FieldGoalsAttempted3")}"
        "FT" -> "${p.optInt("FreeThrowsMade")}/${p.optInt("FreeThrowsAttempted")}"
        "Minutes" -> p.optString("Minutes")
        else -> p.opt(k)?.toString().orEmpty()
    }
}

suspend fun elCenter(slug: String, id: String): BasketCenter {
    val (season, code) = id.split(':')
    val game = runCatching { elGames(slug).firstOrNull { it.id == id } }.getOrNull()?.let { if (it.state == "in") liveScore(it) else it }
    val box = mutableListOf<BoxTeam>()
    val quarters = mutableListOf<Pair<String, List<String>>>()
    runCatching {
        val j = JSONObject(getText("$LIVE/BoxScore?gamecode=$code&seasoncode=$season"))
        val stats = j.optJSONArray("Stats") ?: JSONArray()
        for (i in 0 until stats.length()) {
            val t = stats.optJSONObject(i) ?: continue
            val ps = t.optJSONArray("PlayersStats") ?: JSONArray()
            val players = (0 until ps.length()).mapNotNull { ps.optJSONObject(it) }.map { p ->
                val raw = p.optString("Player")
                val nice = if (',' in raw) raw.substringAfter(',').trim().lowercase().replaceFirstChar { it.uppercase() } + " " + raw.substringBefore(',').trim().lowercase().replaceFirstChar { it.uppercase() } else raw
                BoxPlayer(p.optString("Player_ID").trim(), nice, p.optString("Dorsal"), "", p.optInt("IsStarter") == 1,
                    if (p.optString("Minutes").let { it == "DNP" || it.isBlank() }) "Oynamadı" else "", boxRow(p))
            }
            val tot = t.optJSONObject("totr")?.let { boxRow(it) }.orEmpty()
            val side = if (i == 0) game?.home else game?.away
            box.add(BoxTeam(side?.id ?: t.optString("Team"), t.optString("Team"), side?.logo.orEmpty(), BOX_FIELDS.map { it.second }, players, tot))
        }
        val bq = j.optJSONArray("ByQuarter") ?: JSONArray()
        for (i in 0 until bq.length()) {
            val q = bq.optJSONObject(i) ?: continue
            val vals = (1..4).map { q.optString("Quarter$it") } + (1..4).mapNotNull { q.optString("Extra$it").takeIf { s -> s.isNotBlank() && s != "null" } }
            quarters.add(q.optString("Team").take(14) to vals.filter { it.isNotBlank() && it != "null" })
        }
    }
    // Takım toplamlarından karşılaştırma
    val teamStats = if (box.size == 2) BOX_FIELDS.drop(1).mapIndexed { k, (_, label) ->
        Stat(label, box[0].totals.getOrNull(k + 1).orEmpty(), box[1].totals.getOrNull(k + 1).orEmpty())
    }.filter { it.mine.isNotBlank() } else emptyList()
    return BasketCenter(game, quarters, teamStats, box, "", "", "")
}

suspend fun elStandings(slug: String, season: Int?): List<Table> {
    val year = season ?: currentSeason()
    val key = elSeason(slug, year)
    // Son oynanan haftayı bul
    val games = if (season == null) elGames(slug) else emptyList()
    var round = games.filter { it.state == "post" }.maxOfOrNull { g -> g.league.substringAfter("Round ", "").filter(Char::isDigit).toIntOrNull() ?: 0 } ?: 0
    if (round <= 0) round = runCatching {
        val r = jsonList(getText("$FEED/v2/competitions/${elCode(slug)}/seasons/$key/rounds"), "data", "rounds")
        (0 until r.length()).mapNotNull { r.optJSONObject(it)?.optInt("round") }.maxOrNull() ?: 34
    }.getOrDefault(34)
    var text: String? = null
    for (r in round downTo maxOf(1, round - 6)) {
        text = runCatching { getText("$FEED/v3/competitions/${elCode(slug)}/seasons/$key/rounds/$r/basicstandings") }.getOrNull()
        if (text != null && jsonList(text, "teams", "data").length() > 0) break
    }
    val arr = text?.let { jsonList(it, "teams", "data") } ?: return emptyList()
    val rows = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { t ->
        val club = t.optJSONObject("club")
        val won = t.optInt("gamesWon"); val lost = t.optInt("gamesLost")
        Standing(t.optInt("position"), club?.optString("code").orEmpty(), club?.optString("name").orEmpty(), crest(club),
            t.optString("gamesPlayed").ifBlank { (won + lost).toString() }, won.toString(), "", lost.toString(),
            t.optString("pointsDifference").ifBlank { t.optString("pointsDifferential") },
            t.optString("winPercentage").ifBlank { if (won + lost > 0) "%.3f".format(won.toDouble() / (won + lost)) else "" }, "")
    }.sortedBy { if (it.rank == 0) 99 else it.rank }
    return listOf(Table(if (elCode(slug) == "E") "EuroLeague" else "EuroCup", rows))
}

suspend fun elSquad(slug: String, club: String, season: Int?): List<Player> {
    val key = elSeason(slug, season ?: currentSeason())
    val arr = jsonList(getText("$FEED/v2/competitions/${elCode(slug)}/seasons/$key/clubs/$club/people"), "data", "people")
    return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.filter { it.optString("type") == "J" || it.optString("typeName").contains("Player", true) }.map { o ->
        val p = o.optJSONObject("person") ?: JSONObject()
        val raw = p.optString("name")
        val name = if (',' in raw) raw.substringAfter(',').trim().split(' ').joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) } + " " +
            raw.substringBefore(',').trim().split(' ').joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) } else raw
        val age = p.optString("birthDate").take(10).let { runCatching { java.time.Period.between(LocalDate.parse(it), LocalDate.now()).years.toString() }.getOrDefault("") }
        Player(p.optString("code"), name, o.optString("dorsal"), posTr(o.optString("positionName")), age,
            p.optJSONObject("country")?.optString("name").orEmpty(), "",
            p.optJSONObject("images")?.optString("headshot")?.takeIf { it.isNotBlank() } ?: o.optJSONObject("images")?.optString("headshot").orEmpty(),
            p.optString("height").takeIf { it.isNotBlank() && it != "0" }?.let { "$it cm" }.orEmpty(), p.optString("weight").takeIf { it.isNotBlank() && it != "0" }?.let { "$it kg" }.orEmpty(), emptyList())
    }.sortedBy { it.jersey.toIntOrNull() ?: 99 }
}

suspend fun elLeaders(slug: String, season: Int?): Map<String, List<Leader>> {
    val key = elSeason(slug, season ?: currentSeason())
    val text = getText("$FEED/v3/competitions/${elCode(slug)}/statistics/players/traditional?seasonMode=Single&seasonCode=$key&statisticMode=PerGame&limit=400")
    val arr = jsonList(text, "players", "data")
    val rows = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    fun top(field: String) = rows.mapNotNull { r ->
        val p = r.optJSONObject("player") ?: return@mapNotNull null
        val v = r.optDouble(field, Double.NaN); if (v.isNaN() || v <= 0) return@mapNotNull null
        val team = p.optJSONObject("team")
        val raw = p.optString("name")
        val name = if (',' in raw) raw.substringAfter(',').trim().lowercase().replaceFirstChar(Char::uppercase) + " " + raw.substringBefore(',').trim().lowercase().replaceFirstChar(Char::uppercase) else raw
        Leader("", name, team?.optString("name").orEmpty(), team?.optString("imageUrl").orEmpty(), p.optString("imageUrl"), v, "${r.optInt("gamesPlayed")} maç")
    }.sortedByDescending { it.value }.take(30)
    return linkedMapOf("Sayı" to top("pointsScored"), "Ribaund" to top("totalRebounds"), "Asist" to top("assists"), "Top çalma" to top("steals"),
        "Blok" to top("blocks"), "PIR (verimlilik)" to top("pir")).filterValues { it.isNotEmpty() }
}
