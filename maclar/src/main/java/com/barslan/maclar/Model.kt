package com.barslan.maclar

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

val TR = Locale("tr", "TR")
private val UTC = TimeZone.getTimeZone("UTC")

data class Takim(val id: Int, val ad: String, val kisa: String, val logo: String, val slug: String)
data class Lig(val id: Int, val ad: String, val slug: String, val logo: String, val ulke: String, val basket: Boolean = false)
data class Mac(
    val id: Int, val ev: Takim, val dep: Takim, val durum: String, val ts: Long, val skorEv: Int?, val skorDep: Int?,
    val iyEv: Int?, val iyDep: Int?, val lig: Lig?, val hafta: Int, val ilkBas: Long, val ikinciBas: Long, val detay: Boolean, val dakika: Int = 0, val not: String = "",
) {
    val canli get() = durum == "firstHalf" || durum == "halfTime" || durum == "secondHalf" || durum == "extraTime" || durum == "live"
    val bitti get() = durum == "matchEnded" || durum == "decided"
    val baslamadi get() = !canli && !bitti
    /** Saati açıklanmamış maç gece yarısı (UTC) olarak gelir; Avrupa liglerinde o saatte maç olmaz. */
    val saatsiz get() = durum == "preMatch" && ts % 86_400_000L == 0L && (lig == null || lig.slug.startsWith(Hesap.ON) || LIGLER.any { it.id == lig.id || it.slug == lig.slug })
    val skorlu get() = (canli || bitti) && skorEv != null && skorDep != null
}
data class LigMac(val lig: Lig, val maclar: List<Mac>)

enum class Tur { GOL, PENALTI, KENDI, IPTAL, SARI, IKINCI_SARI, KIRMIZI, DEGISIM, VAR, SERI }
data class Kisi(val id: Int, val ad: String, val slug: String)
data class Olay(val tur: Tur, val ev: Boolean, val dk: Int, val sira: Int, val devre: Int, val kisi: Kisi?, val diger: Kisi?, val not: String, val gordu: Boolean = true)
data class Oyuncu(val kisi: Kisi, val no: Int, val foto: String, val yer: Int, val mevki: String, val ilk: Boolean)
data class Dizilis(val duzen: String, val hoca: String, val oyuncular: List<Oyuncu>)
data class Ista(val ad: String, val ev: String, val dep: String)
data class Detay(
    val mac: Mac, val stat: String, val hakemler: List<Pair<String, String>>, val olaylar: List<Olay>, val ev: Dizilis, val dep: Dizilis,
    val ista: List<Ista>, val gecmis: List<Mac>, val bitis: String, val penEv: Int?, val penDep: Int?,
)

data class Form(val harf: String, val yazi: String)
data class Sira(val takim: Takim, val sira: Int, val degisim: Int, val o: Int, val g: Int, val b: Int, val m: Int, val at: Int, val ye: Int, val av: Int, val p: Int, val form: List<Form>, val hak: String, val hakAd: String, val grup: String = "")
data class Hafta(val no: Int, val asama: Int, val ad: String, val simdi: Boolean)
data class LigBilgi(val lig: Int, val sezon: Int, val sezonAd: String, val genel: List<Sira>, val ic: List<Sira>, val dis: List<Sira>, val haftalar: List<Hafta>, val takimlar: List<Takim>)
data class Krallik(val ad: String, val birim: String, val satir: List<KralSatir>)
data class KralSatir(val ad: String, val sayi: String, val resim: String, val slug: String, val alt: String = "")
data class KadroOyuncu(val kisi: Kisi, val no: Int, val foto: String, val mevki: String, val yas: Int, val ulke: String, val bayrak: String, val mac: Int, val gol: Int, val asist: Int, val sari: Int, val kirmizi: Int)
data class OyuncuBilgi(val ad: String, val foto: String, val no: Int, val yas: Int, val ulke: String, val bayrak: String, val mevki: String, val takim: Takim?, val sezonlar: List<SezonIsta>, val dogum: String = "",
    val yer: String = "", val sozlesme: String = "", val kariyer: List<Triple<String, String, String>> = emptyList())
data class SezonIsta(val ad: String, val lig: String, val takim: String, val logo: String, val ozet: List<Pair<String, String>>, val gruplar: List<Pair<String, List<Pair<String, String>>>>)

