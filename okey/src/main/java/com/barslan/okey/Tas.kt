package com.barslan.okey

/** Taş numarası 0..103: iki takım, 4 renk (kırmızı, siyah, mavi, sarı), 1–13. 104 ve 105 sahte okey. -1: gizli taş. */
const val SAHTE = 104

class Kural(val gosterge: Int, val yuzbir: Boolean) {
    val okRenk = gosterge % 52 / 13
    val okSayi = (gosterge % 13 + 1) % 13 + 1
    fun renk(t: Int) = if (t >= SAHTE) okRenk else t % 52 / 13
    fun sayi(t: Int) = if (t >= SAHTE) okSayi else t % 13 + 1
    /** Gerçek okey (her taşın yerine geçer). Sahte okey ise okeyin kendi değerini taşır. */
    fun okey(t: Int) = t in 0 until SAHTE && t % 52 / 13 == okRenk && t % 13 + 1 == okSayi
    fun anahtar(t: Int) = renk(t) * 13 + sayi(t) - 1

    /** Taşlar sırasına bakılmadan geçerli bir per mi? Okeyler ortadaki boşluğa, sonra uca konur. */
    fun coz(l: List<Int>): Per? {
        if (l.size < 3) return null
        val g = l.filter { !okey(it) }
        if (g.isEmpty()) return null
        if (l.size <= 4 && g.all { sayi(it) == sayi(g[0]) } && g.map { renk(it) }.distinct().size == g.size)
            return Per('G', l, 0, sayi(g[0])).let { a ->
                // Tek taş ve iki okey hem grup hem seri olabilir: sayısı büyük olan
                val b = if (g.size == 1) seri(g + l.filter { okey(it) }, g) { sayi(it) } else null
                if (b != null && b.toplam > a.toplam) b else a
            }
        if (l.size > 13 || g.any { renk(it) != renk(g[0]) }) return null
        return seri(l, g) { sayi(it) } ?: if (!yuzbir && g.any { sayi(it) == 1 }) seri(l, g) { if (sayi(it) == 1) 14 else sayi(it) } else null
    }

    private fun seri(l: List<Int>, g: List<Int>, s: (Int) -> Int): Per? {
        val ust = if (yuzbir) 13 else 14
        for (d in listOf(l, l.reversed())) {
            val i0 = d.indexOfFirst { !okey(it) }
            val bas = s(d[i0]) - i0
            if (bas >= 1 && bas + d.size - 1 <= ust && d.withIndex().all { (i, t) -> okey(t) || s(t) == bas + i }) return Per('S', d, renk(g[0]), bas)
        }
        val sirali = g.sortedBy(s)
        if (sirali.map(s).distinct().size != g.size) return null
        val jok = ArrayDeque(l.filter { okey(it) })
        val son = ArrayList<Int>()
        var n = s(sirali[0])
        var bas = n
        for (t in sirali) {
            while (n < s(t)) { son.add(jok.removeFirstOrNull() ?: return null); n++ }
            son.add(t); n++
        }
        while (jok.isNotEmpty()) {
            if (n <= ust) { son.add(jok.removeFirst()); n++ }
            else if (bas > 1) { son.add(0, jok.removeFirst()); bas-- }
            else return null
        }
        return Per('S', son, renk(g[0]), bas)
    }

    fun cift(a: Int, b: Int) = okey(a) || okey(b) || anahtar(a) == anahtar(b)

    /** Masadaki pere taş işleme; olmuyorsa null. */
    fun ekle(p: Per, t: Int): Per? {
        if (p.tur == 'C') return null
        if (p.tur == 'G') {
            if (p.taslar.size >= 4) return null
            if (okey(t)) return p.copy(taslar = p.taslar + t)
            if (sayi(t) != p.bas || p.taslar.any { !okey(it) && renk(it) == renk(t) }) return null
            return p.copy(taslar = p.taslar + t)
        }
        val son = p.bas + p.taslar.size - 1
        if (okey(t)) return if (son < 13) p.copy(taslar = p.taslar + t) else if (p.bas > 1) p.copy(taslar = listOf(t) + p.taslar, bas = p.bas - 1) else null
        if (renk(t) != p.renk) return null
        if (son < 13 && sayi(t) == son + 1) return p.copy(taslar = p.taslar + t)
        if (p.bas > 1 && sayi(t) == p.bas - 1) return p.copy(taslar = listOf(t) + p.taslar, bas = p.bas - 1)
        return null
    }

