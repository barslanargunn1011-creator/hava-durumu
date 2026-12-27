package com.barslan.harita

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Bir yer: arama sonucu, favori ya da seçilen nokta. */
data class Yer(val ad: String, val lat: Double, val lon: Double) {
    fun nokta() = GeoPoint(lat, lon)
}

/** Rota: metre, saniye ve çizgi noktaları. */
data class Rota(val mesafe: Double, val sure: Double, val cizgi: List<GeoPoint>)

/** İnternetten veri alma: OpenStreetMap arama (Nominatim) ve yol tarifi (OSRM). */
object Ag {
    private const val UA = "BarslanHarita/1.0 (barslan.com)"

    private fun oku(adres: String): String {
        val c = URL(adres).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA)
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    fun ara(sorgu: String): List<Yer> {
        val q = URLEncoder.encode(sorgu, "UTF-8")
        val dizi = JSONArray(oku("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&accept-language=tr&q=$q"))
        return (0 until dizi.length()).map {
            val o = dizi.getJSONObject(it)
            Yer(o.getString("display_name"), o.getString("lat").toDouble(), o.getString("lon").toDouble())
        }
    }

    fun rota(mod: String, a: GeoPoint, b: GeoPoint): Rota? {
        val profil = when (mod) { "foot" -> "foot"; "bike" -> "bike"; else -> "driving" }
        val j = JSONObject(oku("https://router.project-osrm.org/route/v1/$profil/${a.longitude},${a.latitude};${b.longitude},${b.latitude}?overview=full&geometries=geojson"))
        val r = j.optJSONArray("routes")?.optJSONObject(0) ?: return null
        val koor = r.getJSONObject("geometry").getJSONArray("coordinates")
        val cizgi = (0 until koor.length()).map {
            val p = koor.getJSONArray(it)
            GeoPoint(p.getDouble(1), p.getDouble(0))
        }
        return Rota(r.getDouble("distance"), r.getDouble("duration"), cizgi)
    }
}

/** Favori yerler, cihazda saklanır. */
object Favoriler {
    private const val DOSYA = "harita"

    fun oku(c: Context): List<Yer> {
        val dizi = JSONArray(c.getSharedPreferences(DOSYA, 0).getString("fav", "[]") ?: "[]")
        return (0 until dizi.length()).map {
            val o = dizi.getJSONObject(it)
            Yer(o.getString("ad"), o.getDouble("lat"), o.getDouble("lon"))
        }
    }

    fun yaz(c: Context, liste: List<Yer>) {
        val dizi = JSONArray()
        liste.forEach { dizi.put(JSONObject().put("ad", it.ad).put("lat", it.lat).put("lon", it.lon)) }
        c.getSharedPreferences(DOSYA, 0).edit().putString("fav", dizi.toString()).apply()
    }
}
