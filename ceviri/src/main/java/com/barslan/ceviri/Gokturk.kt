package com.barslan.ceviri

/**
 * Türkçe metni Göktürk (Orhun) harflerine yaklaşık çevirir.
 * Harf harf çalışır: kelimenin ünlüleri arkadaysa Orhun, önse Yenisey biçimi kullanılır.
 * Bu bir transliterasyondur, anlamı çevirmez.
 */
object Gokturk {
    private const val ARKA = 0
    private const val ON = 1

    // Türkçe harf -> (arka ünlülü kelimedeki biçim, ön ünlülü kelimedeki biçim)
    private val harf: Map<Char, Pair<Int, Int>> = mapOf(
        'a' to (0x10C00 to 0x10C01), 'e' to (0x10C05 to 0x10C05),
        'ı' to (0x10C03 to 0x10C03), 'i' to (0x10C04 to 0x10C04),
        'o' to (0x10C06 to 0x10C06), 'u' to (0x10C06 to 0x10C06),
        'ö' to (0x10C08 to 0x10C08), 'ü' to (0x10C08 to 0x10C08),
        'b' to (0x10C09 to 0x10C0A), 'c' to (0x10C32 to 0x10C33), 'ç' to (0x10C32 to 0x10C33),
        'd' to (0x10C11 to 0x10C12), 'g' to (0x10C0D to 0x10C0E), 'ğ' to (0x10C0D to 0x10C0E),
        'h' to (0x10C34 to 0x10C35), 'j' to (0x10C32 to 0x10C33), 'k' to (0x10C34 to 0x10C35),
        'l' to (0x10C1E to 0x10C1F), 'm' to (0x10C22 to 0x10C22), 'n' to (0x10C23 to 0x10C25),
        'p' to (0x10C2F to 0x10C2F), 'r' to (0x10C3A to 0x10C3B), 's' to (0x10C3D to 0x10C3E),
        'ş' to (0x10C3F to 0x10C40), 't' to (0x10C43 to 0x10C44), 'v' to (0x10C0B to 0x10C0C),
        'y' to (0x10C16 to 0x10C17), 'z' to (0x10C14 to 0x10C15),
    )

    private val kelime = Regex("\\p{L}+|[^\\p{L}]+")

    fun cevir(metin: String): String {
        val kucuk = metin.lowercase(java.util.Locale("tr"))
        val sb = StringBuilder()
        for (parca in kelime.findAll(kucuk).map { it.value }) {
            if (parca.first().isLetter()) {
                val yon = if (parca.any { it in "aıou" }) ARKA else ON
                for (ch in parca) {
                    val cift = harf[ch]
                    if (cift == null) sb.append(ch)
                    else sb.appendCodePoint(if (yon == ARKA) cift.first else cift.second)
                }
            } else sb.append(parca)
        }
        return sb.toString()
    }
}
