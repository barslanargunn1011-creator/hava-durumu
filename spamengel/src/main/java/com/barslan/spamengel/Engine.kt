package com.barslan.spamengel

import android.content.Context
import android.provider.ContactsContract
import android.net.Uri
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

/** Junkman'daki dört klasörün karşılığı. */
enum class Cat(val label: String) { NORMAL("Normal"), SPAM("Spam"), ISLEM("İşlem"), PROMOSYON("Promosyon") }

data class Verdict(val cat: Cat, val reason: String) {
    /** Bildirimi susturulacak / Spam klasörüne düşecek mi? */
    fun blocked(c: Context) = cat == Cat.SPAM || (cat == Cat.PROMOSYON && Store.blockPromo(c))
}

object Engine {
    private val TR = Locale("tr")

    /** Türkçe karakterleri sadeleştirir: "Kazandınız" -> "kazandiniz" */
    fun norm(s: String): String {
        val low = s.lowercase(TR).replace('ı', 'i')
        return Normalizer.normalize(low, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
    }

    fun classify(c: Context, sender: String, body: String, checkContacts: Boolean = true): Verdict {
        if (!Store.enabled(c)) return Verdict(Cat.NORMAL, "Filtreleme kapalı")
        if (!Schedule.activeNow(c)) return Verdict(Cat.NORMAL, "Zaman çizelgesi dışında")

        // 1) Kural listeleri — İzinli her zaman önce gelir
        val rules = Store.rules(c)
        rules.firstOrNull { it.list == RuleList.IZINLI && it.matches(sender, body) }?.let { return Verdict(Cat.NORMAL, "İzinli kural: ${it.describe()}") }
        rules.firstOrNull { it.list == RuleList.ENGELLI && it.matches(sender, body) }?.let { return Verdict(Cat.SPAM, "Engelli kural: ${it.describe()}") }
        rules.firstOrNull { it.list == RuleList.ISLEM && it.matches(sender, body) }?.let { return Verdict(Cat.ISLEM, "İşlem kuralı: ${it.describe()}") }
        rules.firstOrNull { it.list == RuleList.PROMOSYON && it.matches(sender, body) }?.let { return Verdict(Cat.PROMOSYON, "Promosyon kuralı: ${it.describe()}") }

        // 2) Rehberdeki kişiler filtrelenmez
        if (checkContacts && Store.skipContacts(c) && isContact(c, sender)) return Verdict(Cat.NORMAL, "Rehberde kayıtlı")

        val t = norm(body)

        // 3) Saldırı Altındayım: bilinmeyen herkes spam, yalnızca kod/işlem mesajları geçer
        if (Store.attackActive(c)) {
            return if (isTransaction(t)) Verdict(Cat.ISLEM, "Saldırı modu: işlem mesajı geçti")
            else Verdict(Cat.SPAM, "Saldırı Altındayım modu açık")
        }

        // 4) Proaktif filtre: en rahatsız edici spam, Akıllı Filtre'ye gitmeden engellenir
        if (Store.proactive(c)) proactive(sender, t)?.let { return Verdict(Cat.SPAM, "Proaktif filtre: $it") }

        // 5) Akıllı filtre
        if (Store.smart(c)) return Smart.classify(sender, t)
        return Verdict(Cat.NORMAL, "Hiçbir filtre eşleşmedi")
    }

    // ---- Proaktif filtre / spam veritabanı ----
    private val BET_DOMAIN = Regex("""[a-z]*(bet|bahis|casino|slot|spin|bonus|kumar|jackpot)[a-z]*\d*\s?\.\s?[a-z]{2,}""")
    private val SHORT = Regex("""(bit\.ly|tinyurl|t\.ly|cutt\.ly|is\.gd|shorturl|rebrand\.ly|s\.id/|t\.me/|wa\.me/|rb\.gy|tiny\.cc|ow\.ly|goo\.su|clck\.ru)""")
    val LINK = Regex("""(https?://|www\.|\b[a-z0-9-]+\.(com|net|org|xyz|vip|io|link|top|site|online|club|bet|live|info|me|co|cc|app|win|shop|icu|click|pro|fun|buzz|life)\b)""")
    private val HARD = listOf(
        "deneme bonus", "yatirim bonus", "kayip bonus", "cevrimsiz", "freespin", "free spin", "bedava spin", "canli casino",
        "hosgeldin bonus", "hos geldin bonus", "guncel giris", "yeni adresimiz", "guncel adres", "giris adresi", "%100 bonus",
        "slot oyna", "casino", "bahis", "kumar", "jackpot", "escort", "sohbet hatti", "sorgusuz kredi", "kefilsiz kredi",
        "garantili kazanc", "gunluk kazanc", "vip grup", "sinyal grub", "kripto sinyal"
    )
    private val PHISH = listOf(
        "paketiniz", "teslim edilemedi", "adres bilgi", "gumruk ucret", "e-devlet", "edevlet", "ceza odeme", "icra takib",
        "hesabiniz askiya", "hesabiniz bloke", "kartiniz bloke", "sifrenizi", "dogrulayin", "onaylayin", "puaniniz", "iade hakki",
        "hgs", "ogs", "trafik ceza", "son gun", "hemen tikla", "tiklayin", "linke tik"
    )

    private fun proactive(sender: String, t: String): String? {
        if (BET_DOMAIN.containsMatchIn(t)) return "bahis/casino adresi"
        val hard = HARD.firstOrNull { it in t }
        val link = LINK.containsMatchIn(t)
        if (hard != null && (link || personal(sender))) return "\"$hard\""
        if (personal(sender) && link && SHORT.containsMatchIn(t)) return "bilinmeyen numaradan kısa bağlantı"
        if (personal(sender) && link && PHISH.any { it in t }) return "oltalama (sahte kargo/e-Devlet/banka)"
        return null
    }

    /** Kurumlar harfli başlıkla (TURKCELL, GARANTI) gönderir; düz numara bireysel sayılır. */
    fun personal(sender: String) = sender.none(Char::isLetter)

    private val OTP = Regex("""(\b\d{4,8}\b)""")
    fun isTransaction(t: String): Boolean {
        val words = listOf("dogrulama kod", "tek kullanimlik", "sifreniz", "sifre:", "kodunuz", "kod:", "otp", "verification code",
            "your code", "onay kodu", "giris kodu", "islem kodu", "guvenlik kodu")
        return words.any { it in t } && OTP.containsMatchIn(t)
    }

    private val contactCache = HashMap<String, Boolean>()
    fun isContact(c: Context, sender: String): Boolean = contactCache.getOrPut(sender) {
        if (c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return@getOrPut false
        runCatching {
            if (sender.any(Char::isDigit) && !sender.any(Char::isLetter)) {
                val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(sender))
                c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use { it.moveToFirst() } ?: false
            } else {
                // Bildirim başlığında kişi adı görünür
                c.contentResolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts._ID),
                    "${ContactsContract.Contacts.DISPLAY_NAME}=?", arrayOf(sender), null)?.use { it.moveToFirst() } ?: false
            }
        }.getOrDefault(false)
    }
    fun clearCache() = contactCache.clear()
}