// ---- JSON yardımcıları: alan yoksa ya da null ise boş döner
fun JSONObject.y(k: String): String = if (isNull(k)) "" else optString(k).trim().let { if (it == "\$undefined") "" else it }
fun JSONObject.n(k: String): Int = if (isNull(k)) 0 else optDouble(k, 0.0).let { if (it.isNaN()) 0 else it.toInt() }
fun JSONObject.sayi(k: String): Int? = if (isNull(k)) null else optInt(k)
fun JSONObject.o(k: String): JSONObject = optJSONObject(k) ?: BOS
fun JSONObject.liste(k: String): List<JSONObject> = optJSONArray(k).nesneler()
fun JSONArray?.nesneler(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
private val BOS = JSONObject()

fun zaman(s: String): Long {
    if (s.length < 16) return 0
    return runCatching { SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = UTC }.parse(if (s.length < 19) s.take(16) + ":00" else s.take(19))!!.time }.getOrDefault(0)
}

object Coz {
    /** Eski kayıtlarda takım adları kulübün tam adıyla geliyor; ekranda kısa hâli yeter. */
    fun takimAd(s: String) = s.replace(Regex("^(Corendon|Tümosan|Arca|Eminevim|Fibabanka|Hesap\\.com) "), "").replace("Amed Sportif Faaliyetler", "Amedspor").replace(Regex("\\s+"), " ").trim()

    fun takim(j: JSONObject) = Takim(j.n("id"), takimAd(j.y("name")), j.y("abbreviation"), Logolar.sec(j.n("id"), j.y("logo")), j.y("rewriteId"))
    fun lig(j: JSONObject) = Lig(j.n("id"), LIG_AD[Hesap.asil(j.n("id"))] ?: j.y("name"), Hesap.adres(j.n("id")) ?: j.y("rewriteId"), Logolar.lig(Hesap.asil(j.n("id"))) ?: Hesap.logo(j.n("id")) ?: j.y("logo"), j.o("country").y("name"), j.n("sportId") == 23)
    fun mac(j: JSONObject, lig: Lig? = null): Mac {
        val s = j.o("score")
        return Mac(
            j.n("matchId").let { if (it > 0) it else j.n("id") }, takim(j.o("homeTeam")), takim(j.o("awayTeam")), j.y("liteMatchStatus"), zaman(j.y("matchDate")),
            s.sayi("homeScore"), s.sayi("awayScore"), s.sayi("homeScoreHalf"), s.sayi("awayScoreHalf"), lig ?: j.optJSONObject("league")?.let(::lig), j.n("round"),
            zaman(j.y("firstHalfStarted")), zaman(j.y("secondHalfStarted")), j.optBoolean("viewDetail", false), j.n("matchTime"),
        )
    }
    fun gun(kok: JSONObject): List<LigMac> = kok.o("Data").liste("scores").mapNotNull { g ->
        val l = lig(g.o("league")); val m = g.liste("matches").map { mac(it, l) }.sortedBy { it.ts }
        if (m.isEmpty()) null else LigMac(l, m)
    }

    private fun kisi(j: JSONObject?): Kisi? = j?.let { if (it.y("name").isEmpty()) null else Kisi(it.n("id"), it.y("name"), it.y("rewriteId")) }
    private val DEVRE = listOf("firstHalf", "secondHalf", "extraFirstHalf", "extraSecondHalf", "shootOut")

