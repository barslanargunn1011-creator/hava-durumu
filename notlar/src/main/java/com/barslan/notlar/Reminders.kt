package com.barslan.notlar

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Not hatırlatıcıları. Zaman geldiğinde AlarmManager bildirimi tetikler.
 * Kesin zamanlama izni gerektirmemek için alarm "izin verilirse uyanarak" kurulur (birkaç dakika sapabilir).
 */
object Reminders {
    private const val CHANNEL = "hatirlatici"

    private fun alarmIntent(c: Context, id: Long) = PendingIntent.getBroadcast(
        c, (id % Int.MAX_VALUE).toInt(),
        Intent(c, ReminderReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Listedeki notların hatırlatıcılarını yeniden kurar: gelecekteyse alarm, değilse iptal. */
    fun sync(c: Context, notes: List<Note>) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        notes.forEach { n ->
            if (n.id == 0L) return@forEach
            val pi = alarmIntent(c, n.id)
            if (n.trashed || n.reminder <= now) am.cancel(pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.reminder, pi)
        }
    }

    /** Bildirimi gösterir. Bildirim izni yoksa (Android 13+) sessizce atlanır. */
    @SuppressLint("MissingPermission")
    fun show(c: Context, note: Note) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Not hatırlatıcıları", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(
            c, (note.id % Int.MAX_VALUE).toInt(),
            Intent(c, MainActivity::class.java).putExtra("open", "note:${note.id}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(note.title.ifBlank { "Hatırlatıcı" })
            .setContentText(note.body.lineSequence().firstOrNull { it.isNotBlank() }?.take(120) ?: "Notunu kontrol et")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(c).notify((note.id % Int.MAX_VALUE).toInt(), n)
    }
}

/** Hatırlatıcı zamanı geldiğinde çalışır. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("id", 0L)
        // Çöpe atılmış ya da hatırlatıcısı kaldırılmış not için bildirim gösterilmez
        val note = Store.notes(context).firstOrNull { it.id == id && !it.trashed && it.reminder > 0L } ?: return
        Reminders.show(context, note)
    }
}

/** Telefon açılınca ya da uygulama güncellenince kayıtlı hatırlatıcılar yeniden kurulur. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.sync(context, Store.notes(context))
    }
}
