package com.barslan.izlesem

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.net.wifi.WifiManager
import android.net.http.HttpResponseCache
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.net.URLEncoder

data class Yapim(val id: Int, val dizi: Boolean, val ad: String, val yil: String, val puan: Double, val ozet: String, val afis: String, val genis: String, val turler: List<Int>) {
    val anahtar get() = (if (dizi) "d" else "f") + id
    fun json() = JSONObject().put("id", id).put("dizi", dizi).put("ad", ad).put("yil", yil).put("puan", puan).put("ozet", ozet.take(300)).put("afis", afis).put("genis", genis).put("turler", JSONArray(turler))
}
class Platform(val id: Int, val ad: String)
class Ayrinti(val sure: String, val oyuncular: String, val abonelik: List<Platform>, val kirala: List<Platform>)

fun yapim(o: JSONObject): Yapim = Yapim(o.getInt("id"), o.getBoolean("dizi"), o.getString("ad").take(200), o.optString("yil").take(4), o.optDouble("puan", 0.0), o.optString("ozet"), o.optString("afis"), o.optString("genis"),
    o.optJSONArray("turler")?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty())

val TURLER = mapOf(28 to "Aksiyon", 12 to "Macera", 16 to "Animasyon", 35 to "Komedi", 80 to "Suç", 99 to "Belgesel", 18 to "Dram", 10751 to "Aile", 14 to "Fantastik", 36 to "Tarih", 27 to "Korku", 10402 to "Müzik",
    9648 to "Gizem", 10749 to "Romantik", 878 to "Bilim kurgu", 53 to "Gerilim", 10752 to "Savaş", 37 to "Western", 10759 to "Aksiyon", 10762 to "Çocuk", 10764 to "Reality", 10765 to "Bilim kurgu", 10768 to "Savaş")

/** Film ve dizi bilgisi TMDB'den, hangi platformda olduğu JustWatch'tan (TMDB üzerinden) gelir. */
object Tmdb {
    fun anahtar(c: Context) = p(c).getString("tmdb", "").orEmpty().ifBlank { BuildConfig.TMDB_TOKEN }
    fun p(c: Context) = c.getSharedPreferences("izlesem", Context.MODE_PRIVATE)
    class AnahtarHatasi : IOException()

    fun al(c: Context, yol: String, vararg q: Pair<String, String>): JSONObject {
        val k = anahtar(c)
        val uzun = k.startsWith("eyJ")
        val s = (q.toList() + ("language" to "tr-TR") + if (uzun) emptyList() else listOf("api_key" to k)).joinToString("&") { it.first + "=" + URLEncoder.encode(it.second, "UTF-8") }
        val b = URL("https://api.themoviedb.org/3$yol?$s").openConnection() as HttpURLConnection
        b.connectTimeout = 12_000; b.readTimeout = 15_000
        if (uzun) b.setRequestProperty("Authorization", "Bearer $k")
        try {
            if (b.responseCode == 401) throw AnahtarHatasi()
            if (b.responseCode != 200) throw IOException("HTTP ${b.responseCode}")
            return JSONObject(b.inputStream.bufferedReader().readText())
        } finally { b.disconnect() }
    }
    private fun coz(o: JSONObject, dizi: Boolean): Yapim? {
        fun y(k: String) = if (o.isNull(k)) "" else o.optString(k)
        val ad = y(if (dizi) "name" else "title"); if (ad.isBlank()) return null
        val t = o.optJSONArray("genre_ids")
        return Yapim(o.getInt("id"), dizi, ad, y(if (dizi) "first_air_date" else "release_date").take(4), o.optDouble("vote_average", 0.0), y("overview"), y("poster_path"), y("backdrop_path"), t?.let { a -> (0 until a.length()).map { a.getInt(it) } }.orEmpty())
    }
    private fun liste(o: JSONObject, dizi: Boolean?): List<Yapim> { val a = o.getJSONArray("results")
        return (0 until a.length()).mapNotNull { i -> val x = a.getJSONObject(i); val tur = x.optString("media_type")
            if (dizi == null && tur != "tv" && tur != "movie") null else coz(x, dizi ?: (tur == "tv")) } }

