package com.barslan.ankara

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * EGO'nun mobil servisinden durak, hat, canlı otobüs ve sefer saatleri.
 * Servisin resmî belgesi yok; adresler ve alanlar github.com/byigitt/egomac (MIT) notlarından.
 * Alan türleri habersiz değişebildiği için her satır hoşgörülü okunur: bozuk alan boş sayılır, liste düşmez.
 */
object Ego {
    private const val ANA = "https://egocptsrvand.ego.gov.tr"
    private const val CANLI = "/mblSrv14/service.asp"
    private const val HIBRIT = "/hibrit/action.asp"
    private val kapi = Semaphore(8)
    private lateinit var app: Context
    private val rotalar = ConcurrentHashMap<String, List<HatDurak>>()
    private val konumlar = ConcurrentHashMap<String, Nokta>()

    /** İstasyonların yakınındaki duraklar (iki yönlü) ve girişleri. */
    var baglar: Map<String, List<String>> = emptyMap(); private set
    var girisler: Map<String, List<Giris>> = emptyMap(); private set

    @Synchronized
    fun hazirla(c: Context) {
        if (::app.isInitialized) return
        app = c.applicationContext
        runCatching {
            File(app.filesDir, "konumlar.txt").takeIf { it.exists() }?.forEachLine { s ->
                val p = s.split(' ')
                if (p.size == 3) konumlar[p[0]] = Nokta(p[1].toDouble(), p[2].toDouble())
            }
        }
        runCatching {
            val j = JSONObject(app.assets.open("istasyonlar.json").bufferedReader().readText())
            val b = HashMap<String, MutableList<String>>(); val g = HashMap<String, List<Giris>>()
            j.keys().forEach { k ->
                val o = j.getJSONObject(k)
                konumlar[k] = Nokta(o.getDouble("lat"), o.getDouble("lng"))
                o.getJSONArray("neighbours").let { a ->
                    for (i in 0 until a.length()) {
                        val d = a.getString(i)
                        b.getOrPut(k) { mutableListOf() }.add(d); b.getOrPut(d) { mutableListOf() }.add(k)
                    }
                }
                val e = o.getJSONArray("entrances")
                g[k] = (0 until e.length()).map { i -> e.getJSONObject(i).let { x -> Giris(x.metin("name"), Nokta(x.getDouble("lat"), x.getDouble("lng"))) } }
            }
            baglar = b.mapValues { it.value.distinct() }; girisler = g
        }
    }

    // ---- Duraklar ----

    suspend fun yakin(n: Nokta, metre: Int): List<Durak> =
        satirlar(HIBRIT, "YakinDuraklar", "LAT" to n.lat.toString(), "LNG" to n.lng.toString(), "MSF" to metre.toString())
            .mapNotNull(::durak).sortedBy { it.mesafe ?: Int.MAX_VALUE }

    suspend fun durakAra(q: String): List<Durak> = satirlar(HIBRIT, "Duraklar", "QUERY" to q).mapNotNull(::durak)

    suspend fun durakGetir(no: String): Durak? = satirlar(HIBRIT, "Durak", "KOD" to no).firstNotNullOfOrNull(::durak)

    suspend fun durakHatlari(no: String): List<HatBilgi> = satirlar(HIBRIT, "DuraktanGecenHatlar", "KOD" to no).mapNotNull(::hat)

    /** Bilinen konum; yoksa EGO'ya sorulur. */
    suspend fun konum(no: String): Nokta? = konumlar[no] ?: runCatching { durakGetir(no)?.nokta }.getOrNull()

    fun bilinenKonum(no: String): Nokta? = konumlar[no]

