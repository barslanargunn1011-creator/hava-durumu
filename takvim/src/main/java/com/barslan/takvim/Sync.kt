package com.barslan.takvim

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Veri değişince arayüzü, widget'ları ve hatırlatmaları tazeler. */
object Changes {
    var version by mutableIntStateOf(0)
    fun notify(c: Context) {
        version++
        val app = c.applicationContext
        Thread { runCatching { refreshWidgets(app) }; runCatching { Alerts.schedule(app) } }.start()
    }
}

/** Fikstürü arka planda günde iki kez günceller. */
class SyncJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            runCatching { Fixtures.sync(applicationContext) }
            Changes.notify(applicationContext)
            jobFinished(params, false)
            afterMatch(applicationContext)
        }.start()
        return true
    }
    override fun onStopJob(params: JobParameters) = true

    companion object {
        /** Uygulama güncellenince fikstürü hemen yenile. */
        fun now(c: Context) {
            c.getSystemService(JobScheduler::class.java)?.schedule(
                JobInfo.Builder(9, ComponentName(c, SyncJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
        }

        /** Maç bitince (başlangıçtan ~2 saat sonra) skoru al; gelmediyse 20 dakikada bir yeniden dene. */
        fun afterMatch(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            val now = System.currentTimeMillis()
            val m = Store.matches(c).firstOrNull { it.timeKnown && it.score.isEmpty() && it.kickoff + 8 * 3600_000L > now } ?: return
            js.schedule(
                JobInfo.Builder(8, ComponentName(c, SyncJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setMinimumLatency(maxOf(m.kickoff + 125 * 60_000L - now, 20 * 60_000L))
                    .setPersisted(true)
                    .build()
            )
        }

        fun schedule(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            if (js.getPendingJob(8) == null) runCatching { afterMatch(c) }
            if (js.getPendingJob(7) != null) return
            js.schedule(
                JobInfo.Builder(7, ComponentName(c, SyncJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(12 * 3600_000L, 2 * 3600_000L)
                    .setPersisted(true)
                    .build()
            )
        }
    }
}

/** Saat başı widget yenileme, hatırlatmalar ve maç günü bildirimi. */
class Ticker : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                when (intent.action) {
                    ACTION_ALERT -> Alerts.fire(app)
                    ACTION_TICK -> {}
                    CalendarIcon.ACTION -> CalendarIcon.sync(app)
                    else -> {
                        SyncJob.schedule(app)
                        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) SyncJob.now(app)
                        CalendarIcon.sync(app)
                        CalendarIcon.schedule(app)
                    }
                }
                refreshWidgets(app)
                Alerts.schedule(app)
                scheduleTick(app)
            } finally { pending.finish() }
        }.start()
    }

    companion object {
        const val ACTION_TICK = "com.barslan.takvim.TICK"
        const val ACTION_ALERT = "com.barslan.takvim.ALERT"

        /** Bir sonraki saat başında (cihaz uyanıkken) widget'ları tazele. */
        fun scheduleTick(c: Context) {
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val next = ZonedDateTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val pi = PendingIntent.getBroadcast(c, 1, Intent(c, Ticker::class.java).setAction(ACTION_TICK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            am.setWindow(AlarmManager.RTC, next, 60_000L, pi)
        }
    }
}

object Alerts {
    private const val CH_EVENTS = "events"
    private const val CH_MATCH = "match"

    private data class Due(val at: Long, val key: String, val title: String, val text: String, val match: Boolean)

    private fun dueList(c: Context, from: Long, to: Long): List<Due> {
        val out = mutableListOf<Due>()
        val today = LocalDate.now()
        for (i in -1..2) {
            val day = today.plusDays(i.toLong())
            Store.events(c).forEach { e ->
                if (e.alert < 0) return@forEach
                val origin = e.occurrenceOn(day) ?: return@forEach
                if (origin != day) return@forEach
                val (s, _) = e.timesFor(origin)
                val start = if (e.allDay) LocalDateTime.of(day, LocalTime.of(9, 0)) else s
                val at = start.minusMinutes(e.alert.toLong()).atZone(zone).toInstant().toEpochMilli()
                val text = if (e.allDay) "Bugün · Tüm gün" else "%02d:%02d".format(s.hour, s.minute) +
                    (if (e.location.isNotBlank()) " · ${e.location}" else "")
                out += Due(at, "e${e.id}-$day", e.title.ifBlank { "Etkinlik" }, text, false)
            }
            if (Store.showMatches(c) && Store.matchNotify(c)) {
                Agenda.matchOn(c, day)?.takeIf { it.range.isEmpty() }?.let { m ->
                    var at = LocalDateTime.of(day, LocalTime.of(10, 0))
                    if (m.timeKnown) {
                        val early = LocalDateTime.of(day, m.time).minusHours(3)
                        if (early.isBefore(at)) at = early
                    }
                    out += Due(at.atZone(zone).toInstant().toEpochMilli(), "m$day", "Bugün maç günü! ⚫⚪",
                        "${m.label} · ${m.timeText} · ${m.competition}", true)
                }
            }
        }
        return out.filter { it.at in from..to }.sortedBy { it.at }
    }

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val next = dueList(c, now + 1000, now + 3 * 86400_000L).firstOrNull()
        val pi = PendingIntent.getBroadcast(c, 2, Intent(c, Ticker::class.java).setAction(Ticker.ACTION_ALERT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (next == null) { am.cancel(pi); return }
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
    }

    fun fire(c: Context) {
        val now = System.currentTimeMillis()
        val last = Store.long(c, "alert_last").takeIf { it > 0 && now - it < 86400_000L } ?: (now - 10 * 60_000L)
        val due = dueList(c, last + 1, now)
        Store.setLong(c, "alert_last", now)
        if (due.isEmpty()) return
        channels(c)
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nm = NotificationManagerCompat.from(c)
        due.forEach { d ->
            val n = NotificationCompat.Builder(c, if (d.match) CH_MATCH else CH_EVENTS)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(d.title)
                .setContentText(d.text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setColor(if (d.match) 0xFF000000.toInt() else 0xFFFF3B30.toInt())
                .apply { if (d.match) setLargeIcon(Fixtures.logo(c, 128)) }
                .build()
            runCatching { nm.notify(d.key.hashCode(), n) }
        }
    }

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_EVENTS, "Etkinlik hatırlatmaları", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_MATCH, "Beşiktaş maç günü", NotificationManager.IMPORTANCE_HIGH))
    }
}
