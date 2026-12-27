package com.barslan.iptv

import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

object Ag0 {
    const val UA = "BarTV/1.0 (Android) ExoPlayer"
    fun ac(url: String, ua: String = "", bekle: Int = 60_000): HttpURLConnection {
        var u = url
        repeat(6) {
            val c = (URL(u).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = bekle; instanceFollowRedirects = false; setRequestProperty("User-Agent", ua.ifEmpty { UA }); setRequestProperty("Accept", "*/*") }
            val k = c.responseCode
            if (k in 300..399) { val y = c.getHeaderField("Location") ?: throw IOException("Yönlendirme hatalı"); c.disconnect(); u = URL(URL(u), y).toString() }
            else if (k !in 200..299) { c.disconnect(); throw IOException(when (k) { 401, 403 -> "Sunucu izin vermedi ($k)"; 404 -> "Adres bulunamadı (404)"; else -> "Sunucu yanıtı: $k" }) }
            else return c
        }
        throw IOException("Çok fazla yönlendirme")
    }
    fun <T> akis(url: String, ua: String = "", f: (InputStream) -> T): T { val c = ac(url, ua); return try { c.inputStream.use(f) } finally { c.disconnect() } }
    fun yazi(url: String, ua: String = "") = akis(url, ua) { it.bufferedReader().readText() }
}

/** Xtream Codes hesabı. */
class Xtream(private val k: Kaynak) {
    private val taban = k.url.trim().trimEnd('/').let { if ("://" in it) it else "http://$it" }.substringBefore("/player_api.php").substringBefore("/get.php")
    private fun e(s: String) = URLEncoder.encode(s, "UTF-8")
    private val api = "$taban/player_api.php?username=${e(k.kullanici)}&password=${e(k.sifre)}"
    val epgAdresi = "$taban/xmltv.php?username=${e(k.kullanici)}&password=${e(k.sifre)}"

    /** Hesabın durumu; giriş yapılamazsa hata verir. */
    fun hesap(): JSONObject {
        val j = runCatching { JSONObject(Ag0.yazi(api, k.ua)) }.getOrElse { if (it is IOException) throw it else throw IOException("Bu adres Xtream sunucusu gibi yanıt vermedi") }
        val u = j.optJSONObject("user_info") ?: throw IOException("Hesap bilgisi alınamadı")
        if (u.optString("auth", "1") == "0") throw IOException("Kullanıcı adı ya da şifre yanlış")
        return j
    }

    fun doldur(ilerle: (String) -> Unit, ver: (Oge) -> Unit): Int {
        var n = 0
        ilerle("Canlı kanallar alınıyor…")
        val g1 = gruplar("get_live_categories")
        dizi("get_live_streams") { m -> val id = m["stream_id"] ?: return@dizi; n++
            ver(Oge("${k.id}:$CANLI:$id", k.id, CANLI, m["name"].orEmpty(), m["stream_icon"].orEmpty(), g1[m["category_id"]] ?: "Diğer", epg = m["epg_channel_id"].orEmpty().trim().lowercase(), no = m["num"]?.toIntOrNull() ?: n,
                arsiv = if (m["tv_archive"] == "1") (m["tv_archive_duration"]?.toIntOrNull() ?: 0).coerceAtLeast(1) else 0, arsivTur = "xtream", xid = id, uzanti = "ts", ua = k.ua, eklendi = m["added"]?.toLongOrNull() ?: 0)) }
        ilerle("Filmler alınıyor…")
        runCatching { val g2 = gruplar("get_vod_categories")
            dizi("get_vod_streams") { m -> val id = m["stream_id"] ?: return@dizi; n++
                ver(Oge("${k.id}:$FILM:$id", k.id, FILM, m["name"].orEmpty(), m["stream_icon"].orEmpty(), g2[m["category_id"]] ?: "Diğer", no = n, xid = id, uzanti = m["container_extension"].orEmpty().ifEmpty { "mp4" }, puan = m["rating"].orEmpty(), ua = k.ua, eklendi = m["added"]?.toLongOrNull() ?: 0)) } }
        ilerle("Diziler alınıyor…")
        runCatching { val g3 = gruplar("get_series_categories")
            dizi("get_series") { m -> val id = m["series_id"] ?: return@dizi; n++
                ver(Oge("${k.id}:$DIZI:$id", k.id, DIZI, m["name"].orEmpty(), m["cover"].orEmpty(), g3[m["category_id"]] ?: "Diğer", no = n, xid = id, puan = m["rating"].orEmpty(), yil = m["releaseDate"].orEmpty().take(4), ua = k.ua, eklendi = m["last_modified"]?.toLongOrNull() ?: 0)) } }
        return n
    }

