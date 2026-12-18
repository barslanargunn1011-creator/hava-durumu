package com.barslan.mesajlar

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast

private val KEYWORDS = listOf("kod", "code", "şifre", "sifre", "doğrulama", "dogrulama", "onay", "otp", "parola", "verification", "pin", "tek kullanımlık", "güvenlik")
private val GCODE = Regex("""\b[A-Z]-(\d{4,8})\b""")
private val DIGITS = Regex("""(?<![\d.,])(\d{4,8})(?![\d.,]*\s*(TL|tl|₺|USD|EUR))(?!\d)""")

/** Mesajdaki tek kullanımlık doğrulama kodu (yoksa null). */
fun otpOf(body: String): String? {
    GCODE.find(body)?.let { return it.groupValues[1] }
    val low = body.lowercase()
    if (KEYWORDS.none { low.contains(it) }) return null
    return DIGITS.findAll(body).map { it.groupValues[1] }.firstOrNull { it.length in 4..8 && !(it.length == 4 && it.startsWith("20") && body.contains("/" + it)) }
}

fun copyCode(c: Context, code: String) {
    c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Doğrulama kodu", code))
    Toast.makeText(c, "Kod kopyalandı: $code", Toast.LENGTH_SHORT).show()
}

/** Bildirimdeki "Kodu kopyala" düğmesi. */
class CopyCodeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        intent.getStringExtra("code")?.let { copyCode(c, it) }
        val id = intent.getIntExtra("id", 0)
        if (id != 0) c.getSystemService(android.app.NotificationManager::class.java).cancel(id)
    }
}

/** Kişisel numara mı (yoksa firma / bildirim göndereni mi)? */
fun isPersonal(address: String): Boolean = address.none { it.isLetter() } && address.count { it.isDigit() } >= 10


// Banka, ödeme ve kargo gibi işlem mesajları ("İşlemler" sekmesi)
private val TX_SENDERS = listOf("bank", "garanti", "enpara", "akbank", "isbank", "işbank", "yapikredi", "yapı kredi", "ziraat", "halkbank", "vakif",
    "vakıf", "qnb", "deniz", "teb", "ing", "hsbc", "kuveyt", "albaraka", "fibabanka", "odea", "sekerbank", "şekerbank", "papara", "ininal", "param",
    "troy", "bkm", "paycell", "tosla", "colendi", "midas", "getirfinans", "turkcellpay", "vodafonepay", "hepsipay", "iyzico", "kredi", "finans", "sigorta")
private val TX_WORDS = listOf(" tl", "try ", "₺", "harcama", "ödeme", "odeme", "tahsil", "kartınız", "kartiniz", "hesabınız", "hesabiniz", "bakiye",
    "eft", "havale", "fast ", "taksit", "fatura", "işlem", "islem", "sipariş", "siparis", "kargo", "iade", "doğrulama", "dogrulama", "şifre", "sifre")

fun isTransaction(address: String, body: String): Boolean {
    if (otpOf(body) != null) return true
    val a = address.lowercase()
    if (TX_SENDERS.any { a.contains(it) }) return true
    val b = " " + body.lowercase() + " "
    return TX_WORDS.count { b.contains(it) } >= 2
}
