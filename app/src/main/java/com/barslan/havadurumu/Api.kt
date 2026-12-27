package com.barslan.havadurumu

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Hour(
    val time: String, val temp: Double, val code: Int, val day: Boolean,
    val rain: Int = 0, val wind: Double = 0.0, val mm: Double = 0.0
)
data class Day(
    val date: String, val min: Double, val max: Double, val code: Int, val rain: Int,
    val mm: Double = 0.0, val wind: Double = 0.0,
    // Sabah, öğleden sonra, akşam için en yüksek yağış olasılığı
    val parts: List<Int> = emptyList(),
    val dogus: String = "", val batis: String = ""
)
data class Weather(
    val temp: Double, val feels: Double, val code: Int, val day: Boolean,
    val humidity: Int, val wind: Double, val pressure: Double, val uv: Double,
    val hours: List<Hour>, val days: List<Day>,
    val aqi: Int? = null,
    /** Seçili yerin yerel saati (2026-12-27T14:15). */
    val now: String = ""
)

suspend fun get(url: String): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    try {
        JSONObject(c.inputStream.bufferedReader().use { it.readText() })
    } finally {
        c.disconnect()
    }
}

suspend fun loadWeather(p: Place): Weather {
    val j = get(
        "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day," +
            "relative_humidity_2m,wind_speed_10m,surface_pressure" +
            "&hourly=temperature_2m,weather_code,is_day,precipitation_probability,wind_speed_10m,precipitation" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min," +
            "precipitation_probability_max,uv_index_max,precipitation_sum,wind_speed_10m_max,sunrise,sunset" +
            "&timezone=auto&forecast_days=10"
    )
    val cur = j.getJSONObject("current")
    val h = j.getJSONObject("hourly")
    val d = j.getJSONObject("daily")
    val now = cur.getString("time").take(13)
    val times = h.getJSONArray("time")
    val rainAt = h.getJSONArray("precipitation_probability")
    val start = (0 until times.length()).firstOrNull { times.getString(it).take(13) == now } ?: 0
    val hours = (start until minOf(start + 24, times.length())).map {
        Hour(
            times.getString(it).substring(11, 16),
            h.getJSONArray("temperature_2m").getDouble(it),
            h.getJSONArray("weather_code").getInt(it),
            h.getJSONArray("is_day").getInt(it) == 1,
            rainAt.optInt(it, 0),
            h.getJSONArray("wind_speed_10m").optDouble(it, 0.0),
            h.getJSONArray("precipitation").optDouble(it, 0.0)
        )
    }
    val dates = d.getJSONArray("time")
    val days = (0 until dates.length()).map { k ->
        val date = dates.getString(k)
        // Bu güne ait saatlik kayıtlar (saatler yerel saatle geliyor)
        val idx = (0 until times.length()).filter { times.getString(it).startsWith(date) }
        val parts = listOf(6..11, 12..17, 18..23).map { range ->
            idx.filter { times.getString(it).substring(11, 13).toInt() in range }
                .maxOfOrNull { rainAt.optInt(it, 0) } ?: 0
        }
        Day(
            date,
            d.getJSONArray("temperature_2m_min").getDouble(k),
            d.getJSONArray("temperature_2m_max").getDouble(k),
            d.getJSONArray("weather_code").getInt(k),
            d.getJSONArray("precipitation_probability_max").optInt(k, 0),
            d.getJSONArray("precipitation_sum").optDouble(k, 0.0),
            d.getJSONArray("wind_speed_10m_max").optDouble(k, 0.0),
            parts,
            d.getJSONArray("sunrise").optString(k), d.getJSONArray("sunset").optString(k)
        )
    }
    // Hava kalitesi ayrı bir servis; başarısız olursa ana tahmin yine gösterilir
    val aqi = runCatching {
        get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${p.lat}&longitude=${p.lon}&current=us_aqi")
            .getJSONObject("current").getInt("us_aqi")
    }.getOrNull()
    return Weather(
        cur.getDouble("temperature_2m"), cur.getDouble("apparent_temperature"),
        cur.getInt("weather_code"), cur.getInt("is_day") == 1,
        cur.getInt("relative_humidity_2m"), cur.getDouble("wind_speed_10m"),
        cur.getDouble("surface_pressure"), d.getJSONArray("uv_index_max").optDouble(0, 0.0),
        hours, days, aqi, cur.getString("time")
    )
}

/** İlçe, belde ve köy araması (yalnızca Türkiye). */
suspend fun searchPlaces(query: String): List<Place> {
    val q = URLEncoder.encode(query, "UTF-8")
    val j = get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=30&language=tr&countryCode=TR")
    val a = j.optJSONArray("results") ?: return emptyList()
    return (0 until a.length()).map {
        val o = a.getJSONObject(it)
        val region = listOf(o.optString("admin2"), o.optString("admin1"))
            .filter { s -> s.isNotBlank() }.distinct().joinToString(", ")
        Place(o.getString("name"), region, o.getDouble("latitude"), o.getDouble("longitude"))
    }
}