    private fun gruplar(a: String) = HashMap<String, String>().also { h -> dizi(a) { m -> h[m["category_id"].orEmpty()] = m["category_name"].orEmpty().ifEmpty { "Diğer" } } }

    /** Büyük JSON dizisini tek tek okur; içteki listeleri atlar. */
    private fun dizi(eylem: String, f: (Map<String, String>) -> Unit) = Ag0.akis("$api&action=$eylem", k.ua) { i ->
        JsonReader(i.bufferedReader()).use { r ->
            r.isLenient = true
            if (r.peek() != JsonToken.BEGIN_ARRAY) return@use
            r.beginArray()
            while (r.hasNext()) {
                if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                val m = HashMap<String, String>(); r.beginObject()
                while (r.hasNext()) { val ad = r.nextName(); when (r.peek()) { JsonToken.STRING, JsonToken.NUMBER -> m[ad] = r.nextString(); JsonToken.BOOLEAN -> m[ad] = if (r.nextBoolean()) "1" else "0"; else -> r.skipValue() } }
                r.endObject(); f(m)
            }
            r.endArray()
        }
    }

    fun adres(o: Oge, hls: Boolean = false) = when (o.tur) {
        CANLI -> "$taban/live/${yol(k.kullanici)}/${yol(k.sifre)}/${o.xid}." + if (hls) "m3u8" else "ts"
        FILM -> "$taban/movie/${yol(k.kullanici)}/${yol(k.sifre)}/${o.xid}.${o.uzanti}"
        else -> "$taban/series/${yol(k.kullanici)}/${yol(k.sifre)}/${o.xid}.${o.uzanti}"
    }
    private fun yol(s: String) = e(s).replace("+", "%20")

    /** Sunucu kendi saat diliminde ister. */
    fun arsiv(o: Oge, bas: Long, bit: Long): String {
        val dilim = runCatching { ZoneId.of(hesap().getJSONObject("server_info").getString("timezone")) }.getOrDefault(ZoneId.of("UTC"))
        val z = Instant.ofEpochSecond(bas).atZone(dilim).format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm"))
        return "$taban/timeshift/${yol(k.kullanici)}/${yol(k.sifre)}/${((bit - bas) / 60).coerceAtLeast(1)}/$z/${o.xid}.ts"
    }

    /** Tek kanalın yayın akışı: [tam] arşivli tüm günler, değilse sıradaki birkaç program. */
    fun akis(o: Oge, tam: Boolean): List<Program> {
        val j = JSONObject(Ag0.yazi("$api&action=" + (if (tam) "get_simple_data_table" else "get_short_epg&limit=12") + "&stream_id=${o.xid}", k.ua)).optJSONArray("epg_listings") ?: return emptyList()
        fun coz(s: String) = runCatching { String(Base64.decode(s, Base64.DEFAULT)) }.getOrDefault(s)
        return (0 until j.length()).mapNotNull { i -> j.optJSONObject(i)?.let { p -> val b = p.optString("start_timestamp").toLongOrNull() ?: return@let null; Program(o.epg, b * 1000, (p.optString("stop_timestamp").toLongOrNull() ?: (b + 1800)) * 1000, coz(p.optString("title")).trim(), coz(p.optString("description")).trim()) } }
    }