    /**
     * Rota servisi konum vermiyor. Eksik duraklardan birinin yeri sorulur, çevresindeki duraklar da topluca öğrenilir;
     * öğrenilen konumlar telefonda kalır, bir sonraki açılışta istek gerekmez.
     */
    suspend fun konumlariTamamla(l: List<HatDurak>, ara: () -> Unit) {
        val denenen = HashSet<String>()
        repeat(30) {
            val e = l.firstOrNull { konumlar[it.no] == null && it.no !in denenen } ?: return@repeat
            denenen += e.no
            val n = denet { durakGetir(e.no)?.nokta } ?: return@repeat
            denet { yakin(n, 1800) }
            ara()
        }
        if (denenen.isNotEmpty()) kaydet()
    }

    private suspend fun kaydet() = withContext(Dispatchers.IO) {
        synchronized(konumlar) {
            runCatching {
                val t = File(app.filesDir, "konumlar.tmp")
                t.writeText(konumlar.entries.joinToString("\n") { "${it.key} ${it.value.lat} ${it.value.lng}" })
                t.renameTo(File(app.filesDir, "konumlar.txt"))
            }
        }
        Unit
    }

    private fun durak(o: JSONObject): Durak? {
        val no = o.metin("kod") ?: return null
        val n = nokta(o)
        if (n != null) konumlar[no] = n
        return Durak(no, duzgun(o.metin("ad") ?: no), n, o.metin("msf")?.toDoubleOrNull()?.toInt(),
            o.metin("hatlar")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(), duzgun(o.metin("konum") ?: ""))
    }

    /** Kart satış ve yükleme noktaları; aynı yerdeki gişeler tek satır. */
    suspend fun bayiler(n: Nokta, metre: Int): List<Bayi> =
        satirlar(HIBRIT, "AnkaraKartBayilerYakin", "LAT" to n.lat.toString(), "LNG" to n.lng.toString(), "MSF" to metre.toString()).mapNotNull { o ->
            val y = nokta(o) ?: return@mapNotNull null
            Bayi(duzgun(o.metin("ad") ?: return@mapNotNull null), duzgun(o.metin("adres") ?: ""), y, o.metin("mesafe")?.toDoubleOrNull()?.toInt() ?: y.metre(n))
        }.sortedBy { it.mesafe }.distinctBy { it.nokta }

    private fun nokta(o: JSONObject): Nokta? {
        val a = o.metin("lat")?.replace(',', '.')?.toDoubleOrNull(); val b = o.metin("lng")?.replace(',', '.')?.toDoubleOrNull()
        return if (a != null && b != null && a > 1 && b > 1) Nokta(a, b) else null
    }

    /** Alan adları servisin sürümüne göre değişebildiği için birkaç ad denenir. */
    suspend fun duyurular(): List<Duyuru> = satirlar(HIBRIT, "Duyurular").mapIndexedNotNull { i, o ->
        fun ilk(vararg k: String) = k.firstNotNullOfOrNull { o.metin(it) }?.let(::duzMetin)?.takeIf { it.isNotEmpty() }
        val b = ilk("baslik", "duyuru_baslik", "konu", "ad", "title") ?: return@mapIndexedNotNull null
        Duyuru(ilk("id", "kod", "duyuru_id", "no") ?: "$i", cumle(b), ilk("tarih", "duyuru_tarih", "yayin_tarihi", "date").orEmpty().dropWhile { !it.isDigit() }, ilk("icerik", "metin", "duyuru", "aciklama", "detay", "ozet").orEmpty().takeIf { it != b }.orEmpty())
    }.distinctBy { it.id }