/**
 * Akıllı filtre: cihaz üzerinde çalışan, ağırlıklı kelime/özellik puanlamalı sınıflandırıcı.
 * Türkçe ve İngilizce mesajlar için Normal / Spam / İşlem / Promosyon ayrımı yapar.
 */
object Smart {
    private val SPAM = mapOf(
        "bonus" to 2.5, "bahis" to 3.0, "casino" to 3.0, "kazandiniz" to 2.5, "tebrikler" to 1.2, "odul" to 1.2,
        "hediye ceki" to 1.5, "kredi onay" to 2.5, "acil kredi" to 2.5, "kredi notu" to 1.5, "borc kapat" to 2.0, "faizsiz kredi" to 2.0,
        "kripto" to 1.5, "forex" to 2.0, "yatirim firsati" to 2.0, "kazanc" to 1.2, "evden calis" to 2.0, "telegram" to 1.5,
        "whatsapp grub" to 1.8, "takipci" to 1.5, "+18" to 2.5, "uye ol" to 1.2, "spin" to 1.8, "iddaa" to 2.0, "kupon" to 0.8,
        "congratulations" to 1.5, "you won" to 2.5, "winner" to 1.5, "claim" to 1.0, "prize" to 1.5, "loan" to 1.5, "crypto" to 1.5,
        "paketiniz" to 1.2, "teslim edilemedi" to 1.8, "adres bilginizi" to 1.8, "gumruk" to 1.0, "hesabiniz askiya" to 2.5,
        "bloke" to 1.2, "e-devlet" to 1.0, "iade" to 0.6, "tiklayin" to 1.0, "tikla" to 1.0
    )
    private val PROMO = mapOf(
        "indirim" to 2.0, "kampanya" to 2.0, "firsat" to 1.5, "%" to 1.0, "kupon kodu" to 2.0, "ucretsiz kargo" to 2.0, "sepette" to 2.0,
        "magaza" to 1.2, "koleksiyon" to 1.2, "yeni sezon" to 2.0, "son gun" to 1.0, "kacirma" to 1.5, "ozel fiyat" to 1.8,
        "puan kazan" to 1.5, "hediye" to 0.8, "mersis" to 3.0, "iys" to 2.0, "ret icin" to 3.0, "red icin" to 3.0, "iptal icin" to 1.5,
        "almamak icin" to 3.0, "sms almak istemiyorsan" to 3.0, "b0" to 1.0, "4609" to 1.0, "3438" to 1.0, "tl'ye varan" to 2.0,
        "e varan" to 1.0, "sale" to 1.5, "discount" to 2.0, "offer" to 1.2, "unsubscribe" to 2.0, "stop to" to 1.5, "promo" to 2.0,
        "black friday" to 2.0, "efsane cuma" to 2.0, "taksit" to 1.0, "tarife" to 1.0, "paket" to 0.6, "gb" to 0.6
    )
    private val TRANS = mapOf(
        "dogrulama kod" to 3.5, "tek kullanimlik" to 3.5, "sifreniz" to 3.0, "kodunuz" to 3.0, "onay kodu" to 3.5, "giris kodu" to 3.5,
        "guvenlik kodu" to 3.5, "kimseyle paylasmayin" to 3.0, "harcama" to 2.5, "kartinizdan" to 2.5, "hesabiniza" to 2.0,
        "hesabinizdan" to 2.0, "odeme" to 1.5, "faturaniz" to 2.5, "son odeme" to 2.0, "siparisiniz" to 2.5, "kargoya verildi" to 2.5,
        "kargonuz" to 1.5, "takip no" to 2.0, "randevu" to 2.5, "bakiye" to 2.0, "eft" to 2.0, "havale" to 2.0, "fast" to 1.0,
        "tl tutarinda" to 2.0, "islem" to 1.0, "verification" to 3.0, "your code" to 3.0, "otp" to 3.0, "receipt" to 2.0,
        "order" to 1.5, "appointment" to 2.0, "delivered" to 1.5, "teslim edildi" to 2.0, "biletiniz" to 2.5, "pnr" to 2.5, "rezervasyon" to 2.5
    )
    private val CODE = Regex("""\b\d{4,8}\b""")