    /** Türkiye'de abonelikle izlenebilen, beğenilen yapımlar. */
    fun kesfet(c: Context, dizi: Boolean, platformlar: Set<Int>, turler: List<Int> = emptyList(), sayfa: Int = 1): List<Yapim> = liste(al(c, if (dizi) "/discover/tv" else "/discover/movie", *buildList {
        add("watch_region" to "TR"); add("with_watch_monetization_types" to "flatrate|free|ads"); add("sort_by" to "popularity.desc"); add("vote_count.gte" to "80"); add("vote_average.gte" to "6"); add("include_adult" to "false"); add("page" to "$sayfa")
        if (platformlar.isNotEmpty()) add("with_watch_providers" to platformlar.joinToString("|"))
        if (turler.isNotEmpty()) add("with_genres" to turler.joinToString("|"))
        if (dizi) add("without_genres" to "10763|10767|10766")
    }.toTypedArray()), dizi).filter { it.afis.isNotBlank() }
    fun ara(c: Context, s: String): List<Yapim> = liste(al(c, "/search/multi", "query" to s, "include_adult" to "false", "region" to "TR"), null).filter { it.afis.isNotBlank() }

    fun ayrinti(c: Context, y: Yapim): Ayrinti {
        val o = al(c, (if (y.dizi) "/tv/" else "/movie/") + y.id, "append_to_response" to "credits,watch/providers")
        val sure = if (y.dizi) o.optInt("number_of_seasons").let { if (it > 0) "$it sezon" else "" } else o.optInt("runtime").let { if (it > 0) (if (it >= 60) "${it / 60} sa " else "") + "${it % 60} dk" else "" }
        val cast = o.optJSONObject("credits")?.optJSONArray("cast")
        val tr = o.optJSONObject("watch/providers")?.optJSONObject("results")?.optJSONObject("TR")
        fun pl(vararg k: String) = k.flatMap { x -> tr?.optJSONArray(x)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty() }.map { Platform(it.getInt("provider_id"), it.getString("provider_name")) }.distinctBy { it.id }
        return Ayrinti(sure, (0 until minOf(4, cast?.length() ?: 0)).joinToString(", ") { cast!!.getJSONObject(it).optString("name") }, pl("flatrate", "free", "ads"), pl("rent", "buy"))
    }
    fun platformlar(c: Context): List<Platform> { val a = al(c, "/watch/providers/movie", "watch_region" to "TR").getJSONArray("results")
        return (0 until a.length()).map { a.getJSONObject(it) }.sortedBy { it.optInt("display_priority", 999) }.map { Platform(it.getInt("provider_id"), it.getString("provider_name")) }.take(24) }
    fun secili(c: Context): Set<Int> = p(c).getStringSet("platform", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
}

object Resim {
    private val bellek = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    fun kur(c: Context) { if (HttpResponseCache.getInstalled() == null) runCatching { HttpResponseCache.install(File(c.cacheDir, "http"), 60L * 1024 * 1024) } }
    fun hazir(u: String): Bitmap? = bellek.get(u)
    fun al(u: String): Bitmap? = bellek.get(u) ?: runCatching {
        val b = URL("https://image.tmdb.org/t/p/$u").openConnection() as HttpURLConnection; b.connectTimeout = 12_000; b.readTimeout = 15_000
        try { b.inputStream.use { BitmapFactory.decodeStream(it) } } finally { b.disconnect() }
    }.getOrNull()?.also { bellek.put(u, it) }
}

/** İzleme listesi. Aynı Wi-Fi'da telefon ve TV'de uygulama açıkken kendiliğinden eşitlenir. */
object Liste {
    private class Kayit(val y: Yapim, val t: Long, val silindi: Boolean)
    private val hepsi = LinkedHashMap<String, Kayit>()
    val gorunen = mutableStateListOf<Yapim>()
    private const val KAPI = 47315
    @Volatile private var soket: DatagramSocket? = null
    private var ctx: Context? = null
    private val el = android.os.Handler(android.os.Looper.getMainLooper())

