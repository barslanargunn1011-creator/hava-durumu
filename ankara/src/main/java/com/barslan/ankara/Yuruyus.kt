package com.barslan.ankara

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class YuruYol(val noktalar: List<Nokta>, val metre: Int, val adimlar: List<String>)

/** Adım adım yürüyüş tarifi: FOSSGIS'in herkese açık OSRM sunucusu (OpenStreetMap verisi). Yalnızca rota ayrıntısı açılınca sorulur. */
object Yuruyus {
    private val bellek = ConcurrentHashMap<String, YuruYol>()

    suspend fun al(a: Nokta, b: Nokta): YuruYol? = withContext(Dispatchers.IO) {
        val k = String.format(Locale.ROOT, "%.5f,%.5f;%.5f,%.5f", a.lng, a.lat, b.lng, b.lat)
        bellek[k] ?: runCatching {
            val c = URL("https://routing.openstreetmap.de/routed-foot/route/v1/foot/$k?steps=true&geometries=geojson&overview=full").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("User-Agent", "AnkaraUlasim/1.0 (Android)")
                oku(JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }))
            } finally { c.disconnect() }
        }.getOrNull()?.takeIf { it.metre <= a.metre(b) * 4 + 600 }?.also { bellek[k] = it } // Hedef yolun ortasına düşünce sunucu kilometrelerce dolaştırıyor
    }

    private fun oku(j: JSONObject): YuruYol {
        val r = j.getJSONArray("routes").getJSONObject(0)
        val g = r.getJSONObject("geometry").getJSONArray("coordinates")
        val adim = ArrayList<Triple<String, String, Int>>()
        val s = r.getJSONArray("legs").getJSONObject(0).getJSONArray("steps")
        for (i in 0 until s.length()) {
            val o = s.getJSONObject(i); val m = o.getJSONObject("maneuver"); val d = o.getDouble("distance").toInt(); val ad = o.optString("name")
            if (m.optString("type") == "arrive") continue
            val yon = hareket(m.optString("type"), m.optString("modifier"))
            val son = adim.lastOrNull()
            // Adsız kısa parçalar ve düz devamlar önceki adıma katılır
            if (son != null && (d < 15 || (yon == DUZ && (ad.isEmpty() || ad == son.second)))) adim[adim.lastIndex] = son.copy(third = son.third + d)
            else adim += Triple(yon, ad, d)
        }
        return YuruYol((0 until g.length()).map { i -> g.getJSONArray(i).let { Nokta(it.getDouble(1), it.getDouble(0)) } }, r.getDouble("distance").toInt(),
            adim.map { (y, ad, d) -> listOf(y, ad, "$d m").filter { it.isNotEmpty() }.joinToString(" · ") })
    }

    private const val DUZ = "Düz devam et"
    fun hareket(tur: String, yon: String): String = when {
        tur == "depart" -> "Yürümeye başla"
        tur.contains("roundabout") || tur == "rotary" -> "Kavşağı geç"
        yon == "left" -> "Sola dön"; yon == "right" -> "Sağa dön"
        yon == "slight left" -> "Hafif sola dön"; yon == "slight right" -> "Hafif sağa dön"
        yon == "sharp left" -> "Keskin sola dön"; yon == "sharp right" -> "Keskin sağa dön"
        yon == "uturn" -> "Geri dön"
        else -> DUZ
    }
}
