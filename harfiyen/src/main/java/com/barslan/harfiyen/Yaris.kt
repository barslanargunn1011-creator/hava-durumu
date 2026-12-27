package com.barslan.harfiyen

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.BufferedInputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Aynı Wi-Fi'da iki kişilik yarış. Kuran telefon hakemdir: kelimeyi seçer, turu kimin aldığına karar verir.
 * Satırlar: G ad (tanışma, iki yönlü), T tur⇥kelime, R renkler (yalnızca yakınlık, harf yok), S kazanan⇥kuran puanı⇥konuk puanı, P yoklama.
 */
object Yaris {
    private const val TUR = "_harfiyen._tcp."
    private const val KAPI = 47130
    private val ana = Handler(Looper.getMainLooper())

    enum class Hal { BOS, KURULDU, OYUN, TUR_BITTI }
    class Masa(val ad: String, val ip: String, val kapi: Int)

    var hal by mutableStateOf(Hal.BOS)
    var kuran by mutableStateOf(false)
    var rakip by mutableStateOf("")
    var oyun by mutableStateOf(Tahmin("....."))
    var rakipSatir by mutableStateOf(listOf<IntArray>())
    var tur by mutableIntStateOf(0)
    var puan by mutableStateOf(0 to 0)
    /** 1 ben, 2 rakip, 0 kimse */
    var kazanan by mutableIntStateOf(0)
    var basladi by mutableLongStateOf(0L)
    var sure by mutableLongStateOf(0L)
    var uzunluk by mutableIntStateOf(5)
    var adres by mutableStateOf("")
    var baglaniyor by mutableStateOf(false)
    val bulunan = mutableStateListOf<Masa>()

    private var nesil = 0
    private var sunucu: ServerSocket? = null
    private var hat: Hat? = null
    private var kayit: NsdManager.RegistrationListener? = null
    private var arama: NsdManager.DiscoveryListener? = null
    private var kilit: WifiManager.MulticastLock? = null
    private var nsd: NsdManager? = null
    private var kullanilan = HashSet<String>()

    private class Hat(val s: Socket) {
        private val yaz = Executors.newSingleThreadExecutor()
        fun yolla(x: String) { runCatching { yaz.execute { runCatching { s.getOutputStream().write((x + "\n").toByteArray()) }.onFailure { runCatching { s.close() } } } } }
        fun kapat() { runCatching { yaz.execute { runCatching { s.close() } }; yaz.shutdown() } }
    }

    private val benimAd get() = Kontrol.ad.trim().let { if (it.isEmpty() || it == "Ben") (if (kuran) "Yarışı kuran" else "Konuk") else it }

