package com.barslan.yedek

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Yedek şifreleme. Dosya düzeni: "YDK1" (4 bayt) + tuz (16 bayt) + iv (12 bayt) + AES-256-GCM verisi.
 * Anahtar, parolanın PBKDF2-HMAC-SHA256 ile türetilmesiyle üretilir. Parola yoksa veri açılamaz.
 */
object Crypt {
    private val MAGIC = byteArrayOf(0x59, 0x44, 0x4B, 0x31) // "YDK1"
    private const val ITERATIONS = 210_000
    private const val GCM_TAG_BITS = 128
    private const val HEADER = 4 + 16 + 12

    private fun keyFor(pass: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(pass.toCharArray(), salt, ITERATIONS, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    /** Akış şifreli bir yedek mi? Akışın konumunu değiştirmez (mark/reset). */
    fun isEncrypted(inp: BufferedInputStream): Boolean {
        inp.mark(4)
        val head = ByteArray(4)
        val n = readFully(inp, head)
        inp.reset()
        return n == 4 && head.contentEquals(MAGIC)
    }

    /** Kaynağı parolayla şifreleyip çıkışa yazar. */
    fun encrypt(src: InputStream, out: OutputStream, pass: String) {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyFor(pass, salt), GCMParameterSpec(GCM_TAG_BITS, iv))
        out.write(MAGIC)
        out.write(salt)
        out.write(iv)
        CipherOutputStream(out, cipher).use { src.copyTo(it) }
    }

    /** Şifreli yedeği çözer. Parola yanlışsa ya da veri bozuksa IOException fırlatır. */
    fun decrypt(inp: BufferedInputStream, out: OutputStream, pass: String) {
        val header = ByteArray(HEADER)
        if (readFully(inp, header) != HEADER) throw IOException("Yedek başlığı eksik")
        val salt = header.copyOfRange(4, 20)
        val iv = header.copyOfRange(20, 32)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keyFor(pass, salt), GCMParameterSpec(GCM_TAG_BITS, iv))
        CipherInputStream(inp, cipher).use { it.copyTo(out) }
    }

    private fun readFully(inp: InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val r = inp.read(buf, off, buf.size - off)
            if (r < 0) break
            off += r
        }
        return off
    }
}

/**
 * Otomatik yedek parolası: Android Keystore'da tutulan bir anahtarla şifrelenip yerel tercihlerde saklanır.
 * Düz metin olarak hiçbir yerde durmaz.
 */
object Stash {
    private const val ALIAS = "yedek-parola-anahtari"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun prefs(c: Context) = c.getSharedPreferences("yedek", Context.MODE_PRIVATE)

    fun save(c: Context, pass: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val enc = cipher.doFinal(pass.toByteArray(Charsets.UTF_8))
        prefs(c).edit().putString("parola", Base64.encodeToString(cipher.iv + enc, Base64.NO_WRAP)).apply()
    }

    /** Kayıtlı parola; yoksa ya da çözülemezse null. */
    fun load(c: Context): String? = runCatching {
        val stored = prefs(c).getString("parola", null) ?: return null
        val raw = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        String(cipher.doFinal(raw.copyOfRange(12, raw.size)), Charsets.UTF_8)
    }.getOrNull()
}
