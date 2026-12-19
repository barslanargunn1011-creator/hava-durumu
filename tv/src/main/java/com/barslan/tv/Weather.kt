package com.barslan.tv

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

// Telefondaki Hava Durumu uygulamasının (app/) TV'ye uyarlanmış hali. Veri: Open-Meteo (CC BY 4.0).

/** [address]: "Mahalle, Sokak, İlçe, İl" biçiminde tam adres. */
data class Place(val address: String, val lat: Double, val lon: Double)

data class DayForecast(val date: String, val min: Double, val max: Double, val code: Int, val rain: Int)
data class HourForecast(val time: String, val temp: Double, val code: Int, val day: Boolean)
data class Weather(
    val temp: Double, val feels: Double, val code: Int, val day: Boolean,
    val humidity: Int, val wind: Double,
    val hours: List<HourForecast>, val days: List<DayForecast>,
)

val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

fun hasLocationPermission(ctx: Context) =
    LOCATION_PERMISSIONS.any { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

private suspend fun getJson(url: String): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    c.setRequestProperty("User-Agent", "TvBaslatici/2.0 (Android TV)")
    try {
        JSONObject(c.inputStream.bufferedReader().use { it.readText() })
    } finally {
        c.disconnect()
    }
}

suspend fun loadWeather(p: Place): Weather {
    val j = getJson(
        "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day,relative_humidity_2m,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&timezone=auto&forecast_days=6"
    )
    val cur = j.getJSONObject("current")
    val h = j.getJSONObject("hourly")
    val d = j.getJSONObject("daily")
    val now = cur.getString("time").take(13)
    val times = h.getJSONArray("time")
    val start = (0 until times.length()).firstOrNull { times.getString(it).take(13) == now } ?: 0
    val hours = (start until minOf(start + 24, times.length())).map {
        HourForecast(
            times.getString(it).substring(11, 16),
            h.getJSONArray("temperature_2m").getDouble(it),
            h.getJSONArray("weather_code").getInt(it),
            h.getJSONArray("is_day").getInt(it) == 1,
        )
    }
    val dates = d.getJSONArray("time")
    val days = (0 until dates.length()).map {
        DayForecast(
            dates.getString(it),
            d.getJSONArray("temperature_2m_min").getDouble(it),
            d.getJSONArray("temperature_2m_max").getDouble(it),
            d.getJSONArray("weather_code").getInt(it),
            d.getJSONArray("precipitation_probability_max").optInt(it, 0),
        )
    }
    return Weather(
        cur.getDouble("temperature_2m"), cur.getDouble("apparent_temperature"),
        cur.getInt("weather_code"), cur.getInt("is_day") == 1,
        cur.getInt("relative_humidity_2m"), cur.getDouble("wind_speed_10m"),
        hours, days,
    )
}

/** Cihaz konumu (yoksa internet bağlantısının konumu) ve tam adresi. */
suspend fun currentPlace(ctx: Context): Place? {
    val loc = (if (hasLocationPermission(ctx)) deviceLocation(ctx) else null)
    val (lat, lon) = if (loc != null) loc.latitude to loc.longitude else ipLocation() ?: return null
    return Place(fullAddress(ctx, lat, lon) ?: "Konumum", lat, lon)
}

private suspend fun ipLocation(): Pair<Double, Double>? = runCatching {
    val j = getJson("https://ipwho.is/")
    if (!j.optBoolean("success", false)) null else j.getDouble("latitude") to j.getDouble("longitude")
}.getOrNull()

/** "Mahalle, Sokak, İlçe, İl". Önce Android'in adres servisi, olmazsa OpenStreetMap. */
suspend fun fullAddress(ctx: Context, lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
    val a: Address? = runCatching {
        @Suppress("DEPRECATION")
        Geocoder(ctx, Locale("tr", "TR")).getFromLocation(lat, lon, 1)?.firstOrNull()
    }.getOrNull()
    val fromAndroid = a?.let {
        join(it.subLocality, it.thoroughfare, it.subAdminArea ?: it.locality, it.adminArea)
    }
    if (fromAndroid != null && a?.thoroughfare != null) return@withContext fromAndroid
    val fromOsm = runCatching {
        val o = getJson(
            "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&accept-language=tr&lat=$lat&lon=$lon"
        ).getJSONObject("address")
        fun s(vararg keys: String) = keys.firstNotNullOfOrNull { k -> o.optString(k).takeIf { it.isNotBlank() } }
        join(
            s("neighbourhood", "quarter", "suburb", "village"),
            s("road", "pedestrian", "street"),
            s("town", "county", "district", "city_district"),
            s("province", "state", "city"),
        )
    }.getOrNull()
    fromOsm ?: fromAndroid
}

private fun join(vararg parts: String?): String? =
    parts.mapNotNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }.distinct().joinToString(", ").ifEmpty { null }

