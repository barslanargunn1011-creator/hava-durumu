package com.barslan.ankara

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

private const val K_YOL = "yolculuk"
private const val K_UYARI = "uyari"

private fun kanallar(c: Context) = c.getSystemService(NotificationManager::class.java).apply {
    createNotificationChannel(NotificationChannel(K_YOL, "Yolculuk takibi", NotificationManager.IMPORTANCE_LOW).apply { lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
    createNotificationChannel(NotificationChannel(K_UYARI, "İnme ve son sefer uyarıları", NotificationManager.IMPORTANCE_HIGH).apply {
        enableVibration(true); vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 800); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    })
}

private fun ac(c: Context) = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

@SuppressLint("MissingPermission")
private fun uyar(c: Context, id: Int, baslik: String, metin: String) {
    val nm = kanallar(c)
    nm.notify(id, NotificationCompat.Builder(c, K_UYARI).setSmallIcon(R.drawable.ic_bildirim).setContentTitle(baslik).setContentText(metin)
        .setStyle(NotificationCompat.BigTextStyle().bigText(metin)).setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_NAVIGATION)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setAutoCancel(true).setContentIntent(ac(c)).build())
}

/** Bir bacağın takip için gereken hali; [duraklar] binilenden inilene kadar, konumu bilinmeyen null. */
class TakipBacak(val b: Bacak, val duraklar: List<Pair<String, Nokta?>>)

/**
 * Yolculuk boyunca kilit ekranında kalan bildirim: sıradaki adım ve ineceğin durağa kaç durak kaldığı.
 * Metroda GPS kesilince çizelge süresine göre tahmin eder ve "~" ile gösterir.
 */
class Takip : Service(), LocationListener {
    companion object {
        /** Ekran ile servis aynı süreçte; yolculuk buradan geçer. */
        private var bacaklar: List<TakipBacak> = emptyList()
        private var son: Secenek? = null
        var durum by mutableStateOf<String?>(null); private set

        fun basla(c: Context, s: Secenek, l: List<TakipBacak>) {
            bacaklar = l; son = s
            ContextCompat.startForegroundService(c, Intent(c, Takip::class.java))
        }
        fun bitir(c: Context) { c.stopService(Intent(c, Takip::class.java)) }
    }

