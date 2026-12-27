package com.barslan.market

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import kotlin.concurrent.thread

/** Takip edilenleri günde iki kez denetler; servis fiyatları günde bir yeniliyor. */
class Gunluk : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Depo.kur(this)
        if (Depo.takip.isEmpty() || System.currentTimeMillis() - Depo.yenilendi < 8 * 3_600_000L) return false
        thread { val tekrar = runCatching { bildir(this, Depo.yenile()) }.isFailure; jobFinished(p, tekrar) }
        return true
    }
    override fun onStopJob(p: JobParameters) = true

    companion object {
        fun kur(c: Context) { val j = c.getSystemService(JobScheduler::class.java) ?: return
            if (j.getPendingJob(1) == null) runCatching { j.schedule(JobInfo.Builder(1, ComponentName(c, Gunluk::class.java)).setPeriodic(12 * 3_600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build()) } }

        fun bildir(c: Context, l: List<Pair<Urun, String>>) {
            if (l.isEmpty()) return
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("fiyat", "Fiyat düşünce", NotificationManager.IMPORTANCE_DEFAULT))
            for ((u, yazi) in l.take(6)) {
                val ac = PendingIntent.getActivity(c, u.id.hashCode(), Intent(c, MainActivity::class.java).putExtra("urun", u.id).setAction(u.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                nm.notify(u.id, 1, Notification.Builder(c, "fiyat").setSmallIcon(R.drawable.ic_bildirim).setContentTitle(u.ad).setContentText(yazi).setContentIntent(ac).setAutoCancel(true).setColor(0xFF0E8F74.toInt()).build())
            }
        }
    }
}