    fun classify(sender: String, t: String): Verdict {
        if (t.isBlank()) return Verdict(Cat.NORMAL, "Boş mesaj")
        val personal = Engine.personal(sender)
        val link = Engine.LINK.containsMatchIn(t)
        fun score(m: Map<String, Double>) = m.entries.filter { it.key in t }.sortedByDescending { it.value }
        val s = score(SPAM); val p = score(PROMO); val tr = score(TRANS)
        var spam = s.sumOf { it.value } + (if (link) 0.8 else 0.0) + (if (personal && link) 1.5 else 0.0) + (if (personal) 0.3 else 0.0)
        var promo = p.sumOf { it.value } + (if (!personal) 0.5 else 0.0)
        var trans = tr.sumOf { it.value } + (if (CODE.containsMatchIn(t)) 0.8 else 0.0) + (if (!personal) 0.5 else 0.0)
        // Kurumsal başlıklı ve linksiz mesajlarda spam ihtimali düşüktür
        if (!personal && !link) spam *= 0.5
        // Doğrulama kodu güçlü bir işlem işaretidir
        if (Engine.isTransaction(t)) trans += 3.0
        if (personal) promo *= 0.7
        val best = listOf(Triple(Cat.SPAM, spam, s), Triple(Cat.PROMOSYON, promo, p), Triple(Cat.ISLEM, trans, tr)).maxBy { it.second }
        val threshold = when (best.first) { Cat.SPAM -> 3.0; Cat.PROMOSYON -> 3.0; else -> 3.0 }
        if (best.second < threshold) return Verdict(Cat.NORMAL, "Akıllı filtre: belirgin işaret yok")
        val words = best.third.take(3).joinToString(", ") { "\"${it.key}\"" }.ifEmpty { "bağlantı/numara türü" }
        return Verdict(best.first, "Akıllı filtre (puan ${"%.1f".format(Locale.US, best.second)}): $words")
    }
}

object Schedule {
    /** Zaman çizelgesi kapalıysa filtre her zaman çalışır. */
    fun activeNow(c: Context): Boolean {
        if (!Store.scheduleOn(c)) return true
        val cal = Calendar.getInstance()
        val day = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Pazartesi=0
        if (day !in Store.scheduleDays(c)) return false
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val s = Store.scheduleStart(c); val e = Store.scheduleEnd(c)
        return if (s <= e) now in s until e else now >= s || now < e // gece yarısını aşan aralık
    }
}
