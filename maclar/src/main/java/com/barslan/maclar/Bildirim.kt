package com.barslan.maclar

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlin.concurrent.thread

/** Favori takımların yaklaşan maçları için saat kurar; maç başlayınca CanliServis skoru izler. */
class Planci : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Depo.kur(this)
        thread { val tekrar = runCatching { planla(this) }.isFailure; jobFinished(p, tekrar) }
        return true
    }
    override fun onStopJob(p: JobParameters) = true

    companion object {
        private fun is_(c: Context, id: Int) = JobInfo.Builder(id, ComponentName(c, Planci::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        fun kur(c: Context) { val j = c.getSystemService(JobScheduler::class.java) ?: return
            if (j.getPendingJob(1) == null) runCatching { j.schedule(is_(c, 1).setPeriodic(6 * 3_600_000L).setPersisted(true).build()) } }
        fun simdi(c: Context) { kur(c); runCatching { c.getSystemService(JobScheduler::class.java)?.schedule(is_(c, 2).setOverrideDeadline(3_000).build()) } }

        private fun planla(c: Context) {
            val am = c.getSystemService(AlarmManager::class.java); val simdi = System.currentTimeMillis()
            val maclar = if (!Depo.bildirimVar) emptyList() else Depo.favoriler.flatMap { Depo.takimMaclariAl(it.id, 30 * 60_000L) }.distinctBy { it.id }
            for (m in maclar) {
                if (m.bitti || m.lig?.basket == true || m.saatsiz || m.durum == "postponed" || m.durum == "canceled") continue
                if (m.ts < simdi - 3 * 3_600_000L || m.ts > simdi + 48 * 3_600_000L) continue
                val i = Intent(c, Zil::class.java).setAction("mac${m.id}").putExtra("m", intArrayOf(m.id, m.ev.id, m.dep.id))
                val pi = PendingIntent.getBroadcast(c, m.id, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val t = maxOf(m.ts - 60_000, simdi + 2_000)
                runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) }
            }
        }
    }
}

class Zil : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val m = i.getIntArrayExtra("m") ?: return; runCatching { c.startForegroundService(Intent(c, CanliServis::class.java).putExtra("m", m)) } }
}
class Acilis : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Planci.simdi(c) }

