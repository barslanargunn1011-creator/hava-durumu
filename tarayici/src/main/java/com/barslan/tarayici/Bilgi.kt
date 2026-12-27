package com.barslan.tarayici

import android.content.Context
import android.text.Html
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")
class Il(val ad: String, val en: Double, val boy: Double)

val ILLER: List<Il> by lazy {
    ("Adana 37.00 35.32,Adıyaman 37.76 38.28,Afyonkarahisar 38.76 30.54,Ağrı 39.72 43.05,Aksaray 38.37 34.03,Amasya 40.65 35.83,Ankara 39.93 32.86,Antalya 36.90 30.69,Ardahan 41.11 42.70,Artvin 41.18 41.82," +
        "Aydın 37.84 27.84,Balıkesir 39.65 27.88,Bartın 41.64 32.34,Batman 37.88 41.13,Bayburt 40.26 40.22,Bilecik 40.14 29.98,Bingöl 38.88 40.50,Bitlis 38.40 42.11,Bolu 40.73 31.61,Burdur 37.72 30.29," +
        "Bursa 40.19 29.06,Çanakkale 40.15 26.41,Çankırı 40.60 33.61,Çorum 40.55 34.95,Denizli 37.78 29.09,Diyarbakır 37.91 40.23,Düzce 40.84 31.16,Edirne 41.68 26.56,Elazığ 38.68 39.22,Erzincan 39.75 39.49," +
        "Erzurum 39.90 41.27,Eskişehir 39.78 30.52,Gaziantep 37.07 37.38,Giresun 40.91 38.39,Gümüşhane 40.46 39.48,Hakkari 37.57 43.74,Hatay 36.20 36.16,Iğdır 39.92 44.04,Isparta 37.76 30.56,İstanbul 41.01 28.98," +
        "İzmir 38.42 27.14,Kahramanmaraş 37.58 36.93,Karabük 41.20 32.63,Karaman 37.18 33.22,Kars 40.60 43.10,Kastamonu 41.38 33.78,Kayseri 38.73 35.49,Kilis 36.72 37.12,Kırıkkale 39.85 33.51,Kırklareli 41.74 27.22," +
        "Kırşehir 39.15 34.16,Kocaeli 40.77 29.94,Konya 37.87 32.48,Kütahya 39.42 29.98,Malatya 38.35 38.31,Manisa 38.61 27.43,Mardin 37.31 40.74,Mersin 36.80 34.63,Muğla 37.22 28.36,Muş 38.73 41.49," +
        "Nevşehir 38.62 34.71,Niğde 37.97 34.68,Ordu 40.98 37.88,Osmaniye 37.07 36.25,Rize 41.02 40.52,Sakarya 40.77 30.40,Samsun 41.29 36.33,Siirt 37.93 41.94,Sinop 42.03 35.15,Sivas 39.75 37.02," +
        "Şanlıurfa 37.16 38.79,Şırnak 37.52 42.46,Tekirdağ 40.98 27.51,Tokat 40.31 36.55,Trabzon 41.00 39.72,Tunceli 39.11 39.55,Uşak 38.68 29.41,Van 38.49 43.38,Yalova 40.65 29.28,Yozgat 39.82 34.81,Zonguldak 41.45 31.79")
        .split(',').map { x -> x.split(' ').let { Il(it[0], it[1].toDouble(), it[2].toDouble()) } }
}
fun ilBul(ad: String) = ILLER.firstOrNull { it.ad == ad } ?: ILLER.first { it.ad == "Ankara" }

class Gun(val tarih: LocalDate, val kod: Int, val az: Int, val cok: Int, val yagis: Int)
class HavaDurumu(val derece: Int, val his: Int, val kod: Int, val gunduz: Boolean, val nem: Int, val ruzgar: Int, val gunler: List<Gun>)
class Namaz(val vakitler: List<Pair<String, LocalTime>>, val yarinImsak: LocalTime?) {
    /** Sıradaki vakit ve ona kalan dakika. */
    fun siradaki(z: LocalDateTime): Triple<String, LocalTime, Long> {
        vakitler.firstOrNull { it.second > z.toLocalTime() }?.let { return Triple(it.first, it.second, java.time.Duration.between(z, z.toLocalDate().atTime(it.second)).toMinutes() + 1) }
        val y = yarinImsak ?: vakitler.first().second
        return Triple("İmsak", y, java.time.Duration.between(z, z.toLocalDate().plusDays(1).atTime(y)).toMinutes() + 1)
    }
}
class Mac(val zaman: LocalDateTime, val saatli: Boolean, val ev: String, val dep: String, val skor: String)
class Haber(val ad: String, val url: String, val resim: String, val zaman: Long)
class Deprem(val yer: String, val buyukluk: Double, val derinlik: String, val zaman: Long)
class Gazete(val baslik: String, val pdf: String, val satirlar: List<Pair<String, String?>>)

