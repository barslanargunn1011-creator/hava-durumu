package com.barslan.havadurumu

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import org.json.JSONObject

data class Alert(val type: String, val title: String, val text: String)
data class Report(val summary: String, val alerts: List<Alert>)

private data class Slot(
    val time: String, val temp: Double, val code: Int,
    val chance: Int, val gust: Double, val uv: Double
)

/** Önümüzdeki 6 saati tarar. */
suspend fun fetchReport(p: Place): Report {
    val j: JSONObject = get(
        "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,wind_gusts_10m,uv_index" +
            "&timezone=auto&forecast_hours=7"
    )
    val h = j.getJSONObject("hourly")
    val times = h.getJSONArray("time")
    val slots = (0 until times.length()).map {
        Slot(
            times.getString(it).substring(11, 16),
            h.getJSONArray("temperature_2m").getDouble(it),
            h.getJSONArray("weather_code").getInt(it),
            h.getJSONArray("precipitation_probability").optInt(it, 0),
            h.getJSONArray("wind_gusts_10m").optDouble(it, 0.0),
            h.getJSONArray("uv_index").optDouble(it, 0.0)
        )
    }
    val alerts = mutableListOf<Alert>()
    fun check(type: String, title: String, match: (Slot) -> Boolean, text: (Slot) -> String) {
        val i = slots.indexOfFirst(match)
        if (i < 0) return
        val s = slots[i]
        val time = if (i == 0) "Şu an" else "Saat ${s.time} civarı"
        alerts.add(Alert(type, title, "$time: ${text(s)}"))
    }
    val rainCodes = setOf(51, 53, 55, 61, 63, 65, 80, 81, 82)
    val snowCodes = setOf(71, 73, 75, 77, 85, 86)
    val freezingCodes = setOf(56, 57, 66, 67)
    val wet = slots.any { it.code in rainCodes || it.code in snowCodes || it.code in freezingCodes }

    check("storm", "⛈️ Gök gürültülü fırtına", { it.code >= 95 }) { "gök gürültülü sağanak bekleniyor." }
    check("gale", "🌪️ Fırtına uyarısı", { it.gust >= 75 }) { "rüzgar hamlesi ${it.gust.roundToInt()} km/sa." }
    if (alerts.none { it.type == "gale" }) {
        check("wind", "💨 Kuvvetli rüzgar", { it.gust >= 50 }) { "rüzgar hamlesi ${it.gust.roundToInt()} km/sa." }
    }
    check("heavy", "🌧️ Şiddetli yağış", { it.code in setOf(65, 82) }) { "şiddetli yağmur bekleniyor." }
    if (alerts.none { it.type == "heavy" }) {
        check("rain", "🌧️ Yağış uyarısı", { it.code in rainCodes }) { "yağmur, olasılık %${it.chance}." }
    }
    check("snow", "❄️ Kar uyarısı", { it.code in snowCodes }) { "kar yağışı, olasılık %${it.chance}." }
    check("ice", "🧊 Buzlanma uyarısı", { it.code in freezingCodes || (wet && it.temp <= 1) }) {
        "yollar buzlanabilir, ${it.temp.roundToInt()}°."
    }
    check("frost", "🥶 Don uyarısı", { it.temp <= 0 }) { "sıcaklık ${it.temp.roundToInt()}°, don olayı bekleniyor." }
    check("cold", "🥶 Aşırı soğuk", { it.temp <= -10 }) { "sıcaklık ${it.temp.roundToInt()}°." }
    check("heat", "🔥 Aşırı sıcak", { it.temp >= 35 }) { "sıcaklık ${it.temp.roundToInt()}°." }
    check("fog", "🌫️ Sis uyarısı", { it.code == 45 || it.code == 48 }) { "görüş mesafesi düşebilir." }
    check("uv", "☀️ Yüksek UV", { it.uv >= 8 }) { "UV indeksi ${it.uv.roundToInt()}." }

    val now = slots.first()
    val summary = "${now.temp.roundToInt()}° · ${label(now.code)} · Yağış olasılığı %${now.chance}"
    return Report(summary, alerts)
}

/**
 * Uyarı saat aralığı (alert_from, alert_to). From < to ise o aralık, from > to ise gece yarısını geçen
 * aralık (ör. 22–07), eşitse gün boyu. Varsayılan 0–24: gün boyu.
 */
fun inAlertWindow(settings: SharedPreferences, hour: Int): Boolean {
    val from = settings.getInt("alert_from", 0)
    val to = settings.getInt("alert_to", 24)
    return when {
        from == to -> true
        from < to -> hour in from until to
        else -> hour >= from || hour < to
    }
}

@SuppressLint("MissingPermission")
fun notifyReport(context: Context, place: Place, report: Report) {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
        NotificationChannel("alerts", "Hava uyarıları", NotificationManager.IMPORTANCE_HIGH)
    )
    manager.createNotificationChannel(
        NotificationChannel("status", "Anlık durum", NotificationManager.IMPORTANCE_LOW)
    )
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )
    fun build(channel: String, title: String, text: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notify)
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(Notification.BigTextStyle().bigText(text))
        .setContentIntent(open)
        .setOnlyAlertOnce(true)
        .setAutoCancel(channel == "alerts")
        .build()

    val settings = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    // Uyarılar anlık durum bildiriminde de en başta görünsün
    val warning = report.alerts.joinToString(" · ") { it.title.removeSuffix(" uyarısı") }
    val status = if (warning.isEmpty()) report.summary else "$warning\n${report.summary}"
    if (settings.getBoolean("status_on", true)) manager.notify("status", 0, build("status", place.name, status))
    else manager.cancel("status", 0)

    // Uyarı bildirimleri kapalıysa ya da saat aralığının dışındaysa uyarı gönderilmez
    if (!settings.getBoolean("alerts_on", true) || !inAlertWindow(settings, LocalTime.now().hour)) return

    // Aynı uyarı aynı yer için 6 saatte bir tekrarlanır
    val prefs = context.getSharedPreferences("alerts", Context.MODE_PRIVATE)
    val time = System.currentTimeMillis()
    for (a in report.alerts) {
        val key = "${a.type}:${place.name}"
        if (time - prefs.getLong(key, 0) < TimeUnit.HOURS.toMillis(6)) continue
        manager.cancel(a.type, 1)
        manager.notify(a.type, 1, build("alerts", "${a.title} · ${place.name}", a.text))
        prefs.edit().putLong(key, time).apply()
    }
}

class AlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val place = savedPlace(applicationContext)
        return runCatching {
            val report = fetchReport(place)
            notifyReport(applicationContext, place, report)
            updateWidgets(applicationContext, place, loadWeather(place))
            showAlerts(applicationContext, place, report)
        }.fold({ Result.success() }, { Result.retry() })
    }
}

fun scheduleAlerts(context: Context) {
    val request = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork("alerts", ExistingPeriodicWorkPolicy.KEEP, request)
}
