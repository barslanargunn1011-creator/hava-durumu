package com.barslan.abonelik

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.Notification
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Her gün ayarlanan saatte bir kez kontrol yapılır: yaklaşan ödemeler, bugün ödenecekler,
 * geciken (ödendi işaretlenmemiş) ödemeler ve biten ücretsiz denemeler bildirilir.
 */
object Reminders {
    private const val CHANNEL = "odemeler"
    const val ACTION_CHECK = "com.barslan.abonelik.CHECK"
    const val ACTION_PAID = "com.barslan.abonelik.PAID"

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val hour = Store.settings(c).hour
        var t = LocalDate.now().atTime(hour, 0)
        if (!t.isAfter(LocalDateTime.now())) t = t.plusDays(1)
        val ms = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(c, 1, Intent(c, ReminderReceiver::class.java).setAction(ACTION_CHECK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    fun check(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ödeme hatırlatıcıları", NotificationManager.IMPORTANCE_HIGH))
        val today = LocalDate.now()
        Store.subs(c).filter { it.active }.forEach { s ->
            val tutar = if (s.amount > 0) money(s.amount, s.currency) else "Tutar girilmedi"
            val base = (s.id % 100000).toInt() * 10
            // Geciken
            val late = s.overdue(today)
            if (late.isNotEmpty()) {
                notify(c, nm, base + 1, s, late.first(), "Ödeme gecikti: ${s.name}",
                    "${late.first().format(trFmt)} vadeli ödeme ($tutar) ödendi olarak işaretlenmedi.")
                return@forEach
            }
            // Yaklaşan / bugün
            val next = s.nextDue(today) ?: return@forEach
            val days = next.toEpochDay() - today.toEpochDay()
            if (!s.isPaid(next) && (days == 0L || days == s.remindDays.toLong())) {
                val text = if (days == 0L) "Bugün ödenecek: $tutar"
                else "$days gün sonra (${next.format(trShort)}): $tutar"
                notify(c, nm, base + 2, s, next, s.name, text)
            }
            // Ücretsiz deneme
            if (s.trialEnd != 0L) {
                val d = s.trialEnd - today.toEpochDay()
                if (d == 0L || d == 1L || d == 3L)
                    notify(c, nm, base + 3, s, null, "Deneme bitiyor: ${s.name}",
                        if (d == 0L) "Ücretsiz deneme bugün bitiyor. İstemiyorsan şimdi iptal et." else "Ücretsiz deneme $d gün sonra bitiyor.")
            }
        }
    }

    private fun notify(c: Context, nm: NotificationManager, id: Int, s: Sub, due: LocalDate?, title: String, text: String) {
        val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).putExtra("sub", s.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title).setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
        if (due != null) {
            val paid = PendingIntent.getBroadcast(c, id,
                Intent(c, ReminderReceiver::class.java).setAction(ACTION_PAID)
                    .putExtra("sub", s.id).putExtra("due", due.toEpochDay()).putExtra("nid", id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Ödendi", paid).build())
        }
        runCatching { nm.notify(id, b.build()) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Reminders.ACTION_PAID -> {
                Store.markPaid(c, i.getLongExtra("sub", 0), i.getLongExtra("due", 0))
                c.getSystemService(NotificationManager::class.java)?.cancel(i.getIntExtra("nid", 0))
            }
            else -> {
                Reminders.check(c)
                Reminders.schedule(c)
                Widget.refresh(c)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Reminders.schedule(c)
        Widget.refresh(c)
    }
}