/** Ana sayfadaki kartlar ve bilgi sayfaları. Yanıtlar önbellekte tutulur; hiçbir kimlik gönderilmez. */
object Bilgi {
    private fun getir(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection; c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Mobile"); c.setRequestProperty("Accept-Language", "tr-TR,tr;q=0.9")
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            val b = c.inputStream.use { it.readBytes() }; val ara = Regex("charset=[\"']?([\\w-]+)", RegexOption.IGNORE_CASE)
            val k = ara.find(c.contentType ?: "")?.groupValues?.get(1) ?: ara.find(String(b, 0, minOf(b.size, 3000), Charsets.ISO_8859_1))?.groupValues?.get(1)
            return String(b, runCatching { Charset.forName(k ?: "UTF-8") }.getOrDefault(Charsets.UTF_8))
        } finally { c.disconnect() }
    }
    /** [taze] süresinden yeniyse önbellekten, değilse internetten; internet yoksa [eski] süresine kadar önbellekten. */
    private suspend fun <T> al(c: Context, ad: String, url: String, tazeDk: Int, eskiDk: Int, coz: (String) -> T?): T? = withContext(Dispatchers.IO) {
        val f = File(File(c.cacheDir, "bilgi").apply { mkdirs() }, ad); val yas = (System.currentTimeMillis() - f.lastModified()) / 60_000
        fun dosyadan() = runCatching { coz(f.readText()) }.getOrNull()
        if (f.exists() && yas in 0 until tazeDk.toLong()) dosyadan()?.let { return@withContext it }
        val yeni = runCatching { val t = getir(url); coz(t)?.also { f.writeText(t) } }.getOrNull()
        yeni ?: if (f.exists() && yas in 0 until eskiDk.toLong()) dosyadan() else null
    }

    suspend fun hava(c: Context, il: Il) = al(c, "hava-${il.ad}", "https://api.open-meteo.com/v1/forecast?latitude=${il.en}&longitude=${il.boy}&current=temperature_2m,apparent_temperature,weather_code,is_day,relative_humidity_2m,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=Europe%2FIstanbul&forecast_days=7", 20, 180) { t ->
        val o = JSONObject(t); val n = o.getJSONObject("current"); val d = o.getJSONObject("daily"); val g = d.getJSONArray("time")
        fun y(x: JSONObject, k: String) = Math.round(x.getDouble(k)).toInt()
        fun dizi(k: String, i: Int) = d.getJSONArray(k).optDouble(i, 0.0).let { if (it.isNaN()) 0 else Math.round(it).toInt() }
        HavaDurumu(y(n, "temperature_2m"), y(n, "apparent_temperature"), n.getInt("weather_code"), n.optInt("is_day", 1) == 1, y(n, "relative_humidity_2m"), y(n, "wind_speed_10m"),
            (0 until g.length()).map { i -> Gun(LocalDate.parse(g.getString(i)), dizi("weather_code", i), dizi("temperature_2m_min", i), dizi("temperature_2m_max", i), dizi("precipitation_probability_max", i)) })
    }
    fun havaAdi(k: Int) = when (k) { 0 -> "Açık"; 1 -> "Az bulutlu"; 2 -> "Parçalı bulutlu"; 3 -> "Kapalı"; 45, 48 -> "Sisli"; in 51..57 -> "Çisenti"; in 61..67 -> "Yağmurlu"; in 71..77, 85, 86 -> "Karlı"; in 80..82 -> "Sağanak"; in 95..99 -> "Gök gürültülü"; else -> "" }

    private suspend fun vakit(c: Context, il: Il, g: LocalDate) = al(c, "namaz-${il.ad}-$g", "https://api.aladhan.com/v1/timings/${g.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))}?latitude=${il.en}&longitude=${il.boy}&method=13&timezonestring=Europe%2FIstanbul", 20_000, 20_000) { t ->
        val o = JSONObject(t).getJSONObject("data").getJSONObject("timings")
        listOf("İmsak" to "Fajr", "Güneş" to "Sunrise", "Öğle" to "Dhuhr", "İkindi" to "Asr", "Akşam" to "Maghrib", "Yatsı" to "Isha").map { (ad, k) -> ad to LocalTime.parse(o.getString(k).take(5)) }
    }
    suspend fun namaz(c: Context, il: Il): Namaz? { val g = LocalDate.now(ISTANBUL); return vakit(c, il, g)?.let { Namaz(it, vakit(c, il, g.plusDays(1))?.first()?.second) } }

    private val parca = Regex("(\\d{2}\\.\\d{2}\\.\\d{4})(?:\\s|&nbsp;)*(\\d{2}:\\d{2})?|kulupI[Dd]=(\\d+)[^>]*>\\s*([^<]+?)\\s*</a>|macId=(\\d+)[^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    fun maclariCoz(html: String): List<Mac> {
        val son = html.indexOf("Sezonu Puan Cetveli").let { if (it < 0) html.length else it }; val l = mutableListOf<Mac>()
        var g: LocalDate? = null; var s: LocalTime? = null; val t = mutableListOf<String>(); var skor = ""
        for (m in parca.findAll(html.substring(0, son))) {
            val x = m.groupValues
            when {
                x[1].isNotEmpty() -> { g = runCatching { LocalDate.parse(x[1], DateTimeFormatter.ofPattern("dd.MM.yyyy")) }.getOrNull(); s = x[2].takeIf { it.isNotEmpty() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }; t.clear(); skor = "" }
                x[3].isNotEmpty() -> { t += takim(duz(x[4])); if (t.size == 2) { g?.let { l += Mac(it.atTime(s ?: LocalTime.MIDNIGHT), s != null, t[0], t[1], skor) }; t.clear(); skor = "" } }
                x[5].isNotEmpty() -> duz(x[6]).let { if (Regex("\\d+\\s*-\\s*\\d+").containsMatchIn(it)) skor = it.replace(" ", "") }
            }
        }
        return l.distinctBy { it.ev + it.dep }.sortedBy { it.zaman }
    }
    /** Sponsor ve şirket eki olmadan takım adı. */
    fun takim(a: String) = a.replace(Regex("\\s*(A\\.?Ş\\.?|Futbol Kulübü|Sportif Faaliyetler|F\\.?K\\.?)(?=\\s|$)", RegexOption.IGNORE_CASE), "").replace(Regex("^(Tümosan|Corendon|Çaykur|Arca|Rams|Zecorner|İkas|Hesap\\.com|Bitexen|Trendyol|Mondihome|Net Global|Onvo|Atakaş|Bellona|Siltaş|Yılport)\\s+", RegexOption.IGNORE_CASE), "").trim()
    suspend fun maclar(c: Context) = al(c, "maclar", "https://www.tff.org/Default.aspx?pageID=198", 60, 3000) { t -> maclariCoz(t).ifEmpty { null } }

    fun duz(h: String) = Html.fromHtml(h, Html.FROM_HTML_MODE_LEGACY).toString().replace('\uFFFC', ' ').replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()

    val KONULAR = listOf("Manşet" to "manset", "Son dakika" to "sondakika", "Gündem" to "gundem", "Ekonomi" to "ekonomi", "Spor" to "spor", "Dünya" to "dunya", "Teknoloji" to "bilim_teknoloji", "Sağlık" to "saglik", "Kültür" to "kultur_sanat")
    fun haberleriCoz(x: String): List<Haber>? = x.split("<item>").drop(1).mapNotNull { i ->
        fun et(k: String) = Regex("<$k[^>]*>(.*?)</$k>", RegexOption.DOT_MATCHES_ALL).find(i)?.groupValues?.get(1)?.replace("<![CDATA[", "")?.replace("]]>", "")?.trim().orEmpty()
        val u = et("link").replace("&amp;", "&"); val ad = duz(et("title")); if (ad.isEmpty() || !u.startsWith("http")) return@mapNotNull null
        val r = Regex("<(?:media:content|enclosure)[^>]*url=\"([^\"]+)\"").find(i)?.groupValues?.get(1).orEmpty().replace("&amp;", "&").replace("http://", "https://")
        Haber(ad, u, r, runCatching { ZonedDateTime.parse(et("pubDate"), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrDefault(0))
    }.distinctBy { it.url }.ifEmpty { null }
    suspend fun haberler(c: Context, k: String) = al(c, "haber-$k", "https://www.trthaber.com/${k}_articles.rss", 10, 1440, ::haberleriCoz)

    suspend fun depremler(c: Context): List<Deprem>? {
        val z = LocalDateTime.now(ZoneOffset.UTC).withNano(0); val f = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
        return al(c, "deprem", "https://servisnet.afad.gov.tr/apigateway/deprem/apiv2/event/filter?start=${z.minusDays(3).format(f)}&end=${z.plusHours(1).format(f)}&orderby=timedesc&minmag=2.5", 2, 720) { t ->
            val a = JSONArray(t); (0 until a.length()).map { i -> a.getJSONObject(i).let { o -> Deprem(o.optString("location"), o.optString("magnitude").toDoubleOrNull() ?: 0.0, o.optString("depth").toDoubleOrNull()?.let { "%.0f".format(TR, it) } ?: "?", LocalDateTime.parse(o.getString("date").take(19)).toInstant(ZoneOffset.UTC).toEpochMilli()) } } }
    }

    fun gazeteCoz(h: String): Gazete? {
        val bas = Regex("(\\d{1,2} \\S+ \\d{4} Tarihli ve \\d+ Sayılı Resm[îi] Gazete)").find(duz(h))?.groupValues?.get(1) ?: return null
        val pdf = Regex("href=[\"']([^\"']*/eskiler/\\d{4}/\\d{2}/\\d{8}\\.pdf)[\"']").find(h)?.groupValues?.get(1).orEmpty()
        val l = Regex("<a\\b[^>]*href=[\"']([^\"']*eskiler/\\d{4}/\\d{2}/\\d{8}-[^\"']+|[^\"']*eskiilanlar/[^\"']+)[\"'][^>]*>(.*?)</a>|<div[^>]*class=[\"'][^\"']*(?:html-title|html-subtitle)[^\"']*[\"'][^>]*>(.*?)</div>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(h).mapNotNull { m ->
            val u = m.groupValues[1]; val ad = duz(if (u.isEmpty()) m.groupValues[3] else m.groupValues[2]).trimStart('–', '—', '-', ' ')
            if (ad.isEmpty()) null else ad to if (u.isEmpty()) null else java.net.URI("https://www.resmigazete.gov.tr/").resolve(u.trim().replace(" ", "%20")).toString()
        }.toList()
        return if (l.isEmpty()) null else Gazete(bas, if (pdf.isEmpty()) "" else java.net.URI("https://www.resmigazete.gov.tr/").resolve(pdf).toString(), l)
    }
    suspend fun gazete(c: Context) = al(c, "gazete", "https://www.resmigazete.gov.tr/", 30, 1440, ::gazeteCoz)

    /** Döviz ve altın satış fiyatları (TL). */
    suspend fun kurlar(c: Context): Map<String, Double>? = al(c, "kur", "https://finans.truncgil.com/today.json", 10, 720) { t ->
        val o = JSONObject(t); val m = HashMap<String, Double>()
        listOf("USD", "EUR", "GBP", "CHF", "SAR", "AZN", "RUB", "JPY", "gram-altin", "ceyrek-altin").forEach { k -> o.optJSONObject(k)?.optString("Satış")?.replace("$", "")?.trim()?.replace(".", "")?.replace(',', '.')?.toDoubleOrNull()?.let { m[k] = it } }
        if (m.isEmpty()) null else m
    }
    suspend fun sozluk(c: Context, k: String): List<String>? = al(c, "tdk-" + k.hashCode(), "https://sozluk.gov.tr/gts?ara=" + URLEncoder.encode(k.lowercase(TR), "UTF-8"), 100_000, 100_000) { t ->
        val a = JSONArray(t).getJSONObject(0).getJSONArray("anlamlarListe"); (0 until minOf(3, a.length())).map { duz(a.getJSONObject(it).getString("anlam")) } }
    fun temizle(c: Context) { File(c.cacheDir, "bilgi").deleteRecursively() }
}

fun once(z: Long): String { val d = (System.currentTimeMillis() - z) / 60_000; return when { z <= 0 -> ""; d < 1 -> "şimdi"; d < 60 -> "$d dk önce"; d < 1440 -> "${d / 60} saat önce"; else -> java.text.SimpleDateFormat("d MMMM HH:mm", TR).format(java.util.Date(z)) } }
fun para(d: Double): String = String.format(TR, "%,.2f ₺", d)
