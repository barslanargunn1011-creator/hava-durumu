package com.barslan.tarayici

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Verilen DNS sunucusuna sorar. "1.1.1.1" düz DNS, "dns.adguard-dns.com" TLS üstünden (DoT), "https://…/dns-query" HTTPS üstünden (DoH). */
class Cozucu(adres: String) {
    private val a = adres.trim()
    private class Kayit(val l: List<InetAddress>, val son: Long)
    private val bellek = ConcurrentHashMap<String, Kayit>(); private val no = AtomicInteger((System.nanoTime() and 0xFFFF).toInt())

    fun coz(host: String): List<InetAddress> {
        val h = host.trim('[', ']').trimEnd('.').lowercase()
        if (ip(h) || !h.contains('.') || h.endsWith(".local")) return InetAddress.getAllByName(h).toList()
        bellek[h]?.let { if (it.son > System.currentTimeMillis()) return it.l }
        var (l, ttl) = sor(h, 1)
        if (l.isEmpty()) sor(h, 28).let { l = it.first; ttl = it.second }
        // Engelleyen DNS'ler 0.0.0.0 döndürür
        l = l.filterNot { it.isAnyLocalAddress }
        if (l.isEmpty()) throw java.net.UnknownHostException(h)
        if (bellek.size > 2000) bellek.clear()
        bellek[h] = Kayit(l, System.currentTimeMillis() + ttl.coerceIn(60, 3600) * 1000L); return l
    }

