package com.barslan.maclar

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * live-football-api.com: her istek kullanıcının kendi hesabından kredi harcar. Bu yüzden yalnızca kişi istatistik
 * sekmesini açtığında ve asıl kaynakta istatistik yokken sorulur; cevaplar saklanır, canlı skor için hiç kullanılmaz.
 */
object EkVeri {
    class Sonuc(val ista: List<Ista>, val kanallar: List<String>)
    class Hata(m: String) : Exception(m)
    private const val KOK = "http://10.0.2.2:8099/api/v1/"
    private val AD = mapOf("possession" to "Topla Oynama", "shots" to "Toplam Şut", "shots_on_target" to "İsabetli Şut", "corners" to "Korner", "fouls" to "Faul", "offsides" to "Ofsayt", "yellow_cards" to "Sarı Kart", "red_cards" to "Kırmızı Kart", "saves" to "Kurtarış", "passes" to "Pas")

    private fun cek(yol: String): String {
        val c = URL("$KOK$yol&api_key=" + URLEncoder.encode(Depo.ekAnahtar, "UTF-8")).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", KIMLIK)
        try {
            when (c.responseCode) { 200 -> {}; 401 -> throw Hata("Anahtar kabul edilmedi. Ayarlar'dan yeniden gir."); 403 -> throw Hata("Football API isteği reddetti: anahtar hatalı ya da kredi bitmiş."); 429 -> throw Hata("Çok sık istek gönderildi, biraz sonra dene."); else -> throw Hata("Football API cevap vermedi (${c.responseCode}).") }
            val t = c.inputStream.bufferedReader().readText(); val j = JSONObject(t)
            if (j.has("credits_remaining")) Depo.ekKrediYaz(j.optInt("credits_remaining", -1))
            if (!j.optBoolean("success", true)) throw Hata(j.optString("message").ifEmpty { "Football API cevap vermedi." })
            return j.optJSONObject("data")?.toString() ?: throw Hata("Bu maç için veri yok.")
        } finally { c.disconnect() }
    }

    fun sade(s: String): Set<String> = Normalizer.normalize(s.lowercase(Locale("tr", "TR")).replace('ı', 'i'), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").split(Regex("[^a-z0-9]+")).filter { it.length > 2 && it !in setOf("spor", "kulubu", "club", "the", "afc") }.toSet()
    private fun benzer(a: String, b: String): Int { val x = sade(a); val y = sade(b); return x.count { k -> y.any { it == k || (k.length >= 5 && it.length >= 5 && (it.startsWith(k.take(5)) || k.startsWith(it.take(5)))) } } }
    private fun utc(t: Long, k: String) = SimpleDateFormat(k, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(t))

    /** Maçı günün listesinde bulur: başlama saati aynı olmalı, iki takımın adı da benzemeli; yalnızca biri benziyorsa tek aday olmalı. */
    fun bul(liste: JSONObject, m: Mac): String? {
        val dk = utc(m.ts, "HH:mm").let { it.take(2).toInt() * 60 + it.takeLast(2).toInt() }
        val aday = liste.liste("matches").mapNotNull { x ->
            val s = x.y("kickoff").split(":").mapNotNull { it.toIntOrNull() }; if (s.size < 2 || abs(s[0] * 60 + s[1] - dk) > 20) return@mapNotNull null
            Triple(x.y("id"), benzer(m.ev.ad, x.o("home").y("name")), benzer(m.dep.ad, x.o("away").y("name")))
        }.filter { it.first.isNotEmpty() }
        return (aday.filter { it.second > 0 && it.third > 0 }.maxByOrNull { it.second + it.third } ?: aday.filter { it.second + it.third > 0 }.singleOrNull())?.first
    }

    fun coz(d: JSONObject): Sonuc = Sonuc(
        d.liste("stats").map { Ista(AD[it.y("type")] ?: it.y("label"), it.y("home").removeSuffix("%"), it.y("away").removeSuffix("%")) }.filter { it.ev.isNotEmpty() && it.dep.isNotEmpty() },
        d.optJSONArray("tv_channels")?.let { l -> (0 until l.length()).map { l.optString(it) }.filter { it.isNotEmpty() } }.orEmpty())

    class Oyuncu(val boy: Int, val kilo: Int, val ayak: String, val deger: String)
    private fun oyuncuCoz(j: JSONObject) = Oyuncu(sayi(j.y("height")), sayi(j.y("weight")), when (j.y("foot").lowercase(Locale.US)) { "left" -> "Sol"; "right" -> "Sağ"; "both" -> "İki ayak"; "" -> ""; else -> j.y("foot") }, j.y("market_value"))
    private fun sayi(s: String) = Regex("\\d+").find(s)?.value?.toIntOrNull() ?: 0
    /** Daha önce kredi harcanıp alınmışsa yeniden sorulmaz. */
    fun saklanan(slug: String): Oyuncu? = runCatching { Depo.ekOku("ek/oyuncu/$slug")?.let { oyuncuCoz(JSONObject(it)) } }.getOrNull()
    fun oyuncu(slug: String, o: OyuncuBilgi): Oyuncu = oyuncuCoz(JSONObject(Depo.metinAra("ek/oyuncu/$slug", 45L * 86_400_000) {
        val d = JSONObject(cek("player_search?q=" + URLEncoder.encode(o.ad, "UTF-8") + "&lang=tr"))
        val l = d.keys().asSequence().toList().flatMap { d.liste(it) }.filter { it.y("id").isNotEmpty() || it.y("player_id").isNotEmpty() }
        // Aynı adlılar arasından doğum tarihi ya da kulübü tutan; hiçbiri yazmıyorsa ilk sonuç, aşağıda doğum tarihiyle denetlenir
        val a = l.firstOrNull { it.y("birthdate").take(10) == o.dogum && o.dogum.isNotEmpty() } ?: l.firstOrNull { o.takim != null && benzer(o.takim.ad, it.o("team").y("name") + " " + it.y("team") + " " + it.o("current_team").y("name") + " " + it.y("team_name")) > 0 } ?: l.firstOrNull() ?: throw Hata("Bu oyuncu Football API'de bulunamadı.")
        val p = cek("player?player_id=" + URLEncoder.encode(a.y("id").ifEmpty { a.y("player_id") }, "UTF-8") + "&lang=tr"); val dt = JSONObject(p).y("birthdate").take(10)
        if (dt.isNotEmpty() && o.dogum.isNotEmpty() && dt != o.dogum) throw Hata("Football API'de aynı adlı başka biri çıktı."); p
    }))

    fun al(m: Mac): Sonuc {
        val yarim = 30 * 60_000L; val uzun = 5L * 86_400_000
        // Maç numaraları değişmez: biten günün listesi uzun süre yeniden istenmez
        val gun = JSONObject(Depo.metinAra("ek/gun/" + utc(m.ts, "yyyy-MM-dd"), if (m.bitti) uzun else 12 * 60 * 60_000L) { cek("matches?date=" + utc(m.ts, "yyyy-MM-dd") + "&lang=tr") })
        val id = bul(gun, m) ?: throw Hata("Bu maç Football API'de bulunamadı.")
        return coz(JSONObject(Depo.metinAra("ek/mac/$id/" + m.bitti, if (m.bitti) uzun else 5 * 60_000L) { cek("live_match_details?match_id=" + URLEncoder.encode(id, "UTF-8") + "&lang=tr") }))
    }
}