    fun olaylar(j: JSONObject): List<Olay> = DEVRE.flatMapIndexed { d, ad ->
        j.liste(ad).mapNotNull { e ->
            val iptal = e.optBoolean("cancelledByVAR", false)
            val tur = when (e.y("type")) {
                "Goal" -> if (iptal) Tur.IPTAL else Tur.GOL
                "Penalty" -> if (iptal) Tur.IPTAL else Tur.PENALTI
                "Own" -> if (iptal) Tur.IPTAL else Tur.KENDI
                "Yellow" -> Tur.SARI
                "Red" -> if (e.y("cardType") == "SecondYellow") Tur.IKINCI_SARI else Tur.KIRMIZI
                "Substitution" -> Tur.DEGISIM
                "VarCheck" -> Tur.VAR
                "ShootOutPenalties" -> Tur.SERI
                else -> return@mapNotNull null
            }
            // Kaynak golü atan oyuncunun değil, golün yazıldığı takımın tarafını verir
            val ev = e.y("eventTeamSide") == "Home"
            val (a, b) = when (tur) {
                Tur.DEGISIM -> kisi(e.optJSONObject("playerOn")) to kisi(e.optJSONObject("playerOff"))
                Tur.GOL, Tur.PENALTI, Tur.KENDI, Tur.IPTAL, Tur.SERI -> kisi(e.optJSONObject("goalPlayer")) to kisi(e.optJSONObject("assistPlayer"))
                else -> kisi(e.optJSONObject("player")) to null
            }
            Olay(tur, ev, e.n("officialTime"), e.n("minute") * 60 + e.n("second") + e.n("allPenaltyOrder"), d, a, b, if (tur == Tur.VAR) e.y("description") else "", e.y("outcome").let { it.isEmpty() || it == "Scored" })
        }
    }.sortedWith(compareBy({ it.devre }, { it.sira }))

    private fun dizilis(l: JSONObject, t: String, hoca: String) = Dizilis(l.y("${t}TeamFormation"), l.y("${t}TeamManager").ifEmpty { hoca }, l.liste("${t}TeamLineUp").mapNotNull { p ->
        val k = kisi(p.optJSONObject("player")) ?: return@mapNotNull null
        Oyuncu(k, p.n("no"), p.o("player").y("playerImage"), p.n("formationPlace"), p.y("mission"), p.y("status") == "Start")
    })
    private val HAKEM = linkedMapOf("Main" to "Hakem", "Assistant Referee 1" to "1. yardımcı", "Assistant Referee 2" to "2. yardımcı", "Fourth official" to "4. hakem", "Video Assistant Referee" to "VAR", "Assistant VAR Official" to "AVAR")

    fun detay(j: JSONObject): Detay? {
        val m = j.optJSONObject("match") ?: return null
        val sezon = m.o("season"); val org = sezon.o("organization")
        val lig = Lig(org.n("id"), org.y("name"), org.y("rewriteId"), org.y("logo"), "", org.n("sportId") == 23)
        val ol = olaylar(j.o("matchEvent")); val seri = ol.filter { it.tur == Tur.SERI }
        val h = m.liste("referees").associate { it.y("type") to (it.y("firstName") + " " + it.y("lastName")).trim() }
        val l = j.o("lineUps"); val mac = mac(m, lig)
        return Detay(
            mac, m.y("venue"), HAKEM.mapNotNull { (k, ad) -> h[k]?.takeIf { it.isNotEmpty() }?.let { ad to it } }, ol,
            dizilis(l, "home", m.y("homeTeamManager")), dizilis(l, "away", m.y("awayTeamManager")),
            j.o("matchTeamStat").liste("teamStat").map { Ista(it.y("caption"), it.y("homeTeamValue"), it.y("awayTeamValue")) },
            j.liste("previousFixture").map { mac(it) }.filter { it.id != mac.id && it.skorlu }.sortedByDescending { it.ts }, m.y("matchEndStatus"),
            if (seri.isEmpty()) null else seri.count { it.ev && it.gordu }, if (seri.isEmpty()) null else seri.count { !it.ev && it.gordu },
        )
    }