    private fun sor(h: String, tur: Int): Pair<List<InetAddress>, Int> {
        val id = no.incrementAndGet() and 0xFFFF; val q = soru(h, tur, if (a.startsWith("https://")) 0 else id)
        val y = when { a.startsWith("https://") -> doh(q); ip(a.substringBefore(':').let { if (a.count { c -> c == ':' } > 1) a else it }) -> udp(q); else -> dot(q) }
        require(y.size >= 12 && y[0] == q[0] && y[1] == q[1]) { "yanlış yanıt" }
        return oku(y, tur)
    }
    private fun udp(q: ByteArray): ByteArray {
        val v6 = a.count { it == ':' } > 1; val ad = InetAddress.getByName(if (v6) a else a.substringBefore(':')); val port = if (v6) 53 else a.substringAfter(':', "53").toInt()
        repeat(2) { i -> try { DatagramSocket().use { s -> s.soTimeout = 2500 + i * 1500; s.connect(ad, port); s.send(DatagramPacket(q, q.size)); val b = ByteArray(4096); val p = DatagramPacket(b, b.size); s.receive(p)
            if (b[2].toInt() and 2 == 0) return b.copyOf(p.length) else return tcp(Socket().apply { connect(InetSocketAddress(ad, port), 4000) }, q) } } catch (e: java.net.SocketTimeoutException) { if (i == 1) throw e } }
        error("zaman aşımı")
    }
    private fun dot(q: ByteArray): ByteArray {
        val h = a.removePrefix("tls://").substringBefore(':'); val port = a.removePrefix("tls://").substringAfter(':', "853").toInt()
        val duz = Socket().apply { connect(InetSocketAddress(h, port), 5000) }
        val s = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(duz, h, port, true) as SSLSocket
        // Sertifika bu ada ait mi diye de bakılır
        s.sslParameters = s.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }; s.soTimeout = 5000; s.startHandshake()
        return tcp(s, q)
    }
    private fun tcp(s: Socket, q: ByteArray): ByteArray = s.use { it.soTimeout = 5000; it.getOutputStream().apply { write(byteArrayOf((q.size shr 8).toByte(), q.size.toByte()) + q); flush() }
        DataInputStream(it.getInputStream()).run { ByteArray(readUnsignedShort()).also { b -> readFully(b) } } }
    private fun doh(q: ByteArray): ByteArray {
        val c = URL(a).openConnection() as HttpURLConnection
        c.connectTimeout = 5000; c.readTimeout = 6000; c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/dns-message"); c.setRequestProperty("Accept", "application/dns-message")
        c.outputStream.use { it.write(q) }; if (c.responseCode != 200) error("HTTP ${c.responseCode}"); return c.inputStream.use { it.readBytes() }
    }

    companion object {
        fun ip(h: String) = Regex("(\\d{1,3}\\.){3}\\d{1,3}").matches(h) || (h.contains(':') && Regex("[0-9a-f:.]+", RegexOption.IGNORE_CASE).matches(h))
        fun gecerli(a: String) = Regex("https://[^\\s/]+\\.[^\\s/]+(/\\S*)?").matches(a) || ip(a) || Regex("(\\d{1,3}\\.){3}\\d{1,3}:\\d{1,5}").matches(a) || Regex("(tls://)?[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(:\\d{1,5})?").matches(a)
        fun soru(h: String, tur: Int, id: Int): ByteArray = ByteArrayOutputStream().apply {
            write(byteArrayOf((id shr 8).toByte(), id.toByte(), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
            java.net.IDN.toASCII(h).split('.').forEach { p -> require(p.length in 1..63); write(p.length); write(p.toByteArray(Charsets.US_ASCII)) }
            write(byteArrayOf(0, 0, tur.toByte(), 0, 1))
        }.toByteArray()
        fun oku(b: ByteArray, tur: Int): Pair<List<InetAddress>, Int> {
            fun u(i: Int): Int = b[i].toInt() and 255
            fun u2(i: Int): Int = (u(i) shl 8) or u(i + 1)
            fun atla(i0: Int): Int { var i = i0; while (true) { val n = u(i); if (n == 0) return i + 1; if (n and 0xC0 == 0xC0) return i + 2; i += n + 1 } }
            var i = 12; repeat(u2(4)) { i = atla(i) + 4 }
            val l = ArrayList<InetAddress>(); var ttl = 3600
            repeat(u2(6)) { i = atla(i); val t = u2(i); val sure = (u2(i + 4) shl 16) or u2(i + 6); val n = u2(i + 8); i += 10; if (t == tur && (n == 4 || n == 16)) { l += InetAddress.getByAddress(b.copyOfRange(i, i + n)); ttl = minOf(ttl, sure) }; i += n }
            return l to ttl
        }
    }
}

/** Yalnızca telefonun içinden erişilen küçük aktarıcı: adları seçilen DNS ile çözer, trafiği olduğu gibi siteye geçirir. HTTPS şifresine dokunmaz. */
class DnsVekil(adres: String) {
    private val coz = Cozucu(adres); private val s = ServerSocket(0, 128, InetAddress.getByName("127.0.0.1")); private val havuz = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
    val port get() = s.localPort
    init { havuz.execute { while (!s.isClosed) runCatching { val c = s.accept(); havuz.execute { runCatching { bak(c) }; runCatching { c.close() } } } } }
    fun kapat() { runCatching { s.close() }; havuz.shutdownNow() }

    private fun baslik(i: InputStream): String? {
        val o = ByteArrayOutputStream(); var son = 0
        while (o.size() < 65536) { val b = i.read(); if (b < 0) return null; o.write(b); son = if (b == '\r'.code || b == '\n'.code) son + 1 else 0; if (son == 4) return o.toString("ISO-8859-1") }
        return null
    }
    private fun baglan(h: String, port: Int): Socket {
        var hata: Exception = java.net.UnknownHostException(h)
        coz.coz(h).take(4).forEach { ip -> val x = Socket(); try { x.tcpNoDelay = true; x.connect(InetSocketAddress(ip, port), 8000); return x } catch (e: Exception) { runCatching { x.close() }; hata = e } }
        throw hata
    }
    private fun bak(c: Socket) {
        c.tcpNoDelay = true; val gir = c.getInputStream().buffered(); val cik = c.getOutputStream(); val b = baslik(gir) ?: return
        val ilk = b.substringBefore("\r\n").split(' '); if (ilk.size < 3) return
        val tunel = ilk[0] == "CONNECT"; val hedef = if (tunel) ilk[1] else ilk[1].removePrefix("http://").substringBefore('/').substringBefore('?').substringAfterLast('@')
        val port = hedef.substringAfterLast(':', "").toIntOrNull(); val h = if (port != null) hedef.substringBeforeLast(':') else hedef
        val y = try { baglan(h, port ?: if (tunel) 443 else 80) } catch (e: Exception) { cik.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()); return }
        y.use {
            if (tunel) cik.write("HTTP/1.1 200 OK\r\n\r\n".toByteArray())
            else {
                val yol = ilk[1].removePrefix("http://").let { r -> r.indexOfFirst { k -> k == '/' || k == '?' }.let { i -> if (i < 0) "/" else if (r[i] == '?') "/" + r.substring(i) else r.substring(i) } }
                val satir = b.trimEnd().split("\r\n").drop(1).filterNot { l -> l.startsWith("Proxy-", true) || l.startsWith("Connection:", true) }
                y.getOutputStream().write((listOf("${ilk[0]} $yol ${ilk[2]}") + satir + "Connection: close").joinToString("\r\n", postfix = "\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
            }
            val git = havuz.submit { akit(gir, y.getOutputStream()); runCatching { y.shutdownOutput() } }
            akit(y.getInputStream(), cik); runCatching { c.shutdownOutput() }
            runCatching { git.get(30, java.util.concurrent.TimeUnit.SECONDS) }
        }
    }
    private fun akit(i: InputStream, o: OutputStream) { val b = ByteArray(16384); runCatching { while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); o.flush() } } }
}