/** Elle konum seçimi: mahalle, ilçe ya da il adıyla (ör. "Karakaya Keçiören"). */
suspend fun searchPlaces(query: String): List<Place> = runCatching {
    val q = URLEncoder.encode(query, "UTF-8")
    val r = withContext(Dispatchers.IO) {
        val c = URL(
            "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=12&countrycodes=tr&accept-language=tr&q=$q"
        ).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "TvBaslatici/2.0 (Android TV)")
        try { org.json.JSONArray(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
    }
    (0 until r.length()).mapNotNull {
        val o = r.getJSONObject(it)
        val a = o.optJSONObject("address") ?: return@mapNotNull null
        fun s(vararg keys: String) = keys.firstNotNullOfOrNull { k -> a.optString(k).takeIf { v -> v.isNotBlank() } }
        val name = join(
            s("neighbourhood", "quarter", "suburb", "village"),
            s("road"),
            s("town", "county", "district", "city_district"),
            s("province", "state", "city"),
        ) ?: o.optString("display_name")
        Place(name, o.getString("lat").toDouble(), o.getString("lon").toDouble())
    }.distinctBy { it.address }
}.getOrDefault(emptyList())

/** Kısa adres: "Karakaya, Keçiören" */
fun shortAddress(address: String): String =
    address.split(", ").filter { it.isNotBlank() }.let { parts ->
        val mah = parts.firstOrNull()?.removeSuffix(" Mahallesi")?.removeSuffix(" Mah.")
        listOfNotNull(mah, parts.getOrNull(if (parts.size >= 4) 2 else 1)).distinct().joinToString(", ")
    }

@SuppressLint("MissingPermission")
private suspend fun deviceLocation(ctx: Context): Location? {
    val manager = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
    val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in providers }
    val fresh = provider?.let {
        withTimeoutOrNull(10000) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    LocationManagerCompat.getCurrentLocation(manager, it, signal, ContextCompat.getMainExecutor(ctx)) { l ->
                        if (cont.isActive) cont.resume(l)
                    }
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
    }
    return fresh ?: providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
}

fun weatherLabel(code: Int) = when (code) {
    0 -> "Açık"
    1 -> "Çoğunlukla açık"
    2 -> "Parçalı bulutlu"
    3 -> "Bulutlu"
    45, 48 -> "Sisli"
    in 51..57 -> "Çisenti"
    in 61..67 -> "Yağmurlu"
    in 71..77, 85, 86 -> "Karlı"
    in 80..82 -> "Sağanak"
    in 95..99 -> "Gök gürültülü"
    else -> "Bulutlu"
}

// --- Hava ikonları (telefon uygulamasıyla aynı çizim) ---

private const val SUN = 0xFFFFD21F.toInt()
private const val MOON = 0xFFFFE9A8.toInt()
private const val CLOUD = 0xFFFFFFFF.toInt()
private const val DARK_CLOUD = 0xFFC3D0E0.toInt()
private const val RAIN = 0xFF4FC3FF.toInt()

private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color
    strokeCap = Paint.Cap.ROUND
}

fun drawWeatherIcon(canvas: Canvas, size: Float, code: Int, day: Boolean) {
    canvas.save()
    canvas.scale(size / 100f, size / 100f)
    when (code) {
        0 -> if (day) sun(canvas, 50f, 50f, 24f) else moon(canvas, 50f, 50f, 32f)
        1, 2 -> {
            if (day) sun(canvas, 64f, 36f, 18f) else moon(canvas, 66f, 34f, 24f)
            cloud(canvas, -6f, 14f, 0.9f, CLOUD)
        }
        45, 48 -> {
            cloud(canvas, 0f, -10f, 1f, DARK_CLOUD)
            val p = paint(CLOUD).apply { strokeWidth = 7f }
            canvas.drawLine(16f, 76f, 84f, 76f, p)
            canvas.drawLine(26f, 90f, 74f, 90f, p)
        }
        in 51..67, in 80..82 -> {
            cloud(canvas, 0f, -12f, 1f, DARK_CLOUD)
            val p = paint(RAIN).apply { strokeWidth = 8f }
            for (x in listOf(32f, 52f, 72f)) canvas.drawLine(x, 72f, x - 8f, 90f, p)
        }
        in 71..77, 85, 86 -> {
            cloud(canvas, 0f, -12f, 1f, CLOUD)
            val p = paint(RAIN)
            for ((x, y) in listOf(28f to 76f, 50f to 89f, 72f to 76f)) canvas.drawCircle(x, y, 6f, p)
        }
        in 95..99 -> {
            cloud(canvas, 0f, -12f, 1f, DARK_CLOUD)
            val bolt = Path().apply {
                moveTo(54f, 56f); lineTo(36f, 80f); lineTo(48f, 80f); lineTo(42f, 100f)
                lineTo(66f, 72f); lineTo(53f, 72f); lineTo(62f, 56f); close()
            }
            canvas.drawPath(bolt, paint(SUN))
        }
        else -> {
            cloud(canvas, 14f, -10f, 0.75f, DARK_CLOUD)
            cloud(canvas, -5f, 10f, 0.95f, CLOUD)
        }
    }
    canvas.restore()
}

private fun sun(canvas: Canvas, x: Float, y: Float, r: Float) {
    val p = paint(SUN)
    canvas.drawCircle(x, y, r, p)
    p.strokeWidth = r * 0.28f
    for (i in 0 until 8) {
        val a = i * Math.PI / 4
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        canvas.drawLine(x + c * r * 1.38f, y + s * r * 1.38f, x + c * r * 1.75f, y + s * r * 1.75f, p)
    }
}

private fun moon(canvas: Canvas, x: Float, y: Float, r: Float) {
    canvas.saveLayer(0f, 0f, 100f, 100f, null)
    canvas.drawCircle(x, y, r, paint(MOON))
    val cut = paint(MOON).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    canvas.drawCircle(x + r * 0.55f, y - r * 0.35f, r * 0.82f, cut)
    canvas.restore()
}

private fun cloud(canvas: Canvas, dx: Float, dy: Float, scale: Float, color: Int) {
    val p = paint(color)
    canvas.save()
    canvas.translate(dx + 50f * (1 - scale), dy + 50f * (1 - scale))
    canvas.scale(scale, scale)
    canvas.drawCircle(30f, 58f, 18f, p)
    canvas.drawCircle(52f, 46f, 25f, p)
    canvas.drawCircle(73f, 59f, 17f, p)
    canvas.drawRect(30f, 55f, 73f, 76f, p)
    canvas.restore()
}
