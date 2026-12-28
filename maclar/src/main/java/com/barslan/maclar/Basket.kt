package com.barslan.maclar

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Basketbol: her ligin verisi kendi sitesinden; NBA nba.com, EuroLeague ve EuroCup euroleague.net, FIBA Şampiyonlar Ligi championsleague.basketball, Süper Lig beinsports.com.tr ve tbf.org.tr. */
enum class BLig(val ad: String, val logo: String) {
    BSL("Basketbol Süper Ligi", "https://media02.tr.beinsports.com/img/org/23/O393.png"),
    EL("EuroLeague", "https://media02.tr.beinsports.com/img/org/23/O394.png"),
    EC("EuroCup", ""),
    BCL("FIBA Şampiyonlar Ligi", "https://media01.tr.beinsports.com/img/org/23/132.png"),
    NBA("NBA", "https://media01.tr.beinsports.com/img/org/23/9.png"),
}
data class BTakim(val lig: BLig, val kod: String, val ad: String, val kisa: String, val logo: String) { val t get() = Takim(0, ad, kisa, logo, "") }
data class BMac(
    val lig: BLig, val id: String, val ev: BTakim, val dep: BTakim, val ts: Long, val durum: Int /* 0 başlamadı 1 canlı 2 bitti 3 ertelendi */, val sEv: Int?, val sDep: Int?,
    val cEv: List<Int>, val cDep: List<Int>, val periyot: Int, val saat: String, val hafta: String, val haftaSira: Int, val salon: String = "", val grup: String = "", val saatsiz: Boolean = false,
) { val canli get() = durum == 1; val bitti get() = durum == 2; val skorlu get() = (canli || bitti) && sEv != null && sDep != null }
data class BOyuncu(val ad: String, val no: String, val foto: String, val mevki: String, val ilk: Boolean, val sure: String, val say: Int, val rib: Int, val ast: Int, val iki: String, val uc: String, val sa: String, val tc: Int, val blk: Int, val tk: Int, val faul: Int, val arti: Int, val ver: Int?)
data class BDetay(val mac: BMac, val hoca: Pair<String, String>, val hakemler: String, val seyirci: Int, val ev: List<BOyuncu>, val dep: List<BOyuncu>, val ista: List<Ista>)
data class BSira(val takim: BTakim, val sira: Int, val g: Int, val m: Int, val at: Int, val ye: Int, val p: Int, val form: List<Form>, val hak: Boolean = false) { val o get() = g + m; val av get() = at - ye; val yuzde get() = if (o == 0) 0 else Math.round(g * 100f / o) }

private fun sade(s: String) = Normalizer.normalize(s.lowercase(TR).replace('ı', 'i'), Normalizer.Form.NFD).replace(Regex("[^a-z0-9 ]"), "")
/** Futbolda favori olan kulübün basketbol takımı da favoridir; ayrıca yıldızla eklenenler. */
fun bFavori(t: BTakim) = "${t.lig}:${t.kod}" in Depo.bFav || (t.lig != BLig.NBA && Depo.favoriler.any { val a = sade(it.ad); a.length > 3 && a in sade(t.ad) })

object Basket {
    private const val DK = 60_000L
    private val sezon get() = Calendar.getInstance().let { it.get(Calendar.YEAR) - if (it.get(Calendar.MONTH) < Calendar.JULY) 1 else 0 }
    private const val EURO = "https://api-live.euroleague.net/"; private const val FIBA = "https://www.championsleague.basketball/en/"; private const val NBA = "https://www.nba.com/"; private const val TBF = "https://www.tbf.org.tr/"

    // ---- yazı düzeltme
    private fun bas(s: String, l: Locale) = Regex("[\\p{L}\\p{N}]+").replace(s.lowercase(l)) { it.value.replaceFirstChar { c -> c.titlecase(l) } }
    fun kisiAd(s: String): String { val p = s.split(", "); return bas(if (p.size > 1) p[1] + " " + p[0] else s, Locale.ENGLISH).replace(Regex("\\b(Ii|Iii|Iv)\\b")) { it.value.uppercase() }.trim() }
    private val KULUP = mapOf("Fenerbahce" to "Fenerbahçe", "Besiktas" to "Beşiktaş", "Bahcesehir" to "Bahçeşehir", "Turk Telekom" to "Türk Telekom", "Anadolu Efes Istanbul" to "Anadolu Efes", "Tofas" to "TOFAŞ", "Karsiyaka" to "Karşıyaka", "Petkimspor" to "Petkim")
    private fun kulup(s: String): String { var a = s; for ((k, v) in KULUP) a = a.replace(k, v); return a.trim() }
    private fun mevki(s: String) = when (s.uppercase().take(1)) { "G" -> "Guard"; "F" -> "Forvet"; "C" -> "Pivot"; "P" -> if (s.uppercase() == "PG") "Guard" else "Forvet"; "S" -> if (s.uppercase() == "SG") "Guard" else "Forvet"; else -> "" }
    private fun haftaAd(faz: String, no: Int) = when (faz) { "RS", "TS" -> "$no. hafta"; "PI" -> "Play-in"; "PO", "QF" -> "Play-off"; "FF" -> "Final Four"; "SF" -> "Yarı final"; "EF", "8F" -> "Son 16"; "F" -> "Final"; else -> "$no. hafta" }

