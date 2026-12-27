package com.barslan.iptv

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/** Eşitlenen tek kayıt: en son değiştirilen kazanır; silinen de "silindi" olarak dolaşır. */
data class Kayit(val k: String, val v: String, val t: Long, val s: Boolean = false)

object Birlestir {
    /** Gelen kayıt bizdekinden yeni mi? Zaman eşitse iki cihaz da aynı sonuca varsın diye içeriğe bakılır. */
    fun yeni(biz: Kayit?, gelen: Kayit) = biz == null || gelen.t > biz.t || (gelen.t == biz.t && gelen != biz && (gelen.v + gelen.s) > (biz.v + biz.s))
}

/** Eşleştirme kodundan anahtar üretir; telefon ile TV arasındaki her şey AES-GCM ile kilitli gider. */
class Kilit(val kod: String) {
    private val ham = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(sade(kod).toCharArray(), "bariptv-1".toByteArray(), 60_000, 256)).encoded
    private val anahtar = SecretKeySpec(ham, "AES")
    /** Ağda aynı koddaki cihazı tanımak için; anahtarı ele vermez. */
    val iz: String = MessageDigest.getInstance("SHA-256").digest(ham + "iz".toByteArray()).take(6).joinToString("") { "%02x".format(it) }
    fun kapa(b: ByteArray): ByteArray { val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }; return iv + Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, anahtar, GCMParameterSpec(128, iv)); doFinal(b) } }
    fun ac(b: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, anahtar, GCMParameterSpec(128, b, 0, 12)); doFinal(b, 12, b.size - 12) }
    companion object {
        private const val HARF = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun yeniKod() = SecureRandom().let { r -> (1..12).map { HARF[r.nextInt(HARF.length)] }.chunked(4).joinToString("-") { it.joinToString("") } }
        fun sade(k: String) = k.uppercase(java.util.Locale.ROOT).filter { it in HARF }
        fun gecerli(k: String) = sade(k).length == 12
    }
}

/** Şifreli istek/yanıt. Yanlış kodla gelen bağlantı sessizce kapanır. */
class Takas(private val kilit: Kilit, private val yanit: (String, InetAddress) -> String) {
    private var s: ServerSocket? = null
    val port get() = s?.localPort ?: 0
    fun ac(istenen: Int): Int {
        val x = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(istenen)) } }.getOrElse { ServerSocket(0) }; s = x
        thread(isDaemon = true) {
            while (!x.isClosed) runCatching {
                val c = x.accept()
                thread(isDaemon = true) { runCatching { c.use { c.soTimeout = 8000; val g = String(kilit.ac(oku(c))); yaz(c, kilit.kapa(yanit(g, c.inetAddress).toByteArray())) } } }
            }
        }
        return x.localPort
    }
    fun kapat() { runCatching { s?.close() }; s = null }
    companion object {
        fun sor(k: Kilit, adres: InetAddress, port: Int, istek: String): String = Socket().use { c ->
            c.connect(InetSocketAddress(adres, port), 3000); c.soTimeout = 10_000; yaz(c, k.kapa(istek.toByteArray())); String(k.ac(oku(c)))
        }
        private fun oku(c: Socket): ByteArray { val d = DataInputStream(c.getInputStream()); val n = d.readInt(); require(n in 28..20_000_000); return ByteArray(n).also { d.readFully(it) } }
        private fun yaz(c: Socket, b: ByteArray) { val d = DataOutputStream(c.getOutputStream().buffered()); d.writeInt(b.size); d.write(b); d.flush() }
    }
}
