package com.barslan.ankara

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Otobüs hattının yol üstündeki gerçek izi: duraklar arası, FOSSGIS'in herkese açık OSRM sunucusundan (OpenStreetMap verisi). */
object YolSekli {
    private val bellek = ConcurrentHashMap<List<Nokta>, List<Nokta>>()
    private const val PARCA = 50

    /** [d]: sırayla duraklar. Yolu bulunamayan aralar düz çizgi kalır; sunucuya hiç ulaşılamazsa null. */
    suspend fun al(d: List<Nokta>): List<Nokta>? = withContext(Dispatchers.IO) {
        if (d.size < 2) return@withContext null
        bellek[d]?.let { return@withContext it }
        val son = ArrayList<Nokta>(); var i = 0; var oldu = false; var eksik = false
        while (i < d.size - 1) {
            val l = d.subList(i, minOf(i + PARCA, d.size)); val x = runCatching { sor(l) }.getOrNull()
            if (x != null) oldu = true else eksik = true
            son += x ?: l; i += l.size - 1
        }
        son.takeIf { oldu }?.also { if (!eksik) bellek[d.toList()] = it }
    }

    private fun sor(l: List<Nokta>): List<Nokta> {
        val k = l.joinToString(";") { String.format(Locale.ROOT, "%.5f,%.5f", it.lng, it.lat) }
        val c = URL("https://routing.openstreetmap.de/routed-car/route/v1/driving/$k?steps=true&geometries=geojson&overview=false").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000; c.readTimeout = 12_000; c.setRequestProperty("User-Agent", "AnkaraUlasim/1.0 (Android)")
            return birlestir(l, JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }))
        } finally { c.disconnect() }
    }

    private fun birlestir(l: List<Nokta>, j: JSONObject): List<Nokta> {
        val a = j.getJSONArray("routes").getJSONObject(0).getJSONArray("legs"); val r = ArrayList<Nokta>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            // Durak karşı şeride düşünce sunucu uzun bir tur attırıyor; o ara düz çizilir
            if (o.getDouble("distance") > l[i].metre(l[i + 1]) * 1.8 + 150) { r += l[i]; r += l[i + 1]; continue }
            val s = o.getJSONArray("steps")
            for (q in 0 until s.length()) { val g = s.getJSONObject(q).getJSONObject("geometry").getJSONArray("coordinates"); for (n in 0 until g.length()) g.getJSONArray(n).let { val x = Nokta(it.getDouble(1), it.getDouble(0)); if (r.lastOrNull() != x) r += x } }
        }
        return r
    }
}