    /**
     * Masadaki perde okeyin yerini tuttuğu gerçek taş: taş konur, okey alınır. Yeni per ve alınan okey; olmuyorsa null.
     * Üç taşlı grupta okeyin hangi renk olduğu belli değildir; eksik renk oraya işlenir, grup dört olunca okey alınabilir.
     */
    fun degis(p: Per, t: Int): Pair<Per, Int>? {
        if (okey(t) || t < 0) return null
        val j = when (p.tur) {
            'S' -> if (renk(t) != p.renk) -1 else sayi(t) - p.bas
            'G' -> if (p.taslar.size == 4 && sayi(t) == p.bas && p.taslar.none { !okey(it) && renk(it) == renk(t) }) p.taslar.indexOfFirst { okey(it) } else -1
            else -> -1
        }
        val o = p.taslar.getOrNull(j) ?: return null
        return if (okey(o)) p.copy(taslar = p.taslar.toMutableList().also { it[j] = t }) to o else null
    }

    /** Eldeki çiftler; okey tek kalan taşı tamamlar. */
    fun ciftler(el: List<Int>): List<List<Int>> {
        val cik = ArrayList<List<Int>>()
        val tek = ArrayList<Int>()
        for ((_, v) in el.filter { !okey(it) }.groupBy { anahtar(it) }) {
            var i = 0
            while (i + 1 < v.size) { cik.add(listOf(v[i], v[i + 1])); i += 2 }
            if (i < v.size) tek.add(v[i])
        }
        val jok = ArrayDeque(el.filter { okey(it) })
        tek.sortByDescending { sayi(it) }
        while (jok.isNotEmpty() && tek.isNotEmpty()) cik.add(listOf(tek.removeAt(0), jok.removeFirst()))
        if (jok.size == 2) cik.add(jok.toList())
        return cik
    }

    // ---- en iyi dizilim ----
    private class Dugum(val skor: Int, val ata: Dugum?, val karar: IntArray?)

    /**
     * Elden aynı anda çıkabilecek en iyi perler. Sayılar 1'den 13'e (okeyde 14 = sondaki 1) gezilir; durum: her renkte açık iki
     * serinin boyu ve kullanılan okey. [deger] açıkken taşların sayı toplamı, değilse taş adedi en büyük olur.
     */
    fun enIyi(el: List<Int>, deger: Boolean): List<Per> {
        val jok = el.filter { okey(it) }
        val taslar = Array(4) { Array(15) { ArrayList<Int>(2) } }
        for (t in el) if (!okey(t)) taslar[renk(t)][sayi(t)].add(t)
        val say = Array(4) { r -> IntArray(15) { n -> taslar[r][n].size } }
        // Okeyde 12-13-1: hangi 1'ler sona ayrılacak
        val ayir = ArrayList<IntArray>()
        fun ay(r: Int, a: IntArray) {
            if (r == 4) { ayir.add(a.clone()); return }
            val ust = if (yuzbir || (say[r][13] == 0 && jok.isEmpty())) 0 else say[r][1]
            for (x in 0..ust) { a[r] = x; ay(r + 1, a) }
            a[r] = 0
        }
        ay(0, IntArray(4))
        var enD: Dugum? = null
        var enA = ayir[0]
        for (a in ayir) {
            val s = Array(4) { r -> say[r].clone().also { it[1] -= a[r]; it[14] = a[r] } }
            val d = coz(s, jok.size, deger)
            if (d != null && (enD == null || d.skor > enD!!.skor)) { enD = d; enA = a }
        }
        return kur(enD ?: return emptyList(), taslar, enA, jok)
    }

