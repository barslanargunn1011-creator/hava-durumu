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

fun savedPlace(context: Context): Place {
    val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    val name = prefs.getString("name", null) ?: return CITIES.first { it.name == "İstanbul" }
    return Place(
        name, prefs.getString("region", "") ?: "",
        prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lon", 0f).toDouble()
    )
}

fun updateWidgets(context: Context, place: Place, w: Weather) {
    val manager = AppWidgetManager.getInstance(context)
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )
    fun deg(v: Double) = "${v.roundToInt()}°"
    val widgets = listOf(
        SmallWidget::class.java to R.layout.widget_small,
        WideWidget::class.java to R.layout.widget_wide
    )
    for ((type, layout) in widgets) {
        val ids = manager.getAppWidgetIds(ComponentName(context, type))
        if (ids.isEmpty()) continue
        val views = RemoteViews(context.packageName, layout)
        views.setTextViewText(R.id.place, place.name)
        views.setTextViewText(R.id.temp, deg(w.temp))
        views.setImageViewBitmap(R.id.icon, weatherBitmap(144, w.code, w.day))
        if (layout == R.layout.widget_wide) {
            val today = w.days.first()
            views.setTextViewText(R.id.range, "Y: ${deg(today.max)}  D: ${deg(today.min)}")
        }
        setAlertLine(context, views, place, layout == R.layout.widget_wide)
        views.setOnClickPendingIntent(R.id.root, open)
        manager.updateAppWidget(ids, views)
    }
}

/** Uyarıları saklar ve widget'lardaki uyarı satırını yeniler. */
fun showAlerts(context: Context, place: Place, report: Report) {
    context.getSharedPreferences("widget", Context.MODE_PRIVATE).edit()
        .putString("place", place.name)
        .putString("alerts", report.alerts.joinToString("\n") { it.title.removeSuffix(" uyarısı") })
        .putLong("time", System.currentTimeMillis())
        .apply()
    val manager = AppWidgetManager.getInstance(context)
    val widgets = listOf(
        SmallWidget::class.java to R.layout.widget_small,
        WideWidget::class.java to R.layout.widget_wide
    )
    for ((type, layout) in widgets) {
        val ids = manager.getAppWidgetIds(ComponentName(context, type))
        if (ids.isEmpty()) continue
        val views = RemoteViews(context.packageName, layout)
        setAlertLine(context, views, place, layout == R.layout.widget_wide)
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
