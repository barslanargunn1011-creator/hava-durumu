package com.barslan.ankara

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Tek araç yolculuğu. Saatler servis dakikası ([Saat]). */
data class Bacak(val hat: String, val bin: Durak, val inis: Durak, val kalkis: Int, val canli: Boolean, val durakSayisi: Int, val sure: Int, val yon: String, val sonSefer: Int?, val digerleri: List<String> = emptyList()) {
    val varis get() = kalkis + sure
}

/** Yürü → bir veya iki araç → yürü. */
data class Secenek(val bacaklar: List<Bacak>, val yuruBas: Int, val yuruSon: Int, val aktarmaYuru: Int = 0, val aktarmaKesin: Boolean = true, val girBas: Giris? = null, val cikSon: Giris? = null) {
    val cikis get() = bacaklar.first().kalkis - yuruBas
    val varis get() = bacaklar.last().varis + yuruSon
    val sure get() = varis - cikis
    val bekleme get() = if (bacaklar.size == 2) bacaklar[1].kalkis - bacaklar[0].varis else 0
    /** Bu güzergâhla dönülebilecek son saat: ilk aracın son seferi. */
    val sonSefer get() = bacaklar.first().sonSefer
    val kimlik get() = bacaklar.joinToString("|") { "${it.hat}@${it.bin.no}>${it.inis.no}" }
}

data class Sonuc(val secenekler: List<Secenek>, val yuruyerek: Int?)

/**
 * Durakların saat çizelgesinden doğrudan ve tek aktarmalı yolculuk arar.
 * Yöntem github.com/byigitt/egomac TripPlanner'dan uyarlandı (MIT, THIRD_PARTY_LICENSE.txt).
 */
object Plan {
    private const val DURAK_CAP = 600
    private const val ISTASYON_CAP = 1500
    /** Yakında uygun sefer yoksa denenen uzak sınırlar. */
    private const val GENIS_DURAK = 1300
    private const val GENIS_ISTASYON = 2500
    private const val AKTARMA_HAT = 12
    private const val AYNI_AD_YURU = 3
    private const val ISTASYON_YURU = 4
    private const val AYNI_AD_CAP = 400
    private const val EN_COK_BEKLEME = 30
    private const val EN_COK_ONCEDEN = 120
    private const val AKTARMA_KAZANC = 5

    fun yuru(metre: Int) = max(1, ceil(metre * 1.3 / 80).toInt())

    class Girdi(val baslar: List<Durak>, val sonlar: List<Durak>, val rotalar: Map<String, List<HatDurak>>, val ilkHatlar: Set<String>, val sonHatlar: Set<String>, val baglar: Map<String, List<String>>)

    /** [zaman] null ise şimdi; canlı süreler yalnızca o zaman kullanılır. */
    suspend fun ara(bas: Nokta, son: Nokta, zaman: Int?): Sonuc {
        val s = ara(bas, son, zaman, false)
        return if (s.secenekler.isEmpty()) ara(bas, son, zaman, true) else s
    }

    private suspend fun ara(bas: Nokta, son: Nokta, zaman: Int?, genis: Boolean): Sonuc {
        val cap = if (genis) GENIS_ISTASYON else ISTASYON_CAP
        val uzak = bas.metre(son)
        val yuruyerek = if (uzak < 2000) yuru(uzak) else null
        val (b, girB) = girisli(Ego.yakin(bas, cap).filter { yurunur(it, genis) }, bas)
        val (s, girS) = girisli(Ego.yakin(son, cap).filter { yurunur(it, genis) }, son)
        val bh = yakinHatlar(b); val sh = yakinHatlar(s)
        val dogrudan = bh.filter { it in sh.toSet() }
        val ilk = (bh.take(AKTARMA_HAT) + bh.filter(::rayli)).toSet()
        val ikinci = (sh.take(AKTARMA_HAT) + sh.filter(::rayli)).toSet()
        val istenen = dogrudan.toSet() + ilk + ikinci
        val rotalar = Ego.rotalar(istenen)
        if (istenen.isNotEmpty() && rotalar.isEmpty()) throw java.io.IOException("Sefer saatleri alınamadı")
        val g = Girdi(b, s, rotalar, ilk, ikinci, Ego.baglar)
        val t = zaman ?: Saat.simdi()
        var l = hesapla(g, emptyMap(), t)
        if (zaman == null && l.isNotEmpty()) {
            val canli = Ego.gelislerHepsi(l.map { it.bacaklar[0].bin.no }.filter { !istasyonMu(it) }.toSet())
            l = hesapla(g, canli, Saat.simdi())
        }
        l = l.filter { x ->
            if (x.aktarmaKesin) return@filter true
            val p = Ego.konum(x.bacaklar[0].inis.no); val q = Ego.konum(x.bacaklar[1].bin.no)
            p != null && q != null && p.metre(q) <= AYNI_AD_CAP
        }.map { x -> x.copy(bacaklar = x.bacaklar.map { b -> b.copy(digerleri = digerleri(b, rotalar)) }) }.map { it.copy(girBas = girB[it.bacaklar.first().bin.no], cikSon = girS[it.bacaklar.last().inis.no]) }
        return Sonuc(l, yuruyerek)
    }

