package com.barslan.havadurumu

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateStackWidgets(context)
        val place = savedPlace(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val weather = withTimeoutOrNull(4000) { runCatching { loadWeather(place) }.getOrNull() }
                if (weather != null) updateWidgets(context, place, weather)
                withTimeoutOrNull(4000) { runCatching { fetchReport(place) }.getOrNull() }
                    ?.let { showAlerts(context, place, it) }
            } finally {
                pending.finish()
            }
        }
    }
}

class SmallWidget : BaseWidget()
class WideWidget : BaseWidget()
class SquareWidget : BaseWidget()
class HourlyWidget : BaseWidget()
class DailyWidget : BaseWidget()
class DetailsWidget : BaseWidget()
class MinimalWidget : BaseWidget()
class TallWidget : BaseWidget()
class MidWidget : BaseWidget()
class MidDailyWidget : BaseWidget()
class HugeWidget : BaseWidget()

private val WIDGETS = listOf(
    SmallWidget::class.java to R.layout.widget_small,
    WideWidget::class.java to R.layout.widget_wide,
    SquareWidget::class.java to R.layout.widget_square,
    HourlyWidget::class.java to R.layout.widget_hourly,
    DailyWidget::class.java to R.layout.widget_daily,
    DetailsWidget::class.java to R.layout.widget_details,
    MinimalWidget::class.java to R.layout.widget_minimal,
    TallWidget::class.java to R.layout.widget_tall,
    MidWidget::class.java to R.layout.widget_hourly,
    MidDailyWidget::class.java to R.layout.widget_daily,
    HugeWidget::class.java to R.layout.widget_huge
)
private val SKY = setOf(R.layout.widget_square, R.layout.widget_hourly, R.layout.widget_daily, R.layout.widget_details, R.layout.widget_tall, R.layout.widget_huge)

fun savedPlace(context: Context): Place {
    val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    val name = prefs.getString("name", null) ?: return CITIES.first { it.name == "İstanbul" }
    return Place(
        name, prefs.getString("region", "") ?: "",
        prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lon", 0f).toDouble()
    )
}

fun updateWidgets(context: Context, place: Place, w: Weather) {
    saveStackSnapshot(context, place, w)
    updateStackWidgets(context)
    val manager = AppWidgetManager.getInstance(context)
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )
    fun deg(v: Double) = "${v.roundToInt()}°"
    for ((type, layout) in WIDGETS) {
        val ids = manager.getAppWidgetIds(ComponentName(context, type))
        if (ids.isEmpty()) continue
        val views = RemoteViews(context.packageName, layout)
        views.setTextViewText(R.id.place, place.name)
        if (layout == R.layout.widget_small) {
            views.setImageViewBitmap(R.id.icon, simgeVeDerece(w.code, w.day, deg(w.temp)))
            views.setContentDescription(R.id.icon, "${label(w.code)}, ${deg(w.temp)}")
        } else {
            views.setTextViewText(R.id.temp, deg(w.temp))
            views.setImageViewBitmap(R.id.icon, weatherBitmap(144, w.code, w.day))
        }
        val today = w.days.first()
        if (layout != R.layout.widget_small) {
            views.setTextViewText(R.id.range, "Y:${deg(today.max)} D:${deg(today.min)}")
        }
        if (layout in SKY) {
            views.setTextViewText(R.id.cond, label(w.code))
            val sky = when {
                !w.day -> R.drawable.sky_night
                w.code in 51..99 -> R.drawable.sky_rain
                w.code >= 3 -> R.drawable.sky_cloud
                else -> R.drawable.sky_day
            }
            views.setInt(R.id.root, "setBackgroundResource", sky)
        }
        if (layout == R.layout.widget_minimal) views.setTextViewText(R.id.cond, label(w.code))
        if (layout == R.layout.widget_details) {
            views.setTextViewText(R.id.x0, deg(w.feels))
            views.setTextViewText(R.id.x1, "%${w.humidity}")
            views.setTextViewText(R.id.x2, "${w.wind.roundToInt()} km/sa")
            views.setTextViewText(R.id.x3, "${w.uv.roundToInt()}")
        }
        if (layout == R.layout.widget_hourly || layout == R.layout.widget_tall) {
            val ids = hourIds
            w.hours.take(5).forEachIndexed { i, h ->
                views.setTextViewText(ids[i][0], if (i == 0) "Şimdi" else h.time)
                views.setImageViewBitmap(ids[i][1], weatherBitmap(96, h.code, h.day))
                views.setTextViewText(ids[i][2], deg(h.temp))
            }
        }
        if (layout == R.layout.widget_daily) {
            val ids = dayIds
            w.days.take(5).forEachIndexed { i, d ->
                val name = if (i == 0) "Bugün" else java.time.LocalDate.parse(d.date).dayOfWeek
                    .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("tr", "TR"))
                views.setTextViewText(ids[i][0], name)
                views.setImageViewBitmap(ids[i][1], weatherBitmap(96, d.code, true))
                views.setTextViewText(ids[i][2], "${deg(d.max)}/${deg(d.min)}")
            }
        }
        if (layout == R.layout.widget_huge) {
            w.hours.take(6).forEachIndexed { i, h ->
                views.setTextViewText(hugeHourIds[i][0], if (i == 0) "Şimdi" else h.time)
                views.setImageViewBitmap(hugeHourIds[i][1], weatherBitmap(96, h.code, h.day))
                views.setTextViewText(hugeHourIds[i][2], deg(h.temp))
            }
            w.days.take(7).forEachIndexed { i, d ->
                val name = if (i == 0) "Bugün" else java.time.LocalDate.parse(d.date).dayOfWeek
                    .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("tr", "TR"))
                views.setTextViewText(hugeDayIds[i][0], name)
                views.setImageViewBitmap(hugeDayIds[i][1], weatherBitmap(96, d.code, true))
                views.setTextViewText(hugeDayIds[i][2], "${deg(d.max)} / ${deg(d.min)}")
            }
        }
        setAlertLine(context, views, place, true)
        views.setOnClickPendingIntent(R.id.root, open)
        manager.updateAppWidget(ids, views)
    }
}

