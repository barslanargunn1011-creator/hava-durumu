package com.barslan.maclar

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

/** Veri beinsports.com.tr'nin herkese açık sayfalarından gelir; belgelenmemiştir, habersiz değişebilir. */
const val SITE = "https://beinsports.com.tr"
const val KIMLIK = "BurakMaclar/1.0 (kisisel Android uygulamasi)"

object Depo {
    private lateinit var sp: SharedPreferences
    private lateinit var klasor: File

    var favoriler by mutableStateOf<List<Takim>>(emptyList()); private set
    var ligler by mutableStateOf<Set<Int>>(emptySet()); private set
    var tema by mutableStateOf(0); private set // 0 telefona göre, 1 açık, 2 koyu
    var bGol by mutableStateOf(true); private set
    var bBasla by mutableStateOf(true); private set
    var bBitti by mutableStateOf(true); private set
    var bKart by mutableStateOf(true); private set

    fun kur(c: Context) {
        if (::sp.isInitialized) return
        sp = c.applicationContext.getSharedPreferences("maclar", 0); klasor = File(c.cacheDir, "veri").apply { mkdirs() }
        favoriler = runCatching { JSONArray(sp.getString("fav", null) ?: ILK).nesneler().map { Coz.takim(it) } }.getOrDefault(emptyList())
        ligler = (sp.getStringSet("lig", null) ?: setOf("18")).mapNotNull { it.toIntOrNull() }.toSet()
        tema = sp.getInt("tema", 0); bGol = sp.getBoolean("bGol", true); bBasla = sp.getBoolean("bBasla", true); bBitti = sp.getBoolean("bBitti", true); bKart = sp.getBoolean("bKart", true)
    }
    private const val ILK = """[{"id":439,"name":"Beşiktaş","abbreviation":"BJK","logo":"https://media03.tr.beinsports.com/img/teams/1/F439.png","rewriteId":"besiktas"}]"""

    fun favori(id: Int) = favoriler.any { it.id == id }
    fun favoriDegis(c: Context, t: Takim) {
        favoriler = if (favori(t.id)) favoriler.filter { it.id != t.id } else favoriler + t
        sp.edit().putString("fav", JSONArray(favoriler.map { JSONObject().put("id", it.id).put("name", it.ad).put("abbreviation", it.kisa).put("logo", it.logo).put("rewriteId", it.slug) }).toString()).apply()
        Planci.simdi(c)
    }
    fun ligDegis(id: Int) { ligler = if (id in ligler) ligler - id else ligler + id; sp.edit().putStringSet("lig", ligler.map { "$it" }.toSet()).apply() }
    fun temaSec(i: Int) { tema = i; sp.edit().putInt("tema", i).apply() }
    fun bildirim(k: String, v: Boolean) { when (k) { "bGol" -> bGol = v; "bBasla" -> bBasla = v; "bBitti" -> bBitti = v; "bKart" -> bKart = v }; sp.edit().putBoolean(k, v).apply() }
    val bildirimVar get() = bGol || bBasla || bBitti || bKart
    fun izinSoruldu(): Boolean = sp.getBoolean("izin", false).also { if (!it) sp.edit().putBoolean("izin", true).apply() }