    private fun coz(say: Array<IntArray>, jk: Int, deger: Boolean): Dugum? {
        var kat = HashMap<Int, Dugum>()
        kat[0] = Dugum(0, null, null)
        val ust = if (yuzbir) 13 else 14
        val sec = IntArray(4)
        for (n in 1..ust) {
            val yeni = HashMap<Int, Dugum>()
            val a = if (deger) (if (n == 14) 1 else n) else 1
            val renkVar = (0..3).count { say[it][n] > 0 }
            for ((du, dg) in kat) {
                val j0 = du shr 16
                val grup = n <= 13 && renkVar + (jk - j0) >= 3
                fun git(r: Int, durum: Int, kalan: Int, top: Int, grTop: Int, grEn: Int) {
                    if (r == 4) {
                        if (grTop > 0) { val m = grEn; if (!((grTop in 3 * m..4 * m) || (m == 1 && grTop in 6..8))) return }
                        val k = durum or ((jk - kalan) shl 16)
                        val sk = dg.skor + top * a
                        val e = yeni[k]
                        if (e == null || e.skor < sk) yeni[k] = Dugum(sk, dg, sec.clone())
                        return
                    }
                    val iki = du shr (r * 4) and 15
                    val x = iki shr 2
                    val y = iki and 3
                    for (m in 0..3) {
                        val dx = m and 1
                        val dy = m shr 1
                        if (dx == 0 && x in 1..2 || dy == 0 && y in 1..2) continue
                        if (x == y && dx == 0 && dy == 1) continue
                        if (n == 14 && (dx == 1 && x < 2 || dy == 1 && y < 2)) continue
                        val nx = if (dx == 1) minOf(3, x + 1) else 0
                        val ny = if (dy == 1) minOf(3, y + 1) else 0
                        for (g in 0..(if (grup) 2 else 0)) {
                            val u = dx + dy + g
                            val j = maxOf(0, u - say[r][n])
                            if (j > kalan) break
                            sec[r] = m or (g shl 2)
                            git(r + 1, durum or ((if (nx >= ny) nx * 4 + ny else ny * 4 + nx) shl (r * 4)), kalan - j, top + u, grTop + g, maxOf(grEn, g))
                        }
                    }
                }
                git(0, 0, jk - j0, 0, 0, 0)
            }
            kat = yeni
        }
        return kat.entries.filter { e -> (0..7).all { (e.key shr (it * 2) and 3) % 3 == 0 } }.maxByOrNull { it.value.skor }?.value
    }

    private fun kur(son: Dugum, taslar: Array<Array<ArrayList<Int>>>, ayir: IntArray, jok: List<Int>): List<Per> {
        val yol = ArrayList<IntArray>()
        var d: Dugum? = son
        while (d?.karar != null) { yol.add(0, d.karar!!); d = d.ata }
        val jk = ArrayDeque(jok)
        val cik = ArrayList<Per>()
        class Seri(val bas: Int, val t: ArrayList<Int> = ArrayList())
        val acik = Array(4) { arrayOfNulls<Seri>(2) }
        fun boy(s: Seri?) = minOf(3, s?.t?.size ?: 0)
        val havuz = Array(4) { r -> Array(15) { n -> ArrayDeque(if (n == 14) taslar[r][1].takeLast(ayir[r]) else if (n == 1) taslar[r][1].dropLast(ayir[r]) else taslar[r][n]) } }
        yol.forEachIndexed { i, k ->
            val n = i + 1
            val gr = ArrayList<Pair<Int, Int>>()
            for (r in 0..3) {
                fun al() = havuz[r][n].removeFirstOrNull() ?: jk.removeFirst()
                for (s in 0..1) {
                    if (k[r] shr s and 1 == 1) { val o = acik[r][s] ?: Seri(n); o.t.add(al()); acik[r][s] = o }
                    else { acik[r][s]?.let { cik.add(Per('S', it.t, r, it.bas)) }; acik[r][s] = null }
                }
                repeat(k[r] shr 2) { gr.add(r to al()) }
                if (boy(acik[r][0]) < boy(acik[r][1])) { val x = acik[r][0]; acik[r][0] = acik[r][1]; acik[r][1] = x }
            }
            if (gr.isNotEmpty()) {
                val m = if (gr.size > 4) 2 else 1
                val ks = Array(m) { ArrayList<Pair<Int, Int>>() }
                for ((r, t) in gr.sortedByDescending { x -> gr.count { it.first == x.first } }) ks.filter { q -> q.none { it.first == r } }.minByOrNull { it.size }!!.add(r to t)
                ks.forEach { q -> cik.add(Per('G', q.map { it.second }, 0, n)) }
            }
        }
        for (r in 0..3) for (s in 0..1) acik[r][s]?.let { cik.add(Per('S', it.t, r, it.bas)) }
        return cik
    }
}

/** tur: S seri, G aynı sayı, C çift. bas: serinin ilk sayısı ya da grubun sayısı. */
data class Per(val tur: Char, val taslar: List<Int>, val renk: Int, val bas: Int, val sahip: Int = 0) {
    val toplam get() = when (tur) { 'S' -> taslar.indices.sumOf { val n = bas + it; if (n == 14) 1 else n }; 'G' -> bas * taslar.size; else -> 0 }
}