    fun yukle(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        runCatching { val a = JSONArray(Tmdb.p(c).getString("liste", "[]")); for (i in 0 until a.length()) kat(a.getJSONObject(i)) }
        goster()
    }
    private fun kat(o: JSONObject): Boolean {
        val y = yapim(o.getJSONObject("y")); val t = o.getLong("t").coerceAtMost(System.currentTimeMillis() + 60_000)
        val e = hepsi[y.anahtar]
        if (e != null && e.t >= t || e == null && hepsi.size >= 500) return false
        hepsi[y.anahtar] = Kayit(y, t, o.optBoolean("s")); return true
    }
    private fun json(k: Kayit) = JSONObject().put("y", k.y.json()).put("t", k.t).put("s", k.silindi)
    private fun yaz() { ctx?.let { c -> Tmdb.p(c).edit().putString("liste", JSONArray().apply { hepsi.values.forEach { put(json(it)) } }.toString()).apply() } }
    private fun goster() { gorunen.clear(); gorunen.addAll(hepsi.values.filter { !it.silindi }.sortedByDescending { it.t }.map { it.y }) }
    fun var1(y: Yapim) = gorunen.any { it.anahtar == y.anahtar }
    fun degistir(y: Yapim) {
        val k = Kayit(y, System.currentTimeMillis(), var1(y)); hepsi[y.anahtar] = k; goster(); yaz()
        val v = json(k).toString(); Thread { yolla(v, null) }.start()
    }

    fun esitlemeyiBaslat(c: Context) {
        if (soket != null) return
        val s = runCatching { DatagramSocket(null).apply { reuseAddress = true; broadcast = true; bind(InetSocketAddress(KAPI)) } }.getOrNull() ?: return
        soket = s
        val kilit = runCatching { c.applicationContext.getSystemService(WifiManager::class.java).createMulticastLock("izlesem").apply { setReferenceCounted(false); acquire() } }.getOrNull()
        Thread {
            yolla("NEIZLESEM?", null)
            val b = ByteArray(8192)
            while (!s.isClosed) {
                val p = DatagramPacket(b, b.size)
                if (runCatching { s.receive(p) }.isFailure) break
                if (!p.address.isSiteLocalAddress) continue
                val m = String(p.data, 0, p.length, Charsets.UTF_8); val adres = p.address
                el.post {
                    if (m == "NEIZLESEM?") { val l = hepsi.values.map { json(it).toString() }; Thread { l.forEach { yolla(it, adres); Thread.sleep(8) } }.start() }
                    else if (runCatching { kat(JSONObject(m)) }.getOrDefault(false)) { goster(); yaz() }
                }
            }
            runCatching { kilit?.release() }
        }.start()
    }
    fun esitlemeyiBitir() { soket?.close(); soket = null }
    private fun yolla(m: String, a: InetAddress?) { val b = m.toByteArray(); runCatching { soket?.send(DatagramPacket(b, b.size, a ?: InetAddress.getByName("255.255.255.255"), KAPI)) } }
}

/** Platformun uygulamasını açar; Netflix doğrudan aramayla açılır. */
fun platformAc(c: Context, p: Platform, y: Yapim): Boolean {
    val ad = p.ad.lowercase()
    fun ac(i: Intent) = runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    val pm = c.packageManager
    val aranan = when { "netflix" in ad -> listOf("netflix"); "prime" in ad || "amazon" in ad -> listOf("prime video", "amazon video"); "disney" in ad -> listOf("disney"); "hbo" in ad || ad.startsWith("max") || "blutv" in ad -> listOf("hbo max", "max", "blutv")
        "apple" in ad -> listOf("apple tv"); "tv+" in ad || "turkcell" in ad -> listOf("tv+"); "youtube" in ad -> listOf("youtube"); else -> listOf(ad.substringBefore(" ")) }
    val uyg = pm.getInstalledApplications(0).firstOrNull { a -> pm.getApplicationLabel(a).toString().lowercase().trim().let { l -> aranan.any { if (it.length < 5) l == it else l.startsWith(it) } } }?.packageName
    if (uyg != null) {
        if ("netflix" in ad && ac(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.netflix.com/search?q=" + Uri.encode(y.ad))).setPackage(uyg))) return true
        (pm.getLeanbackLaunchIntentForPackage(uyg) ?: pm.getLaunchIntentForPackage(uyg))?.let { return ac(it) }
    }
    return ac(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(p.ad) + "&c=apps")))
}