    /** Duyurunun ayrıntı sayfası; başlık ve biçim atılıp düz yazı kalır. */
    suspend fun duyuruMetni(d: Duyuru): String = withContext(Dispatchers.IO) {
        val h = kapi.withPermit { indir("$ANA/hibrit/duyuru.asp?FNC=Duyuru&ID=${URLEncoder.encode(d.id, "UTF-8")}") }
        android.util.Log.d("DUYURU", h.replace('\n', ' ').take(3000))
        val ham = runCatching { ayikla(h).firstOrNull()?.let { o -> listOf("icerik", "metin", "duyuru", "aciklama", "detay").firstNotNullOfOrNull { o.metin(it) } } }.getOrNull()
            ?: h.replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), "").takeIf { !it.trimStart('\uFEFF', ' ', '\n', '\r').startsWith("{") }.orEmpty()
        duzMetin(ham).lines().filter { !it.equals(d.baslik, true) && cumle(it) != d.baslik }.joinToString("\n").trim()
    }

    // ---- Hatlar ----

    suspend fun hatlar(): List<HatBilgi> = satirlar(HIBRIT, "HatAra", "QUERY" to "", gunluk = true).mapNotNull(::hat).distinctBy { it.kod }

    private fun hat(o: JSONObject): HatBilgi? =
        o.metin("kod")?.let { HatBilgi(it, duzgun(o.metin("ad") ?: ""), o.metin("tur") ?: "", o.metin("detay") ?: "") }

    /** Hattın durakları, sırayla; her birinde bugünün geçiş saatleri. */
    suspend fun rota(hat: String): List<HatDurak> {
        val anahtar = "$hat@${bugun()}"
        rotalar[anahtar]?.let { return it }
        val r = satirlar(HIBRIT, "DuraklardanGecisSaatleri", "HAT" to hat, gunluk = true).mapNotNull { o ->
            val sira = o.metin("sira")?.toDoubleOrNull()?.toInt() ?: return@mapNotNull null
            val no = o.metin("kod") ?: return@mapNotNull null
            HatDurak(sira, no, duzgun(o.metin("ad") ?: no),
                (o.metin("saat") ?: "").split(Regex("\\s+")).mapNotNull(Saat::oku).sorted())
        }.sortedBy { it.sira }
        if (r.isNotEmpty()) rotalar[anahtar] = r
        return r
    }

    /** Birçok hattın rotası birlikte; gelmeyenler atlanır. */
    suspend fun rotalar(hatlar: Collection<String>): Map<String, List<HatDurak>> = coroutineScope {
        hatlar.map { h -> async { h to denet { rota(h) } } }.awaitAll()
            .mapNotNull { (h, r) -> if (r.isNullOrEmpty()) null else h to r }.toMap()
    }

    // ---- Canlı ----

    /** Duraktan geçen her hat; önce en erken gelen. */
    suspend fun gelisler(durak: String): List<Gelis> {
        val m = LinkedHashMap<String, Gelis>()
        for (o in satirlar(CANLI, "Otobusler", "VER" to "3.1.0", "LAN" to "tr", "DURAK" to durak)) {
            val h = o.metin("hat_kisa_kod") ?: o.metin("hat_no") ?: continue
            val g = m[h] ?: Gelis(h, duzgun(o.metin("hat_ad") ?: ""), emptyList(), null)
            val b = otobus(o, h)
            m[h] = when {
                b != null -> if (b.gecti) g else g.copy(otobusler = (g.otobusler + b).sortedBy { it.saniye })
                g.not == null -> g.copy(not = not(o.metin("sure")))
                else -> g
            }
        }
        return m.values.sortedWith(compareBy({ it.otobusler.firstOrNull()?.saniye ?: Int.MAX_VALUE }, { it.not == null }, { it.hat }))
    }

    suspend fun gelislerHepsi(duraklar: Collection<String>): Map<String, List<Gelis>> = coroutineScope {
        duraklar.map { d -> async { d to denet { gelisler(d) } } }.awaitAll().mapNotNull { (d, g) -> g?.let { d to it } }.toMap()
    }

    /** Hattaki bütün otobüsler; süreler verilen durağa göre. */
    suspend fun hattakiler(hat: String, durak: String): List<Otobus> =
        satirlar(CANLI, "Otobus", "VER" to "3.1.0", "LAN" to "tr", "HAT" to hat, "DURAK" to durak)
            .mapNotNull { otobus(it, hat) }.sortedWith(compareBy({ it.gecti }, { it.saniye }))

    private fun otobus(o: JSONObject, hat: String): Otobus? {
        val plaka = o.metin("plaka_no") ?: return null
        val sn = o.metin("saniye")?.toDoubleOrNull()?.toInt() ?: return null
        val gecti = sn >= 999_999
        val doluluk = o.optJSONObject("doluluk")?.metin("densityLevel") ?: (o.opt("doluluk") as? String)?.trim()?.takeIf { it.isNotEmpty() }
        return Otobus(hat, plaka, if (gecti) 0 else sn, gecti, nokta(o), o.metin("durak_sira_no")?.toIntOrNull(), o.metin("secili_durak_sira_no")?.toIntOrNull(), doluluk)
    }

    private fun not(s: String?): String? {
        if (s == null) return null
        if (s.contains("Servisi Yok", true)) return "Bugün başka sefer yok"
        val t = Regex("\\b\\d{1,2}:\\d{2}\\b").find(s)?.value ?: return s.lineSequence().first()
        return if (s.contains("Son Hareket", true)) "Son sefer $t" else "İlk duraktan $t"
    }

    // ---- Ağ ----

    private suspend fun satirlar(yol: String, fnc: String, vararg p: Pair<String, String>, gunluk: Boolean = false): List<JSONObject> = withContext(Dispatchers.IO) {
        val sorgu = "FNC=$fnc" + p.joinToString("") { "&${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" }
        val dosya = File(app.cacheDir, "ego/${bugun()}/${sorgu.replace(Regex("[^A-Za-z0-9=-]"), "_")}.json")
        if (gunluk && dosya.exists()) runCatching { ayikla(dosya.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
        val metin = kapi.withPermit { indir("$ANA$yol?$sorgu") }
        val l = ayikla(metin)
        if (gunluk && l.isNotEmpty()) runCatching {
            dosya.parentFile!!.let { k -> if (!k.exists()) k.parentFile?.deleteRecursively(); k.mkdirs() }
            dosya.writeText(metin)
        }
        l
    }

    private fun indir(adres: String): String {
        val c = URL(adres).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 12_000
            c.setRequestProperty("User-Agent", "AnkaraUlasim/1.0 (Android)")
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != 200) throw IOException("EGO ${c.responseCode}")
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally { c.disconnect() }
    }

    private fun ayikla(s: String): List<JSONObject> {
        val t = s.trim().trimStart('\uFEFF')
        if (t.isEmpty()) return emptyList()
        val a = JSONObject(t).optJSONArray("table") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    private fun bugun() = LocalDate.now(ZoneId.of("Europe/Istanbul")).toString()
}

private fun JSONObject.metin(k: String): String? = if (isNull(k)) null else opt(k)?.takeIf { it is String || it is Number }?.toString()?.trim()?.takeIf { it.isNotEmpty() }

/** Baştan sona BÜYÜK yazılmış başlığı cümle düzenine çevirir. */
fun cumle(s: String): String {
    val t = s.trim().trimEnd('.'); val tr = java.util.Locale("tr", "TR")
    if (t.any { it.isLowerCase() }) return t
    val ozel = setOf("EGO", "AŞTİ", "OSB", "ODTÜ", "AKM", "TCDD", "YHT", "TBMM", "GOP", "NFC", "ABB"); var ilk = true
    return Regex("[\\p{L}\\d]+").replace(t) { m -> val w = m.value; val k = w.lowercase(tr)
        val c = if (w in ozel || Regex("[MAB]\\d+").matches(w)) w else if (ilk || k in setOf("ankaray", "başkentray", "ankara", "başkent", "kızılay", "ulus")) k.replaceFirstChar { it.uppercase(tr) } else k
        ilk = false; c }
}

/** HTML duyuru metnini düz yazıya çevirir. */
fun duzMetin(s: String): String = s.replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), "\n").replace(Regex("<[^>]+>"), "")
    .replace("\u200B", "").replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
    .lines().joinToString("\n") { it.trim() }.replace(Regex("\n{3,}"), "\n\n").trim()
