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
        Dinle.baslat(c)
        Hesaplar.oku(c).forEach { h -> runCatching { denetle(c, h) }; runCatching { copDenetle(c, h) } }
        return Result.success()
    }

    companion object {
        private const val KANAL = "yeni"

        fun kur(c: Context) {
            val i = PeriodicWorkRequestBuilder<Kontrol>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("posta", ExistingPeriodicWorkPolicy.KEEP, i)
        }

        /** Yeni postaları bulup bildirir. İlk çalışmada yalnızca başlangıç noktası yazılır. Aynı posta iki kez bildirilmez. */
        @Synchronized fun denetle(c: Context, h: Hesap) {
            val ayar = c.getSharedPreferences("kontrol", Context.MODE_PRIVATE)
            val k = "son_${h.id}"
            val (son, yeni) = Posta.yeniler(h, ayar.getLong(k, 0))
            if (ayar.contains(k)) yeni.take(6).forEach { bildir(c, h, it) }
            ayar.edit().putLong(k, maxOf(son, ayar.getLong(k, 0))).apply()
            if (yeni.isNotEmpty()) M.yeniGeldi()
        }

        /** Günde bir: çöpte 30 günü dolanlar silinir. Gmail bunu kendisi yapar. */
        private fun copDenetle(c: Context, h: Hesap) {
            if (h.gmail) return
            val ayar = c.getSharedPreferences("cop", Context.MODE_PRIVATE); val simdi = System.currentTimeMillis()
            if (simdi - ayar.getLong("son_${h.id}", 0) in 0 until 20L * 3_600_000) return
            val j = org.json.JSONObject(ayar.getString("g_${h.id}", null) ?: "{}")
            val (v, g) = Posta.copEskiler(h, j.keys().asSequence().associate { it.toLong() to j.getLong(it) }, ayar.getLong("v_${h.id}", -1), simdi)
            ayar.edit().putLong("son_${h.id}", simdi).putLong("v_${h.id}", v).putString("g_${h.id}", org.json.JSONObject().apply { g.forEach { (u, t) -> put("$u", t) } }.toString()).apply()
        }

        /** İletiye bağlı olmayan kısa uyarı. */
        fun uyar(c: Context, baslik: String, metin: String) {
            if (android.os.Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("uyari", "Gönderim uyarıları", NotificationManager.IMPORTANCE_HIGH))
            val ac = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(metin.hashCode(), NotificationCompat.Builder(c, "uyari").setSmallIcon(R.drawable.ic_bildirim).setContentTitle(baslik).setContentText(metin)
                .setStyle(NotificationCompat.BigTextStyle().bigText(metin)).setContentIntent(ac).setAutoCancel(true).build())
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
            fun dugme(is_: String) = PendingIntent.getBroadcast(c, no, Intent(c, Eylemler::class.java).setAction(is_).putExtra("hesap", i.hesap).putExtra("klasor", i.klasor).putExtra("uid", i.uid),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(no, NotificationCompat.Builder(c, KANAL).setSmallIcon(R.drawable.ic_bildirim).setColor(0xFF2458B8.toInt())
                .setContentTitle(i.kimden).setContentText(i.konu).setSubText(h.adres).setWhen(i.tarih).setShowWhen(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(ac).setAutoCancel(true)
                .addAction(R.drawable.ic_okundu, "Okundu", dugme("okundu")).addAction(R.drawable.ic_arsiv, "Arşivle", dugme("arsiv")).addAction(R.drawable.ic_sil, "Sil", dugme("sil")).build())
        }
    }
}