    /** Aynı iki durak arasında kullanılabilecek öbür hatlar, sıklığa göre. */
    fun digerleri(b: Bacak, rotalar: Map<String, List<HatDurak>>): List<String> = rotalar.filter { (h, r) ->
        h != b.hat && r.indexOfFirst { it.no == b.bin.no }.let { i -> i >= 0 && r.drop(i + 1).any { it.no == b.inis.no } && r[i].saatler.any { it in b.kalkis - 15..b.kalkis + 45 } }
    }.entries.sortedByDescending { (_, r) -> r.first { it.no == b.bin.no }.saatler.size }.map { it.key }.take(3)

    private fun yurunur(d: Durak, genis: Boolean) = (d.mesafe ?: Int.MAX_VALUE) <=
        if (d.istasyon) (if (genis) GENIS_ISTASYON else ISTASYON_CAP) else if (genis) GENIS_DURAK else DURAK_CAP

    /** İstasyona uzaklık, en yakın girişine göre ölçülür. */
    private fun girisli(l: List<Durak>, n: Nokta): Pair<List<Durak>, Map<String, Giris>> {
        val g = HashMap<String, Giris>()
        val y = l.map { d ->
            val e = Ego.girisler[d.no]?.minByOrNull { it.nokta.metre(n) } ?: return@map d
            g[d.no] = e; d.copy(mesafe = e.nokta.metre(n))
        }
        return y to g
    }

    private fun yakinHatlar(l: List<Durak>) = l.sortedBy { it.mesafe ?: Int.MAX_VALUE }.flatMap { it.hatlar }.distinct()

    private val sira = compareBy<Secenek>({ it.varis }, { it.bacaklar.size }, { -it.cikis }, { it.kimlik })

    /** Ağa çıkmaz; bütün veri dışarıdan gelir. */
    fun hesapla(g: Girdi, canli: Map<String, List<Gelis>>, simdi: Int): List<Secenek> {
        val r = g.rotalar.mapValues { Dizin(it.value) }
        val d = dogrudan(g, r, canli, simdi)
        val enIyi = d.firstOrNull()?.varis ?: Int.MAX_VALUE
        val a = aktarmali(g, r, canli, simdi).filter { it.varis + AKTARMA_KAZANC <= enIyi }.take(3)
        return (d + a).sortedWith(sira).take(6)
    }

    private fun dogrudan(g: Girdi, r: Map<String, Dizin>, canli: Map<String, List<Gelis>>, simdi: Int): List<Secenek> {
        val iyi = HashMap<String, Secenek>()
        for ((hat, rota) in r) for (bin in g.baslar) {
            if (hat !in bin.hatlar) continue
            val y = yuru(bin.mesafe ?: 0)
            for (bi in rota.yer[bin.no].orEmpty()) {
                val (kalkis, c) = kalkis(hat, rota.d[bi], canli[bin.no], y, simdi) ?: continue
                for (inis in g.sonlar) {
                    if (hat !in inis.hatlar) continue
                    val ii = rota.sonraki(inis.no, bi) ?: continue
                    koy(iyi, hat, Secenek(listOf(bacak(hat, rota, bi, ii, bin, inis, kalkis, c)), y, yuru(inis.mesafe ?: 0)))
                }
            }
        }
        return iyi.values.sortedWith(sira)
    }

