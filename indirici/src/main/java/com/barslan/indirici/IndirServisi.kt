package com.barslan.indirici

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** İndirme sürerken bildirimli ön plan servisi; uygulama kapalıyken de indirme sürer. */
class IndirServisi : Service() {
    private val ana = Handler(Looper.getMainLooper())
    private val kontrol = object : Runnable {
        override fun run() {
            val aktif = Indirici.aktif()
            if (aktif == 0) { ServiceCompat.stopForeground(this@IndirServisi, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf(); return }
            val ilk = Indirici.isler.firstOrNull { it.durum == "iniyor" }
            val yuzde = if (ilk != null && ilk.toplam > 0) (ilk.indi * 100 / ilk.toplam).toInt() else 0
            val metin = if (ilk != null) "${ilk.ad} · ${boyut(ilk.hiz)}/sn" else "Sırada $aktif indirme"
            getSystemService(NotificationManager::class.java).notify(BILDIRIM, bildirim(metin, yuzde, ilk != null && ilk.toplam > 0))
            ana.postDelayed(this, 1000)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 26) {
            val kanal = NotificationChannel("indirme", "İndirmeler", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(kanal)
        }
        ServiceCompat.startForeground(this, BILDIRIM, bildirim("İndirme başlıyor", 0, false), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        ana.removeCallbacks(kontrol)
        ana.post(kontrol)
        return START_NOT_STICKY
    }

    private fun bildirim(metin: String, yuzde: Int, belirli: Boolean): Notification {
        val git = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "indirme")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("İndirme Yöneticisi")
            .setContentText(metin)
            .setProgress(100, yuzde, !belirli)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(git)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        ana.removeCallbacks(kontrol)
        super.onDestroy()
    }

    companion object {
        private const val BILDIRIM = 4217

        fun baslat(c: Context) {
            ContextCompat.startForegroundService(c, Intent(c, IndirServisi::class.java))
        }
    }
}
