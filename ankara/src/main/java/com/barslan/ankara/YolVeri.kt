package com.barslan.ankara

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

val YURU_RENK = Color(0xFF8A94A6)

/** Bir yolculuğun durakları ve yürüyüş yolları; rota listesi ile ayrıntı ekranı aynı veriyi kullanır. */
class YolVeri {
    var bacaklar by mutableStateOf<List<TakipBacak>?>(null)
    var yuru by mutableStateOf<Map<Int, YuruYol>>(emptyMap())
    /** Otobüs bacaklarının yol üstündeki izi; gelene kadar duraklar düz birleştirilir. */
    var sekil by mutableStateOf<Map<Int, List<Nokta>>>(emptyMap())
    private var tamam = false

    suspend fun yukle(y: Sayfa.YolS) {
        if (tamam) return
        val s = y.s
        val k = s.bacaklar.map { b ->
            val r = denet { Ego.rota(b.hat) }.orEmpty()
            val j = r.indices.firstOrNull { it >= b.durakSayisi && r[it].no == b.inis.no && r[it - b.durakSayisi].no == b.bin.no }
            b to if (j == null) emptyList() else r.subList(j - b.durakSayisi, j + 1)
        }
        fun yaz() { bacaklar = k.map { (b, l) ->
            TakipBacak(b, if (l.isEmpty()) listOf(b.bin.ad to b.bin.nokta, b.inis.ad to b.inis.nokta) else l.map { it.ad to Ego.bilinenKonum(it.no) }) } }
        yaz()
        for ((_, l) in k) if (l.isNotEmpty()) Ego.konumlariTamamla(l, ::yaz)
        yaz()
        // Yürüyüşler: baştan ilk durağa, aktarma, son duraktan hedefe
        val t = bacaklar.orEmpty()
        val u = buildList {
            add(Triple(0, y.bas.nokta, s.girBas?.nokta ?: t.first().duraklar.first().second))
            for (i in 1 until t.size) if (s.aktarmaYuru > 0) t[i - 1].duraklar.last().second?.let { a -> add(Triple(i, a, t[i].duraklar.first().second)) }
            (s.cikSon?.nokta ?: t.last().duraklar.last().second)?.let { a -> add(Triple(t.size, a, y.son.nokta)) }
        }
        var eksik = k.any { it.second.isEmpty() }
        for ((i, a, b) in u) if (b != null && a.metre(b) > 25) Yuruyus.al(a, b)?.let { yuru = yuru + (i to it) } ?: run { eksik = true }
        t.forEachIndexed { i, x -> if (!rayli(x.b.hat) && i !in sekil) YolSekli.al(x.duraklar.mapNotNull { it.second })?.let { sekil = sekil + (i to it) } ?: run { eksik = true } }
        tamam = !eksik
    }

    companion object {
        private val bellek = object : LinkedHashMap<Sayfa.YolS, YolVeri>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<Sayfa.YolS, YolVeri>?) = size > 12 }
        fun al(y: Sayfa.YolS): YolVeri = bellek.getOrPut(y) { YolVeri() }
    }
}

fun yolCizgileri(y: Sayfa.YolS, b: List<TakipBacak>?, yuru: Map<Int, YuruYol>, sekil: Map<Int, List<Nokta>> = emptyMap()): List<Cizgi> {
    val l = b.orEmpty().map { t -> Cizgi(t.duraklar.mapNotNull { it.second }, hatRengi(t.b.hat)) }
    val uc = listOf(y.bas.nokta) + l.flatMap { listOfNotNull(it.noktalar.firstOrNull(), it.noktalar.lastOrNull()) } + y.son.nokta
    return l.mapIndexed { i, z -> sekil[i]?.let { z.copy(noktalar = it) } ?: z } + uc.chunked(2).mapIndexedNotNull { i, x -> (yuru[i]?.noktalar ?: x.takeIf { it.size == 2 })?.let { Cizgi(it, YURU_RENK, kesikli = true) } }
}

fun yolIsaretleri(y: Sayfa.YolS, b: List<TakipBacak>?): List<Isaret> =
    listOf(Isaret(y.son.nokta, Color(0xFF30B158), y.son.ad.substringBefore(',').take(28), buyuk = true)) + b.orEmpty().flatMap { t ->
        val tr = turu(t.b.hat)
        listOfNotNull(t.duraklar.first().second?.let { Isaret(it, tr.c, t.b.bin.ad, true, tr) }, t.duraklar.last().second?.let { Isaret(it, tr.c, t.b.inis.ad, false, tr) })
    }
