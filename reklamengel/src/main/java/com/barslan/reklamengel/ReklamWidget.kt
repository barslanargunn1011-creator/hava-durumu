package com.barslan.reklamengel

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Reklam Engel ana ekran widget'ı: bugün ve toplam engellenen reklam sayısı. */
class ReklamWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(c, mgr, it) }
    }

    companion object {
        fun update(c: Context, mgr: AppWidgetManager, id: Int) {
            val v = RemoteViews(c.packageName, R.layout.widget_reklam)
            v.setTextViewText(R.id.wToday, "${Stats.blockedToday(c)}")
            v.setTextViewText(R.id.wTotal, "toplam ${Stats.blockedAll(c)}")
            v.setOnClickPendingIntent(
                R.id.wRoot,
                PendingIntent.getActivity(
                    c, 0, Intent(c, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            mgr.updateAppWidget(id, v)
        }

        /** Engellenen sayı değişince ya da sıfırlanınca açık widget'ları yeniler. */
        fun refresh(c: Context) {
            runCatching { refreshMini(c) }
            runCatching {
                val mgr = AppWidgetManager.getInstance(c)
                mgr.getAppWidgetIds(ComponentName(c, ReklamWidget::class.java)).forEach { update(c, mgr, it) }
            }
        }
    }
}

/** Günlük özet: her akşam 21:00'de, o gün en az bir reklam engellendiyse bildirim. */
object ReklamDaily {
    private const val CH = "reklam_ozet"
    private const val NOTIF_ID = 402
    private const val REQ = 42

    fun enabled(c: Context) = c.getSharedPreferences("reklam_stats", Context.MODE_PRIVATE).getBoolean("daily", true)

    fun setEnabled(c: Context, on: Boolean) {
        c.getSharedPreferences("reklam_stats", Context.MODE_PRIVATE).edit().putBoolean("daily", on).apply()
        if (on) ensure(c) else cancel(c)
    }

    private fun pi(c: Context) = PendingIntent.getBroadcast(
        c, REQ, Intent(c, ReklamDailyReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun ensure(c: Context) {
        if (!enabled(c)) { cancel(c); return }
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        var next = LocalDate.now().atTime(21, 0)
        if (next.isBefore(LocalDateTime.now())) next = next.plusDays(1)
        am.setInexactRepeating(
            AlarmManager.RTC, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            AlarmManager.INTERVAL_DAY, pi(c)
        )
    }

    fun cancel(c: Context) {
        c.getSystemService(AlarmManager::class.java)?.cancel(pi(c))
    }

    fun notifySummary(c: Context) {
        val today = Stats.blockedToday(c)
        if (today == 0) return
        if (Build.VERSION.SDK_INT >= 26) {
            c.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(NotificationChannel(CH, "Reklam özeti", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(
            c, NOTIF_ID, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Reklam Engel özeti")
            .setContentText("Bugün $today reklam engellendi · toplam ${Stats.blockedAll(c)}")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(c).notify(NOTIF_ID, n) }
    }
}

class ReklamDailyReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (ReklamDaily.enabled(c)) ReklamDaily.notifySummary(c)
    }
}

// ---- 2×1 widget ----

/** 2×1 widget'ın kimlikleri; ekranda yoksa boş. */
private fun miniIds(c: Context, cls: Class<*>) =
    android.appwidget.AppWidgetManager.getInstance(c).getAppWidgetIds(android.content.ComponentName(c, cls))

/** Üstte küçük etiket, altta büyük değer. */
private fun mini(c: Context, ids: IntArray, layout: Int, label: CharSequence, main: CharSequence,
                 open: android.app.PendingIntent?) {
    val v = android.widget.RemoteViews(c.packageName, layout)
    v.setTextViewText(R.id.m_label, label); v.setTextViewText(R.id.m_main, main)
    open?.let { v.setOnClickPendingIntent(R.id.m_root, it) }
    android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids, v)
}
class ReklamMiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshMini(c)
}

fun refreshMini(c: Context) {
    val ids = miniIds(c, ReklamMiniWidget::class.java)
    if (ids.isEmpty()) return
    mini(c, ids, R.layout.w_mini, "Bugün engellenen", "${Stats.blockedToday(c)} reklam", PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
}