/** 2×1 widget'ın üst satırı: simge ve derece yan yana. Tek resim olduğu için kartın boyuna göre birlikte büyür. */
private fun simgeVeDerece(code: Int, day: Boolean, derece: String): android.graphics.Bitmap {
    val h = 168
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; textSize = 166f
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        setShadowLayer(9f, 0f, 3f, 0xCC000000.toInt())
    }
    val simge = weatherBitmap(h, code, day)
    val b = android.graphics.Bitmap.createBitmap((h + 34 + p.measureText(derece) + 10).toInt(), h, android.graphics.Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(b).apply {
        drawBitmap(simge, 0f, 0f, null)
        val r = android.graphics.Rect().also { p.getTextBounds("0", 0, 1, it) }
        drawText(derece, h + 34f, h / 2f - r.exactCenterY(), p)
    }
    return b
}

/** Uyarıları saklar ve widget'lardaki uyarı satırını yeniler. */
fun showAlerts(context: Context, place: Place, report: Report) {
    context.getSharedPreferences("widget", Context.MODE_PRIVATE).edit()
        .putString("place", place.name)
        .putString("alerts", report.alerts.joinToString("\n") { it.title.removeSuffix(" uyarısı") })
        .putLong("time", System.currentTimeMillis())
        .apply()
    val manager = AppWidgetManager.getInstance(context)
    for ((type, layout) in WIDGETS) {
        val ids = manager.getAppWidgetIds(ComponentName(context, type))
        if (ids.isEmpty()) continue
        val views = RemoteViews(context.packageName, layout)
        setAlertLine(context, views, place, layout == R.layout.widget_wide || layout == R.layout.widget_small)
        manager.partiallyUpdateAppWidget(ids, views)
    }
}

private fun setAlertLine(context: Context, views: RemoteViews, place: Place, wide: Boolean) {
    val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
    // Başka yere ait ya da 3 saatten eski uyarı gösterilmez
    val valid = prefs.getString("place", null) == place.name &&
        System.currentTimeMillis() - prefs.getLong("time", 0) < 3 * 60 * 60 * 1000
    val alerts = if (valid) {
        prefs.getString("alerts", "").orEmpty().split("\n").filter { it.isNotBlank() }
    } else {
        emptyList()
    }
    val shown = if (wide) 2 else 1
    var text = alerts.take(shown).joinToString(" · ")
    if (alerts.size > shown) text += " +${alerts.size - shown}"
    views.setTextViewText(R.id.alert, text)
    views.setViewVisibility(R.id.alert, if (alerts.isEmpty()) View.GONE else View.VISIBLE)
}

private val hourIds = listOf(
    intArrayOf(R.id.ht0, R.id.hi0, R.id.hv0), intArrayOf(R.id.ht1, R.id.hi1, R.id.hv1),
    intArrayOf(R.id.ht2, R.id.hi2, R.id.hv2), intArrayOf(R.id.ht3, R.id.hi3, R.id.hv3),
    intArrayOf(R.id.ht4, R.id.hi4, R.id.hv4)
)
private val dayIds = listOf(
    intArrayOf(R.id.dt0, R.id.di0, R.id.dv0), intArrayOf(R.id.dt1, R.id.di1, R.id.dv1),
    intArrayOf(R.id.dt2, R.id.di2, R.id.dv2), intArrayOf(R.id.dt3, R.id.di3, R.id.dv3),
    intArrayOf(R.id.dt4, R.id.di4, R.id.dv4)
)

private val hugeHourIds = listOf(
    intArrayOf(R.id.hgt0, R.id.hgi0, R.id.hgv0), intArrayOf(R.id.hgt1, R.id.hgi1, R.id.hgv1),
    intArrayOf(R.id.hgt2, R.id.hgi2, R.id.hgv2), intArrayOf(R.id.hgt3, R.id.hgi3, R.id.hgv3),
    intArrayOf(R.id.hgt4, R.id.hgi4, R.id.hgv4), intArrayOf(R.id.hgt5, R.id.hgi5, R.id.hgv5)
)
private val hugeDayIds = listOf(
    intArrayOf(R.id.hdt0, R.id.hdi0, R.id.hdv0), intArrayOf(R.id.hdt1, R.id.hdi1, R.id.hdv1),
    intArrayOf(R.id.hdt2, R.id.hdi2, R.id.hdv2), intArrayOf(R.id.hdt3, R.id.hdi3, R.id.hdv3),
    intArrayOf(R.id.hdt4, R.id.hdi4, R.id.hdv4), intArrayOf(R.id.hdt5, R.id.hdi5, R.id.hdv5),
    intArrayOf(R.id.hdt6, R.id.hdi6, R.id.hdv6)
)