    fun film(o: Oge): Ayrinti {
        val i = JSONObject(Ag0.yazi("$api&action=get_vod_info&vod_id=${o.xid}", k.ua)).optJSONObject("info") ?: return Ayrinti()
        return ayrinti(i)
    }
    /** Dizinin bölümleri ve ayrıntısı. */
    fun diziBilgi(o: Oge): Pair<Ayrinti, List<Oge>> {
        val j = JSONObject(Ag0.yazi("$api&action=get_series_info&series_id=${o.xid}", k.ua)); val l = ArrayList<Oge>()
        fun sezon(s: Int, a: JSONArray) { for (n in 0 until a.length()) { val b = a.optJSONObject(n) ?: continue; val id = b.optString("id"); val inf = b.optJSONObject("info")
            l.add(Oge("${k.id}:$BOLUM:$id", k.id, BOLUM, b.optString("title").ifEmpty { "${b.optInt("episode_num", n + 1)}. bölüm" }, inf?.optString("movie_image").orEmpty().ifEmpty { o.logo }, o.grup, ust = o.anahtar, sezon = b.optInt("season", s), bolum = b.optInt("episode_num", n + 1), xid = id, uzanti = b.optString("container_extension").ifEmpty { "mp4" }, ua = k.ua)) } }
        when (val e = j.opt("episodes")) { is JSONObject -> e.keys().forEach { s -> e.optJSONArray(s)?.let { sezon(s.toIntOrNull() ?: 1, it) } }; is JSONArray -> for (s in 0 until e.length()) e.optJSONArray(s)?.let { sezon(s + 1, it) } }
        return ayrinti(j.optJSONObject("info") ?: JSONObject()) to l
    }
    private fun ayrinti(i: JSONObject): Ayrinti {
        fun s(vararg k: String) = k.firstNotNullOfOrNull { a -> i.opt(a)?.takeIf { it is String || it is Number }?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "null" } }.orEmpty()
        val arka = i.optJSONArray("backdrop_path")?.optString(0).orEmpty().ifEmpty { s("backdrop_path") }
        return Ayrinti(s("plot", "description"), s("cast", "actors"), s("director"), s("genre"), s("releasedate", "releaseDate", "release_date").take(4), s("rating"), s("duration"), arka, s("movie_image", "cover_big", "cover"), s("youtube_trailer"))
    }
}

data class Ayrinti(val konu: String = "", val oyuncular: String = "", val yonetmen: String = "", val turu: String = "", val yil: String = "", val puan: String = "", val sure: String = "", val arka: String = "", val afis: String = "", val fragman: String = "") {
    fun tamamla(b: Ayrinti) = Ayrinti(konu.ifEmpty { b.konu }, oyuncular.ifEmpty { b.oyuncular }, yonetmen.ifEmpty { b.yonetmen }, turu.ifEmpty { b.turu }, yil.ifEmpty { b.yil }, puan.takeIf { it.isNotEmpty() && it != "0" } ?: b.puan, sure.ifEmpty { b.sure }, arka.ifEmpty { b.arka }, afis.ifEmpty { b.afis }, fragman.ifEmpty { b.fragman })
}

