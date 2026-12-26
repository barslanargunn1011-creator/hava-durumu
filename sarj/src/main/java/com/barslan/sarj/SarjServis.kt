package com.barslan.sarj

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

/** Şarja takılmayı dinler. Android bu haberi kapalı uygulamaya vermediği için servis açık kalır; başka iş yapmaz. */
class SarjServis : Service() {
    private val alici = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_POWER_CONNECTED) goster() }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("bekle", "Şarjı bekliyor", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val ac = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "bekle").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("Şarj Ekranı hazır")
            .setContentText("Şarja takınca açılır").setContentIntent(ac).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        registerReceiver(alici, IntentFilter(Intent.ACTION_POWER_CONNECTED))
    }

    private fun goster() {
        if (!Ayar.acik(this)) return
        // Görüşme sırasında araya girme
        if (getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL) return
        val kullaniliyor = getSystemService(PowerManager::class.java).isInteractive && !getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (kullaniliyor && !Ayar.kullanirken(this)) return
        runCatching { startActivity(Intent(this, SarjActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { runCatching { unregisterReceiver(alici) }; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun ayarla(c: Context) {
            val i = Intent(c, SarjServis::class.java)
            runCatching { if (Ayar.acik(c)) c.startForegroundService(i) else c.stopService(i) }
        }
    }
}

class Baslatici : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (Ayar.acik(c)) SarjServis.ayarla(c) }
}