/** Maç sürerken yarım dakikada bir skora bakar; bitince kendini kapatır. */
class CanliServis : Service() {
    private class Izlenen(val id: Int, val ev: Int, val dep: Int) { val basla = System.currentTimeMillis(); var son: Detay? = null; var hata = 0 }
    private val maclar = java.util.concurrent.ConcurrentHashMap<Int, Izlenen>()
    @Volatile private var calisiyor = false
    private lateinit var nm: NotificationManager

    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Depo.kur(this); nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("canli", "Canlı skor satırı", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("olay", "Gol, kart ve sonuç", NotificationManager.IMPORTANCE_HIGH))
        val n = satir("Maç bekleniyor", "Skor burada görünecek", null)
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(1, n)
        i?.getIntArrayExtra("m")?.let { maclar.putIfAbsent(it[0], Izlenen(it[0], it[1], it[2])) }
        if (!calisiyor) { calisiyor = true; thread { dongu() } }
        return START_REDELIVER_INTENT
    }
    override fun onTimeout(s: Int, t: Int) = stopSelf() // Android 15: veri servisi günde altı saatten uzun kalamaz
    override fun onDestroy() { calisiyor = false }

    private fun dongu() {
        while (calisiyor && maclar.isNotEmpty()) {
            for (m in maclar.values) {
                val d = runCatching { Depo.detayAl(m.id, m.ev, m.dep, 0) }.getOrNull()
                if (d == null) { if (++m.hata > 40) maclar.remove(m.id); continue }
                m.hata = 0; m.son?.let { karsilastir(it, d) }; m.son = d
                if (d.mac.bitti || d.mac.durum == "postponed" || d.mac.durum == "canceled" || System.currentTimeMillis() - m.basla > 4 * 3_600_000L) maclar.remove(m.id)
            }
            val l = maclar.values.mapNotNull { it.son }.filter { it.mac.canli }.ifEmpty { maclar.values.mapNotNull { it.son } }
            l.firstOrNull()?.let { d -> nm.notify(1, satir(if (l.size > 1) l.joinToString("  ·  ") { kisa(it.mac) } else baslik(d.mac), if (d.mac.canli) dakikaYazi(d.mac, System.currentTimeMillis()).replace("İY", "Devre arası") else "Başlama saati ${saat(d.mac.ts)}", d.mac)) }
            if (maclar.isNotEmpty()) runCatching { Thread.sleep(if (l.any { it.mac.canli }) 25_000 else 45_000) }
        }
        calisiyor = false; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    private fun baslik(m: Mac) = "${m.ev.ad} ${m.skorEv ?: 0}-${m.skorDep ?: 0} ${m.dep.ad}"
    private fun kisa(m: Mac) = "${m.ev.kisa} ${m.skorEv ?: 0}-${m.skorDep ?: 0} ${m.dep.kisa}"

    private fun karsilastir(a: Detay, b: Detay) {
        val m = b.mac
        if (Depo.bBasla && a.mac.baslamadi && m.canli) olay(m, "Maç başladı", "${m.ev.ad} - ${m.dep.ad}")
        val oncekiGol = (a.mac.skorEv ?: 0) to (a.mac.skorDep ?: 0); val gol = (m.skorEv ?: 0) to (m.skorDep ?: 0)
        if (Depo.bGol && gol != oncekiGol) {
            val g = b.olaylar.lastOrNull { it.tur == Tur.GOL || it.tur == Tur.PENALTI || it.tur == Tur.KENDI }
            val artti = gol.first + gol.second > oncekiGol.first + oncekiGol.second
            val atan = if (gol.first > oncekiGol.first) m.ev.ad else m.dep.ad
            // Golcü skordan birkaç saniye sonra gelebilir; o zaman yalnızca skor yazılır
            val yeni = artti && g != null && b.olaylar.count { it.tur == g.tur } > a.olaylar.count { it.tur == g.tur }
            olay(m, if (artti) "Gol! $atan" else "Gol iptal edildi", baslik(m) + if (yeni) "  ·  ${g!!.dk}' ${g.kisi?.ad.orEmpty()}" else "")
        }
        if (Depo.bKart) { val k = { d: Detay -> d.olaylar.filter { it.tur == Tur.KIRMIZI || it.tur == Tur.IKINCI_SARI } }
            k(b).drop(k(a).size).forEach { olay(m, "Kırmızı kart: ${if (it.ev) m.ev.ad else m.dep.ad}", "${it.dk}' ${it.kisi?.ad.orEmpty()}  ·  ${baslik(m)}") } }
        if (Depo.bBitti && a.mac.canli && m.bitti) olay(m, "Maç bitti", baslik(m) + if (b.penEv != null) "  ·  penaltılar ${b.penEv}-${b.penDep}" else "")
    }
    private fun ac(m: Mac?): PendingIntent = PendingIntent.getActivity(this, m?.id ?: 0, Intent(this, MainActivity::class.java).setAction("ac${m?.id}").apply { if (m != null) putExtra("m", intArrayOf(m.id, m.ev.id, m.dep.id)) }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun satir(b: String, y: String, m: Mac?): Notification = Notification.Builder(this, "canli").setSmallIcon(R.drawable.ic_bildirim).setContentTitle(b).setContentText(y).setContentIntent(ac(m)).setOngoing(true).setOnlyAlertOnce(true).setColor(0xFF1FAE63.toInt()).build()
    private fun olay(m: Mac, b: String, y: String) = nm.notify((System.nanoTime() / 1000).toInt(), Notification.Builder(this, "olay").setSmallIcon(R.drawable.ic_bildirim).setContentTitle(b).setContentText(y).setContentIntent(ac(m)).setAutoCancel(true).setColor(0xFF1FAE63.toInt()).setGroup("mac${m.id}").build())
}
