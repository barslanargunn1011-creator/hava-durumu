package com.barslan.saglik

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Sağlık hatırlatmaları:
 * - Su: 09–21 arasında 2 saatte bir, bugünkü hedef tamamlanmadıysa bildirim.
 * - Haftalık özet: her pazar 20:00'de, son 7 günün adım ve su özeti.
 */
object HealthRemind {
    private const val CH = "saglik"
    private const val WATER_ID = 301
    private const val WEEK_ID = 302
    private const val WATER_REQ = 31
    private const val WEEK_REQ = 32

    private fun p(c: Context) = c.getSharedPreferences("saglik", Context.MODE_PRIVATE)
    fun waterOn(c: Context) = p(c).getBoolean("waterRemind", true)
    fun weeklyOn(c: Context) = p(c).getBoolean("weekRemind", true)
    fun setWaterOn(c: Context, v: Boolean) { p(c).edit().putBoolean("waterRemind", v).apply(); ensure(c) }
    fun setWeeklyOn(c: Context, v: Boolean) { p(c).edit().putBoolean("weekRemind", v).apply(); ensure(c) }

    /** Açılışta, yeniden başlatmada ve ayar değişince çağrılır: alarmları kurar ya da iptal eder. */
    fun ensure(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val waterPi = pending(c, WATER_REQ, WaterRemindReceiver::class.java)
        if (waterOn(c)) {
            val next = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0).plusHours(1)
            am.setInexactRepeating(AlarmManager.RTC, millis(next), AlarmManager.INTERVAL_HOUR * 2, waterPi)
        } else am.cancel(waterPi)

        val weekPi = pending(c, WEEK_REQ, WeeklyRemindReceiver::class.java)
        if (weeklyOn(c)) {
            var next = LocalDate.now().atTime(20, 0)
            if (next.isBefore(LocalDateTime.now())) next = next.plusDays(1)
            am.setInexactRepeating(AlarmManager.RTC, millis(next), AlarmManager.INTERVAL_DAY, weekPi)
        } else am.cancel(weekPi)
    }

    /** Son 7 günün özeti: ortalama adım, adım hedefi gün sayısı, ortalama su ve su hedefi gün sayısı. */
    fun weekSummary(c: Context): String {
        val today = LocalDate.now()
        val days = (0L..6L).map { today.minusDays(it) }
        val steps = Steps.days(c)
        val stepDays = days.mapNotNull { steps[it] }.filter { it > 0 }
        val avgSteps = if (stepDays.isEmpty()) 0 else stepDays.sum() / stepDays.size
        val stepGoalDays = days.count { (steps[it] ?: 0) >= Steps.goal(c) }
        val water = Water.days(c)
        val wGoal = Water.goal(c)
        val waterGoalDays = days.count { (water[it] ?: 0) >= wGoal }
        val avgCups = days.map { water[it] ?: 0 }.average()
        return "Ortalama $avgSteps adım; adım hedefine $stepGoalDays/7 gün ulaştın. " +
            "Ortalama ${"%.1f".format(avgCups)} bardak su; su hedefine $waterGoalDays/7 gün ulaştın."
    }

    fun notify(c: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 26) {
            c.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(NotificationChannel(CH, "Sağlık", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            c, id, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, CH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Bildirim izni yoksa (Android 13+) sessizce atlanır
        runCatching { NotificationManagerCompat.from(c).notify(id, n) }
    }

    private fun pending(c: Context, req: Int, cls: Class<*>) = PendingIntent.getBroadcast(
        c, req, Intent(c, cls), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

class WaterRemindReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!HealthRemind.waterOn(c)) return
        val hour = LocalDateTime.now().hour
        if (hour !in 9..21) return
        val cups = Water.today(c)
        val goal = Water.goal(c)
        if (cups >= goal) return
        HealthRemind.notify(c, 301, "Su zamanı", "Bugün $cups / $goal bardak. Bir bardak daha iç.")
    }
}

class WeeklyRemindReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!HealthRemind.weeklyOn(c)) return
        if (LocalDate.now().dayOfWeek != DayOfWeek.SUNDAY) return
        HealthRemind.notify(c, 302, "Haftalık özet", HealthRemind.weekSummary(c))
    }
}
