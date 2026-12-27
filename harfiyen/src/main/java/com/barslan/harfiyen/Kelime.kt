package com.barslan.harfiyen

import java.util.Locale

val TR: Locale = Locale("tr", "TR")
fun String.buyuk() = uppercase(TR)
const val HAK = 6

/** Harf durumu: 0 yok, 1 yeri yanlış, 2 yeri doğru */
fun renkler(tahmin: String, gizli: String): IntArray {
    val r = IntArray(tahmin.length)
    val kalan = HashMap<Char, Int>()
    for (i in tahmin.indices) if (tahmin[i] == gizli[i]) r[i] = 2 else kalan.merge(gizli[i], 1, Int::plus)
    for (i in tahmin.indices) if (r[i] == 0) { val n = kalan[tahmin[i]] ?: 0; if (n > 0) { r[i] = 1; kalan[tahmin[i]] = n - 1 } }
    return r
}

/** Klavye için: her harfin bilinen en iyi durumu. */
fun harfler(tahminler: List<String>, gizli: String): Map<Char, Int> {
    val m = HashMap<Char, Int>()
    for (t in tahminler) renkler(t, gizli).forEachIndexed { i, r -> m[t[i]] = maxOf(m[t[i]] ?: 0, r) }
    return m
}

class Yer(val kelime: String, val x: Int, val y: Int, val dikey: Boolean) {
    fun gozler() = kelime.indices.map { if (dikey) x to y + it else x + it to y }
}

class Bolum(val harfler: String, val yerler: List<Yer>) {
    val en = yerler.maxOf { if (it.dikey) it.x + 1 else it.x + it.kelime.length }
    val boy = yerler.maxOf { if (it.dikey) it.y + it.kelime.length else it.y + 1 }
}

class Kelimeler(gizliMetin: String, sozlukMetin: String, cemberMetin: String) {
    /** 4, 5, 6 ve 7 harfli gizli kelimeler; sıraları karışık ve sabittir, günün kelimesi bu sıradan gelir. */
    val gizli: List<List<String>> = gizliMetin.trim().lines().map { it.split(" ") }
    val sozluk: Set<String> = sozlukMetin.lineSequence().filter { it.isNotBlank() }.toHashSet()
    val bolumler: List<Bolum> = cemberMetin.trim().lines().map { s ->
        val p = s.split(" ")
        Bolum(p[0], p.drop(1).map { val a = it.split(","); Yer(a[0], a[1].toInt(), a[2].toInt(), a[3] == "1") })
    }
    fun liste(n: Int) = gizli[n - 4]
    /** 1 Ocak 2026'dan bu yana geçen güne göre; aynı gün herkeste aynı. */
    fun gunun(gun: Long): String { val l = liste(5); return l[Math.floorMod(gun - 20454L, l.size.toLong()).toInt()] }
}

/** Bir tahmin oyunu. */
class Tahmin(val gizli: String, val tahminler: List<String> = emptyList()) {
    val bulundu get() = tahminler.lastOrNull() == gizli
    val bitti get() = bulundu || tahminler.size >= HAK
}
