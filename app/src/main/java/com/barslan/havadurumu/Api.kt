package com.barslan.havadurumu

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Hour(val time: String, val temp: Double, val code: Int, val day: Boolean, val rain: Int = 0)
data class Day(val date: String, val min: Double, val max: Double, val code: Int, val rain: Int)
data class Weather(
    val temp: Double, val feels: Double, val code: Int, val day: Boolean,
    val humidity: Int, val wind: Double, val pressure: Double, val uv: Double,
    val hours: List<Hour>, val days: List<Day>,
    val aqi: Int? = null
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
            "&hourly=temperature_2m,weather_code,is_day,precipitation_probability" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min," +
            "precipitation_probability_max,uv_index_max" +
            "&timezone=auto&forecast_days=10"
    )
    val cur = j.getJSONObject("current")
    val h = j.getJSONObject("hourly")
    val d = j.getJSONObject("daily")
    val now = cur.getString("time").take(13)
    val times = h.getJSONArray("time")
    val start = (0 until times.length()).firstOrNull { times.getString(it).take(13) == now } ?: 0
    val hours = (start until minOf(start + 24, times.length())).map {
        Hour(
            times.getString(it).substring(11, 16),
            h.getJSONArray("temperature_2m").getDouble(it),
            h.getJSONArray("weather_code").getInt(it),
            h.getJSONArray("is_day").getInt(it) == 1,
            h.getJSONArray("precipitation_probability").optInt(it, 0)
        )
    }
    val dates = d.getJSONArray("time")
    val days = (0 until dates.length()).map {
        Day(
            dates.getString(it),
            d.getJSONArray("temperature_2m_min").getDouble(it),
            d.getJSONArray("temperature_2m_max").getDouble(it),
            d.getJSONArray("weather_code").getInt(it),
            d.getJSONArray("precipitation_probability_max").optInt(it, 0)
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
        hours, days, aqi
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
