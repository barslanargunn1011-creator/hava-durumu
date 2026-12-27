package com.barslan.okey

import kotlin.math.abs
import kotlin.random.Random

/** Bilgisayar oyuncu: yalnızca kendi elini, masayı ve atılanları görür. zorluk 0 kolay, 1 orta, 2 zor. */
class Bot(private val o: Oyun, private val p: Int, private val r: Random = Random.Default) {
    private val k get() = o.kural
    private val el get() = o.eller[p]

    /** Yakınlık: perlere girmeyen taşların birbirine uygunluğu. */
    private fun umut(kalan: List<Int>): Int {
        val g = kalan.filter { !k.okey(it) }
        var s = 0
        for (i in g.indices) {
            var en = 0
            for (j in g.indices) if (i != j) {
                val f = abs(k.sayi(g[i]) - k.sayi(g[j]))
                val v = if (k.renk(g[i]) == k.renk(g[j])) (if (f == 1) 5 else if (f == 2) 3 else if (f == 12 && !o.yuzbir) 3 else 0) else if (f == 0) 4 else 0
                if (v > 0) en = maxOf(en, v + 1).let { if (en >= v) it else en + v }
            }
            s += minOf(en, 9)
        }
        return s + (kalan.size - g.size) * 25
    }

    private fun seriDeger(l: List<Int>): Int {
        val per = k.enIyi(l, o.yuzbir)
        val kul = per.flatMap { it.taslar }.toSet()
        val t = if (o.yuzbir) per.sumOf { it.toplam } * 4 else kul.size * 20
        return t + umut(l.filter { it !in kul })
    }

    private fun deger(l: List<Int>): Int {
        val c = k.ciftler(l).size
        val s = seriDeger(l)
        return if (o.yuzbir) (if (c >= 4 && k.enIyi(l, true).sumOf { it.toplam } < 45) maxOf(s, 60 * c) else s) else if (c >= 5) maxOf(s, c * 42) else s
    }

    /** Sıradaki tek adımı oynar. */
    fun oyna() {
        if (o.durum != 0 || o.sira != p) return
        if (!o.yuzbir && o.gosterdi < 0 && o.goster(p) == null) return
        if (o.asama == CEK) { if (almali()) o.al(p) else o.cek(p); return }
        if (o.yuzbir) { if (indir()) return; atYuzbir() } else {
            val b = o.bitirenler(p)
            if (b.isNotEmpty() && o.bitir(p, b.first()) == null) return
            o.at(p, atilacak())
        }
    }

    private fun almali(): Boolean {
        val t = o.atilan[o.sol(p)].lastOrNull() ?: return false
        if (!o.alabilir(p)) return false
        if (o.yuzbir) {
            if (k.okey(t) && o.acti[p] == 0) return acilir(el + t)?.flatten()?.contains(t) == true
            if (o.acti[p] == 0) return acilir(el + t)?.flatten()?.contains(t) == true
            if (el.isEmpty()) return false
            if (o.islek(t) && el.size >= 1) return true
            if (o.acti[p] == 2) return el.any { k.cift(it, t) } && el.size > 1
            return k.enIyi(el + t, true).let { x -> x.any { t in it.taslar } && x.sumOf { it.taslar.size } < el.size + 1 }
        }
        if (o.zorluk == 0 && r.nextInt(3) == 0) return false
        if (k.okey(t)) return true
        val once = k.enIyi(el, false).sumOf { it.taslar.size }
        val sonra = k.enIyi(el + t, false).sumOf { it.taslar.size }
        val c = k.ciftler(el).size
        if (c >= 5 && c * 42 > seriDeger(el)) return k.ciftler(el + t).size > c
        return sonra > once
    }

    private fun acilir(l: List<Int>): List<List<Int>>? {
        val s = k.enIyi(l, true)
        if (s.sumOf { it.toplam } >= o.sinir) return birak(s, l.size)
        val c = k.ciftler(l)
        return if (c.size >= o.ciftSinir && c.size * 2 < l.size) c else null
    }

    /** Atılacak taş kalmıyorsa bir taş geri tutulur. */
    private fun birak(s: List<Per>, n: Int): List<List<Int>>? {
        if (s.sumOf { it.taslar.size } < n) return s.map { it.taslar }
        val uzun = s.firstOrNull { it.taslar.size > 3 } ?: return null
        val kis = if (uzun.tur == 'S') uzun.taslar.drop(1) else uzun.taslar.dropLast(1)
        val y = s.map { if (it === uzun) kis else it.taslar }
        return if (o.acti[p] != 0 || y.sumOf { k.coz(it)?.toplam ?: 0 } >= o.sinir) y else null
    }

    private fun indir(): Boolean {
        if (o.acti[p] == 0) {
            val a = acilir(el) ?: return false
            if (o.zorluk == 0 && o.alinan < 0 && r.nextInt(3) == 0) return false
            return o.ac(p, a) == null
        }
        if (el.size < 2) return false
        if (o.acti[p] == 1) { val s = k.enIyi(el, true); if (s.isNotEmpty()) { val b = birak(s, el.size); if (b != null && o.ac(p, b) == null) return true } }
        else { val c = k.ciftler(el).filter { it.none { t -> k.okey(t) } || el.size <= 4 }; if (c.isNotEmpty() && c.size * 2 < el.size && o.ac(p, c) == null) return true }
        // Okeyi işlemeden önce son taşa saklar: okey atarak bitmek ikiye katlar
        for (t in el.sortedBy { if (k.okey(it)) 1 else 0 }) {
            if (k.okey(t) && el.size > 2) continue
            for (i in o.masa.indices) if (o.isle(p, t, i) == null) return true
        }
        // Biri çiftle açtıysa seriyle açan da çiftlerini onun önüne bırakır
        if (o.acti[p] == 1 && o.ciftci(p) >= 0) { val c = k.ciftler(el.filter { !k.okey(it) }).let { if (it.size * 2 >= el.size) it.dropLast(1) else it }; if (c.isNotEmpty() && o.ac(p, c) == null) return true }
        return false
    }

    private fun atYuzbir() {
        if (o.alinan >= 0 && o.alinan in el) { o.geri(p); o.cek(p); return }
        if (el.size == 1) { o.at(p, el[0]); return }
        o.at(p, atilacak())
    }

    private fun atilacak(): Int {
        var aday = el.filter { !k.okey(it) }
        if (o.yuzbir) aday.filter { !o.islek(it) }.let { if (it.isNotEmpty()) aday = it }
        if (aday.isEmpty()) aday = el.toList()
        if (o.zorluk == 0 && r.nextInt(4) == 0) return aday.random(r)
        aday = aday.distinctBy { k.anahtar(it) }
        // Açmış oyuncu elini hafifletir; açmamış olan umutlu taşı tutar
        val acik = o.yuzbir && o.acti[p] != 0
        return aday.maxByOrNull { t ->
            var d = deger(el - t) * 4 + if (acik) k.sayi(t) * 10 else if (o.yuzbir) -k.sayi(t) else 0
            if (o.zorluk == 2 && !acik) { // sonrakinin işine yarama ihtimali: benzerleri atılmışsa güvenli
                val gorulen = o.atilan.flatMap { it } + o.masa.flatMap { it.taslar }
                d += gorulen.count { !k.okey(it) && (k.sayi(it) == k.sayi(t) || k.renk(it) == k.renk(t) && abs(k.sayi(it) - k.sayi(t)) <= 1) }
            }
            d
        }!!
    }
}