    private fun aktarmali(g: Girdi, r: Map<String, Dizin>, canli: Map<String, List<Gelis>>, simdi: Int): List<Secenek> {
        val iyi = HashMap<String, Secenek>()
        val ikinciler = r.filterKeys { it in g.sonHatlar }
        for ((h1, r1) in r) {
            if (h1 !in g.ilkHatlar) continue
            for (bin in g.baslar) {
                if (h1 !in bin.hatlar) continue
                val y = yuru(bin.mesafe ?: 0)
                for (bi in r1.yer[bin.no].orEmpty()) {
                    val (kalkis, c) = kalkis(h1, r1.d[bi], canli[bin.no], y, simdi) ?: continue
                    for (ai in bi + 1 until r1.d.size) {
                        val ad = r1.d[ai]
                        var b1: Bacak? = null
                        for ((h2, r2) in ikinciler) {
                            // Aynı hattın öbür yönüne "aktarma" anlamsız
                            if (hatAdi(h2) == hatAdi(h1)) continue
                            val (ci, cy, kesin) = r2.gecis(ad, g.baglar) ?: continue
                            for (inis in g.sonlar) {
                                if (h2 !in inis.hatlar) continue
                                val ii = r2.sonraki(inis.no, ci) ?: continue
                                val x = b1 ?: bacak(h1, r1, bi, ai, bin, Durak(ad.no, ad.ad), kalkis, c).also { b1 = it }
                                val hazir = x.varis + 2 + cy
                                val cd = r2.d[ci]
                                val k2 = cd.saatler.firstOrNull { it >= hazir } ?: continue
                                if (k2 - hazir > EN_COK_BEKLEME) continue
                                val b2 = bacak(h2, r2, ci, ii, Durak(cd.no, cd.ad), inis, k2, false)
                                koy(iyi, "$h1>$h2", Secenek(listOf(x, b2), y, yuru(inis.mesafe ?: 0), cy, kesin))
                            }
                        }
                    }
                }
            }
        }
        return iyi.values.sortedWith(sira)
    }

    private fun koy(m: HashMap<String, Secenek>, k: String, s: Secenek) {
        val e = m[k]
        if (e == null || s.varis < e.varis || (s.varis == e.varis && s.yuruBas + s.yuruSon + s.aktarmaYuru < e.yuruBas + e.yuruSon + e.aktarmaYuru)) m[k] = s
    }

    private fun bacak(hat: String, r: Dizin, b: Int, i: Int, bin: Durak, inis: Durak, kalkis: Int, canli: Boolean) =
        Bacak(hat, bin, inis, kalkis, canli, i - b, surus(r, b, i, kalkis), r.d.last().ad, r.d[b].saatler.lastOrNull())

    /** Durağa yürüdükten sonra yetişilecek ilk araç: yoldaysa canlı, değilse çizelge. */
    private fun kalkis(hat: String, d: HatDurak, canli: List<Gelis>?, y: Int, simdi: Int): Pair<Int, Boolean>? {
        canli?.firstOrNull { it.hat == hat }?.otobusler?.firstOrNull { it.saniye >= y * 60 }?.let { return simdi + it.saniye / 60 to true }
        val k = d.saatler.firstOrNull { it >= simdi + y } ?: return null
        return if (k - simdi <= EN_COK_ONCEDEN) k to false else null
    }

    /**
     * Aynı aracı durak durak izler: her durakta, öncekinden sonraki ilk geçiş. Biniş ile inişi doğrudan karşılaştırmak
     * sık seferli hatlarda öndeki aracın saatini verirdi. Çizelgede 4 dakikadan uzun boşluk varsa 1,2 dakika/durak alınır.
     */
    private fun surus(r: Dizin, b: Int, i: Int, kalkis: Int): Int {
        var t = kalkis.toDouble()
        for (j in b + 1..i) {
            val s = r.d[j].saatler.firstOrNull { it >= t }
            t = if (s != null && s - t <= 4) s.toDouble() else t + 1.2
        }
        return max(1, (t - kalkis).roundToInt())
    }

    private class Dizin(val d: List<HatDurak>) {
        val yer = d.indices.groupBy { d[it].no }
        val adla = d.indices.groupBy { d[it].ad }
        fun sonraki(no: String, i: Int) = yer[no]?.firstOrNull { it > i }
        /** Bu hatta geçilebilecek yer: aynı durak, aynı adlı durak ya da istasyonun yanındaki durak. */
        fun gecis(s: HatDurak, bag: Map<String, List<String>>): Triple<Int, Int, Boolean>? {
            yer[s.no]?.let { return Triple(it[0], 0, true) }
            adla[s.ad]?.let { return Triple(it[0], AYNI_AD_YURU, false) }
            for (k in bag[s.no].orEmpty()) yer[k]?.let { return Triple(it[0], ISTASYON_YURU, true) }
            return null
        }
    }
}