    // ---- EuroLeague ve EuroCup
    private fun kod(l: BLig) = if (l == BLig.EL) "E" else "U"
    private fun eTakim(l: BLig, c: JSONObject) = BTakim(l, c.y("code"), kulup(c.y("abbreviatedName").ifEmpty { c.y("name") }), c.y("tvCode").ifEmpty { c.y("code") }, c.o("images").y("crest"))
    private fun eMac(l: BLig, j: JSONObject): BMac {
        val a = j.o("local"); val b = j.o("road"); val oynandi = j.optBoolean("played")
        fun c(o: JSONObject): List<Int> { val p = o.o("partials"); val x = p.o("extraPeriods"); return (1..4).map { p.n("partials$it") } + x.keys().asSequence().sorted().map { x.n(it) }.filter { it > 0 } }
        val faz = j.o("phaseType").y("code"); val cEv = c(a); val cDep = c(b)
        return BMac(l, j.y("gameCode"), eTakim(l, a.o("club")), eTakim(l, b.o("club")), zaman(j.y("utcDate")), if (oynandi) 2 else 0, if (oynandi) a.n("score") else null, if (oynandi) b.n("score") else null,
            if (oynandi) cEv else emptyList(), if (oynandi) cDep else emptyList(), 0, "", haftaAd(faz, j.n("round")), j.n("round"), kisiAd(j.o("venue").y("name")), if (l == BLig.EC && faz == "RS") j.o("group").y("rawName").ifEmpty { j.o("group").y("name") } else "", !j.optBoolean("confirmedHour", true))
    }
    /** Oynanan maçın skoru sezon listesine geç düşer; canlı satır ayrı adresten gelir. */
    private fun eCanli(m: BMac): BMac {
        val t = System.currentTimeMillis(); if (m.bitti || t < m.ts - 2 * DK || t > m.ts + 200 * DK) return m
        val h = runCatching { JSONObject(Depo.metin("https://live.euroleague.net/api/Header?gamecode=${m.id}&seasoncode=${kod(m.lig)}$sezon", 0)) }.getOrNull() ?: return m
        val top = { x: String -> (1..4).map { h.n("ScoreQuarter$it$x") } }; val a = top("A"); val b = top("B"); val sA = h.n("ScoreA"); val sB = h.n("ScoreB"); val canli = h.optBoolean("Live")
        if (!canli && sA + sB == 0) return m
        fun fark(l: List<Int>, son: Int): List<Int> { val r = ArrayList<Int>(); var o = 0; for (v in l) { if (v < o || v == 0) break; r += v - o; o = v }; if (son > o) r += son - o; return r }
        val cA = fark(a, sA); val cB = fark(b, sB); val per = h.y("Quarter").filter { it.isDigit() }.toIntOrNull()?.takeIf { it in 1..9 } ?: maxOf(cA.size, cB.size, 1)
        val n = maxOf(cA.size, cB.size)
            fun tam(l: List<Int>) = l + List(n - l.size) { 0 }
        return m.copy(durum = if (canli) 1 else 2, sEv = sA, sDep = sB, cEv = tam(cA), cDep = tam(cB), periyot = per, saat = h.y("RemainingPartialTime"))
    }
    private fun eListe(l: BLig, omur: Long) = JSONObject(Depo.metin("${EURO}v2/competitions/${kod(l)}/seasons/${kod(l)}$sezon/games?limit=500", omur)).liste("data").map { eMac(l, it) }
    private fun eDetay(m: BMac): BDetay {
        val j = JSONObject(Depo.metin("${EURO}v3/competitions/${kod(m.lig)}/seasons/${kod(m.lig)}$sezon/games/${m.id}/stats", if (m.bitti) 60 * DK else 0))
        fun oy(t: JSONObject) = t.liste("players").map { p -> val k = p.o("player"); val s = p.o("stats"); val sn = s.n("timePlayed")
            BOyuncu(kisiAd(k.o("person").y("name")), k.y("dorsal"), k.o("images").y("headshot"), mevki(k.y("positionName")), s.optBoolean("startFive"), "%d:%02d".format(sn / 60, sn % 60), s.n("points"), s.n("totalRebounds"), s.n("assistances"), "${s.n("fieldGoalsMade2")}/${s.n("fieldGoalsAttempted2")}", "${s.n("fieldGoalsMade3")}/${s.n("fieldGoalsAttempted3")}", "${s.n("freeThrowsMade")}/${s.n("freeThrowsAttempted")}", s.n("steals"), s.n("blocksFavour"), s.n("turnovers"), s.n("foulsCommited"), s.n("plusMinus"), s.n("valuation")) }.filter { it.sure != "0:00" }
        val a = j.o("local").o("total"); val b = j.o("road").o("total")
        fun i(ad: String, k: String) = Ista(ad, "${a.n(k)}", "${b.n(k)}")
            fun y(ad: String, k: String, d: String) = Ista(ad, oran(a.n(k), a.n(d)), oran(b.n(k), b.n(d)))
        return BDetay(m, kisiAd(j.o("local").o("coach").y("name")) to kisiAd(j.o("road").o("coach").y("name")), "", 0, oy(j.o("local")), oy(j.o("road")), if (a.n("points") + b.n("points") == 0) emptyList() else listOf(
            y("2 sayılık", "fieldGoalsMade2", "fieldGoalsAttempted2"), y("3 sayılık", "fieldGoalsMade3", "fieldGoalsAttempted3"), y("Serbest atış", "freeThrowsMade", "freeThrowsAttempted"), i("Ribaund", "totalRebounds"), i("Hücum ribaundu", "offensiveRebounds"), i("Asist", "assistances"), i("Top çalma", "steals"), i("Blok", "blocksFavour"), i("Top kaybı", "turnovers"), i("Faul", "foulsCommited"), i("Verimlilik", "valuation")))
    }
    private fun oran(a: Int, b: Int) = if (b == 0) "%0" else "%${Math.round(a * 100f / b)}"
    private fun ePuan(l: BLig): List<Pair<String, List<BSira>>> {
        val son = eListe(l, 5 * DK).filter { it.bitti }.maxOfOrNull { it.haftaSira } ?: 1
        val s = JSONObject(Depo.metin("${EURO}v3/competitions/${kod(l)}/seasons/${kod(l)}$sezon/rounds/$son/basicstandings", 10 * DK)).liste("teams").map { t ->
            t.y("groupName") to BSira(eTakim(l, t.o("club")), t.n("position"), t.n("gamesWon"), t.n("gamesLost"), t.n("pointsFor"), t.n("pointsAgainst"), 0, (t.optJSONArray("last5Form") ?: JSONArray()).let { a -> (0 until a.length()).map { Form(a.optString(it), "") } }, t.optBoolean("qualified")) }
        return if (l == BLig.EL) listOf("" to s.map { it.second }.sortedBy { it.sira }) else s.groupBy { it.first }.toSortedMap().map { (g, x) -> "$g Grubu" to x.map { it.second }.sortedBy { it.sira } }
    }
    private fun eLider(l: BLig): List<Krallik> {
        val j = JSONObject(Depo.metin("${EURO}v3/competitions/${kod(l)}/statistics/players/leaders?category=Score&SeasonCode=${kod(l)}$sezon&SeasonMode=Single&StatisticMode=PerGame&limit=15", 60 * DK))
        val AD = linkedMapOf("points" to "Sayı", "rebounds" to "Ribaund", "totalRebounds" to "Ribaund", "assists" to "Asist", "assistances" to "Asist", "steals" to "Top çalma", "blocks" to "Blok", "blocksFavour" to "Blok", "pir" to "Verimlilik", "valuation" to "Verimlilik", "score" to "Sayı")
        return AD.mapNotNull { (k, ad) -> j.optJSONArray(k)?.nesneler()?.takeIf { it.isNotEmpty() }?.let { x -> Krallik(ad, "", x.map { o -> val d = o.o("details"); KralSatir(kisiAd(d.y("name")), "%.1f".format(TR, o.optDouble("average", 0.0)), d.y("imageUrl") + "#/players/", "", kulup(d.o("team").y("name"))) }) } }.distinctBy { it.ad }
    }
    fun eKadro(t: BTakim): List<KadroOyuncu> = JSONArray(Depo.metin("${EURO}v2/competitions/${kod(t.lig)}/seasons/${kod(t.lig)}$sezon/clubs/${t.kod}/people", 12 * 60 * DK)).nesneler().filter { it.y("type") == "J" && it.optBoolean("active", true) }.map { p -> val k = p.o("person")
        val yas = zaman(k.y("birthDate")).let { if (it == 0L) 0 else ((System.currentTimeMillis() - it) / (365.25 * 86_400_000)).toInt() }
        KadroOyuncu(Kisi(0, kisiAd(k.y("name")), ""), p.y("dorsal").toIntOrNull() ?: 0, p.o("images").y("headshot"), mevki(p.y("positionName")), yas, Locale("", iki(k.o("country").y("code"))).getDisplayCountry(TR).replace("Amerika Birleşik Devletleri", "ABD").ifEmpty { k.o("country").y("name") }, "", k.n("height"), 0, 0, 0, 0) }.sortedBy { it.no }
    private fun iki(k: String) = Locale.getISOCountries().firstOrNull { runCatching { Locale("", it).isO3Country }.getOrDefault("") == k } ?: ""

