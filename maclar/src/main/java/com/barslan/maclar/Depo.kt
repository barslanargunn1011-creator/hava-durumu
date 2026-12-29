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
    private lateinit var uyg: Context

    var favoriler by mutableStateOf<List<Takim>>(emptyList()); private set
    var ligler by mutableStateOf<Set<Int>>(emptySet()); private set
    var tema by mutableStateOf(0); private set // 0 telefona göre, 1 açık, 2 koyu
    var bGol by mutableStateOf(true); private set
    var bBasla by mutableStateOf(true); private set
    var bBitti by mutableStateOf(true); private set
    var bKart by mutableStateOf(true); private set

    fun kur(c: Context) {
        if (::sp.isInitialized) return
        uyg = c.applicationContext; sp = uyg.getSharedPreferences("maclar", 0); klasor = File(c.cacheDir, "veri").apply { mkdirs() }
        favoriler = runCatching { JSONArray(sp.getString("fav", null) ?: "[]").nesneler().map { Coz.takim(it) } }.getOrDefault(emptyList())
        ligler = (sp.getStringSet("lig", null) ?: setOf("18")).mapNotNull { it.toIntOrNull() }.toSet()
        bFav = sp.getStringSet("bFav", null)?.toSet() ?: emptySet()
        yildizlar = runCatching { JSONArray(sp.getString("yildiz", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList()); kapali = sp.getStringSet("kapali", null)?.toSet() ?: emptySet()
        aramalar = runCatching { JSONArray(sp.getString("aramalar", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
        ekAnahtar = sp.getString("ekAnahtar", "").orEmpty(); ekKredi = sp.getInt("ekKredi", -1)
        tema = sp.getInt("tema", 0); bGol = sp.getBoolean("bGol", true); bBasla = sp.getBoolean("bBasla", true); bBitti = sp.getBoolean("bBitti", true); bKart = sp.getBoolean("bKart", true)
    }

    private fun yaz() { sp.edit().putString("fav", JSONArray(favoriler.map { JSONObject().put("id", it.id).put("name", it.ad).put("abbreviation", it.kisa).put("logo", it.logo).put("rewriteId", it.slug) }).toString()).apply() }
    fun favori(id: Int) = favoriler.any { it.id == id }
    fun favoriDegis(c: Context, t: Takim) {
        favoriler = if (favori(t.id)) favoriler.filter { it.id != t.id } else favoriler + t
        yaz()
        Planci.simdi(c)
    }
    /** Yıldızla eklenen basketbol takımları: "NBA:1610612745" gibi. */
    var bFav by mutableStateOf<Set<String>>(emptySet()); private set
    fun bFavDegis(c: Context, t: BTakim) { val k = "${t.lig}:${t.kod}"; bFav = if (k in bFav) bFav - k else bFav + k; sp.edit().putStringSet("bFav", bFav).apply(); Planci.simdi(c) }
    fun bMacYaz(m: BMac): String { fun t(x: BTakim) = JSONObject().put("k", x.kod).put("a", x.ad).put("s", x.kisa).put("l", x.logo)
        return JSONObject().put("g", m.lig.name).put("i", m.id).put("e", t(m.ev)).put("d", t(m.dep)).put("t", m.ts).put("h", m.hafta).put("n", m.haftaSira).toString() }
    fun bMacOku(s: String): BMac? = runCatching { val j = JSONObject(s); val l = BLig.valueOf(j.getString("g")); fun t(x: JSONObject) = BTakim(l, x.y("k"), x.y("a"), x.y("s"), x.y("l"))
        BMac(l, j.y("i"), t(j.o("e")), t(j.o("d")), j.getLong("t"), 0, null, null, emptyList(), emptyList(), 0, "", j.y("h"), j.n("n")) }.getOrNull()
    fun ligDegis(id: Int) { ligler = if (id in ligler) ligler - id else ligler + id; sp.edit().putStringSet("lig", ligler.map { "$it" }.toSet()).apply() }
    fun temaSec(i: Int) { tema = i; sp.edit().putInt("tema", i).apply() }
    fun bildirim(k: String, v: Boolean) { when (k) { "bGol" -> bGol = v; "bBasla" -> bBasla = v; "bBitti" -> bBitti = v; "bKart" -> bKart = v }; sp.edit().putBoolean(k, v).apply() }
    /** live-football-api.com anahtarı; yalnızca telefonda durur. Kredi bilinmiyorsa -1. */
    var ekAnahtar by mutableStateOf(""); private set
    var ekKredi by mutableStateOf(-1); private set
    fun ekAnahtarYaz(s: String) { ekAnahtar = s.trim(); ekKredi = -1; sp.edit().putString("ekAnahtar", ekAnahtar).remove("ekKredi").apply() }
    /** Yıldızlanan oyuncular ("O:slug", ad, alt yazı) ve ligler ("L:adres", ad, alt yazı); sekmeyle ayrılmış. */
    var yildizlar by mutableStateOf<List<String>>(emptyList()); private set
    fun yildizli(k: String) = yildizlar.any { it.startsWith(k + "\t") }
    fun yildizDegis(k: String, ad: String, alt: String) { yildizlar = if (yildizli(k)) yildizlar.filter { !it.startsWith(k + "\t") } else yildizlar + "$k\t$ad\t$alt"; sp.edit().putString("yildiz", JSONArray(yildizlar).toString()).apply() }
    /** Ana sayfada kapatılan haber ve transfer kartları. */
    var kapali by mutableStateOf<Set<String>>(emptySet()); private set
    fun kapat(k: String) { kapali = (kapali.toList().takeLast(40) + k).toSet(); sp.edit().putStringSet("kapali", kapali).apply() }
    fun wifi(): Boolean = uyg.getSystemService(android.net.ConnectivityManager::class.java).let { m -> m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true }
    private fun cevDosya(u: String) = File(klasor, "cev_" + u.hashCode().toUInt().toString(36) + "_" + u.length)
    fun ceviriOku(u: String): Pair<String, String>? = cevDosya(u).takeIf { it.exists() }?.readText()?.split('\n')?.takeIf { it.size == 2 }?.let { it[0] to it[1] }
    fun ceviriYaz(u: String, a: String, b: String) { runCatching { cevDosya(u).writeText(a.replace('\n', ' ') + "\n" + b.replace('\n', ' ')) } }
    /** Aramada açılan son sekiz şey. */
    var aramalar by mutableStateOf<List<String>>(emptyList()); private set
    fun aramaYaz(s: String) { aramalar = (listOf(s) + (aramalar - s)).take(8); sp.edit().putString("aramalar", JSONArray(aramalar).toString()).apply() }
    fun aramaSil() { aramalar = emptyList(); sp.edit().remove("aramalar").apply() }
    fun ekKrediYaz(n: Int) { if (n >= 0) { ekKredi = n; sp.edit().putInt("ekKredi", n).apply() } }
    /** Kredi harcayan istekler için: süresi dolmadıysa saklanan cevap; hata olursa saklananla idare edilmez, hata gösterilir. */
    fun metinAra(ad: String, omur: Long, al: () -> String): String { val f = File(klasor, "ek_" + ad.hashCode().toUInt().toString(36) + "_" + ad.length)
        return synchronized(kilit.getOrPut(f.name) { Any() }) { if (f.exists() && System.currentTimeMillis() - f.lastModified() in 0 until omur) f.readText() else al().also { f.writeText(it) } } }
    val bildirimVar get() = bGol || bBasla || bBitti || bKart
    fun izinSoruldu(): Boolean = sp.getBoolean("izin", false).also { if (!it) sp.edit().putBoolean("izin", true).apply() }

    // ---- ağ ve saklama
    private fun cek(yol: String): String {
        val c = URL(if (yol.startsWith("http")) yol else SITE + yol).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", KIMLIK)
        try { if (c.responseCode != 200) error("HTTP ${c.responseCode}"); return c.inputStream.bufferedReader(if ("tff.org" in yol) java.nio.charset.Charset.forName("windows-1254") else Charsets.UTF_8).readText() } finally { c.disconnect() }
    }
    /** Next.js sayfasının içindeki veri; [tut] verilirse yalnızca o bölümler, verilmezse menü ve reklam dışındakiler. */
    fun sayfaVerisi(h: String, tut: List<String>? = null): String {
        val b = h.indexOf("id=\"__NEXT_DATA__\""); if (b < 0) error("Sayfa değişmiş"); val i = h.indexOf('>', b) + 1
        val j = JSONObject(h.substring(i, h.indexOf("</script>", i))).getJSONObject("props").getJSONObject("pageProps")
        if (tut != null) return JSONObject().apply { tut.forEach { if (!j.isNull(it)) put(it, j.get(it)) } }.toString()
        for (k in listOf("layout", "blocks", "menus", "activeLeagues", "seo", "jsonLd")) j.remove(k)
        return j.toString()
    }
    /** Süresi dolmadıysa saklanan, dolduysa yenisi; ağ yoksa eskisi. */
    fun metin(yol: String, omur: Long, cevir: (String) -> String = { it }): String {
        val f = File(klasor, yol.hashCode().toUInt().toString(36) + "_" + yol.length)
        // Aynı sayfayı aynı anda isteyenler tek indirmeyi bekler
        return synchronized(kilit.getOrPut(f.name) { Any() }) { metinAl(f, yol, omur, cevir) }
    }
    private val kilit = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private fun metinAl(f: File, yol: String, omur: Long, cevir: (String) -> String): String {
        val yas = System.currentTimeMillis() - f.lastModified()
        if (f.exists() && yas in 0 until omur) return f.readText()
        return try {
            val t = cevir(cek(yol)); val g = File(klasor, f.name + "." + Thread.currentThread().id); g.writeText(t); g.renameTo(f); t
        } catch (e: Exception) { if (f.exists()) f.readText() else throw e }
    }
    private fun al(yol: String, omur: Long, html: Boolean = false) = JSONObject(metin(yol, omur) { if (html) sayfaVerisi(it) else it })
    fun ligSayfa(slug: String): JSONObject = al("/lig/$slug/puan-durumu", 5 * DK, true)
    fun haftaAl(b: LigBilgi, h: Hafta, omur: Long): List<Mac> = if (h.asama == Hesap.HESAP_ASAMA) Hesap.hafta(b.lig, h.no) else al("/api/fixture?a=l&o=${b.lig}&s=${b.sezon}&r=${h.no}&st=${h.asama}", omur).liste("Data").map { Coz.mac(it) }.sortedBy { it.ts }
    fun tffLogo(id: Int): String = sp.getString("tl$id", "").orEmpty()
    fun tffLogoYaz(id: Int, u: String) { if (tffLogo(id) != u) sp.edit().putString("tl$id", u).apply() }
    fun temizle() { val s = System.currentTimeMillis() - 45L * 86_400_000; klasor.listFiles()?.forEach { if (it.lastModified() < s) it.delete() } }

    suspend fun <T> io(f: () -> T): T = withContext(Dispatchers.IO) { f() }
    private const val DK = 60_000L

    suspend fun gun(t: Long, omur: Long): List<LigMac> = io {
        Coz.gun(al("/api/livescore?d=${bic(t, "yyyy-MM-dd")}&s=0", omur)) + arapGun(t) }
    /** Arap liglerinin günün maçları; toplayıcı (tabela-canli dalı) güncel tutar. Ağ yoksa boş. */
    private fun arapGun(t: Long): List<LigMac> = runCatching {
        metin("https://raw.githubusercontent.com/barslanargunn1011-creator/hava-durumu/tabela-canli/gun.tsv", 10 * DK) { if (!it.startsWith("G\t")) error("Eksik liste"); it }
            .lineSequence().mapNotNull { Hesap.arapMac(it) }.filter { it.ts >= t && it.ts < gunEkle(t, 1) }.toList()
            .groupBy { it.lig!!.id }.map { (_, m) -> LigMac(m[0].lig!!, m.sortedBy { it.ts }) }
    }.getOrDefault(emptyList())
    /** Favori alt lig takımlarının o günkü maçları; federasyon sitesi yavaş olduğu için günün listesinden ayrı gelir. */
    suspend fun altGun(t: Long, yakin: Boolean): List<LigMac> = io {
        favoriler.filter { it.id < 0 }.flatMap { f -> runCatching { if (yakin) Tff.yakinMaclar(f.id, f.slug, 2 * DK) else Tff.takimMaclari(f.id, f.slug, 2 * DK) }.getOrDefault(emptyList()) }.filter { it.ts in t until gunEkle(t, 1) }.distinctBy { it.id }.groupBy { it.lig!! }.map { LigMac(it.key, it.value) } }
    fun detayAl(id: Int, ev: Int, dep: Int, omur: Long): Detay? = Coz.detay(al("/api/livescore/detail?i=$id&ai=$dep&hi=$ev", omur))
    suspend fun detay(id: Int, ev: Int, dep: Int, omur: Long) = io { detayAl(id, ev, dep, omur) }
    suspend fun ozetYolu(id: Int): String = io { runCatching { al("/api/livescore/matchevents?i=$id", 30 * DK).y("highlightPageLink") }.getOrDefault("") }
    suspend fun lig(slug: String, omur: Long = 5 * DK): LigBilgi? = io { val n = Hesap.eksik(slug); if (n != null) Hesap.lig("${Hesap.ON}$n") else if (slug.startsWith(Hesap.ON)) Hesap.lig(slug) else Coz.ligBilgi(al("/lig/$slug/puan-durumu", omur, true)) }
    fun gunAl(t: Long): List<LigMac> = Coz.gun(al("/api/livescore?d=${bic(t, "yyyy-MM-dd")}&s=0", 2 * DK))
    fun sporDosya(ad: String, omur: Long): String { repeat(3) { n -> try { return metin("https://raw.githubusercontent.com/barslanargunn1011-creator/hava-durumu/tabela-veri/spor/$ad", omur) { if (!it.startsWith("V\t")) error("Eksik liste"); it } } catch (e: Exception) { if (n < 2) Thread.sleep(700) } }
        return varlik("spor/$ad").bufferedReader().use { it.readText() } }
    /** Bağlantı takılırsa birkaç kez denenir; yine olmazsa uygulamayla gelen liste açılır. */
    fun hesapDosya(u: String): String { repeat(3) { n -> try { return metin(u, 3 * 60 * DK) { if (!it.startsWith("L\t")) error("Eksik liste"); it } } catch (e: Exception) { if (n < 2) Thread.sleep(700) } }
        return varlik("lig/" + u.substringAfterLast('/')).bufferedReader().use { it.readText() } }
    suspend fun hafta(b: LigBilgi, h: Hafta): List<Mac> = io { haftaAl(b, h, DK) }
    /** Ligin bu aşamada bugüne kadar oynanan bütün haftaları; geçmiş haftalar telefonda kalır. */
    suspend fun ligMaclari(b: LigBilgi): List<Mac> = io { val i = b.haftalar.indexOfFirst { it.simdi }.let { if (it < 0) b.haftalar.lastIndex else it }; if (i < 0) return@io emptyList()
        val asama = b.haftalar[i].asama; val havuz = java.util.concurrent.Executors.newFixedThreadPool(4) { r -> Thread(r).apply { priority = Thread.MIN_PRIORITY } }
        try { b.haftalar.take(i + 1).withIndex().filter { it.value.asama == asama }.map { (n, h) -> havuz.submit(java.util.concurrent.Callable { runCatching { haftaAl(b, h, if (n < i - 2) 20L * 86_400_000 else 10 * DK) }.getOrDefault(emptyList()) }) }.flatMap { it.get() } } finally { havuz.shutdown() } }
    suspend fun krallik(slug: String): List<Krallik> = io { Coz.krallik(al("/lig/$slug/istatistikler", 30 * DK, true).liste("data")) }
    fun sezon(t: Long): Int { val c = Calendar.getInstance().apply { timeInMillis = t }; return c.get(Calendar.YEAR) - if (c.get(Calendar.MONTH) < Calendar.JULY) 1 else 0 }
    /** Biten sezonun maçları değişmez; bir kez indirilip telefonda tutulur. */
    fun takimSezon(id: Int, yil: Int): List<Mac> = al("/api/fixture/team?s=$yil&t=$id", if (yil < sezon(System.currentTimeMillis())) 40L * 86_400_000 else 10 * DK).liste("Data").filter { it.o("league").n("sportId") in 0..1 }.map { Coz.mac(it) }
    fun takimMaclariAl(id: Int, omur: Long): List<Mac> {
        if (id < 0) return favoriler.firstOrNull { it.id == id }?.let { Tff.takimMaclari(id, it.slug, omur) }.orEmpty()
        val c = Calendar.getInstance(); val yil = c.get(Calendar.YEAR) - if (c.get(Calendar.MONTH) < Calendar.JULY) 1 else 0
        return al("/api/fixture/team?s=$yil&t=$id", omur).liste("Data").map { Coz.mac(it) }.distinctBy { it.id }.sortedBy { it.ts }
    }
    suspend fun takimMaclari(id: Int) = io { takimMaclariAl(id, 2 * DK) }
    /** Kaynakta kadrosu boş olan takım için toplanan liste (kadro/<takım no>.tsv, Wikipedia). Sayfası hiç olmayan takımın adresi "ek:<no>" olur. */
    suspend fun kadro(slug: String): Pair<Takim, List<KadroOyuncu>> = io { if (slug.startsWith("ek:")) return@io Takim(0, "", "", "", "") to kadroEk(slug.drop(3).toInt())
        val p = al("/takim/$slug/kadro", 3 * 60 * DK, true); val t = Coz.takim(p.o("selectedTeam")); val l = Coz.kadro(p); t to l.ifEmpty { kadroEk(t.id) } }
    private fun kadroEk(id: Int): List<KadroOyuncu> = try { metin("https://raw.githubusercontent.com/barslanargunn1011-creator/hava-durumu/tabela-veri/kadro/$id.tsv", 24 * 60 * DK) { if (!it.startsWith("V\t")) error("Eksik liste"); it }.lineSequence().drop(1).map { it.split('\t') }.filter { it.size >= 4 }
        .map { (no, m, ad, u) -> KadroOyuncu(Kisi(0, ad, ""), no.toIntOrNull() ?: 0, "", m, 0, Ulkeler.ad(u), Ulkeler.bayrak(u), -1, 0, 0, 0, 0) }.toList() } catch (_: Exception) { emptyList() }
    suspend fun takimIsta(slug: String): List<Krallik> = io { if (slug.startsWith("ek:")) emptyList() else Coz.krallik(al("/takim/$slug/istatistikler", 60 * DK, true).liste("data1")) }
    /** Kaynak, sayfası olmayan oyuncuda 404 ya da 500 verir; bu durumda null. */
    suspend fun oyuncu(slug: String): OyuncuBilgi? = io { if (slug.startsWith("tff:")) Tff.oyuncu(slug.removePrefix("tff:")) else try { Coz.oyuncu(al("/oyuncu/$slug", 3 * 60 * DK, true)) } catch (e: IllegalStateException) { if (e.message in setOf("HTTP 404", "HTTP 500")) null else throw e } }
    fun varlik(ad: String) = uyg.assets.open(ad)
    fun varlikListesi(ad: String): List<String> = uyg.assets.list(ad).orEmpty().toList()
    fun logoListesi(): List<String> = uyg.assets.list("logo").orEmpty().toList()
    // Arama ve transfer listesi: günde en çok bir kez yenisine bakılır
    fun uzakMetin(u: String) = cek(u)
    fun dizinOku(ad: String): String? = File(uyg.filesDir, ad).takeIf { it.exists() }?.readText()
    fun dizinYaz(ad: String, s: String) { val g = File(uyg.filesDir, "$ad.yeni"); g.writeText(s); g.renameTo(File(uyg.filesDir, ad)) }
    fun dizinBak() = System.currentTimeMillis() - sp.getLong("dizin", 0) !in 0 until 20 * 3_600_000L
    fun dizinBakildi() { sp.edit().putLong("dizin", System.currentTimeMillis()).apply() }
}

/** Ligler sekmesindeki ligler, önem sırasıyla. Günün maçlarında da bu sıra kullanılır. */
val LIGLER = (listOf(
    l(18, "Trendyol Süper Lig", "super-lig", "O18.png", "Türkiye"), l(19, "Ziraat Türkiye Kupası", "ziraat-turkiye-kupasi", "71.png", "Türkiye"), l(130, "Trendyol 1. Lig", "tff-1-lig", "O130.jpg", "Türkiye"),
    l(39, "UEFA Şampiyonlar Ligi", "sampiyonlar-ligi", "3.png", "Avrupa"), l(46, "UEFA Avrupa Ligi", "uefa-avrupa-ligi", "351.png", "Avrupa"), l(410, "UEFA Konferans Ligi", "uefa-konferans-ligi", "8018.png", "Avrupa"),
    l(17, "Premier League", "ingiltere-premier-ligi", "2.png", "İngiltere"), l(60, "LaLiga", "ispanya-la-liga", "O60.png", "İspanya"), l(20, "Serie A", "italya-serie-a-ligi", "6.png", "İtalya"),
    l(11, "Bundesliga", "almanya-bundesliga", "5.png", "Almanya"), l(88, "Ligue 1", "fransa-ligue-1", "O88.png", "Fransa"), l(56, "Portekiz Ligi", "portekiz-super-ligi", "O56.png", "Portekiz"),
    l(1, "Eredivisie", "hollanda-eredivisie-ligi", "O1.png", "Hollanda"), l(31, "Championship", "ingiltere-sampiyonluk-ligi", "9.png", "İngiltere"), l(10, "2. Bundesliga", "almanya-bundesliga-2-ligi", "14.png", "Almanya"),
    l(8, "LaLiga 2", "ispanya-2-ligi", "84.png", "İspanya"), l(40, "Serie B", "italya-serie-b-ligi", "12.png", "İtalya"), l(12, "Ligue 2", "fransa-ligue-2", "O12.png", "Fransa"),
Lig(15, "Belçika 1. Ligi", "belcika-1-ligi", "", "Belçika"),
    Lig(398, "UEFA Avrupa Şampiyonası", "avrupa-sampiyonasi", "", "Milli takımlar"), Lig(241, "Avrupa Şampiyonası Elemeleri", "avrupa-sampiyonasi-elemeleri", "", "Milli takımlar"), Lig(71, "Dünya Kupası Avrupa Elemeleri", "2022-dunya-kupasi-elemeleri", "", "Milli takımlar"),
    Lig(4, "UEFA Uluslar Ligi", "uefa-uluslar-ligi", "", "Milli takımlar"), Lig(418, "2026 Dünya Kupası", "2026-dunya-kupasi", "https://media02.tr.beinsports.com/img/org/1/O418.png", "Milli takımlar"),
) + Hesap.LIGLER).map { it.copy(ad = LIG_AD[it.id] ?: it.ad, logo = Logolar.lig(it.id) ?: it.logo) }
private fun l(id: Int, ad: String, slug: String, logo: String, ulke: String) = Lig(id, ad, slug, "https://media02.tr.beinsports.com/img/org/1/$logo", ulke)
val LIG_SIRA = LIGLER.withIndex().associate { it.value.id to it.index }
