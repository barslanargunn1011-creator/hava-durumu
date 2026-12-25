package com.barslan.spamengel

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

/** Spam Engel ana ekran widget'ı: bugün ve toplam engellenen mesaj sayısı. */
class SpamWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(c, mgr, it) }
    }

    companion object {
        fun update(c: Context, mgr: AppWidgetManager, id: Int) {
            val v = RemoteViews(c.packageName, R.layout.widget_spam)
            v.setTextViewText(R.id.wToday, "${Store.statToday(c)}")
            v.setTextViewText(R.id.wTotal, "toplam ${Store.statTotal(c)}")
            v.setOnClickPendingIntent(
                R.id.wRoot,
                PendingIntent.getActivity(
                    c, 0, Intent(c, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            mgr.updateAppWidget(id, v)
        }

        /** Sayaç değişince ya da sıfırlanınca açık widget'ları yeniler. */
        fun refresh(c: Context) {
            runCatching { refreshMini(c) }
            val mgr = AppWidgetManager.getInstance(c)
            mgr.getAppWidgetIds(ComponentName(c, SpamWidget::class.java)).forEach { update(c, mgr, it) }
        }
    }
}

/**
 * Günlük özet: her gece 21:00 civarı, o gün en az bir mesaj engellendiyse bildirim.
 */
object SpamDaily {
    private const val CH = "spam"
    private const val NOTIF_ID = 401
    private const val REQ = 41

    private fun pi(c: Context) = PendingIntent.getBroadcast(
        c, REQ, Intent(c, DailyReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun ensure(c: Context) {
        if (!Store.dailyOn(c)) { cancel(c); return }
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
        val today = Store.statToday(c)
        if (today == 0) return
        if (Build.VERSION.SDK_INT >= 26) {
            c.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(NotificationChannel(CH, "Spam özeti", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(
            c, NOTIF_ID, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = "Bugün $today mesaj engellendi · toplam ${Store.statTotal(c)}"
        val n = NotificationCompat.Builder(c, CH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Spam Engel özeti")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(c).notify(NOTIF_ID, n) }
    }
}

class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Store.dailyOn(c)) SpamDaily.notifySummary(c)
    }
}

/** Yeniden başlatmadan sonra günlük alarmı yeniden kurar. */
class SpamBoot : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        SpamDaily.ensure(c)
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
class SpamMiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshMini(c)
}

fun refreshMini(c: Context) {
    val ids = miniIds(c, SpamMiniWidget::class.java)
    if (ids.isEmpty()) return
    mini(c, ids, R.layout.w_mini, "Bugün engellenen", "${Store.statToday(c)} mesaj", PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
}
