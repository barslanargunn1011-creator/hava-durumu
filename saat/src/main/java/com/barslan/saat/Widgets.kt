package com.barslan.saat

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.ZoneId
import java.time.ZonedDateTime

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshWidgets(c)
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle?) = refreshWidgets(c)
}

class AnalogWidget : BaseWidget()
class DigitalWidget : BaseWidget()
class ClockMiniWidget : BaseWidget()
class AlarmMiniWidget : BaseWidget()
class WorldWidget : BaseWidget()
class AlarmWidget : BaseWidget()
class TimerWidget : BaseWidget()

private fun ids(c: Context, cls: Class<*>) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, cls))

private fun open(c: Context, tab: Int): PendingIntent = PendingIntent.getActivity(
    c, 300 + tab, Intent(c, MainActivity::class.java).putExtra("tab", tab)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
)

private fun timerAct(c: Context, action: String, ms: Long = 0): PendingIntent = PendingIntent.getBroadcast(
    c, (action + ms).hashCode(), Intent(c, TimerReceiver::class.java).setAction(action).putExtra("ms", ms),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
)

private fun rid(c: Context, name: String) = c.resources.getIdentifier(name, "id", c.packageName)

/** Sonraki açık alarm (en yakın). */
fun nextAlarm(c: Context): Pair<Alarm, ZonedDateTime>? =
    Store.alarms(c).mapNotNull { a -> a.next()?.let { a to it } }.minByOrNull { it.second }

fun refreshWidgets(c: Context) { runCatching {
    val m = AppWidgetManager.getInstance(c)
    val next = nextAlarm(c)

    ids(c, ClockMiniWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_mini_clock)
        v.setOnClickPendingIntent(R.id.m_root, open(c, 1))
        m.updateAppWidget(list, v)
    }
    ids(c, AlarmMiniWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_mini_alarm)
        v.setTextViewText(R.id.m_label, next?.let { "⏰ " + whenText(it.second) } ?: "⏰ Alarm")
        v.setTextViewText(R.id.m_main, next?.second?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "Alarm yok")
        v.setOnClickPendingIntent(R.id.m_root, open(c, 1))
        m.updateAppWidget(list, v)
    }
    ids(c, AnalogWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_analog)
        v.setOnClickPendingIntent(R.id.root, open(c, 0))
        m.updateAppWidget(list, v)
    }
    ids(c, DigitalWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_digital)
        v.setTextViewText(R.id.next, next?.let { (a, t) -> "⏰ ${whenText(t)} ${"%02d:%02d".format(t.hour, t.minute)} · ${a.label.ifBlank { "Alarm" }}" } ?: "Alarm yok")
        v.setOnClickPendingIntent(R.id.root, open(c, 1))
        m.updateAppWidget(list, v)
    }
    ids(c, WorldWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_world)
        val here = ZonedDateTime.now()
        val zones = Store.zones(c).ifEmpty { listOf("Europe/Istanbul") }
        for (i in 0..3) {
            val col = rid(c, "wc$i")
            val z = zones.getOrNull(i)
            if (z == null) {
                v.setViewVisibility(col, View.INVISIBLE); v.setTextViewText(rid(c, "wn$i"), ""); v.setTextViewText(rid(c, "wo$i"), "")
                continue
            }
            v.setViewVisibility(col, View.VISIBLE)
            v.setTextViewText(rid(c, "wn$i"), CITIES.firstOrNull { it.zone == z }?.name ?: z.substringAfterLast('/').replace('_', ' '))
            v.setTextViewText(rid(c, "wo$i"), offsetText(z, here).replace(", +0 sa", ""))
            if (Build.VERSION.SDK_INT >= 31) {
                val there = here.withZoneSameInstant(ZoneId.of(z))
                val night = there.hour < 6 || there.hour >= 18
                v.setString(col, "setTimeZone", z)
                v.setIcon(col, "setDial", Icon.createWithResource(c, if (night) R.drawable.clock_dial_dark else R.drawable.clock_dial_day))
                v.setIcon(col, "setHourHand", Icon.createWithResource(c, if (night) R.drawable.clock_hour_w else R.drawable.clock_hour))
                v.setIcon(col, "setMinuteHand", Icon.createWithResource(c, if (night) R.drawable.clock_minute_w else R.drawable.clock_minute))
            }
        }
        v.setOnClickPendingIntent(R.id.root, open(c, 0))
        m.updateAppWidget(list, v)
    }
    ids(c, AlarmWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_alarm)
        if (next == null) {
            v.setTextViewText(R.id.whenTxt, "")
            v.setTextViewText(R.id.time, "—")
            v.setTextViewText(R.id.label, "Açık alarm yok")
        } else {
            val (a, t) = next
            v.setTextViewText(R.id.whenTxt, whenText(t))
            v.setTextViewText(R.id.time, "%02d:%02d".format(t.hour, t.minute))
            v.setTextViewText(R.id.label, a.subtitle)
        }
        v.setOnClickPendingIntent(R.id.root, open(c, 1))
        m.updateAppWidget(list, v)
    }
    ids(c, TimerWidget::class.java).takeIf { it.isNotEmpty() }?.let { list ->
        val v = RemoteViews(c.packageName, R.layout.w_timer)
        val t = Store.timer(c)
        when {
            t.running -> {
                v.setViewVisibility(R.id.cd, View.VISIBLE); v.setViewVisibility(R.id.paused, View.GONE); v.setViewVisibility(R.id.presets, View.GONE)
                val base = SystemClock.elapsedRealtime() + t.remaining()
                v.setChronometer(R.id.cd, base, null, true)
                v.setChronometerCountDown(R.id.cd, true)
                v.setTextViewText(R.id.sub, "Duraklatmak için dokun")
                v.setOnClickPendingIntent(R.id.root, timerAct(c, "pause"))
            }
            t.paused > 0 -> {
                v.setViewVisibility(R.id.cd, View.GONE); v.setViewVisibility(R.id.paused, View.VISIBLE); v.setViewVisibility(R.id.presets, View.GONE)
                v.setTextViewText(R.id.paused, fmtTimer(t.paused))
                v.setTextViewText(R.id.sub, "Duraklatıldı · devam için dokun")
                v.setOnClickPendingIntent(R.id.root, timerAct(c, "resume"))
            }
            else -> {
                v.setViewVisibility(R.id.cd, View.GONE); v.setViewVisibility(R.id.paused, View.GONE); v.setViewVisibility(R.id.presets, View.VISIBLE)
                v.setTextViewText(R.id.sub, "Hızlı başlat")
                v.setOnClickPendingIntent(R.id.p5, timerAct(c, "start", 5 * 60_000L))
                v.setOnClickPendingIntent(R.id.p10, timerAct(c, "start", 10 * 60_000L))
                v.setOnClickPendingIntent(R.id.p15, timerAct(c, "start", 15 * 60_000L))
                v.setOnClickPendingIntent(R.id.root, open(c, 3))
            }
        }
        m.updateAppWidget(list, v)
    }
}
}