    // ---- ağ ve saklama
    private fun cek(yol: String): String {
        val c = URL(SITE + yol).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", KIMLIK)
        try { if (c.responseCode != 200) error("HTTP ${c.responseCode}"); return c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }
    private val GOVDE = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    /** Sayfanın içindeki veri; menü ve reklam bölümleri atılır. */
    private fun sayfa(yol: String): String {
        val j = JSONObject(GOVDE.find(cek(yol))?.groupValues?.get(1) ?: error("Sayfa değişmiş")).getJSONObject("props").getJSONObject("pageProps")
        for (k in listOf("layout", "blocks", "menus", "activeLeagues", "seo", "jsonLd")) j.remove(k)
        return j.toString()
    }
    /** Süresi dolmadıysa saklanan, dolduysa yenisi; ağ yoksa eskisi. */
    private fun al(yol: String, omur: Long, html: Boolean = false): JSONObject {
        val f = File(klasor, yol.hashCode().toUInt().toString(36) + "_" + yol.length)
        val yas = System.currentTimeMillis() - f.lastModified()
        if (f.exists() && yas in 0 until omur) runCatching { return JSONObject(f.readText()) }
        return try {
            val t = if (html) sayfa(yol) else cek(yol); val j = JSONObject(t)
            val g = File(klasor, f.name + "." + Thread.currentThread().id); g.writeText(t); g.renameTo(f); j
        } catch (e: Exception) { if (f.exists()) JSONObject(f.readText()) else throw e }
    }
    fun temizle() { val s = System.currentTimeMillis() - 6L * 86_400_000; klasor.listFiles()?.forEach { if (it.lastModified() < s) it.delete() } }

    private suspend fun <T> io(f: () -> T): T = withContext(Dispatchers.IO) { f() }
    private const val DK = 60_000L

    suspend fun gun(t: Long, omur: Long): List<LigMac> = io { Coz.gun(al("/api/livescore?d=${bic(t, "yyyy-MM-dd")}&s=0", omur)) }
    fun detayAl(id: Int, ev: Int, dep: Int, omur: Long): Detay? = Coz.detay(al("/api/livescore/detail?i=$id&ai=$dep&hi=$ev", omur))
    suspend fun detay(id: Int, ev: Int, dep: Int, omur: Long) = io { detayAl(id, ev, dep, omur) }
    suspend fun ozetYolu(id: Int): String = io { runCatching { al("/api/livescore/matchevents?i=$id", 30 * DK).y("highlightPageLink") }.getOrDefault("") }
    suspend fun lig(slug: String, omur: Long = 5 * DK): LigBilgi? = io { Coz.ligBilgi(al("/lig/$slug/puan-durumu", omur, true)) }
    suspend fun hafta(b: LigBilgi, h: Hafta): List<Mac> = io { al("/api/fixture?a=l&o=${b.lig}&s=${b.sezon}&r=${h.no}&st=${h.asama}", DK).liste("Data").map { Coz.mac(it) }.sortedBy { it.ts } }
    suspend fun krallik(slug: String): List<Krallik> = io { Coz.krallik(al("/lig/$slug/istatistikler", 30 * DK, true).liste("data")) }
    fun takimMaclariAl(id: Int, omur: Long): List<Mac> {
        val c = Calendar.getInstance(); val yil = c.get(Calendar.YEAR) - if (c.get(Calendar.MONTH) < Calendar.JULY) 1 else 0
        return al("/api/fixture/team?s=$yil&t=$id", omur).liste("Data").map { Coz.mac(it) }.distinctBy { it.id }.sortedBy { it.ts }
    }
    suspend fun takimMaclari(id: Int) = io { takimMaclariAl(id, 2 * DK) }
    suspend fun kadro(slug: String): Pair<Takim, List<KadroOyuncu>> = io { val p = al("/takim/$slug/kadro", 3 * 60 * DK, true); Coz.takim(p.o("selectedTeam")) to Coz.kadro(p) }
    suspend fun takimIsta(slug: String): List<Krallik> = io { Coz.krallik(al("/takim/$slug/istatistikler", 60 * DK, true).liste("data1")) }
    suspend fun oyuncu(slug: String): OyuncuBilgi? = io { Coz.oyuncu(al("/oyuncu/$slug", 3 * 60 * DK, true)) }
}

/** Ligler sekmesindeki ligler, önem sırasıyla. Günün maçlarında da bu sıra kullanılır. */
val LIGLER = listOf(
    l(18, "Trendyol Süper Lig", "super-lig", "O18.png", "Türkiye"), l(19, "Ziraat Türkiye Kupası", "ziraat-turkiye-kupasi", "71.png", "Türkiye"), l(130, "Trendyol 1. Lig", "tff-1-lig", "O130.jpg", "Türkiye"),
    l(39, "UEFA Şampiyonlar Ligi", "sampiyonlar-ligi", "3.png", "Avrupa"), l(46, "UEFA Avrupa Ligi", "uefa-avrupa-ligi", "351.png", "Avrupa"), l(410, "UEFA Konferans Ligi", "uefa-konferans-ligi", "8018.png", "Avrupa"),
    l(17, "Premier League", "ingiltere-premier-ligi", "2.png", "İngiltere"), l(60, "LaLiga", "ispanya-la-liga", "O60.png", "İspanya"), l(20, "Serie A", "italya-serie-a-ligi", "6.png", "İtalya"),
    l(11, "Bundesliga", "almanya-bundesliga", "5.png", "Almanya"), l(88, "Ligue 1", "fransa-ligue-1", "O88.png", "Fransa"), l(56, "Portekiz Ligi", "portekiz-super-ligi", "O56.png", "Portekiz"),
    l(1, "Eredivisie", "hollanda-eredivisie-ligi", "O1.png", "Hollanda"), l(31, "Championship", "ingiltere-sampiyonluk-ligi", "9.png", "İngiltere"), l(10, "2. Bundesliga", "almanya-bundesliga-2-ligi", "14.png", "Almanya"),
    l(8, "LaLiga 2", "ispanya-2-ligi", "84.png", "İspanya"), l(40, "Serie B", "italya-serie-b-ligi", "12.png", "İtalya"), l(12, "Ligue 2", "fransa-ligue-2", "O12.png", "Fransa"),
    Lig(15, "Belçika 1. Ligi", "belcika-1-ligi", "", "Belçika"), Lig(79, "İskoçya Premiership", "iskocya-premier-ligi", "", "İskoçya"), Lig(65, "Yunanistan Süper Ligi", "yunanistan-super-ligi", "", "Yunanistan"),
    Lig(393, "Basketbol Süper Ligi", "basketbol-super-ligi", "https://media02.tr.beinsports.com/img/org/23/O393.png", "Basketbol", true), Lig(394, "EuroLeague", "euroleague", "https://media02.tr.beinsports.com/img/org/23/O394.png", "Basketbol", true),
)
private fun l(id: Int, ad: String, slug: String, logo: String, ulke: String) = Lig(id, ad, slug, "https://media02.tr.beinsports.com/img/org/1/$logo", ulke)
val LIG_SIRA = LIGLER.withIndex().associate { it.value.id to it.index }