    private fun sira(j: JSONObject) = Sira(
        takim(j.o("team")), j.n("position"), j.n("position_change"), j.n("played"), j.n("won"), j.n("draw"), j.n("lost"), j.n("goals_scored"), j.n("goals_against"), j.n("goals_average"), j.n("point"),
        j.liste("lastMatches").map { Form(it.y("displayText"), "${takimAd(it.y("homeTeamName"))} ${it.n("homeTeamScore")}-${it.n("awayTeamScore")} ${takimAd(it.y("awayTeamName"))}") },
        j.o("qualification").y("qualify"), j.o("qualification").y("description"), j.o("stage").y("name").replace("Group ", "").replace("League ", "Lig "),
    )
    fun ligBilgi(p: JSONObject): LigBilgi? {
        val o = p.optJSONObject("orgData") ?: return null; val d = p.optJSONObject("data") ?: BOS; val r = o.o("activeRound")
        return LigBilgi(
            o.o("activeOrganization").n("id"), o.o("activeSeason").n("id"), o.o("activeSeason").y("name").removePrefix("Season "),
            d.liste("general").filter { "3rds" !in it.toString() }.map(::sira), d.liste("home").map(::sira), d.liste("away").map(::sira),
            o.liste("rounds").map { Hafta(it.n("round"), it.n("stageId"), it.y("weekName").replace(Regex(" \\((Regular Season|Normal Sezon)\\)"), "").replace("(Round of 16)", "(Son 16)"), it.optBoolean("currentWeekForFixture") || (it.n("round") == r.n("round") && it.n("stageId") == r.n("stageId"))) },
            p.liste("teams").map(::takim),
        ).takeIf { it.lig > 0 }
    }
    fun krallik(l: List<JSONObject>) = l.filter { it.y("caption").isNotEmpty() }.map { k ->
        Krallik(k.y("caption").replace("Assist Krallığı", "Asist Krallığı").replace("Disiplin", "En Çok Kart"), k.y("columnName"), k.liste("detail").map { KralSatir(it.y("name"), it.y("count"), it.y("image"), it.y("rewriteId")) })
    }.filter { it.satir.isNotEmpty() }
    fun kadro(p: JSONObject) = p.liste("data").map {
        KadroOyuncu(Kisi(it.n("id"), it.y("name"), it.y("rewriteId")), it.n("no"), it.y("imageUrl"), it.y("position"), it.n("age"), it.o("countryObj").y("name"), it.o("countryObj").y("flag"), it.n("appearances"), it.n("goal"), it.n("assist"), it.n("yellowCard"), it.n("redCard"))
    }
    private fun ikili(l: List<JSONObject>) = l.map { it.y("type") to it.y("value") }
    fun oyuncu(p: JSONObject): OyuncuBilgi? {
        val k = p.optJSONObject("player") ?: return null; val o = k.optJSONObject("player") ?: return null
        return OyuncuBilgi(
            o.y("name"), o.y("playerImage"), o.n("no"), o.n("age"), o.o("country").y("name"), o.o("country").y("flag"),
            when (o.y("position")) { "Goalkeeper" -> "Kaleci"; "Defender" -> "Defans"; "Midfielder" -> "Orta saha"; "Forward", "Striker" -> "Forvet"; else -> "" },
            k.optJSONObject("currentTeam")?.let(::takim)?.takeIf { it.id > 0 },
            k.liste("seasonalInformation").map { s ->
                val si = s.o("seasonItem"); val st = s.o("statistic")
                SezonIsta(si.y("name").removePrefix("Season "), si.o("organization").y("name"), takimAd(s.o("teamItem").y("name")), s.o("teamItem").y("logo"), ikili(s.o("profile").liste("profile")),
                    listOf("attack" to "Hücum", "teamPlay" to "Takım oyunu", "defense" to "Savunma", "discipline" to "Disiplin").map { (a, b) -> b to ikili(st.liste(a)) }.filter { it.second.isNotEmpty() })
            }.sortedWith(compareByDescending<SezonIsta> { it.ad }.thenByDescending { it.ozet.firstOrNull { o -> o.first == "Oynanan Maç" }?.second?.toIntOrNull() ?: 0 }),
            o.y("birthDate").take(10),
        )
    }
}

