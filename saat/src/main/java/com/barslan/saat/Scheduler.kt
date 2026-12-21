package com.barslan.saat

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.app.Notification
import androidx.core.content.ContextCompat

const val CH_RING = "ring"
const val CH_TIMER = "timer"
const val NOTIF_TIMER = 9001
const val TIMER_ID = -1

object Scheduler {
    private fun am(c: Context) = c.getSystemService(AlarmManager::class.java)

    private fun firePi(c: Context, id: Int): PendingIntent = PendingIntent.getBroadcast(
        c, id + 1000, Intent(c, FireReceiver::class.java).setAction("com.barslan.saat.FIRE").putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun showPi(c: Context, tab: Int): PendingIntent = PendingIntent.getActivity(
        c, 500 + tab, Intent(c, MainActivity::class.java).putExtra("tab", tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Kesin alarm kur; izin yoksa en yakın seçeneğe düş. */
    private fun set(c: Context, at: Long, pi: PendingIntent, tab: Int) {
        val am = am(c) ?: return
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showPi(c, tab)), pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun rescheduleAll(c: Context) {
        val list = Store.alarms(c)
        for (a in list) {
            val pi = firePi(c, a.id)
            val n = a.next()
            if (n == null) am(c)?.cancel(pi) else set(c, n.toInstant().toEpochMilli(), pi, 1)
        }
        // Silinmiş alarmların kalıntılarını temizle (ilk 200 id)
        val ids = list.map { it.id }.toSet()
        for (id in 1..200) if (id !in ids) {
            PendingIntent.getBroadcast(c, id + 1000, Intent(c, FireReceiver::class.java).setAction("com.barslan.saat.FIRE"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)?.let { am(c)?.cancel(it); it.cancel() }
        }
        val t = Store.timer(c)
        if (t.running) set(c, t.endAt, firePi(c, TIMER_ID), 3) else am(c)?.cancel(firePi(c, TIMER_ID))
    }

    // ---- Zamanlayıcı işlemleri ----
    fun startTimer(c: Context, ms: Long, sound: String = Store.timer(c).sound) {
        Store.setLastTimer(c, ms)
        Store.saveTimer(c, Store.TimerState(System.currentTimeMillis() + ms, 0, ms, sound))
        afterTimerChange(c)
    }

    fun pauseTimer(c: Context) {
        val t = Store.timer(c); if (!t.running) return
        Store.saveTimer(c, t.copy(endAt = 0, paused = t.remaining().coerceAtLeast(1)))
        afterTimerChange(c)
    }

    fun resumeTimer(c: Context) {
        val t = Store.timer(c); if (t.paused <= 0) return
        Store.saveTimer(c, t.copy(endAt = System.currentTimeMillis() + t.paused, paused = 0))
        afterTimerChange(c)
    }

    fun cancelTimer(c: Context) {
        val t = Store.timer(c)
        Store.saveTimer(c, Store.TimerState(0, 0, t.total, t.sound))
        afterTimerChange(c)
    }

    fun afterTimerChange(c: Context) {
        rescheduleAll(c)
        timerNotification(c)
        refreshWidgets(c)
    }

    /** Zamanlayıcı çalışırken ya da duraklatılmışken bildirimde geri sayım. */
    fun timerNotification(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        val t = Store.timer(c)
        if (!t.active) { nm.cancel(NOTIF_TIMER); return }
        channels(c)
        fun act(a: String) = PendingIntent.getBroadcast(c, a.hashCode(), Intent(c, TimerReceiver::class.java).setAction(a),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(c, CH_TIMER)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Zamanlayıcı")
            .setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setContentIntent(showPi(c, 3))
        if (t.running) {
            b.setWhen(t.endAt).setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
                .setContentText("Çalışıyor")
                .addAction(Notification.Action.Builder(null, "Duraklat", act("pause")).build())
        } else {
            b.setShowWhen(false).setContentText("Duraklatıldı · ${fmtTimer(t.paused)} kaldı")
                .addAction(Notification.Action.Builder(null, "Devam", act("resume")).build())
        }
        b.addAction(Notification.Action.Builder(null, "İptal", act("cancel")).build())
        runCatching { nm.notify(NOTIF_TIMER, b.build()) }
    }

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CH_RING) == null) nm.createNotificationChannel(
            NotificationChannel(CH_RING, "Çalan alarm ve zamanlayıcı", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null); enableVibration(false); setBypassDnd(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            })
        if (nm.getNotificationChannel(CH_TIMER) == null) nm.createNotificationChannel(
            NotificationChannel(CH_TIMER, "Zamanlayıcı geri sayımı", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
    }

    /** Alarm çaldığında: tek seferlikse kapat, ertelemeyi temizle, yeniden kur. */
    fun onAlarmFired(c: Context, id: Int): Alarm? {
        val a = Store.alarms(c).firstOrNull { it.id == id } ?: return null
        Store.upsert(c, a.copy(enabled = a.enabled && (a.days.isNotEmpty() || a.snoozeUntil > System.currentTimeMillis() + 60_000), snoozeUntil = 0))
        return a
    }

    fun snooze(c: Context, id: Int) {
        val a = Store.alarms(c).firstOrNull { it.id == id } ?: return
        Store.upsert(c, a.copy(enabled = true, snoozeUntil = System.currentTimeMillis() + a.snoozeMin * 60_000L))
    }
}

/** AlarmManager tetiklediğinde çalma servisini başlatır. */
class FireReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra("id", 0)
        val svc = Intent(c, RingService::class.java).putExtra("id", id)
        if (id == TIMER_ID) {
            val t = Store.timer(c)
            Store.saveTimer(c, Store.TimerState(0, 0, t.total, t.sound))
            Scheduler.timerNotification(c)
            refreshWidgets(c)
            svc.putExtra("timer", true).putExtra("sound", t.sound)
        } else {
            val a = Scheduler.onAlarmFired(c, id) ?: return
            svc.putExtra("label", a.label).putExtra("sound", a.sound).putExtra("vibrate", a.vibrate)
                .putExtra("snooze", a.snooze).putExtra("snoozeMin", a.snoozeMin).putExtra("time", a.timeText)
        }
        ContextCompat.startForegroundService(c, svc)
    }
}

/** Bildirimdeki zamanlayıcı düğmeleri ve widget kısayolları. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            "pause" -> Scheduler.pauseTimer(c)
            "resume" -> Scheduler.resumeTimer(c)
            "cancel" -> Scheduler.cancelTimer(c)
            "start" -> Scheduler.startTimer(c, i.getLongExtra("ms", 5 * 60_000L))
        }
    }
}

/** Yeniden başlatma, saat/saat dilimi değişimi ve güncelleme sonrası alarmları yeniden kurar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Scheduler.rescheduleAll(c)
        Bedtime.schedule(c)
        Scheduler.timerNotification(c)
        refreshWidgets(c)
    }
}

