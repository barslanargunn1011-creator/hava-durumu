package com.barslan.ev

import java.time.LocalDate
import java.time.YearMonth

val TURLER = listOf("Market", "Kira ve aidat", "Faturalar", "Tamirat ve eşya", "Bebek", "Yemek", "Çocuk", "Sağlık", "Giyim", "Ulaşım", "Eğlence", "Diğer")

/** Bir harcama. İki telefon birleşirken [degisti] zamanı yeni olan kazanır; silinen kayıt [sil] işaretiyle durur ki öteki telefondan geri gelmesin. */
data class Harcama(val id: String, val tarih: Long, val tur: String, val tutar: Double, val kim: String, val not: String = "", val degisti: Long = 0, val sil: Boolean = false)
/** Her ay kendiliğinden yazılan gider; [bas] ve [bit] "2026-12" biçimindedir, [bit] boşsa sürer. */
data class Tekrar(val id: String, val tur: String, val tutar: Double, val kim: String, val not: String, val gun: Int, val bas: String, val bit: String = "", val degisti: Long = 0, val sil: Boolean = false)
/** Ailenin ortak ayarı. */
data class Ortak(val butce: Double = 0.0, val turButce: Map<String, Double> = emptyMap(), val kisiler: Set<String> = emptySet(), val degisti: Long = 0)
data class Defter(val h: Map<String, Harcama> = emptyMap(), val t: Map<String, Tekrar> = emptyMap(), val o: Ortak = Ortak()) {
    val acik: List<Harcama> get() = h.values.filter { !it.sil }.sortedWith(compareByDescending<Harcama> { it.tarih }.thenByDescending { it.degisti })
    fun ay(ym: YearMonth) = acik.filter { YearMonth.from(LocalDate.ofEpochDay(it.tarih)) == ym }
}

object Birlestir {
    private fun <T> kat(a: Map<String, T>, b: Map<String, T>, z: (T) -> Long): Map<String, T> {
        val m = LinkedHashMap(a)
        // Eşit zamanda iki telefon da aynı sonuca varsın diye metni büyük olan seçilir
        b.forEach { (k, v) -> val e = m[k]; if (e == null || z(v) > z(e) || (z(v) == z(e) && v.toString() > e.toString())) m[k] = v }
        return m
    }
    fun iki(a: Defter, b: Defter): Defter {
        val o = if (b.o.degisti > a.o.degisti || (b.o.degisti == a.o.degisti && b.o.copy(kisiler = emptySet()).toString() > a.o.copy(kisiler = emptySet()).toString())) b.o else a.o
        return Defter(kat(a.h, b.h) { it.degisti }, kat(a.t, b.t) { it.degisti }, o.copy(kisiler = (a.o.kisiler + b.o.kisiler).toSortedSet()))
    }
    /** Günü gelen aylık giderleri yazar. Kimlik ay ve gidere bağlıdır: iki telefon da yazsa tek kayıt olur, silinen geri gelmez. */
    fun tekrarla(d: Defter, bugun: LocalDate): Defter {
        val yeni = LinkedHashMap(d.h)
        d.t.values.filter { !it.sil }.forEach { t ->
            var ym = runCatching { YearMonth.parse(t.bas) }.getOrNull() ?: return@forEach
            val son = runCatching { YearMonth.parse(t.bit) }.getOrNull(); var n = 0
            while (ym <= YearMonth.from(bugun) && (son == null || ym <= son) && n++ < 600) {
                val g = ym.atDay(minOf(t.gun, ym.lengthOfMonth())); val k = "t${t.id}-$ym"
                if (!g.isAfter(bugun) && k !in yeni) yeni[k] = Harcama(k, g.toEpochDay(), t.tur, t.tutar, t.kim, t.not, 1)
                ym = ym.plusMonths(1)
            }
        }
        return if (yeni.size == d.h.size) d else d.copy(h = yeni)
    }
}

/** Market fişinden bulunabilenler. */
data class FisSonuc(val tutar: Double? = null, val tarih: LocalDate? = null, val yer: String = "")
object Fis {
    private val NUM = "(\\d{1,3}(?:\\.\\d{3})+,\\d{2}|\\d+[.,]\\d{2})(?!\\d)"
    private fun v(s: String) = (if (s.contains(',')) s.replace(".", "").replace(',', '.') else s).toDoubleOrNull()
    fun oku(metin: String, bugun: LocalDate): FisSonuc {
        val t = metin.uppercase(TR).replace('İ', 'I').replace('Ö', 'O').replace('Ü', 'U').replace('Ğ', 'G').replace('Ş', 'S').replace('Ç', 'C').replace(Regex("(\\d)\\s*([.,])\\s*(\\d)"), "$1$2$3")
        val tarih = Regex("\\b(\\d{2})[./-](\\d{2})[./-](20\\d{2}|\\d{2})\\b").findAll(t).mapNotNull { m -> runCatching { m.groupValues[3].toInt().let { y -> LocalDate.of(if (y < 100) 2000 + y else y, m.groupValues[2].toInt(), m.groupValues[1].toInt()) } }.getOrNull() }
            .firstOrNull { !it.isAfter(bugun) && it.isAfter(bugun.minusYears(2)) }
        val g = t.replace(Regex("\\b\\d{2}[./-]\\d{2}[./-](20\\d{2}|\\d{2})\\b"), " ")
        fun ara(ad: String) = Regex("$ad[^\\d\\n]*(?:\\n[^\\d\\n]*)?$NUM").findAll(g).mapNotNull { v(it.groupValues[1]) }.toList()
        val tutar = ara("(?:ODENECEK(?: TUTAR)?|GENEL TOPLAM)").lastOrNull() ?: ara("(?<![A-Z])(?<!ARA )(?<!KDV )TOPLAM(?! ?KDV)(?! INDIRIM)").maxOrNull() ?: Regex("[*₺]\\s*$NUM").findAll(g).mapNotNull { v(it.groupValues[1]) }.maxOrNull()
        val yer = metin.lines().map { it.trim() }.firstOrNull { l -> l.count { it.isLetter() } >= 3 && l.length <= 32 && !Regex("(?i)te[sş]ekk|ho[sş] ?geld|fi[sş]|tarih|saat|www|e-?ar[sş]iv").containsMatchIn(l) } ?: ""
        return FisSonuc(tutar?.takeIf { it > 0 }, tarih, yer)
    }
}
