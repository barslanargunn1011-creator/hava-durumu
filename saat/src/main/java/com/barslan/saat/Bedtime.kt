package com.barslan.saat

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Uyku zamanı: her akşam yatma saatinden önce hatırlatma; uyku süresi hedefi gösterilir. */
object Bedtime {
    private fun p(c: Context) = c.getSharedPreferences("saat", Context.MODE_PRIVATE)
    fun on(c: Context) = p(c).getBoolean("bed_on", false)
    fun bed(c: Context) = p(c).getInt("bed_min", 23 * 60)      // gece yarısından dakika
    fun wake(c: Context) = p(c).getInt("wake_min", 7 * 60)
    fun before(c: Context) = p(c).getInt("bed_before", 15)    // kaç dakika önce hatırlat

    fun save(c: Context, on: Boolean, bed: Int, wake: Int, before: Int) {
        p(c).edit().putBoolean("bed_on", on).putInt("bed_min", bed).putInt("wake_min", wake).putInt("bed_before", before).apply()
        schedule(c)
    }

    fun sleepText(c: Context): String {
        val m = ((wake(c) - bed(c)) + 1440) % 1440
        return "${m / 60} sa" + if (m % 60 > 0) " ${m % 60} dk" else ""
    }

    private fun pi(c: Context) = PendingIntent.getBroadcast(c, 9090, Intent(c, BedtimeReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(pi(c))
        if (!on(c)) return
        val t = (bed(c) - before(c) + 1440) % 1440
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, t / 60); set(Calendar.MINUTE, t % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi(c))
    }

    fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
}

class BedtimeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("bedtime", "Uyku zamanı", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 0, c.packageManager.getLaunchIntentForPackage(c.packageName), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            nm.notify(9090, Notification.Builder(c, "bedtime").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Yatma vakti yaklaşıyor")
                .setContentText("${Bedtime.hm(Bedtime.bed(c))}'de yatarsan ${Bedtime.sleepText(c)} uyursun (uyanma ${Bedtime.hm(Bedtime.wake(c))}).")
                .setContentIntent(open).setAutoCancel(true).build())
        }
        Bedtime.schedule(c) // ertesi gün
    }
}
