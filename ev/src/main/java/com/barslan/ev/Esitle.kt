package com.barslan.ev

import java.io.DataInputStream
import java.io.DataOutputStream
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

/** Aile kodundan anahtar üretir ve veriyi AES-GCM ile kilitler. Kodu bilmeyen ne okuyabilir ne değiştirebilir. */
class Kilit(kod: String) {
    private val ham = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(sade(kod).toCharArray(), "ev-masraflari-1".toByteArray(), 120_000, 256)).encoded
    private val anahtar = SecretKeySpec(ham, "AES")
    /** Ağda aynı ailenin telefonunu tanımak için; anahtarı ele vermez. */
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

/** İki telefon arasında tek alışveriş: gelen defter birleştirilir, birleşmiş hâli geri gider. */
class Alisveris(private val kilit: Kilit, private val birlestir: (ByteArray) -> ByteArray) {
    private var s: ServerSocket? = null
    fun ac(): Int { val x = ServerSocket(0); s = x
        thread(isDaemon = true) { while (!x.isClosed) runCatching { x.accept().use { c -> c.soTimeout = 8000; val gelen = kilit.ac(oku(DataInputStream(c.getInputStream()))); yaz(DataOutputStream(c.getOutputStream()), kilit.kapa(birlestir(gelen))) } } }
        return x.localPort }
    fun kapat() { runCatching { s?.close() }; s = null }
    fun git(adres: java.net.InetAddress, port: Int, benim: ByteArray) = Socket().use { c -> c.connect(InetSocketAddress(adres, port), 5000); c.soTimeout = 8000; yaz(DataOutputStream(c.getOutputStream()), kilit.kapa(benim)); birlestir(kilit.ac(oku(DataInputStream(c.getInputStream())))) }
    private fun oku(d: DataInputStream): ByteArray { val n = d.readInt(); require(n in 28..20_000_000); return ByteArray(n).also { d.readFully(it) } }
    private fun yaz(d: DataOutputStream, b: ByteArray) { d.writeInt(b.size); d.write(b); d.flush() }
}
