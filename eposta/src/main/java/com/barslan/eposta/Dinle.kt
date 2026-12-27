package com.barslan.eposta

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import java.util.concurrent.ConcurrentHashMap
import javax.mail.AuthenticationFailedException
import javax.mail.Folder
import kotlin.concurrent.thread

/**
 * Anında bildirim: her hesabın gelen kutusuna açık bir bağlantı (IMAP IDLE) tutar; posta gelince sunucu haber verir.
 * Android, açık bağlantı için sessiz bir sabit bildirim ister. Ayarlardan kapatılırsa 15 dakikalık denetim sürer.
 */
class Dinle : Service() {
    private val isler = ConcurrentHashMap<String, Is>()
    private var ag: ConnectivityManager.NetworkCallback? = null

    override fun onBind(i: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("baglanti", "Anında bildirim bağlantısı", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val ac = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, "baglanti").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("Yeni e-postalar dinleniyor")
            .setPriority(NotificationCompat.PRIORITY_MIN).setSilent(true).setOngoing(true).setContentIntent(ac).build()
        ServiceCompat.startForeground(this, 7, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        // Ağ değişince eski bağlantılar ölüdür; hemen yeniden kurulur
        ag = object : ConnectivityManager.NetworkCallback() {
            private var son: Network? = null
            override fun onAvailable(n: Network) { if (son != null && son != n) isler.values.forEach { it.kopar() }; son = n }
        }.also { getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(it) }
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val hs = if (acikMi(this)) Hesaplar.oku(this) else emptyList()
        if (hs.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        isler.keys.filter { k -> hs.none { it.id == k } }.forEach { isler.remove(it)?.bitir() }
        hs.forEach { h -> val eski = isler[h.id]; if (eski == null || eski.h.sifre != h.sifre) { eski?.bitir(); isler[h.id] = Is(h).also { it.basla() } } }
        return START_STICKY
    }

    override fun onDestroy() {
        ag?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        isler.values.forEach { it.bitir() }; isler.clear()
        super.onDestroy()
    }

    private inner class Is(val h: Hesap) {
        @Volatile private var surer = true
        @Volatile private var depo: IMAPStore? = null
        private var is_: Thread? = null

        fun basla() { is_ = thread(isDaemon = true, name = "dinle") { don() } }
        fun kopar() { val d = depo; thread { runCatching { d?.close() } }; is_?.interrupt() }
        fun bitir() { surer = false; kopar() }

        private fun don() {
            var bekle = 5_000L
            while (surer) {
                try {
                    val s = Posta.dinlemeBaglantisi(h); depo = s
                    val f = s.getFolder("INBOX") as IMAPFolder
                    f.open(Folder.READ_ONLY)
                    denetle(); bekle = 5_000L
                    // Bağlantı boşta kapanmasın: 9 dakikada bir kısa bir yoklama IDLE'ı da tazeler
                    val nabiz = thread(isDaemon = true) { runCatching { while (surer && f.isOpen) { Thread.sleep(9 * 60_000L); f.doCommand { p -> p.simpleCommand("NOOP", null); null } } } }
                    try { while (surer && f.isOpen) { val once = f.messageCount; f.idle(true); if (f.isOpen && f.messageCount != once) denetle() } }
                    finally { nabiz.interrupt() }
                } catch (e: AuthenticationFailedException) { bekle = 30 * 60_000L }
                catch (e: Posta.SifreYok) { bekle = 30 * 60_000L }
                catch (e: Exception) { /* bağlantı koptu: aşağıda yeniden denenir */ }
                runCatching { depo?.close() }; depo = null
                if (surer) { try { Thread.sleep(bekle) } catch (e: InterruptedException) { }; bekle = minOf(bekle * 2, 5 * 60_000L) }
            }
        }

        private fun denetle() {
            // Ekran kapalıyken bildirim hazırlanırken işlemci uyumasın
            val kilit = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "eposta:yeni")
            kilit.acquire(60_000)
            try { runCatching { Kontrol.denetle(applicationContext, h) } } finally { if (kilit.isHeld) kilit.release() }
        }
    }

    companion object {
        fun acikMi(c: Context) = c.getSharedPreferences("ayar", Context.MODE_PRIVATE).getBoolean("aninda", true)
        fun ayarla(c: Context, acik: Boolean) {
            c.getSharedPreferences("ayar", Context.MODE_PRIVATE).edit().putBoolean("aninda", acik).apply()
            if (acik) baslat(c) else c.stopService(Intent(c, Dinle::class.java))
        }
        fun baslat(c: Context) {
            if (!acikMi(c)) return
            if (Hesaplar.oku(c).isEmpty()) { c.stopService(Intent(c, Dinle::class.java)); return }
            // Android bazı anlarda arka plandan başlatmaya izin vermez; o zaman 15 dakikalık denetim sürer
            runCatching { c.startForegroundService(Intent(c, Dinle::class.java)) }
        }
    }
}

/** Telefon açılınca ve uygulama güncellenince dinlemeyi yeniden başlatır. */
class Acilis : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (Hesaplar.oku(c).isNotEmpty()) { Kontrol.kur(c); Dinle.baslat(c) } }
}

/** Bildirimdeki Okundu, Arşivle ve Sil düğmeleri. */
class Eylemler : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val h = Hesaplar.oku(c).firstOrNull { it.id == i.getStringExtra("hesap") } ?: return
        val ileti = Ileti(h.id, i.getStringExtra("klasor") ?: return, i.getLongExtra("uid", 0), "", "", "", "", 0, false, false, false)
        Kontrol.kaldir(c, ileti)
        val sonuc = goAsync()
        thread {
            try {
                when (i.action) {
                    "okundu" -> Posta.isaretle(h, ileti, javax.mail.Flags.Flag.SEEN, true)
                    "arsiv" -> Posta.tasi(h, ileti, Kutu.ARSIV)
                    "sil" -> Posta.tasi(h, ileti, Kutu.COP)
                }
            } catch (e: Exception) { Kontrol.uyar(c, "İşlem yapılamadı", Posta.hata(e)) } finally { sonuc.finish() }
        }
    }
}
