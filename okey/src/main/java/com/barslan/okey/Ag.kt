package com.barslan.okey

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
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
 * Aynı Wi-Fi'da oyun. Masayı kuran telefon hakemdir: konuk yalnızca hamle yollar, her oyuncuya sadece kendi görmesi gereken gider.
 * Satır satır yazı: G cihaz⇥ad (giriş), K hamle, L adlar (lobi), O koltuk|durum, H açıklama, B kapandı, P yoklama.
 */
object Ag {
    private const val TUR = "_barokey._tcp."
    private const val KAPI = 47120
    private val ana = Handler(Looper.getMainLooper())

    class Masa(val ad: String, val ip: String, val kapi: Int)
    private class Uc(val s: Socket) {
        var cihaz = ""
        var ad = ""
        var koltuk = -1
        private val yaz = Executors.newSingleThreadExecutor()
        fun yolla(x: String) { runCatching { yaz.execute { runCatching { s.getOutputStream().write((x + "\n").toByteArray()) }.onFailure { runCatching { s.close() } } } } }
        fun kapat() { runCatching { yaz.execute { runCatching { s.close() } }; yaz.shutdown() } }
    }

    val bulunan = mutableStateListOf<Masa>()
    /** Lobide bekleyenler (ev sahibi dahil) */
    val lobi = mutableStateListOf<String>()
    var adres by mutableStateOf("")
    var bagli by mutableStateOf(false)
    var baglaniyor by mutableStateOf(false)

    private var sunucu: ServerSocket? = null
    private val uclar = ArrayList<Uc>()
    private val koltuklar = HashMap<String, Int>()
    private var konuk: Uc? = null
    private var kayit: NsdManager.RegistrationListener? = null
    private var arama: NsdManager.DiscoveryListener? = null
    private var kilit: WifiManager.MulticastLock? = null
    private var nsd: NsdManager? = null
    private var nesil = 0
    private var ayarlar: (() -> Oyun)? = null

    /** Adını yazmamış olan karşıda "Ben" görünmesin */
    private val ad get() = Kontrol.ad.trim().let { if (it.isEmpty() || it == "Ben") (if (Kontrol.mod == Mod.EV) "Masa sahibi" else "Konuk") else it }

    private fun satir(i: InputStream): String? {
        val b = java.io.ByteArrayOutputStream()
        while (true) {
            val c = i.read()
            if (c < 0) return null
            if (c == 10) return b.toString("UTF-8")
            if (b.size() > 16384) return null
            b.write(c)
        }
    }

