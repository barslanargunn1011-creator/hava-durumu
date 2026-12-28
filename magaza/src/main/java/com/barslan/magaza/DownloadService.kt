package com.barslan.magaza

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.PowerManager

/** Bildirim çubuğundaki indirme çubuğu (Play Store'daki gibi): simge, yüzde, inen miktar, İptal. */
object Progress {
    const val ID = 8
    private const val CHANNEL = "indirme"

    fun build(c: Context, app: App?, pct: Int, text: String): Notification {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "İndirmeler", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).putExtra("tab", 1).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(app?.name ?: "Prizma Store").setContentText(text).setContentIntent(open)
            .setProgress(100, maxOf(0, pct), pct < 0).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setCategory(Notification.CATEGORY_PROGRESS)
        val waiting = Store.busy.count { it.value == "Sırada" }
        if (waiting > 0) b.setSubText("Sırada $waiting uygulama")
        if (app != null) {
            b.setLargeIcon(iconBitmap(c, app.pkg))
            if (Store.busy[app.pkg]?.startsWith("İndiriliyor") == true) {
                val stop = PendingIntent.getBroadcast(c, app.pkg.hashCode(), Intent(c, CancelReceiver::class.java).putExtra("pkg", app.pkg),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                b.addAction(Notification.Action.Builder(null as Icon?, "İptal", stop).build())
            }
        }
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return b.build()
    }

    fun show(c: Context, app: App, pct: Int, text: String) {
        runCatching { c.getSystemService(NotificationManager::class.java).notify(ID, build(c, app, pct, text)) }
    }
    fun clear(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(ID)
}

class CancelReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Store.cancel(i.getStringExtra("pkg").orEmpty())
}

/** İndirmeler burada sürer; ön plan hizmeti olduğu için başka uygulamadayken durdurulmaz. */
class DownloadService : Service() {
    private var jobs = 0
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val n = Progress.build(this, null, -1, "İndirme hazırlanıyor")
        // Süren indirme varsa bildirimini ezme
        if (!running) {
            if (Build.VERSION.SDK_INT >= 29) startForeground(Progress.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(Progress.ID, n)
            running = true
            lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "burakstore:indirme").apply { setReferenceCounted(false) }
        }
        lock?.acquire(30 * 60_000L)
        val apps = i?.getStringArrayListExtra("pkgs").orEmpty().mapNotNull { k -> CATALOG.firstOrNull { it.pkg == k } }
        synchronized(this) { jobs++ }
        Thread {
            try { apps.forEach { Store.installReserved(applicationContext, it, false) } }
            finally { if (synchronized(this) { --jobs == 0 }) android.os.Handler(mainLooper).post { if (synchronized(this) { jobs } == 0) end() } }
        }.start()
        return START_NOT_STICKY
    }

    private fun end() { running = false; lock?.release(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onTimeout(startId: Int, type: Int) = end()
    override fun onDestroy() { running = false; if (lock?.isHeld == true) lock?.release(); super.onDestroy() }

    companion object {
        @Volatile var running = false
        fun start(c: Context, pkgs: List<String>) {
            c.startForegroundService(Intent(c, DownloadService::class.java).putStringArrayListExtra("pkgs", ArrayList(pkgs)))
        }
    }
}
