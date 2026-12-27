package com.barslan.iptv

import java.util.Locale

/** Uygulamanın görünen adı (values/ad.xml ile aynı olmalı). */
const val AD = "Prizma TV"
const val CANLI = 0
const val FILM = 1
const val DIZI = 2
const val BOLUM = 3

/** Kanal, film, dizi ya da bölüm. */
data class Oge(
    val anahtar: String, val kaynak: String, val tur: Int, val ad: String,
    val logo: String = "", val grup: String = "", val url: String = "", val epg: String = "", val no: Int = 0,
    /** Bölümse dizinin anahtarı. */
    val ust: String = "", val sezon: Int = 0, val bolum: Int = 0,
    /** Geriye dönük izlenebilen gün sayısı; 0 = yok. */
    val arsiv: Int = 0, val arsivTur: String = "", val arsivKalip: String = "",
    /** Xtream numarası ve dosya uzantısı. */
    val xid: String = "", val uzanti: String = "",
    val puan: String = "", val yil: String = "", val ua: String = "", val referer: String = "", val eklendi: Long = 0,
)

data class Program(val kanal: String, val bas: Long, val bit: Long, val ad: String, val acik: String = "")

data class Kaynak(
    val id: String, val ad: String, val tur: String, val url: String,
    val kullanici: String = "", val sifre: String = "", val epg: String = "", val ua: String = "", val acik: Boolean = true,
) { val xtream get() = tur == "xtream" }

object Metin {
    val TR: Locale = Locale.forLanguageTag("tr-TR")
    private val YETISKIN = Regex("(^|[^\\p{L}\\p{N}])(xxx|adults?|porn\\w*|18\\+|\\+18|yeti[sş]kin|erotik|erotic)($|[^\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
    fun yetiskin(grup: String) = YETISKIN.containsMatchIn(grup)

    /** Arama için: küçük harf, Türkçe harfler sade, noktalama yok. */
    fun ara(s: String): String {
        val b = StringBuilder(s.length); var bosluk = true
        for (c0 in s) {
            val c = when (c0) { 'İ', 'I', 'ı' -> 'i'; 'Ş', 'ş' -> 's'; 'Ğ', 'ğ' -> 'g'; 'Ü', 'ü', 'Û', 'û' -> 'u'; 'Ö', 'ö' -> 'o'; 'Ç', 'ç' -> 'c'; 'Â', 'â' -> 'a'; 'Î', 'î' -> 'i'; else -> c0.lowercaseChar() }
            if (c.isLetterOrDigit()) { b.append(c); bosluk = false } else if (!bosluk) { b.append(' '); bosluk = true }
        }
        return b.toString().trim()
    }

    private val ON_EK = Regex("^\\s*(?:[|\\[(]\\s*[A-Z]{2,4}\\s*[|\\])]|[A-Z]{2,3}\\s*[:|]|[A-Z]{2}\\s+-)\\s*[-:|]*\\s*")
    private val KALITE = Regex("(?<![\\p{L}\\p{N}])(4K|UHD|FHD|HD\\+|HD|SD|HEVC|H\\.?26[45]|RAW|1080[pi]?|720p?|2160p|50 ?FPS|60 ?FPS|HDR|LQ|HQ|VIP|BACKUP|YEDEK)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
    /** "TR: BEIN SPORTS 1 ᶠᴴᴰ | HEVC" gibi adları sadeleştirir. */
    fun temizAd(s: String): String {
        var t = ON_EK.replace(s, "")
        t = t.filter { it.code !in 0x1D00..0x1DBF && it.code !in 0x2070..0x209F && it.code !in 0x2500..0x27BF && it != 'ᴴ' }
        t = KALITE.replace(t, " ").replace(Regex("[\\[(|]\\s*[\\])|]"), " ").replace(Regex("[|_*#◉●★]+"), " ").replace(Regex("\\s{2,}"), " ").trim(' ', '-', ':', '|', '.')
        return t.ifBlank { s.trim() }
    }
    /** Adın içinden kalite etiketi: 4K, FHD, HD… */
    fun kalite(s: String): String {
        val u = s.uppercase(Locale.ROOT)
        return when {
            "4K" in u || "UHD" in u || "2160" in u || "ᵁᴴᴰ" in s -> "4K"
            "FHD" in u || "1080" in u || "ᶠᴴᴰ" in s -> "FHD"
            Regex("(?<![A-Z])HD(?![A-Z])").containsMatchIn(u) || "720" in u || "ᴴᴰ" in s -> "HD"
            else -> ""
        }
    }
    /** "Beşiktaş - Galatasaray", "A vs B", "… maçı" gibi karşılaşma adları. */
    fun macMi(ad: String) = Regex("\\S\\s+(-|–|vs\\.?|v)\\s+\\S|(^|\\s)(maç[ıi]?|derbi)(\\s|$)", RegexOption.IGNORE_CASE).containsMatchIn(ad) && !Regex("özet|tekrar|haber|stüdyo|yorum", RegexOption.IGNORE_CASE).containsMatchIn(ad)
    /** Yayın akışında kanal eşlemek için sade ad. */
    fun kanalIzi(s: String) = ara(temizAd(s)).replace(" ", "")

    private val BOLUM_AD = Regex("^(.*?)[\\s._\\-|(\\[]*(?:S(\\d{1,2})[\\s._-]*[EB](\\d{1,4})|(\\d{1,2})\\s*[.x]\\s*(?:Sezon\\s*)?(\\d{1,4})(?:\\s*\\.?\\s*B[öo]l[üu]m)|(\\d{1,2})x(\\d{1,3})(?!\\d))(.*)$", RegexOption.IGNORE_CASE)
    /** "Dizi Adı S02E05" → (Dizi Adı, 2, 5) */
    fun bolumAyir(s: String): Triple<String, Int, Int>? {
        val m = BOLUM_AD.find(s) ?: return null
        val g = m.groupValues
        val sezon = g[2].ifEmpty { g[4].ifEmpty { g[6] } }.toIntOrNull() ?: return null
        val bolum = g[3].ifEmpty { g[5].ifEmpty { g[7] } }.toIntOrNull() ?: return null
        val ad = g[1].trim(' ', '-', '.', '_', '|').ifEmpty { return null }
        return Triple(ad, sezon, bolum)
    }
}