    private fun ip(): String = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it.isSiteLocalAddress && it.address.size == 4 }?.hostAddress
    }.getOrNull() ?: ""

    // ---- masayı kuran ----
    fun kur(c: Context) {
        kapat(); Kontrol.mod = Mod.EV; Kontrol.ben = 0
        val n = nesil
        lobi.add(ad)
        thread(isDaemon = true) {
            val s = runCatching { ServerSocket(KAPI) }.getOrElse { runCatching { ServerSocket(0) }.getOrNull() }
            ana.post {
                if (s == null) { Kontrol.soyle("Masa kurulamadı"); return@post }
                if (n != nesil) { s.close(); return@post }
                sunucu = s
                val a = ip()
                adres = if (a.isEmpty()) "" else if (s.localPort == KAPI) a else "$a:${s.localPort}"
                if (a.isEmpty()) Kontrol.soyle("Önce Wi-Fi'a bağlan")
                duyur(c, s.localPort)
                thread(isDaemon = true) { while (!s.isClosed) { val k = runCatching { s.accept() }.getOrNull() ?: break; ana.post { if (n == nesil && uclar.size < 8) dinle(k, n) else runCatching { k.close() } } } }
            }
        }
        yokla(n)
    }

    private fun yokla(n: Int) { ana.postDelayed({ if (n == nesil) { uclar.forEach { it.yolla("P") }; konuk?.yolla("P"); yokla(n) } }, 4000) }

    private fun duyur(c: Context, kapi: Int) {
        val m = c.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        nsd = m
        val b = NsdServiceInfo().apply { serviceName = "Okey $ad".take(40); serviceType = TUR; port = kapi }
        val l = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(i: NsdServiceInfo?, e: Int) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo?, e: Int) {}
            override fun onServiceRegistered(i: NsdServiceInfo?) {}
            override fun onServiceUnregistered(i: NsdServiceInfo?) {}
        }
        kayit = l
        runCatching { m.registerService(b, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { kayit = null }
    }

    private fun dinle(s: Socket, n: Int) {
        val u = Uc(s)
        uclar.add(u)
        thread(isDaemon = true) {
            runCatching {
                s.soTimeout = 15000; s.tcpNoDelay = true
                val i = BufferedInputStream(s.getInputStream())
                while (true) { val x = satir(i) ?: break; if (x != "P") ana.post { if (n == nesil) evAldi(u, x) } }
            }
            ana.post { if (n == nesil && uclar.remove(u)) ayrildi(u) }
            runCatching { s.close() }
        }
    }

    private fun evAldi(u: Uc, x: String) {
        val o = Kontrol.oyun
        if (x.startsWith("G ") && u.cihaz.isEmpty()) {
            val a = x.drop(2).split("\t")
            val c = a[0].take(40)
            if (c.isEmpty()) return
            u.ad = a.getOrElse(1) { "" }.replace(Regex("[\t|\n\r]"), " ").trim().take(14).ifEmpty { "Konuk" }
            uclar.filter { it !== u && it.cihaz == c }.forEach { e -> uclar.remove(e); e.kapat() }
            u.cihaz = c
            if (o != null) { // oyun sürerken geri dönen
                val k = koltuklar[c]
                if (k == null) { u.yolla("H Oyun başlamış, bu masada yerin yok"); u.yolla("B"); uclar.remove(u); u.kapat(); return }
                u.koltuk = k
                val y = Oyun.oku(o.yaz())!!
                y.bot[k] = false; y.haber = "${y.adlar[k]} geri döndü"; y.no++
                Kontrol.yerlestir(y)
            } else {
                if (uclar.count { it.cihaz.isNotEmpty() } > 3) { u.yolla("H Masa dolu"); u.yolla("B"); uclar.remove(u); u.kapat(); return }
                lobiYay()
            }
        } else if (x.startsWith("K ") && u.koltuk > 0) Kontrol.uygula(u.koltuk, x.drop(2))?.let { u.yolla("H $it") }
    }

    private fun lobiYay() {
        lobi.clear(); lobi.add(ad); lobi.addAll(uclar.filter { it.cihaz.isNotEmpty() }.map { it.ad })
        uclar.forEach { it.yolla("L " + lobi.joinToString("\t")) }
    }

    private fun ayrildi(u: Uc) {
        val o = Kontrol.oyun
        if (o == null) { lobiYay(); return }
        if (u.koltuk < 0) return
        val y = Oyun.oku(o.yaz()) ?: return
        y.bot[u.koltuk] = true; y.haber = "${y.adlar[u.koltuk]} ayrıldı, yerine bilgisayar oynuyor"; y.no++
        Kontrol.yerlestir(y)
    }

    /** Lobidekilerle başla: iki kişide konuk karşıya (eşlide eş olur), kalan yerler bilgisayar. */
    fun baslat(yuzbir: Boolean, esli: Boolean, el: Int, katla: Boolean, zorluk: Int) {
        val g = uclar.filter { it.cihaz.isNotEmpty() }.take(3)
        val adlar = arrayOf(ad, "Ayla", "Defne", "Kerem")
        val bot = booleanArrayOf(false, true, true, true)
        koltuklar.clear()
        g.forEachIndexed { i, u -> val k = intArrayOf(2, 1, 3)[i]; u.koltuk = k; koltuklar[u.cihaz] = k; adlar[k] = u.ad; bot[k] = false }
        Kontrol.oyun = null
        Kontrol.baslat(Oyun(yuzbir, esli, el, katla, zorluk, adlar, bot))
    }

    fun yayinla(o: Oyun) { for (u in uclar) if (u.koltuk > 0) u.yolla("O ${u.koltuk}|${o.yaz(u.koltuk)}") }

    // ---- konuk ----
    fun ara(c: Context) {
        kapat()
        val n = nesil
        kilit = (c.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createMulticastLock("okey")?.apply { setReferenceCounted(false); runCatching { acquire() } }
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
                        ana.post { mesgul = false; if (n == nesil && a != null) { bulunan.removeAll { it.ip == a }; bulunan.add(Masa(i.serviceName.removePrefix("Okey "), a, i.port)) }; coz() }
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
            override fun onServiceLost(i: NsdServiceInfo) { ana.post { if (n == nesil) bulunan.removeAll { it.ad == i.serviceName.removePrefix("Okey ") } } }
        }
        arama = l
        runCatching { m.discoverServices(TUR, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { arama = null }
    }

    fun katil(adr: String) {
        val p = adr.trim().split(":")
        katil(p[0], p.getOrNull(1)?.toIntOrNull() ?: KAPI)
    }

    fun katil(ip: String, kapi: Int) {
        if (baglaniyor || ip.isBlank()) return
        val n = nesil
        baglaniyor = true
        thread(isDaemon = true) {
            // Bağlantı koparsa birkaç kez kendisi yeniden dener; koltuk aynı kalır
            var deneme = 0
            while (n == nesil && deneme < 6) {
                val s = Socket()
                val oldu = runCatching { s.connect(InetSocketAddress(ip, kapi), 4000) }.isSuccess
                if (oldu) {
                    val u = Uc(s)
                    var kapandi = false
                    var girdi = false
                    ana.post { if (n == nesil) { konuk = u; Kontrol.mod = Mod.KONUK; bagli = true; baglaniyor = false; u.yolla("G ${Kontrol.ayar.getString("cihaz", "")}\t$ad"); if (deneme == 0) yokla(n) } else u.kapat() }
                    runCatching {
                        s.soTimeout = 15000; s.tcpNoDelay = true
                        val i = BufferedInputStream(s.getInputStream())
                        while (true) { val x = satir(i) ?: break; girdi = true; if (x == "B") { kapandi = true; break }; if (x != "P") ana.post { if (n == nesil) konukAldi(x) } }
                    }
                    runCatching { s.close() }
                    if (kapandi) { ana.post { if (n == nesil) { Kontrol.cik(); Kontrol.ekran = Ekran.LOBI; Kontrol.soyle(sonAciklama.ifEmpty { "Masa kapandı" }) } }; return@thread }
                    if (girdi) deneme = 1 else deneme++
                } else if (deneme == 0) { ana.post { if (n == nesil) { baglaniyor = false; Kontrol.soyle("Masaya bağlanılamadı. Aynı Wi-Fi'da mısınız?") } }; return@thread } else deneme++
                if (n == nesil) ana.post { if (n == nesil) Kontrol.mesaj = "Bağlantı koptu, yeniden deneniyor" }
                Thread.sleep(1500)
            }
            ana.post { if (n == nesil) { Kontrol.cik(); Kontrol.soyle("Masa ile bağlantı koptu") } }
        }
    }

    private var sonAciklama = ""
    private fun konukAldi(x: String) {
        when {
            x.startsWith("L ") -> { lobi.clear(); lobi.addAll(x.drop(2).split("\t").take(4)) }
            x.startsWith("H ") -> { sonAciklama = x.drop(2); Kontrol.soyle(sonAciklama) }
            x.startsWith("O ") -> {
                val b = x.indexOf('|')
                val k = x.substring(2, maxOf(2, b)).toIntOrNull() ?: return
                val o = Oyun.oku(x.substring(b + 1)) ?: return
                if (k !in 0..3) return
                Kontrol.ben = k; Kontrol.yerlestir(o); Kontrol.ekran = Ekran.MASA
            }
        }
    }

    fun gonder(k: String) { konuk?.yolla("K $k") }

    fun kapat() {
        nesil++
        uclar.forEach { it.yolla("B"); it.kapat() }; uclar.clear(); koltuklar.clear()
        konuk?.kapat(); konuk = null
        runCatching { sunucu?.close() }; sunucu = null
        kayit?.let { l -> runCatching { nsd?.unregisterService(l) } }; kayit = null
        arama?.let { l -> runCatching { nsd?.stopServiceDiscovery(l) } }; arama = null
        runCatching { kilit?.release() }; kilit = null
        lobi.clear(); bulunan.clear(); adres = ""; bagli = false; baglaniyor = false; sonAciklama = ""
    }
}
