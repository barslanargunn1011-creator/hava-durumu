package com.barslan.eposta

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/** Eklenen bir posta hesabı. Şifre yalnızca şifrelenmiş olarak durur. */
data class Hesap(
    val id: String = UUID.randomUUID().toString(), val ad: String, val adres: String,
    val imap: String, val imapPort: Int = 993, val smtp: String, val smtpPort: Int = 465,
    val sifre: String = "", val imza: String = ""
) {
    val gmail get() = imap == "imap.gmail.com"
}

/** Bilinen servislerin sunucuları. [sifreSayfasi]: uygulama şifresinin alındığı sayfa. */
class Servis(val imap: String, val smtp: String, val smtpPort: Int, val ad: String, val sifreSayfasi: String?)

fun servis(adres: String): Servis? = when (adres.substringAfterLast('@').lowercase()) {
    "gmail.com", "googlemail.com" -> Servis("imap.gmail.com", "smtp.gmail.com", 465, "Gmail", "https://myaccount.google.com/apppasswords")
    "yahoo.com", "yahoo.com.tr", "ymail.com" -> Servis("imap.mail.yahoo.com", "smtp.mail.yahoo.com", 465, "Yahoo", "https://login.yahoo.com/account/security")
    "icloud.com", "me.com", "mac.com" -> Servis("imap.mail.me.com", "smtp.mail.me.com", 587, "iCloud", "https://account.apple.com")
    "yandex.com", "yandex.com.tr", "yandex.ru" -> Servis("imap.yandex.com", "smtp.yandex.com", 465, "Yandex", "https://id.yandex.com/security/app-passwords")
    else -> null
}

/** Microsoft, kişisel hesaplarda şifreyle IMAP girişini kapattı. */
fun microsoftMu(adres: String) = adres.substringAfterLast('@').lowercase().let {
    it.startsWith("hotmail.") || it.startsWith("outlook.") || it.startsWith("live.") || it == "msn.com"
}

/** Şifreleri Android Keystore'daki, telefondan çıkmayan bir anahtarla kilitler. */
object Kilit {
    private const val AD = "eposta-sifre"
    private fun anahtar(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(AD, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(AD, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    fun kapat(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, anahtar()) }
        return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray()), Base64.NO_WRAP)
    }

    /** Yedek başka telefona yüklendiyse açılamaz; o zaman şifre yeniden istenir. */
    fun ac(s: String): String? = runCatching {
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, anahtar(), GCMParameterSpec(128, b, 0, 12)) }
        String(c.doFinal(b, 12, b.size - 12))
    }.getOrNull()
}

object Hesaplar {
    private fun dosya(c: Context) = File(c.filesDir, "hesaplar.json")

    @Synchronized fun oku(c: Context): List<Hesap> = runCatching {
        val a = JSONArray(dosya(c).readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            Hesap(o.getString("id"), o.getString("ad"), o.getString("adres"), o.getString("imap"), o.getInt("imapPort"),
                o.getString("smtp"), o.getInt("smtpPort"), o.getString("sifre"), o.optString("imza"))
        }
    }.getOrDefault(emptyList())

    @Synchronized fun yaz(c: Context, l: List<Hesap>) {
        val a = JSONArray()
        l.forEach { h ->
            a.put(JSONObject().put("id", h.id).put("ad", h.ad).put("adres", h.adres).put("imap", h.imap).put("imapPort", h.imapPort)
                .put("smtp", h.smtp).put("smtpPort", h.smtpPort).put("sifre", h.sifre).put("imza", h.imza))
        }
        val tmp = File(c.filesDir, "hesaplar.json.tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(dosya(c))
    }
}
