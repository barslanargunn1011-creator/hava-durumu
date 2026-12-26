package com.barslan.arac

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

/** Her gün 10.00'da yaklaşan bakım, muayene, sigorta ve MTV ile artan tüketimi kontrol eder. */
object Reminders {
    const val CHECK = "com.barslan.arac.CHECK"

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        var t = LocalDate.now().atTime(10, 0)
        if (!t.isAfter(LocalDateTime.now())) t = t.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            PendingIntent.getBroadcast(c, 1, Intent(c, ReminderReceiver::class.java).setAction(CHECK), FLAGS))
    }

    fun check(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel("arac", "Araç hatırlatmaları", NotificationManager.IMPORTANCE_HIGH))
        // İzin yokken gönderilmiş sayılmasın
        if (!nm.areNotificationsEnabled()) return
        val p = c.getSharedPreferences("bildirim", Context.MODE_PRIVATE)
        val sent = p.getStringSet("sent", emptySet())!!; val now = HashSet<String>()
        val cars = Store.load(c).cars
        fun post(car: Car, keys: List<String>, title: String, text: String, page: String) {
            val k = keys.map { "${car.id}:$it" }; now += k
            if (k.isEmpty() || k.all { it in sent }) return
            val id = "${car.id}:$title".hashCode()
            val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).putExtra("page", page).putExtra("car", car.id), FLAGS)
            nm.notify(id, Notification.Builder(c, "arac").setSmallIcon(R.drawable.ic_notif).setContentTitle(if (cars.size > 1) "${car.name}: $title" else title)
                .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build())
        }
        cars.forEach { car ->
            Hesap.dues(car, LocalDate.now()).forEach { post(car, it.stages, it.title, it.text, it.page) }
            Hesap.abnormal(car).forEach { post(car, listOf("tuk:${it.last.fillId}"), "Araç normalden fazla yakıyor",
                "Son depoda 100 km'de ${one(it.last.per100)} lt ${it.fuel.ad} yaktı, ortalaman ${one(it.usual)} lt. Lastik havasını kontrol et.", "") }
        }
        // Yalnızca hâlâ geçerli olanlar saklanır, liste büyümez
        p.edit().putStringSet("sent", now).apply()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { runCatching { Reminders.check(c) }; Reminders.schedule(c); MiniWidget.refresh(c) }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Reminders.schedule(c); MiniWidget.refresh(c) }
}

/** 2×1 widget: seçili aracın ortalama tüketimi. */
class MiniWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refresh(c)
    companion object {
        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c) ?: return
            val ids = m.getAppWidgetIds(ComponentName(c, MiniWidget::class.java)); if (ids.isEmpty()) return
            val car = Store.load(c).car
            val f = car?.let { x -> x.fuels.sortedByDescending { it == Fuel.LPG }.firstOrNull { Hesap.average(x, it) != null } }
            val v = RemoteViews(c.packageName, R.layout.w_mini)
            v.setTextViewText(R.id.m_main, if (car != null && f != null) one(Hesap.average(car, f)!!) + " lt" else "– lt")
            v.setTextViewText(R.id.m_label, if (car != null && f != null && car.dual) "100 km · ${f.ad}" else "100 km")
            v.setOnClickPendingIntent(R.id.m_root, PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS))
            m.updateAppWidget(ids, v)
        }
    }
}