    // ---- NBA
    private fun nTakim(t: JSONObject) = BTakim(BLig.NBA, t.y("teamId"), (t.y("teamCity") + " " + t.y("teamName")).trim(), t.y("teamTricode"), "https://cdn.nba.com/logos/nba/${t.y("teamId")}/global/L/logo.svg")
    private fun nSaat(s: String) = Regex("PT(\\d+)M(\\d+)").find(s)?.let { "${it.groupValues[1].toInt()}:${it.groupValues[2]}" } ?: ""
    private fun nMac(g: JSONObject): BMac {
        val a = g.o("homeTeam"); val b = g.o("awayTeam"); val d = when (g.n("gameStatus")) { 3 -> 2; 2 -> 1; else -> 0 }; val c = { t: JSONObject -> t.liste("periods").map { it.n("score") } }
        val yazi = g.y("gameStatusText"); val er = "PPD" in yazi || "Postponed" in yazi
        return BMac(BLig.NBA, g.y("gameId"), nTakim(a), nTakim(b), zaman(g.y("gameTimeUtc").ifEmpty { g.y("gameTimeUTC") }), if (er) 3 else d, a.sayi("score"), b.sayi("score"), if (d > 0) c(a).take(maxOf(4, g.n("period"))) else emptyList(), if (d > 0) c(b).take(maxOf(4, g.n("period"))) else emptyList(), g.n("period"), if ("Half" in yazi) "Devre" else nSaat(g.y("gameClock")), "", 0, g.o("arena").y("arenaName"))
    }
    private val DOGU_BATI = TimeZone.getTimeZone("America/New_York")
    private fun nGun(gun: String, omur: Long): List<Pair<BMac, JSONObject>> = JSONObject(Depo.metin("${NBA}games?date=$gun", omur) { Depo.sayfaVerisi(it, listOf("gameCardFeed")) }).o("gameCardFeed").liste("modules").flatMap { it.liste("cards") }.map { it.o("cardData") }.filter { it.y("gameId").isNotEmpty() }.map { nMac(it) to it }
    private fun nTarih(t: Long) = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = DOGU_BATI }.format(java.util.Date(t))
    /** Türkiye'deki bir gün, Amerika'da iki takvim gününe düşer. */
    private fun nba(gun: Long, omur: Long): List<BMac> { val son = gunEkle(gun, 1); return setOf(nTarih(gun), nTarih(son - 1)).flatMap { d -> nGun(d, if (d < nTarih(System.currentTimeMillis())) 6 * 60 * DK else omur) }.map { it.first }.filter { it.ts in gun until son }.distinctBy { it.id } }
    private fun nDetay(m: BMac): BDetay {
        val g = JSONObject(Depo.metin("${NBA}game/${m.dep.kisa.lowercase()}-vs-${m.ev.kisa.lowercase()}-${m.id}/box-score", if (m.bitti) 60 * DK else 0) { Depo.sayfaVerisi(it, listOf("game")) }).o("game"); val a = g.o("homeTeam"); val b = g.o("awayTeam")
        fun oy(t: JSONObject) = t.liste("players").map { p -> val s = p.o("statistics")
            BOyuncu(p.y("firstName") + " " + p.y("familyName"), p.y("jerseyNum"), "https://cdn.nba.com/headshots/nba/latest/260x190/${p.y("personId")}.png", mevki(p.y("position")), p.y("position").isNotEmpty(), s.y("minutes"), s.n("points"), s.n("reboundsTotal"), s.n("assists"), "${s.n("fieldGoalsMade") - s.n("threePointersMade")}/${s.n("fieldGoalsAttempted") - s.n("threePointersAttempted")}", "${s.n("threePointersMade")}/${s.n("threePointersAttempted")}", "${s.n("freeThrowsMade")}/${s.n("freeThrowsAttempted")}", s.n("steals"), s.n("blocks"), s.n("turnovers"), s.n("foulsPersonal"), s.n("plusMinusPoints"), null) }.filter { it.sure.any { c -> c in '1'..'9' } }
        val x = a.o("statistics"); val z = b.o("statistics")
            fun i(ad: String, k: String) = Ista(ad, "${x.n(k)}", "${z.n(k)}")
            fun y(ad: String, k: String, d: String) = Ista(ad, oran(x.n(k), x.n(d)), oran(z.n(k), z.n(d)))
        return BDetay(if (g.y("gameId").isEmpty()) m else nMac(g).copy(hafta = ""), "" to "", g.liste("officials").joinToString(", ") { it.y("name") }, g.n("attendance"), oy(a), oy(b), if (x.n("points") == 0) emptyList() else listOf(y("Şut", "fieldGoalsMade", "fieldGoalsAttempted"), y("3 sayılık", "threePointersMade", "threePointersAttempted"), y("Serbest atış", "freeThrowsMade", "freeThrowsAttempted"), i("Ribaund", "reboundsTotal"), i("Hücum ribaundu", "reboundsOffensive"), i("Asist", "assists"), i("Top çalma", "steals"), i("Blok", "blocks"), i("Top kaybı", "turnovers"), i("Faul", "foulsPersonal")))
    }
    private val DOGU = setOf("ATL", "BOS", "BKN", "CHA", "CHI", "CLE", "DET", "IND", "MIA", "MIL", "NYK", "ORL", "PHI", "TOR", "WAS")
    /** Site puan durumunu sayfaya koymuyor; galibiyet ve mağlubiyetler son günlerin maç kartlarından toplanır. */
    private fun nPuan(): List<Pair<String, List<BSira>>> {
        val son = HashMap<String, BSira>(); val simdi = System.currentTimeMillis()
        for (i in 0..8) { if (son.size >= 30) break
            for ((m, j) in nGun(nTarih(gunEkle(simdi, -i)), if (i == 0) 10 * DK else 6 * 60 * DK).sortedByDescending { it.first.ts }) for ((t, o) in listOf(m.ev to j.o("homeTeam"), m.dep to j.o("awayTeam"))) if (t.kod !in son && o.n("wins") + o.n("losses") > 0) son[t.kod] = BSira(t, 0, o.n("wins"), o.n("losses"), 0, 0, 0, emptyList()) }
        return listOf("Doğu" to true, "Batı" to false).map { (ad, d) -> ad to son.values.filter { (it.takim.kisa in DOGU) == d }.sortedWith(compareByDescending<BSira> { it.g.toFloat() / it.o }.thenByDescending { it.g }).mapIndexed { i, s -> s.copy(sira = i + 1, hak = i < 6) } }.filter { it.second.isNotEmpty() }
    }

    // ---- FIBA Şampiyonlar Ligi
    private fun akis(h: String): String { val s = StringBuilder(); val b = "self.__next_f.push([1,\""; var i = h.indexOf(b)
        while (i >= 0) { val k = i + b.length - 1; var e = k + 1; while (e < h.length && h[e] != '"') e += if (h[e] == '\\') 2 else 1; s.append(JSONArray("[" + h.substring(k, minOf(e + 1, h.length)) + "]").getString(0)); i = h.indexOf(b, e) }; return s.toString() }
    private fun parca(t: String, k: String): Any? { val i = t.indexOf(k); return if (i < 0) null else runCatching { JSONTokener(t.substring(i + k.indexOf(':') + 1)).nextValue() }.getOrNull() }
    private fun fLogo(o: String, y: String) = "https://assets.fiba.basketball/image/upload/d_.logoflag--light--organisation_$o.webp/w_160/f_auto/q_auto/.logoflag--light--organisation_$o--competition_$y"
    private fun fMac(g: JSONObject): BMac {
        val y = g.o("competition").y("competitionId")
            fun t(o: JSONObject, r: String) = BTakim(BLig.BCL, o.y("organisationId"), kulup(o.y("shortName").ifEmpty { r }), o.y("code"), if (o.n("organisationId") > 0) fLogo(o.y("organisationId"), y) else "")
        val a = g.n("teamAScore"); val b = g.n("teamBScore"); val c = g.optBoolean("isLive"); val bit = !c && g.y("statusCode") == "VALID" && a + b > 0; val r = g.o("round"); val per = g.y("currentPeriod")
        return BMac(BLig.BCL, g.y("gameId"), t(g.o("teamA"), "Belli değil"), t(g.o("teamB"), "Belli değil"), zaman(g.y("gameDateTimeUTC")), if (g.optBoolean("isPostponed")) 3 else if (c) 1 else if (bit) 2 else 0, a, b, emptyList(), emptyList(), per.filter { it.isDigit() }.toIntOrNull()?.let { if (per.startsWith("O")) 4 + it else it } ?: 0, g.y("chrono"),
            when (r.y("roundName")) { "Regular Season" -> "Normal sezon"; "Play-ins" -> "Play-in"; "Round of 16" -> "Son 16"; "Quarter-Finals" -> "Çeyrek final"; "Semi-Finals" -> "Yarı final"; "3rd Place Game" -> "Üçüncülük"; else -> r.y("roundName") }, r.n("roundOrder"), g.y("venueName"), g.y("groupPairingCode"), !g.optBoolean("hasTimeGameDateTime", true))
    }
    private fun fListe(omur: Long) = JSONObject(Depo.metin("${FIBA}games", omur) { h -> JSONObject().put("g", parca(akis(h), "\"games\":[{\"gameId\"") ?: error("Sayfa değişmiş")).toString() }).liste("g").map(::fMac).filter { it.ts > 0 }
    private fun fDetay(m: BMac): BDetay {
        val j = JSONObject(Depo.metin("${FIBA}games/${m.id}-${m.ev.kisa}-${m.dep.kisa}", if (m.bitti) 60 * DK else 0) { h -> val t = akis(h); JSONObject().put("a", parca(t, "\"playersTeamA\":")).put("b", parca(t, "\"playersTeamB\":")).put("d", parca(t, "\"gameDetails\":")).toString() })
        val c = j.o("d").liste("c")
            fun tk(t: BTakim) = c.firstOrNull { it.y("Id") == "T_${t.kod}" } ?: JSONObject()
        fun oy(l: List<JSONObject>, t: JSONObject): List<BOyuncu> { val k = l.associateBy { "P_" + it.y("personId") }
            return t.liste("Children").mapNotNull { x -> val s = x.o("Stats"); val p = k[x.y("Id")] ?: return@mapNotNull null; if (!s.optBoolean("HasPlayed")) null else BOyuncu(p.y("firstName") + " " + p.y("lastName"), p.y("uniformNumber"), "", mevki(p.y("position")), s.optBoolean("Starter"), s.y("TP"), s.n("PTS"), s.n("REB"), s.n("AS"), "${s.n("FG2M")}/${s.n("FG2A")}", "${s.n("FG3M")}/${s.n("FG3A")}", "${s.n("FTM")}/${s.n("FTA")}", s.n("ST"), s.n("BS"), s.n("TO"), s.n("PF"), s.n("PM"), s.n("EFF")) } }
        val a = tk(m.ev); val b = tk(m.dep); val x = oy(j.liste("a"), a); val z = oy(j.liste("b"), b); val c1 = a.liste("Periods").map { it.n("Score") }; val c2 = b.liste("Periods").map { it.n("Score") }
        fun t(ad: String, f: (BOyuncu) -> Int) = Ista(ad, "${x.sumOf(f)}", "${z.sumOf(f)}")
            fun or(ad: String, f: (BOyuncu) -> String): Ista { fun h(l: List<BOyuncu>) = oran(l.sumOf { f(it).substringBefore('/').toInt() }, l.sumOf { f(it).substringAfter('/').toInt() })
            return Ista(ad, h(x), h(z)) }
        return BDetay(m.copy(cEv = c1, cDep = c2, sEv = if (m.canli) a.n("Score") else m.sEv, sDep = if (m.canli) b.n("Score") else m.sDep), "" to "", "", 0, x, z, if (x.isEmpty()) emptyList() else listOf(or("2 sayılık") { it.iki }, or("3 sayılık") { it.uc }, or("Serbest atış") { it.sa }, t("Ribaund") { it.rib }, t("Asist") { it.ast }, t("Top çalma") { it.tc }, t("Blok") { it.blk }, t("Top kaybı") { it.tk }, t("Faul") { it.faul }))
    }
    private fun hesapla(l: List<BMac>): List<BSira> = l.filter { it.bitti && it.skorlu }.flatMap { listOf(Triple(it.ev, it.sEv!!, it.sDep!!) to it.ts, Triple(it.dep, it.sDep, it.sEv) to it.ts) }.groupBy { it.first.first.kod }.values.map { x ->
        val s = x.sortedBy { it.second }.map { it.first }; val g = s.count { it.second > it.third }; BSira(s[0].first, 0, g, s.size - g, s.sumOf { it.second }, s.sumOf { it.third }, g + s.size, s.takeLast(5).map { Form(if (it.second > it.third) "W" else "L", "") }) }
        .sortedWith(compareByDescending<BSira> { it.p }.thenByDescending { it.av }).mapIndexed { i, s -> s.copy(sira = i + 1) }

    // ---- Basketbol Süper Ligi
    private const val BSL = "basketbol-super-ligi"
    private fun bMac(m: Mac) = BMac(BLig.BSL, "${m.id}", bT(m.ev), bT(m.dep), m.ts, if (m.canli) 1 else if (m.bitti) 2 else if (m.durum == "postponed") 3 else 0, m.skorEv, m.skorDep, emptyList(), emptyList(), 0, "", "${m.hafta}. hafta", m.hafta)
    private fun bT(t: Takim) = BTakim(BLig.BSL, "${t.id}", kulup(t.ad.replace(Regex(" (Spor Kulübü|Basketbol|Jimnastik Kulübü|Beko)\\b.*"), "")), t.kisa, t.logo)
    private fun bBilgi() = Depo.ligSayfa(BSL)
    private fun bHafta(b: LigBilgi, h: Hafta, omur: Long) = Depo.haftaAl(b, h, omur).map(::bMac)
    private fun bGun(gun: Long, omur: Long): List<BMac> { val p = bBilgi(); val b = Coz.ligBilgi(p) ?: return emptyList(); val son = gunEkle(gun, 1)
        val r = p.o("data").liste("general").firstOrNull()?.o("stage")?.liste("rounds").orEmpty().filter { zaman(it.y("firstMatchDate")) - 86_400_000 < son && zaman(it.y("lastMatchDate")) + 86_400_000 > gun }.map { it.n("id") }
        return b.haftalar.filter { it.no in r }.flatMap { bHafta(b, it, omur) }.filter { it.ts in gun until son }.distinctBy { it.id } }
    /** Federasyon sayfasındaki sıkıştırılmış veri: sayılar dizideki yerleri gösterir. */
    private fun nuxt(h: String): String { val b = h.indexOf("__NUXT_DATA__"); val i = h.indexOf('>', b) + 1; val a = JSONArray(h.substring(i, h.indexOf("</script>", i)))
        fun r(n: Int, d: Int): Any? { if (n < 0 || d > 12) return JSONObject.NULL; return when (val v = a.opt(n)) { is JSONObject -> JSONObject().also { o -> v.keys().forEach { k -> o.put(k, r(v.optInt(k, -1), d + 1)) } }
            is JSONArray -> if (v.opt(0) is String) r(v.optInt(1, -1), d + 1) else JSONArray().also { o -> for (k in 0 until v.length()) o.put(r(v.optInt(k, -1), d + 1)) }; else -> v } }
        val kok = a.getJSONObject(if (a.opt(0) is JSONArray) a.getJSONArray(0).optInt(1) else 0); val d = a.opt(kok.getInt("data")).let { if (it is JSONArray) a.getJSONObject(it.optInt(1)) else it as JSONObject }
        val k = d.keys().asSequence().first { "leaders" in it }; return (r(d.getInt(k), 0) as JSONObject).toString() }
    private fun bLider() = listOf("sayi" to "Sayı", "ribaund" to "Ribaund", "asist" to "Asist", "top-calma" to "Top çalma", "blok" to "Blok", "verimlilik" to "Verimlilik").mapNotNull { (y, ad) -> runCatching {
        val j = JSONObject(Depo.metin("${TBF}ligler/bsl-$sezon-${sezon + 1}/liderler/$y", 3 * 60 * DK, ::nuxt)); Krallik(ad, "", j.o("data").liste("avg").map { KralSatir(it.y("oyuncuAdi"), "%.1f".format(TR, it.optDouble("grup", 0.0)), it.y("fotograf") + "#/players/", "", bas(it.y("takimAdi"), TR)) }) }.getOrNull()?.takeIf { it.satir.isNotEmpty() } }

    // ---- ortak kapı (hepsi arka planda çağrılır)
    fun gun(l: BLig, gun: Long, omur: Long): List<BMac> { val son = gunEkle(gun, 1)
        return when (l) { BLig.NBA -> nba(gun, omur); BLig.EL, BLig.EC -> eListe(l, maxOf(omur, 3 * DK)).filter { it.ts in gun until son }.map(::eCanli); BLig.BCL -> fListe(maxOf(omur, DK / 2)).filter { it.ts in gun until son }; BLig.BSL -> bGun(gun, omur) }.sortedBy { it.ts } }
    fun tek(m: BMac): BMac = when (m.lig) { BLig.NBA -> nGun(nTarih(m.ts), 0).firstOrNull { it.first.id == m.id }?.first; BLig.EL, BLig.EC -> eCanli(eListe(m.lig, 3 * DK).firstOrNull { it.id == m.id } ?: m); BLig.BCL -> fListe(0).firstOrNull { it.id == m.id }; BLig.BSL -> bGun(gunBasi(m.ts), 0).firstOrNull { it.id == m.id } } ?: m
    fun detay(m0: BMac): BDetay { val m = if (m0.bitti) m0 else tek(m0); return when (m.lig) { BLig.NBA -> nDetay(m); BLig.EL, BLig.EC -> if (m.durum == 0) BDetay(m, "" to "", "", 0, emptyList(), emptyList(), emptyList()) else eDetay(m); BLig.BCL -> fDetay(m); BLig.BSL -> BDetay(m, "" to "", "", 0, emptyList(), emptyList(), emptyList()) } }
    fun puan(l: BLig): List<Pair<String, List<BSira>>> = when (l) {
        BLig.EL, BLig.EC -> ePuan(l); BLig.NBA -> nPuan()
        BLig.BCL -> fListe(5 * DK).filter { it.grup.isNotEmpty() && it.hafta == "Normal sezon" }.groupBy { it.grup }.toSortedMap().map { (g, x) -> "$g Grubu" to hesapla(x) }
        BLig.BSL -> listOf("" to Coz.ligBilgi(bBilgi())?.genel.orEmpty().map { BSira(bT(it.takim), it.sira, it.g, it.m, it.at, it.ye, it.p, it.form) })
    }
    /** Sezonun bütün maçları; NBA'de gün gün bakılır. */
    fun sezonMaclari(l: BLig): List<BMac> = when (l) { BLig.EL, BLig.EC -> eListe(l, 3 * DK).map(::eCanli); BLig.BCL -> fListe(DK); else -> emptyList() }.sortedBy { it.ts }
    fun bslHaftalar(): LigBilgi? = Coz.ligBilgi(bBilgi())
    fun bslHafta(b: LigBilgi, h: Hafta) = bHafta(b, h, DK).sortedBy { it.ts }
    fun lider(l: BLig) = when (l) { BLig.EL, BLig.EC -> eLider(l); BLig.BSL -> bLider(); else -> emptyList() }
    fun takimMaclari(t: BTakim): List<BMac> = if (t.lig == BLig.BSL) Depo.takimMaclariAl(t.kod.toInt(), 3 * DK).map(::bMac) else sezonMaclari(t.lig).filter { it.ev.kod == t.kod || it.dep.kod == t.kod }
    /** Bildirim için: önümüzdeki iki günde favori takımların maçları. */
    fun yaklasan(): List<BMac> { val t = System.currentTimeMillis(); return BLig.entries.filter { it != BLig.NBA || Depo.bFav.any { f -> f.startsWith("NBA") } }.flatMap { l -> (0..1).flatMap { g -> runCatching { gun(l, gunBasi(gunEkle(t, g)), 30 * DK) }.getOrDefault(emptyList()) } }.distinctBy { it.lig to it.id }.filter { bFavori(it.ev) || bFavori(it.dep) } }
}

fun periyotYazi(m: BMac): String = when { m.saat == "Devre" -> "Devre"; m.periyot <= 0 -> "Canlı"; m.periyot <= 4 -> "${m.periyot}. çeyrek"; m.periyot == 5 -> "Uzatma"; else -> "${m.periyot - 4}. uzatma" }
