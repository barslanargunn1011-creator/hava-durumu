package com.barslan.mesajlar

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Mesaj hatırlatıcısı: seçilen mesaj belirlenen saatte bildirim olarak geri gelir. */
object Remind {
    private const val CHANNEL = "hatirlatici"

    fun add(c: Context, body: String, address: String, at: Long) {
        val id = System.currentTimeMillis()
        val pi = PendingIntent.getBroadcast(c, id.toInt(),
            Intent(c, ReminderReceiver::class.java).putExtra("id", id).putExtra("body", body).putExtra("address", address),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val am = c.getSystemService(AlarmManager::class.java)
        if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Yarın sabah belirtilen saat (ör. 9). */
    fun tomorrowAt(hour: Int): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun show(c: Context, id: Long, body: String, address: String) {
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Mesaj hatırlatıcıları", NotificationManager.IMPORTANCE_HIGH))
        val open = c.packageManager.getLaunchIntentForPackage(c.packageName) ?: Intent()
        val pi = PendingIntent.getActivity(c, id.toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(id.toInt(), Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Mesaj hatırlatması" + if (address.isNotBlank()) " · $address" else "")
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build().badge(0))
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        Remind.show(c, intent.getLongExtra("id", 0), intent.getStringExtra("body").orEmpty(), intent.getStringExtra("address").orEmpty())
    }
}
