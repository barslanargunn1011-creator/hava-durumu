package com.barslan.mesajlar

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import android.widget.Toast

private val KEYWORDS = listOf("kod", "code", "şifre", "sifre", "doğrulama", "dogrulama", "onay", "otp", "parola", "verification", "pin", "tek kullanımlık", "güvenlik")
private val GCODE = Regex("""\b[A-Z]-(\d{4,8})\b""")
private val DIGITS = Regex("""(?<![\d.,])(\d{4,8})(?![\d.,]*\s*(TL|tl|₺|USD|EUR))(?!\d)""")

private val CODE_WORD = Regex("kod|code|şifre|sifre|parola|otp|\\bpin")
private val NOT_CODE = Regex("^('|’|/|:\\d| ?(ile |no|nolu|numara|hane|son|dk|dakika|saniye|sn\\b|gün|puan|mil\\b))")

/** Mesajdaki tek kullanımlık doğrulama kodu (yoksa null). */
fun otpOf(body: String): String? {
    GCODE.find(body)?.let { return it.groupValues[1] }
    val low = body.lowercase()
    if (KEYWORDS.none { low.contains(it) }) return null
    val words = CODE_WORD.findAll(low).map { it.range }.toList()
    // "1234 ile biten kart", "7000'e SMS", tarih ve benzeri sayılar kod değildir
    return DIGITS.findAll(body).filter { m ->
        val v = m.groupValues[1]
        val after = body.substring(m.range.last + 1).lowercase()
        !(v.length == 4 && v.startsWith("20") && (body.contains("/$v") || body.contains("-$v"))) && !NOT_CODE.containsMatchIn(after)
    }.minByOrNull { m ->
        // Birden çok sayı varsa "kod / şifre" sözcüğüne en yakın olan
        words.minOfOrNull { w -> if (w.last < m.range.first) m.range.first - w.last else w.first - m.range.last + 8 } ?: 1000
    }?.groupValues?.get(1)
}

fun copyCode(c: Context, code: String) {
    putCode(c, code)
    Toast.makeText(c, "Kod kopyalandı: $code", Toast.LENGTH_SHORT).show()
}

/** Kodu "hassas" işaretiyle panoya koyar: klavye önerisinde ve pano geçmişinde gizli görünür. */
private fun putCode(c: Context, code: String) {
    val clip = ClipData.newPlainText("Doğrulama kodu", code)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    c.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

private fun otpPrefs(c: Context) = c.getSharedPreferences("otp", Context.MODE_PRIVATE)
fun autoCodeOn(c: Context) = otpPrefs(c).getBoolean("auto", true)
fun setAutoCode(c: Context, on: Boolean) = otpPrefs(c).edit().putBoolean("auto", on).apply()

/** Gelen onay kodunu panoya koyar; klavye (Gboard) bunu yazı alanının üstünde tek dokunuşluk öneri olarak gösterir. */
fun offerCode(c: Context, address: String, body: String) {
    if (!autoCodeOn(c) || nameFor(c, address) != null) return // rehberdeki kişinin mesajı panoyu değiştirmesin
    otpOf(body)?.let { runCatching { putCode(c, it) } }
}

/** Bildirimdeki "Kodu kopyala" düğmesi. */
class CopyCodeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        intent.getStringExtra("code")?.let { copyCode(c, it) }
        val id = intent.getIntExtra("id", 0)
        if (id != 0) c.getSystemService(android.app.NotificationManager::class.java).cancel(id)
    }
}
