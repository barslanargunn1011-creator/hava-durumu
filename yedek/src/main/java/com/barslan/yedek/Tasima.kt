package com.barslan.yedek

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/**
 * Yeni telefona taşıma: iki telefon aynı Wi-Fi'da doğrudan konuşur, arada sunucu yoktur.
 * Eski telefonun gösterdiği karede adres ve bir kerelik 80 bitlik kod var; her şey o koddan türeyen anahtarla şifrelenir (AES-256-GCM).
 * Bu dosya Android'e bağlı değildir.
 */
object Tasima {
    const val KAPI = 47200
    private const val ABC = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun yeniKod() = SecureRandom().let { r -> String(CharArray(16) { ABC[r.nextInt(32)] }) }
    fun sade(s: String) = s.uppercase(java.util.Locale.ROOT).filter { it in ABC }

    class Hedef(val adresler: List<String>, val kapi: Int, val kod: String)
    fun yazi(h: Hedef) = "yedektasi://${h.adresler.joinToString(",")}:${h.kapi}/${h.kod}"
    /** Kareden ya da elle: "192.168.1.5 ABCD EFGH ..." */
    fun oku(t0: String): Hedef? {
        val t = t0.trim(); val ip = Regex("\\d{1,3}(\\.\\d{1,3}){3}").findAll(t).map { it.value }.toList(); if (ip.isEmpty()) return null
        val son = t.substring(t.lastIndexOf(ip.last()) + ip.last().length)
        val m = Regex("^:(\\d{1,5})").find(son); val kod = sade(if (m != null) son.substring(m.value.length) else son)
        return if (kod.length == 16) Hedef(ip, m?.groupValues?.get(1)?.toInt()?.takeIf { it in 1..65535 } ?: KAPI, kod) else null
    }
    fun adresler(): List<String> = runCatching { NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.name.startsWith("tun") && !it.name.startsWith("rmnet") }
        .flatMap { it.inetAddresses.toList() }.filter { it is Inet4Address && it.isSiteLocalAddress }.mapNotNull { it.hostAddress } }.getOrDefault(emptyList())

    /** Şifreli bağlantı: her parça sıra numarasıyla kilitli, araya girilemez, eksik kalırsa anlaşılır. */
    class Kanal(private val s: Socket, kod: String, sunucu: Boolean) : AutoCloseable {
        private val i = DataInputStream(s.getInputStream().buffered(1 shl 16)); private val o = DataOutputStream(s.getOutputStream().buffered(1 shl 16))
        private val yazAnahtar: SecretKeySpec; private val okuAnahtar: SecretKeySpec; private var yazNo = 0L; private var okuNo = 0L
        init {
            val ben = ByteArray(16).also { SecureRandom().nextBytes(it) }; val o1 = ByteArray(16)
            if (sunucu) { i.readFully(o1); o.write(ben); o.flush() } else { o.write(ben); o.flush(); i.readFully(o1) }
            val tuz = if (sunucu) o1 + ben else ben + o1
            fun an(ad: String) = SecretKeySpec(Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(sade(kod).toByteArray(), "RAW")); update(tuz); doFinal(ad.toByteArray()) }, "AES")
            val a = an("sunucu"); val b = an("istemci"); yazAnahtar = if (sunucu) a else b; okuAnahtar = if (sunucu) b else a
        }
        private fun c(m: Int, k: SecretKeySpec, no: Long) = Cipher.getInstance("AES/GCM/NoPadding").apply { init(m, k, GCMParameterSpec(128, ByteBuffer.allocate(12).putInt(0).putLong(no).array())) }
        fun yaz(b: ByteArray, n: Int = b.size) { val x = c(Cipher.ENCRYPT_MODE, yazAnahtar, yazNo++).doFinal(b, 0, n); o.writeInt(x.size); o.write(x); if (n < PARCA) o.flush() }
        fun oku(): ByteArray {
            val n = i.readInt(); if (n < 16 || n > PARCA + 16) throw IOException("Kod yanlış ya da bağlantı bozuk")
            val b = ByteArray(n); i.readFully(b)
            return try { c(Cipher.DECRYPT_MODE, okuAnahtar, okuNo++).doFinal(b) } catch (e: java.security.GeneralSecurityException) { throw IOException("Kod yanlış ya da bağlantı bozuk") }
        }
        fun yazi(s: String) = yaz(s.toByteArray()); fun yazi() = String(oku())
        /** Akışın sonu boş parçadır. */
        fun akisYaz(x: InputStream, ilerle: (Int) -> Unit = {}) { val b = ByteArray(PARCA); while (true) { val n = x.read(b); if (n < 0) break; if (n > 0) { yaz(b, n); ilerle(n) } }; yaz(b, 0) }
        fun akisOku(x: OutputStream, ilerle: (Int) -> Unit = {}) { while (true) { val b = oku(); if (b.isEmpty()) return; x.write(b); ilerle(b.size) } }
        override fun close() { runCatching { s.close() } }
    }
    private const val PARCA = 1 shl 16

    /** Eski telefon. [liste]: "paket\tad" satırları; [ac]: uygulamanın verisi, alınamıyorsa null. */
    class Sunucu(val kod: String, private val kimlik: String, private val liste: () -> List<String>, private val ac: (String) -> InputStream?, private val durum: (String, String) -> Unit) : AutoCloseable {
        private val s = ServerSocket().apply { reuseAddress = true; runCatching { bind(InetSocketAddress(KAPI)) }.onFailure { bind(InetSocketAddress(0)) } }
        val kapi get() = s.localPort
        @Volatile private var acik: Kanal? = null
        init { thread(isDaemon = true) { while (!s.isClosed) { val x = runCatching { s.accept() }.getOrNull() ?: continue; runCatching { x.soTimeout = 30_000; Kanal(x, kod, true).use { k -> acik = k; konus(k) { x.soTimeout = 300_000 } } }; acik = null } } }
        private fun konus(k: Kanal, tanindi: () -> Unit) {
            if (k.yazi() != "merhaba") return
            tanindi(); durum("baglandi", ""); val l = liste(); k.yazi(kimlik); k.yazi(l.joinToString("\n"))
            val izinli = l.map { it.substringBefore('\t') }.toSet()
            while (true) {
                val m = runCatching { k.yazi() }.getOrElse { durum("koptu", ""); return }
                if (m == "bitti") { k.yazi("tamam"); durum("bitti", ""); return }
                val p = m.removePrefix("al "); if (p !in izinli) return
                durum("gidiyor", p)
                val x = runCatching { ac(p) }.getOrNull()
                if (x == null) k.yazi("yok") else { k.yazi("var"); try { x.use { k.akisYaz(it) } } catch (e: IOException) { durum("koptu", ""); return } }
            }
        }
        override fun close() { runCatching { s.close() }; acik?.close() }
    }

    fun baglan(h: Hedef): Kanal {
        var e: Exception = IOException("Öteki telefona ulaşılamadı. İkisi de aynı Wi-Fi'da mı?")
        for (a in h.adresler) {
            val s = Socket()
            try { s.connect(InetSocketAddress(a, h.kapi), 4000) } catch (x: IOException) { s.close(); continue }
            try { s.soTimeout = 300_000; return Kanal(s, h.kod, false).also { it.yazi("merhaba") } } catch (x: IOException) { s.close(); e = x }
        }
        throw e
    }

    /** WorkManager'ın iş defteri telefona özeldir; taşınırsa arka plan işleri yeni telefonda hiç kurulmaz. */
    fun temizle(x: InputStream, y: OutputStream) = ZipInputStream(x.buffered()).use { a -> ZipOutputStream(y.buffered()).use { b ->
        while (true) { val e = a.nextEntry ?: break; if ("androidx.work." in e.name) continue; b.putNextEntry(ZipEntry(e.name)); a.copyTo(b); b.closeEntry() } } }
}
