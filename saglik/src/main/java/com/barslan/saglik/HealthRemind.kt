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
 * - Akşam sorusu: her gün tam 21:00'de "Bugün su içtin mi?"; hedef tamamlandıysa sormaz. Cevap bildirimden verilir.
 * - Haftalık özet: her pazar 20:00'de, son 7 günün adım ve su özeti.
 */
object HealthRemind {
    private const val CH = "saglik"
    private const val WATER_ID = 301
    private const val WEEK_ID = 302
    private const val WATER_REQ = 31
    private const val WEEK_REQ = 32
    const val ASK_ID = 303
    const val ASK_HOUR = 21
    private const val ASK_REQ = 33
    private const val SNOOZE_REQ = 34
    private const val ASK_CH = "su-soru"

    private fun p(c: Context) = c.getSharedPreferences("saglik", Context.MODE_PRIVATE)
    fun waterOn(c: Context) = p(c).getBoolean("waterRemind", true)
    fun weeklyOn(c: Context) = p(c).getBoolean("weekRemind", true)
    fun askOn(c: Context) = p(c).getBoolean("waterAsk", true)
    fun setAskOn(c: Context, v: Boolean) { p(c).edit().putBoolean("waterAsk", v).apply(); ensure(c) }
    fun setWaterOn(c: Context, v: Boolean) { p(c).edit().putBoolean("waterRemind", v).apply(); ensure(c) }
    fun setWeeklyOn(c: Context, v: Boolean) { p(c).edit().putBoolean("weekRemind", v).apply(); ensure(c) }

    /** Açılışta, yeniden başlatmada ve ayar değişince çağrılır: alarmları kurar ya da iptal eder. */
    fun ensure(c: Context) {
        scheduleAsk(c)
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

    /** Bir sonraki 21:00 sorusunu kurar; her sorudan sonra yeniden çağrılır. */
    fun scheduleAsk(c: Context) {
        val pi = pending(c, ASK_REQ, WaterAskReceiver::class.java)
        if (askOn(c)) {
            val now = LocalDateTime.now()
            var next = now.toLocalDate().atTime(ASK_HOUR, 0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            exact(c, millis(next), pi)
        } else {
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            am.cancel(pi)
            am.cancel(pending(c, SNOOZE_REQ, WaterAskReceiver::class.java))
        }
    }

    fun snoozeAsk(c: Context) =
        exact(c, System.currentTimeMillis() + 30 * 60_000L, pending(c, SNOOZE_REQ, WaterAskReceiver::class.java))

    private fun exact(c: Context, at: Long, pi: PendingIntent) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        // Tam zamanlı alarm izni yoksa yaklaşık saatte sorar
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** "Bugün su içtin mi?" sorusu; cevap düğmeleri bildirimin üstünde. */
    fun ask(c: Context) {
        val cups = Water.today(c)
        val goal = Water.goal(c)
        if (cups >= goal) return
        val nm = NotificationManagerCompat.from(c)
        nm.cancel(WATER_ID)
        c.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(NotificationChannel(ASK_CH, "Akşam su sorusu", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            c, ASK_ID, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = if (cups == 0) "Bugün hiç su kaydetmedin. Hedefin $goal bardak."
            else "Bugün $cups / $goal bardak kayıtlı."
        val n = NotificationCompat.Builder(c, ASK_CH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Bugün su içtin mi?")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "1 bardak içtim", answer(c, 35, WaterAnswerReceiver.ONE))
            .addAction(0, "Hedef tamam", answer(c, 36, WaterAnswerReceiver.ALL))
            .addAction(0, "30 dk sonra sor", answer(c, 37, WaterAnswerReceiver.LATER))
            .build()
        runCatching { nm.notify(ASK_ID, n) }
    }

    private fun answer(c: Context, req: Int, action: String) = PendingIntent.getBroadcast(
        c, req, Intent(c, WaterAnswerReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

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
        // Akşam sorusu açıksa aynı saatlerde ikinci bir bildirim gelmesin
        if (HealthRemind.askOn(c) && hour >= HealthRemind.ASK_HOUR - 1) return
        val cups = Water.today(c)
        val goal = Water.goal(c)
        if (cups >= goal) return
        HealthRemind.notify(c, 301, "Su zamanı", "Bugün $cups / $goal bardak. Bir bardak daha iç.")
    }
}

class WaterAskReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        HealthRemind.scheduleAsk(c)
        // Gece yarısını geçen ertelemede yeni günün sıfırını sorma
        if (HealthRemind.askOn(c) && LocalDateTime.now().hour >= HealthRemind.ASK_HOUR) HealthRemind.ask(c)
    }
}

class WaterAnswerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        NotificationManagerCompat.from(c).cancel(HealthRemind.ASK_ID)
        when (i.action) {
            ONE -> Water.add(c, 1)
            ALL -> (Water.goal(c) - Water.today(c)).let { if (it > 0) Water.add(c, it) }
            LATER -> HealthRemind.snoozeAsk(c)
        }
    }
    companion object {
        const val ONE = "com.barslan.saglik.SU_BIR"
        const val ALL = "com.barslan.saglik.SU_TAMAM"
        const val LATER = "com.barslan.saglik.SU_SONRA"
    }
}

class WeeklyRemindReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!HealthRemind.weeklyOn(c)) return
        if (LocalDate.now().dayOfWeek != DayOfWeek.SUNDAY) return
        HealthRemind.notify(c, 302, "Haftalık özet", HealthRemind.weekSummary(c))
    }
}