/** Listede bilgi yoksa afiş, konu ve oyuncular TMDB'den gelir; yalnızca filmin adı gönderilir. */
object Tmdb {
    private val YIL = Regex("[(\\[]((?:19|20)\\d{2})[)\\]]")
    fun bul(o: Oge): Ayrinti? = runCatching {
        if (BuildConfig.TMDB_TOKEN.isEmpty()) return null
        val t = if (o.tur == FILM) "movie" else "tv"; val s = esles(o, t) ?: return null
        val d = al("$t/${s.getInt("id")}?language=tr-TR&append_to_response=credits")
        fun img(k: String, b: String) = d.optString(k).takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/$b$it" }.orEmpty()
        fun adlar(a: JSONArray?, n: Int) = a?.let { l -> (0 until minOf(n, l.length())).joinToString(", ") { l.getJSONObject(it).optString("name") } }.orEmpty()
        val ekip = d.optJSONObject("credits")?.optJSONArray("crew"); val yon = ekip?.let { l -> (0 until l.length()).map { l.getJSONObject(it) }.firstOrNull { it.optString("job") == "Director" }?.optString("name") }.orEmpty()
        Ayrinti(d.optString("overview"), adlar(d.optJSONObject("credits")?.optJSONArray("cast"), 8), yon, adlar(d.optJSONArray("genres"), 3), d.optString("release_date").ifEmpty { d.optString("first_air_date") }.take(4),
            "%.1f".format(java.util.Locale.ROOT, d.optDouble("vote_average", 0.0)), d.optInt("runtime").let { if (it > 0) "$it dk" else "" }, img("backdrop_path", "w1280"), img("poster_path", "w500"))
    }.getOrNull()
    private fun esles(o: Oge, t: String): JSONObject? {
        val yil = YIL.find(o.ad)?.groupValues?.get(1) ?: o.yil; val ad = Metin.temizAd(YIL.replace(o.ad, " "))
        val r = al("search/$t?language=tr-TR&query=" + URLEncoder.encode(ad, "UTF-8") + if (yil.length == 4) (if (t == "movie") "&year=$yil" else "&first_air_date_year=$yil") else "").optJSONArray("results") ?: return null
        val iz = Metin.ara(ad)
        return (0 until r.length()).map { r.getJSONObject(it) }.firstOrNull { x -> listOf("title", "name", "original_title", "original_name").any { Metin.ara(x.optString(it)) == iz } }
    }
    /** Oyuncunun yapımları: ad ve tür. */
    fun kisi(ad: String): List<Pair<String, Int>> = runCatching {
        if (BuildConfig.TMDB_TOKEN.isEmpty()) return emptyList()
        val id = al("search/person?query=" + URLEncoder.encode(ad, "UTF-8")).getJSONArray("results").optJSONObject(0)?.getInt("id") ?: return emptyList()
        val c = al("person/$id/combined_credits?language=tr-TR").getJSONArray("cast")
        (0 until c.length()).map { c.getJSONObject(it) }.sortedByDescending { it.optDouble("popularity") }.take(80).flatMap { x -> val t = if (x.optString("media_type") == "tv") DIZI else FILM; listOf(x.optString("title").ifEmpty { x.optString("name") }, x.optString("original_title").ifEmpty { x.optString("original_name") }).filter { it.isNotEmpty() }.distinct().map { it to t } }
    }.getOrDefault(emptyList())
    /** TMDB'nin bu yapımı izleyenlere önerdiği adlar (Türkçe ve özgün). */
    fun benzerAdlar(o: Oge): List<String> = runCatching {
        if (BuildConfig.TMDB_TOKEN.isEmpty()) return emptyList()
        val t = if (o.tur == FILM) "movie" else "tv"; val s = esles(o, t) ?: return emptyList()
        val r = al("$t/${s.getInt("id")}/recommendations?language=tr-TR").getJSONArray("results")
        (0 until r.length()).map { r.getJSONObject(it) }.flatMap { listOf(it.optString("title").ifEmpty { it.optString("name") }, it.optString("original_title").ifEmpty { it.optString("original_name") }) }.filter { it.isNotEmpty() }.distinct()
    }.getOrDefault(emptyList())
    private fun al(y: String): JSONObject { val c = (URL("https://api.themoviedb.org/3/$y").openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000; setRequestProperty("Authorization", "Bearer ${BuildConfig.TMDB_TOKEN}"); setRequestProperty("Accept", "application/json") }; return try { JSONObject(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() } }
}
