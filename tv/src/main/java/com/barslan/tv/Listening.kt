package com.barslan.tv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Telefonu dinleyen bağlantıyı açık tutar. Bu olmadan Android, başka uygulama açıkken Prizma Home'u uyutur
 * ve telefondan gelen istek ancak ana ekrana dönünce görünür.
 */
class ListeningService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CHANNEL, "Telefon bağlantısı", NotificationManager.IMPORTANCE_MIN))
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Telefon bağlantısı açık")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()
        val ok = runCatching {
            ServiceCompat.startForeground(this, 442, n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
        }.onFailure { Log.w("ListeningService", "Ön plana alınamadı", it) }.isSuccess
        Inbox.get(this).start()
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    companion object {
        private const val CHANNEL = "telefon_baglantisi"
        fun start(c: Context) {
            runCatching { ContextCompat.startForegroundService(c, Intent(c, ListeningService::class.java)) }
                .onFailure { Log.w("ListeningService", "Başlatılamadı", it) }
        }
    }
}

/** TV açılınca ve Prizma Home güncellenince telefon bağlantısı yeniden açılır. */
class StartReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Comeback.afterUpdate(c)
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) ListeningService.start(c)
    }
}
