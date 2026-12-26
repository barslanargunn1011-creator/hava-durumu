package com.barslan.eposta

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** 15 dakikada bir (Android'in izin verdiği en sık aralık) yeni postaya bakar. */
class Kontrol(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val c = applicationContext
        val ayar = c.getSharedPreferences("kontrol", Context.MODE_PRIVATE)
        Hesaplar.oku(c).forEach { h ->
            runCatching {
                val k = "son_${h.id}"
                val (son, yeni) = Posta.yeniler(h, ayar.getLong(k, Long.MAX_VALUE))
                if (ayar.contains(k)) yeni.take(6).forEach { bildir(c, h, it) }
                if (son != Long.MAX_VALUE) ayar.edit().putLong(k, son).apply()
            }
        }
        return Result.success()
    }

    companion object {
        private const val KANAL = "yeni"

        fun kur(c: Context) {
            val i = PeriodicWorkRequestBuilder<Kontrol>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("posta", ExistingPeriodicWorkPolicy.KEEP, i)
        }

        fun kaldir(c: Context, i: Ileti) = c.getSystemService(NotificationManager::class.java).cancel(i.anahtar.hashCode())

        private fun bildir(c: Context, h: Hesap, i: Ileti) {
            if (android.os.Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(KANAL, "Yeni e-postalar", NotificationManager.IMPORTANCE_DEFAULT))
            val no = i.anahtar.hashCode()
            val ac = PendingIntent.getActivity(c, no, Intent(c, MainActivity::class.java).setAction("ac-$no").putExtra("hesap", i.hesap)
                .putExtra("uid", i.uid).putExtra("klasor", i.klasor).putExtra("kimden", i.kimden).putExtra("adres", i.kimdenAdres)
                .putExtra("konu", i.konu).putExtra("kime", i.kime).putExtra("tarih", i.tarih),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(no, NotificationCompat.Builder(c, KANAL).setSmallIcon(R.drawable.ic_bildirim).setColor(0xFFD93A54.toInt())
                .setContentTitle(i.kimden).setContentText(i.konu).setSubText(h.adres).setWhen(i.tarih).setShowWhen(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(ac).setAutoCancel(true).build())
        }
    }
}