// ---- Dizilişin sahadaki sıraları (forma yeri numarası veri kaynağının kendi düzeni)
private val SAHA = mapOf(
    "442" to "1|2 5 6 3|7 4 8 11|10 9", "41212" to "1|2 5 6 3|4|7 11|8|10 9", "433" to "1|2 5 6 3|7 4 8|10 9 11", "4411" to "1|2 5 6 3|7 4 8 11|10|9",
    "4141" to "1|2 5 6 3|4|7 8 10 11|9", "4231" to "1|2 5 6 3|8 4|7 10 11|9", "4321" to "1|2 5 6 3|8 4 7|10 11|9", "532" to "1|2 6 5 4 3|7 8 11|10 9",
    "541" to "1|2 6 5 4 3|7 8 10 11|9", "352" to "1|6 5 4|2 7 11 8 3|10 9", "343" to "1|6 5 4|2 7 8 3|10 9 11", "4222" to "1|2 5 6 3|4 8|7 11|10 9",
    "3511" to "1|6 5 4|2 7 11 8 3|10|9", "3421" to "1|6 5 4|2 7 8 3|10 11|9", "3412" to "1|6 5 4|2 7 8 3|9|10 11", "3142" to "1|5 4 6|8|2 7 11 3|9 10", "4132" to "1|2 5 6 3|4|7 8 11|9 10",
)
/** Kaleden forvete sıralar; her sıra sağ kanattan sola. */
fun sahaSiralari(d: Dizilis): List<List<Oyuncu>> {
    val ilk = d.oyuncular.filter { it.ilk }; val yer = ilk.associateBy { it.yer }
    SAHA[d.duzen]?.let { t -> val s = t.split("|").map { r -> r.split(" ").mapNotNull { yer[it.toInt()] } }; if (s.sumOf { it.size } == ilk.size) return s.filter { it.isNotEmpty() } }
    val sirali = ilk.sortedWith(compareBy({ listOf("Goalkeeper", "Defender", "Midfielder", "Striker").indexOf(it.mevki) }, { it.yer }))
    val say = d.duzen.mapNotNull { it.digitToIntOrNull() }
    if (say.sum() + 1 == sirali.size) { var i = 1; return listOf(sirali.take(1)) + say.map { n -> sirali.subList(i, i + n).also { i += n } } }
    return sirali.groupBy { it.mevki }.values.toList()
}

fun soyad(ad: String): String {
    val p = ad.split(" ").filter { it.isNotEmpty() }; if (p.size < 2) return ad
    val son = p.last(); val on = p[p.size - 2].lowercase(TR)
    return if (p.size > 2 && on in setOf("de", "da", "dos", "van", "der", "el", "al", "bin", "di", "le", "la", "den", "von")) p[p.size - 2] + " " + son else son
}

// ---- Tarih ve durum yazıları
fun gunBasi(t: Long): Long = Calendar.getInstance().apply { timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
fun gunEkle(t: Long, n: Int): Long = Calendar.getInstance().apply { timeInMillis = t; add(Calendar.DAY_OF_YEAR, n) }.timeInMillis
fun bic(t: Long, k: String): String = SimpleDateFormat(k, TR).format(Date(t))
fun saat(t: Long) = bic(t, "HH:mm")
fun gunYazi(t: Long, simdi: Long = System.currentTimeMillis()): String = when (gunBasi(t)) {
    gunBasi(simdi) -> "Bugün"; gunBasi(gunEkle(simdi, 1)) -> "Yarın"; gunBasi(gunEkle(simdi, -1)) -> "Dün"
    else -> bic(t, if (bic(t, "yyyy") == bic(simdi, "yyyy") || kotlin.math.abs(t - simdi) < 200L * 86_400_000) "d MMM EEE" else "d MMM yyyy")
}
fun dakikaYazi(m: Mac, simdi: Long): String {
    if (m.dakika > 0 && m.durum != "halfTime") return if (m.durum == "firstHalf" && m.dakika > 45) "45+${m.dakika - 45}'" else if (m.durum == "secondHalf" && m.dakika > 90) "90+${m.dakika - 90}'" else "${m.dakika}'"
    return when (m.durum) {
        "firstHalf" -> if (m.ilkBas > 0) ((simdi - m.ilkBas) / 60_000 + 1).coerceAtLeast(1).let { if (it > 45) "45+" else "$it'" } else "1Y"
        "secondHalf" -> if (m.ikinciBas > 0) ((simdi - m.ikinciBas) / 60_000 + 46).coerceAtLeast(46).let { if (it > 90) "90+" else "$it'" } else "2Y"
        "halfTime" -> "İY"; "extraTime" -> "UZ"; "live" -> "Canlı"; else -> ""
    }
}
fun durumYazi(m: Mac, simdi: Long): String = when {
    m.canli -> dakikaYazi(m, simdi); m.durum == "matchEnded" -> "MS"; m.durum == "decided" -> "Hük."
    m.durum == "postponed" -> "Ert."; m.durum == "canceled" -> "İptal"; m.saatsiz -> "Saat ?"; else -> saat(m.ts)
}