    private val el = Handler(Looper.getMainLooper())
    private var i = 0
    private var yolda = false
    private var binis = 0L
    private var ilerleme = 0
    private var uyarildi = false
    private var geldi = false
    private var nokta: Nokta? = null
    private var noktaZaman = 0L
    private val tik = object : Runnable { override fun run() { guncelle(); el.postDelayed(this, 15_000) } }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        kanallar(this)
        if (intent?.action == "bitir" || bacaklar.isEmpty()) {
            // startForegroundService ile gelindiyse önce ön plana geçmek zorunlu
            runCatching { onPlana(bildirim("Yolculuk bitti", "", 0, 0)) }
            stopSelf(); return START_NOT_STICKY
        }
        i = 0; yolda = false; ilerleme = 0; uyarildi = false; geldi = false
        if (runCatching { onPlana(bildirim("Yolculuk başladı", "Konum bekleniyor", 0, 0)) }.isFailure) { stopSelf(); return START_NOT_STICKY }
        val lm = getSystemService(LocationManager::class.java)
        lm.removeUpdates(this)
        for (k in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) runCatching { lm.requestLocationUpdates(k, 5_000L, 10f, this, Looper.getMainLooper()) }
        el.removeCallbacks(tik); el.post(tik)
        return START_NOT_STICKY
    }

    private fun onPlana(n: Notification) = ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)

    override fun onLocationChanged(l: Location) {
        if (l.hasAccuracy() && l.accuracy > 200) return
        nokta = l.nokta(); noktaZaman = System.currentTimeMillis(); guncelle()
    }
    @Deprecated("") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) {}

    private fun guncelle() {
        val t = bacaklar.getOrNull(i) ?: return vardi()
        val b = t.b; val n = t.duraklar.size - 1; val simdi = Saat.simdi()
        val taze = nokta?.takeIf { System.currentTimeMillis() - noktaZaman < 60_000 }
        val ad = "${hatTuru(b.hat)} ${hatAdi(b.hat)}"
        if (!yolda) {
            val bin = t.duraklar.first().second
            val u = if (taze != null && bin != null) taze.metre(bin) else null
            // Durağa varıldıktan sonra hattın ileriki bir durağının yanındaysak araçtayız
            val ileri = if (taze == null || u == null || u < 250) null else (1..n).firstOrNull { j -> t.duraklar[j].second?.let { it.metre(taze) < 180 } == true }
            if (u != null && u < 80) geldi = true
            if ((geldi && ileri != null) || (taze == null && geldi && simdi > b.kalkis)) { yolda = true; binis = System.currentTimeMillis(); ilerleme = ileri ?: 0 }
            else {
                val metin = if (u == null || u >= 80) "Yürü: ${b.bin.ad}" + (u?.let { " · $it m" } ?: "") else "$ad bekle · ${b.yon} yönü"
                return goster("$ad · ${Saat.yaz(b.kalkis)}", metin, 0, 0)
            }
        }
        var tahmin = ""
        if (taze != null) {
            val yakin = (ilerleme..n).mapNotNull { j -> t.duraklar[j].second?.let { j to it.metre(taze) } }.filter { it.second < 300 }.minByOrNull { it.second }
            if (yakin != null) ilerleme = yakin.first
        } else {
            tahmin = "~"
            val gecen = (System.currentTimeMillis() - binis) / 60_000.0
            ilerleme = maxOf(ilerleme, (gecen / b.sure * n).toInt().coerceIn(0, n))
        }
        val inis = t.duraklar.last().second
        val uzak = if (taze != null && inis != null) taze.metre(inis) else null
        val kalan = n - ilerleme
        if (!uyarildi && (kalan <= Depo.uyariDurak || (uzak != null && uzak < 450))) {
            uyarildi = true
            uyar(this, 2, "İnmeye hazırlan", "İneceğin yer: ${b.inis.ad}")
        }
        if ((uzak != null && uzak < 70) || (taze == null && kalan == 0) || (uzak == null && taze != null && kalan == 0)) {
            i++; yolda = false; ilerleme = 0; uyarildi = false; geldi = false
            return guncelle()
        }
        goster("$ad · $tahmin$kalan durak kaldı", "İneceğin yer: ${b.inis.ad}", n, ilerleme)
    }

    private fun vardi() {
        val y = son?.yuruSon ?: 0
        uyar(this, 2, "Son durağındasın", if (y > 0) "Hedefine yaklaşık $y dk yürüyüş kaldı." else "Vardın.")
        val s = son; val b = Depo.bakiye
        if (s != null && b != null && Depo.otoDus && KartIsleri.bakiyeli(Depo.kart)) {
            Depo.hareketEkle(s.bacaklar.joinToString(" + ") { hatAdi(it.hat) } + " yolculuğu", -Ucret.hesapla(s))
            Depo.bakiye?.let { if (KartIsleri.az(it, KartIsleri.binis())) uyar(this, 4, "Kart bakiyen azaldı", "Tahminen ${Ucret.yaz(it)} kaldı. Yüklemeyi unutma.") }
        }
        el.removeCallbacks(tik); stopSelf()
    }

    @SuppressLint("MissingPermission")
    private fun goster(b: String, m: String, n: Int, x: Int) {
        durum = "$b\n$m"
        getSystemService(NotificationManager::class.java).notify(1, bildirim(b, m, n, x))
    }

    private fun bildirim(baslik: String, metin: String, n: Int, x: Int): Notification {
        val bitir = PendingIntent.getService(this, 2, Intent(this, Takip::class.java).setAction("bitir"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, K_YOL).setSmallIcon(R.drawable.ic_bildirim).setContentTitle(baslik).setContentText(metin)
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_NAVIGATION).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(ac(this)).addAction(0, "Bitir", bitir).apply { if (n > 0) setProgress(n, x, false) }.build()
    }

    override fun onDestroy() {
        el.removeCallbacks(tik); runCatching { getSystemService(LocationManager::class.java).removeUpdates(this) }
        durum = null; bacaklar = emptyList()
        super.onDestroy()
    }
}

/** "Son seferi kaçırma" hatırlatması; yalnızca bugünün son seferi için bir kez çalar. */
class SonSefer : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = uyar(c, 3, i.getStringExtra("baslik") ?: "Son sefer yaklaşıyor", i.getStringExtra("metin") ?: "")

    companion object {
        /** Kurulan saati döndürür; vakit geçtiyse null. */
        fun kur(c: Context, s: Secenek): String? {
            val b = s.bacaklar.first(); val son = b.sonSefer ?: return null
            val an = son - s.yuruBas - Depo.sonDk; val kalan = an - Saat.simdi()
            if (kalan <= 0) return null
            val pi = PendingIntent.getBroadcast(c, 3, Intent(c, SonSefer::class.java)
                .putExtra("baslik", "${hatTuru(b.hat)} ${hatAdi(b.hat)} son seferi ${Saat.yaz(son)}")
                .putExtra("metin", "Biniş: ${b.bin.ad}, ${s.yuruBas} dk yürüyüş. ${Depo.sonDk} dakika içinde çık."), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val am = c.getSystemService(AlarmManager::class.java); val t = System.currentTimeMillis() + kalan * 60_000L
            runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) }
            return Saat.yaz(an)
        }
    }
}
