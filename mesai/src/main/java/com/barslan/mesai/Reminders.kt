package com.barslan.mesai

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

/** Akşam "bugün mesai var mıydı?" bildirimi ve çalışan sayacın bildirimi. */
object Reminders {
    const val CHECK = "com.barslan.mesai.CHECK"; const val ADD = "com.barslan.mesai.ADD"; const val STOP = "com.barslan.mesai.STOP"
    private const val ASK_ID = 1; private const val TIMER_ID = 2

    private fun act(c: Context, code: Int, action: String, min: Int = 0, day: Long = 0) = PendingIntent.getBroadcast(c, code,
        Intent(c, ReminderReceiver::class.java).setAction(action).putExtra("min", min).putExtra("day", day), FLAGS)
    private fun open(c: Context) = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS)
    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = act(c, 1, CHECK); val st = Store.settings(c)
        if (!st.remind) { am.cancel(pi); return }
        var t = LocalDate.now().atTime(st.remindHour, 0)
        if (!t.isAfter(LocalDateTime.now())) t = t.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    fun check(c: Context) {
        val st = Store.settings(c); val today = LocalDate.now(); val d = Store.days(c)[today.toEpochDay()]
        if (!st.remind || Store.timer(c) != 0L || (d != null && (d.ot > 0 || d.leave.isNotEmpty()))) return
        val n = nm(c); n.createNotificationChannel(NotificationChannel("hatirlat", "Günlük hatırlatma", NotificationManager.IMPORTANCE_HIGH))
        val b = Notification.Builder(c, "hatirlat").setSmallIcon(R.drawable.ic_notif).setContentTitle("Bugün mesai yaptın mı?")
            .setContentText("Saati seç, takvime yazayım.").setContentIntent(open(c)).setAutoCancel(true)
        listOf(1, 2, 3).forEach { h -> b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "$h saat", act(c, 10 + h, ADD, h * 60, today.toEpochDay())).build()) }
        runCatching { n.notify(ASK_ID, b.build()) }
    }

    fun showTimer(c: Context) {
        val t = Store.timer(c); if (t == 0L) { nm(c).cancel(TIMER_ID); return }
        val n = nm(c); n.createNotificationChannel(NotificationChannel("sayac", "Mesai sayacı", NotificationManager.IMPORTANCE_LOW))
        runCatching {
            n.notify(TIMER_ID, Notification.Builder(c, "sayac").setSmallIcon(R.drawable.ic_notif).setContentTitle("Mesai sayacı çalışıyor")
                .setWhen(t).setShowWhen(true).setUsesChronometer(true).setOngoing(true).setContentIntent(open(c))
                .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Bitir ve kaydet", act(c, 20, STOP)).build()).build())
        }
    }
    fun cancelAsk(c: Context) = nm(c).cancel(ASK_ID)
    fun addIntent(c: Context) = act(c, 30, ADD, 60)
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Reminders.ADD -> {
                val day = i.getLongExtra("day", 0).takeIf { it != 0L } ?: LocalDate.now().toEpochDay()
                Store.addMinutes(c, day, i.getIntExtra("min", 0)); Reminders.cancelAsk(c)
            }
            Reminders.STOP -> { Store.stopTimer(c); Reminders.showTimer(c) }
            Reminders.CHECK -> { Reminders.check(c); Reminders.schedule(c); Widget.refresh(c) }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Reminders.schedule(c); Reminders.showTimer(c); Widget.refresh(c) }
}

/** Ana ekran aracı: dönemin mesaisi, kazancı, bugünün vardiyası ve +1 saat düğmesi. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = draw(c, m, ids)
    companion object {
        fun refresh(c: Context) {
            refreshMini(c)
            val m = AppWidgetManager.getInstance(c) ?: return
            val ids = m.getAppWidgetIds(ComponentName(c, Widget::class.java))
            if (ids.isNotEmpty()) draw(c, m, ids)
        }
        private fun draw(c: Context, m: AppWidgetManager, ids: IntArray) {
            val st = Store.settings(c); val days = Store.days(c); val today = LocalDate.now()
            val ym = st.periodOf(today); val (a, b) = st.period(ym); val s = Sum(days, st, a, b, ym)
            val d = days[today.toEpochDay()]
            val v = RemoteViews(c.packageName, R.layout.widget)
            v.setTextViewText(R.id.wTop, ymText(ym) + " mesai")
            v.setTextViewText(R.id.wTotal, hm(s.minutes))
            v.setTextViewText(R.id.wPay, if (st.salary > 0) "+ " + money(s.pay) else "")
            v.setTextViewText(R.id.wToday, "Bugün: " + listOfNotNull(st.shiftOf(today, d)?.let { SHIFT_NAMES[it] },
                d?.leave?.let { Leave.of(it)?.title }, hm(d?.ot ?: 0)).joinToString(" · "))
            v.setOnClickPendingIntent(R.id.wRoot, PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS))
            v.setOnClickPendingIntent(R.id.wAdd, Reminders.addIntent(c))
            ids.forEach { m.updateAppWidget(it, v) }
        }
    }
}

// ---- 2×1 widget ----

/** 2×1 widget'ın kimlikleri; ekranda yoksa boş. */
private fun miniIds(c: Context, cls: Class<*>) =
    android.appwidget.AppWidgetManager.getInstance(c).getAppWidgetIds(android.content.ComponentName(c, cls))

/** Üstte küçük etiket, altta büyük değer; [btn] varsa sağdaki yuvarlak düğme. */
private fun mini(c: Context, ids: IntArray, layout: Int, label: CharSequence, main: CharSequence,
                 open: android.app.PendingIntent?, btn: android.app.PendingIntent? = null) {
    val v = android.widget.RemoteViews(c.packageName, layout)
    v.setTextViewText(R.id.m_label, label); v.setTextViewText(R.id.m_main, main)
    open?.let { v.setOnClickPendingIntent(R.id.m_root, it) }
    btn?.let { v.setOnClickPendingIntent(R.id.m_btn, it) }
    android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids, v)
}
class MiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshMini(c)
}

/** Dönemin toplam mesaisi; + düğmesi bugüne 1 saat ekler. */
fun refreshMini(c: Context) {
    val ids = miniIds(c, MiniWidget::class.java)
    if (ids.isEmpty()) return
    val st = Store.settings(c); val ym = st.periodOf(LocalDate.now()); val (a, b) = st.period(ym)
    mini(c, ids, R.layout.w_mini, ymText(ym).substringBefore(' ') + " mesai", hm(Sum(Store.days(c), st, a, b, ym).minutes),
        PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS), Reminders.addIntent(c))
}