    private fun satir(i: InputStream): String? {
        val b = java.io.ByteArrayOutputStream()
        while (true) { val c = i.read(); if (c < 0) return null; if (c == 10) return b.toString("UTF-8"); if (b.size() > 512) return null; b.write(c) }
    }
    private fun ip() = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }.flatMap { it.inetAddresses.toList() }.firstOrNull { it.isSiteLocalAddress && it.address.size == 4 }?.hostAddress
    }.getOrNull() ?: ""

    fun kur(c: Context) {
        kapat(); kuran = true; hal = Hal.KURULDU
        val n = nesil
        thread(isDaemon = true) {
            val s = runCatching { ServerSocket(KAPI) }.getOrElse { runCatching { ServerSocket(0) }.getOrNull() }
            ana.post {
                if (s == null) { kapat(); Kontrol.soyle("Yarış kurulamadı"); return@post }
                if (n != nesil) { s.close(); return@post }
                sunucu = s
                val a = ip()
                adres = if (a.isEmpty()) "" else if (s.localPort == KAPI) a else "$a:${s.localPort}"
                if (a.isEmpty()) Kontrol.soyle("Önce Wi-Fi'a bağlan")
                duyur(c, s.localPort)
                thread(isDaemon = true) { while (!s.isClosed) { val k = runCatching { s.accept() }.getOrNull() ?: break; ana.post { if (n == nesil && hat == null) dinle(k, n) else runCatching { k.close() } } } }
            }
        }
    }

    private fun duyur(c: Context, kapi: Int) {
        val m = c.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        nsd = m
        val l = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(i: NsdServiceInfo?, e: Int) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo?, e: Int) {}
            override fun onServiceRegistered(i: NsdServiceInfo?) {}
            override fun onServiceUnregistered(i: NsdServiceInfo?) {}
        }
        kayit = l
        runCatching { m.registerService(NsdServiceInfo().apply { serviceName = "Harfiyen $benimAd".take(40); serviceType = TUR; port = kapi }, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { kayit = null }
    }

    fun ara(c: Context) {
        kapat()
        val n = nesil
        kilit = (c.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createMulticastLock("harfiyen")?.apply { setReferenceCounted(false); runCatching { acquire() } }
        val m = c.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        nsd = m
        val sira = ArrayDeque<NsdServiceInfo>()
        var mesgul = false
        fun coz() {
            if (mesgul || n != nesil) return
            val s = sira.removeFirstOrNull() ?: return
            mesgul = true
            @Suppress("DEPRECATION")
            runCatching {
                m.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo?, e: Int) { ana.post { mesgul = false; coz() } }
                    override fun onServiceResolved(i: NsdServiceInfo) {
                        val a = i.host?.hostAddress
                        ana.post { mesgul = false; if (n == nesil && a != null) { bulunan.removeAll { it.ip == a }; bulunan.add(Masa(i.serviceName.removePrefix("Harfiyen "), a, i.port)) }; coz() }
                    }
                })
            }.onFailure { mesgul = false }
        }
        val l = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(t: String?, e: Int) {}
            override fun onStopDiscoveryFailed(t: String?, e: Int) {}
            override fun onDiscoveryStarted(t: String?) {}
            override fun onDiscoveryStopped(t: String?) {}
            override fun onServiceFound(i: NsdServiceInfo) { ana.post { sira.add(i); coz() } }
            override fun onServiceLost(i: NsdServiceInfo) { ana.post { if (n == nesil) bulunan.removeAll { it.ad == i.serviceName.removePrefix("Harfiyen ") } } }
        }
        arama = l
        runCatching { m.discoverServices(TUR, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { arama = null }
    }

    fun katil(a: String) { val p = a.trim().split(":"); katil(p[0], p.getOrNull(1)?.toIntOrNull() ?: KAPI) }
    fun katil(ip: String, kapi: Int) {
        if (baglaniyor || ip.isBlank()) return
        val n = nesil
        baglaniyor = true
        thread(isDaemon = true) {
            val s = Socket()
            val oldu = runCatching { s.connect(InetSocketAddress(ip, kapi), 4000) }.isSuccess
            ana.post { if (n != nesil) runCatching { s.close() } else { baglaniyor = false; if (oldu) dinle(s, n) else Kontrol.soyle("Bağlanılamadı. Aynı Wi-Fi'da mısınız?") } }
        }
    }

    private fun dinle(s: Socket, n: Int) {
        val h = Hat(s)
        hat = h
        h.yolla("G ${benimAd.replace(Regex("[\t\n\r]"), " ").take(14)}")
        fun yokla() { ana.postDelayed({ if (n == nesil && hat === h) { h.yolla("P"); yokla() } }, 4000) }
        yokla()
        thread(isDaemon = true) {
            runCatching {
                s.soTimeout = 15000; s.tcpNoDelay = true
                val i = BufferedInputStream(s.getInputStream())
                while (true) { val x = satir(i) ?: break; if (x != "P") ana.post { if (n == nesil && hat === h) geldi(x) } }
            }
            runCatching { s.close() }
            ana.post { if (n == nesil && hat === h) { val v = rakip.ifEmpty { "Rakibin" }; kapat(); Kontrol.soyle("$v ayrıldı, yarış bitti") } }
        }
    }

    private fun geldi(x: String) {
        val v = x.drop(2)
        when (x.take(2)) {
            "G " -> { if (rakip.isEmpty()) { rakip = v.replace(Regex("[\t|]"), " ").trim().take(14).ifEmpty { "Rakip" }; if (kuran) yeniTur() } }
            "T " -> if (!kuran) { val p = v.split("\t"); val k = p.getOrNull(1) ?: return; if (k.length in 4..7) basla(p[0].toIntOrNull() ?: 1, k) }
            "R " -> if (hal == Hal.OYUN && v.length == oyun.gizli.length && v.all { it in '0'..'2' } && rakipSatir.size < HAK) {
                rakipSatir = rakipSatir + listOf(IntArray(v.length) { v[it] - '0' })
                if (kuran) hakem(v.all { it == '2' }, false)
            }
            "S " -> if (!kuran) { val p = v.split("\t").mapNotNull { it.toIntOrNull() }; if (p.size == 3) son(when (p[0]) { 1 -> 2; 2 -> 1; else -> 0 }, p[2] to p[1]) }
        }
    }

    fun yeniTur() {
        if (!kuran || hat == null) return
        val k = Kontrol.kelimeler.liste(uzunluk).filter { it !in kullanilan }.ifEmpty { kullanilan.clear(); Kontrol.kelimeler.liste(uzunluk) }.random()
        kullanilan.add(k)
        hat?.yolla("T ${tur + 1}\t$k"); basla(tur + 1, k)
    }

    private fun basla(n: Int, k: String) { tur = n; oyun = Tahmin(k); rakipSatir = emptyList(); kazanan = 0; Kontrol.yazilan = ""; basladi = SystemClock.elapsedRealtime(); hal = Hal.OYUN; Kontrol.titre(40) }

    fun tahmin(y: Tahmin) {
        if (hal != Hal.OYUN) return
        oyun = y
        hat?.yolla("R " + renkler(y.tahminler.last(), y.gizli).joinToString(""))
        if (kuran) hakem(y.bulundu, true)
    }

    private fun hakem(buldu: Boolean, ben: Boolean) {
        val k = if (buldu) (if (ben) 1 else 2) else if (oyun.tahminler.size >= HAK && rakipSatir.size >= HAK) 0 else return
        val p = puan.first + (if (k == 1) 1 else 0) to puan.second + (if (k == 2) 1 else 0)
        hat?.yolla("S $k\t${p.first}\t${p.second}"); son(k, p)
    }

    private fun son(k: Int, p: Pair<Int, Int>) { kazanan = k; puan = p; sure = SystemClock.elapsedRealtime() - basladi; hal = Hal.TUR_BITTI; Kontrol.yazilan = ""; Kontrol.titre(60) }

    fun kapat() {
        nesil++
        hat?.kapat(); hat = null
        runCatching { sunucu?.close() }; sunucu = null
        kayit?.let { l -> runCatching { nsd?.unregisterService(l) } }; kayit = null
        arama?.let { l -> runCatching { nsd?.stopServiceDiscovery(l) } }; arama = null
        runCatching { kilit?.release() }; kilit = null
        bulunan.clear(); adres = ""; baglaniyor = false; kuran = false; rakip = ""; tur = 0; puan = 0 to 0; rakipSatir = emptyList(); hal = Hal.BOS
    }
}
