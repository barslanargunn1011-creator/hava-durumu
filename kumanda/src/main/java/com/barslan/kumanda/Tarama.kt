package com.barslan.kumanda

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Ağda bulunan bir cihaz. androidTv: Android TV Remote'un eşleştirme portu (6466) açık;
 * yalnızca bu cihazlar kumandayla kontrol edilebilir. Diğerleri listelenir ama kontrol edilemez.
 */
data class AgCihaz(val ip: String, val ad: String, val portlar: List<Int>, val androidTv: Boolean)

private const val ANDROID_TV_PORT = 6466
private val TARA_PORTLARI = listOf(6466, 6467, 8001, 8002, 1925, 55000)
private val TV_IPUCU = Regex(
    "\\b(mediarenderer|dial|roku|samsung|lg|sony|vestel|philips|bravia|webos|android tv|google tv)\\b",
    RegexOption.IGNORE_CASE
)

/**
 * Aynı Wi-Fi'daki cihazları bulur: SSDP (UPnP) çok noktaya yayın yanıtları ve yerel /24 alt ağında
 * port taraması. Sonuç IP'ye göre sıralanır; telefonun kendi IP'si dışarıda bırakılır.
 */
suspend fun taraAg(context: Context): List<AgCihaz> = withContext(Dispatchers.IO) {
    val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val lock = wm.createMulticastLock("kumanda-tara")
    lock.setReferenceCounted(false)
    runCatching { lock.acquire() }
    try {
        val kendi = yerelIp(wm)
        val ssdp = ssdpBul()
        val portlu = ConcurrentHashMap<String, List<Int>>()
        if (kendi != null) {
            val taban = kendi.substringBeforeLast('.')
            val yonetici = Executors.newFixedThreadPool(48)
            for (son in 1..254) {
                val ip = "$taban.$son"
                if (ip == kendi) continue
                yonetici.execute {
                    val acik = TARA_PORTLARI.filter { port -> portAcik(ip, port) }
                    if (acik.isNotEmpty()) portlu[ip] = acik
                }
            }
            yonetici.shutdown()
            yonetici.awaitTermination(40, TimeUnit.SECONDS)
        }
        val tvIpleri = ssdp.filterValues { TV_IPUCU.containsMatchIn(it) }.keys
        (ssdp.keys + portlu.keys).toSet()
            .filter { ip -> ip != kendi && (portlu.containsKey(ip) || ip in tvIpleri) }
            .map { ip ->
                val portlar = portlu[ip].orEmpty()
                AgCihaz(ip, adBul(ip, ssdp[ip].orEmpty()), portlar, portlar.contains(ANDROID_TV_PORT))
            }
            .sortedBy { it.ip.substringAfterLast('.').toIntOrNull() ?: 0 }
    } finally {
        runCatching { lock.release() }
    }
}

/** Telefonun Wi-Fi IP'si, örn. 192.168.1.20. Wi-Fi'da değilse null. */
private fun yerelIp(wm: WifiManager): String? {
    val ip = wm.dhcpInfo?.ipAddress ?: return null
    if (ip == 0) return null
    return "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
}

/** SSDP (UPnP) araması: TV'lerin çoğu yanıt verir. IP → yanıtın tamamı (SERVER ve ST başlıkları dahil). */
private fun ssdpBul(): Map<String, String> {
    val sonuc = ConcurrentHashMap<String, String>()
    runCatching {
        DatagramSocket().use { s ->
            s.soTimeout = 300
            val mesaj = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n").toByteArray()
            val adres = InetAddress.getByName("239.255.255.250")
            repeat(2) { s.send(DatagramPacket(mesaj, mesaj.size, adres, 1900)) }
            val buf = ByteArray(2048)
            val bitis = System.currentTimeMillis() + 2500
            while (System.currentTimeMillis() < bitis) {
                val p = DatagramPacket(buf, buf.size)
                try {
                    s.receive(p)
                } catch (e: SocketTimeoutException) {
                    continue
                }
                val ip = p.address.hostAddress ?: continue
                val metin = String(p.data, 0, p.length, Charsets.UTF_8)
                sonuc[ip] = (sonuc[ip].orEmpty() + "\n" + metin).take(1500)
            }
        }
    }
    return sonuc
}

/** Cihaz adı: önce ters DNS adı (örn. "Salon-TV"), yoksa SSDP SERVER başlığı, o da yoksa IP. */
private fun adBul(ip: String, yanit: String): String {
    val ters = runCatching { InetAddress.getByName(ip).hostName }.getOrNull()
    if (!ters.isNullOrBlank() && ters != ip) return ters.substringBefore('.')
    val server = Regex("(?im)^SERVER:\\s*(.+)$").find(yanit)?.groupValues?.get(1)?.trim()
    return if (!server.isNullOrBlank()) server.take(30) else "Cihaz ($ip)"
}

/** Port açık mı? 350 ms içinde bağlanılırsa açık. */
private fun portAcik(ip: String, port: Int): Boolean = runCatching {
    Socket().use { it.connect(InetSocketAddress(ip, port), 350) }
    true
}.getOrDefault(false)
