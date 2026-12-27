package com.barslan.okey

import kotlin.random.Random

const val CEK = 0
const val AT = 1
/** Kimse bitiremezse 101 eli en geç bu kadar atıştan sonraki ilk taş bitiminde kapanır. */
const val EN_COK_TUR = 300
/** 101 Okey Plus kuralı: bir sırada aynı pere en çok bu kadar taş işlenir (okey almak sayılmaz). */
const val EN_COK_ISLE = 2

/** Masanın tamamı. Bütün hamleler buradan geçer; geçersiz hamle null dışında bir açıklama döndürür, durumu değiştirmez. */
class Oyun(val yuzbir: Boolean, val esli: Boolean, val elSayisi: Int, val katlamali: Boolean, val zorluk: Int, val adlar: Array<String>, val bot: BooleanArray) {
    val puan = IntArray(4) { if (yuzbir) 0 else 20 }
    var elNo = 0
    var bas = 0
    var kural = Kural(0, yuzbir)
    val eller = Array(4) { ArrayList<Int>() }
    var deste = ArrayList<Int>()
    val atilan = Array(4) { ArrayList<Int>() }
    var sira = 0
    var asama = CEK
    /** 0 açmadı, 1 seri açtı, 2 çift açtı */
    val acti = IntArray(4)
    val acisTuru = IntArray(4) { -1 }
    val masa = ArrayList<Per>()
    /** Bu sırada hangi pere kaç taş işlendi; sıra değişince sıfırlanır. */
    val islenen = HashMap<Int, Int>()
    var alinan = -1
    val ceza = IntArray(4)
    var sinir = 101
    var ciftSinir = 5
    var tur = 0
    var gosterdi = -1
    /** 0 oynanıyor, 1 el bitti, 2 oyun bitti */
    var durum = 0
    var bitiren = -1
    var bitisSekli = ""
    val elPuan = IntArray(4)
    var haber = ""
    var no = 0

    val gosterge get() = kural.gosterge
    fun sol(p: Int) = (p + 3) % 4
    fun es(a: Int, b: Int) = a != b && esli && (a + b) % 2 == 0

    fun dagit(r: Random = Random.Default) {
        if (elNo > 0) bas = (bas + 1) % 4 else bas = r.nextInt(4)
        elNo++
        val t = (0..105).shuffled(r).toMutableList()
        val gi = t.indexOfFirst { it < SAHTE }
        kural = Kural(t.removeAt(gi), yuzbir)
        val n = if (yuzbir) 21 else 14
        for (p in 0..3) { eller[p].clear(); repeat(n + if (p == bas) 1 else 0) { eller[p].add(t.removeAt(t.size - 1)) }; atilan[p].clear(); acti[p] = 0; acisTuru[p] = -1; ceza[p] = 0; elPuan[p] = 0 }
        deste = ArrayList(t)
        masa.clear(); islenen.clear(); alinan = -1; sinir = 101; ciftSinir = 5; tur = 0; gosterdi = -1; durum = 0; bitiren = -1; bitisSekli = ""
        sira = bas; asama = AT; haber = "${adlar[bas]} başlıyor"; no++
    }

    private fun sirada(p: Int, a: Int) = when { durum != 0 -> "El bitti"; p != sira -> "Sıra sende değil"; a != asama -> if (asama == CEK) "Önce taş çek" else "Taş çektin, şimdi at"; else -> null }

    fun cek(p: Int): String? {
        sirada(p, CEK)?.let { return it }
        if (deste.isEmpty()) return "Ortada taş kalmadı"
        eller[p].add(deste.removeAt(deste.size - 1)); asama = AT; alinan = -1; haber = "${adlar[p]} ortadan çekti"; no++
        return null
    }

    /** 101'de soldan taş almak için el açılmış olmalı. */
    fun alabilir(p: Int) = !yuzbir || acti[p] != 0
    fun al(p: Int): String? {
        sirada(p, CEK)?.let { return it }
        if (!alabilir(p)) return "Soldan taş almak için önce elini açmalısın"
        val t = atilan[sol(p)].removeLastOrNull() ?: return "Alınacak taş yok"
        eller[p].add(t); asama = AT; alinan = t; haber = "${adlar[p]} yandan aldı"; no++
        return null
    }

    /** 101'de yandan alınan taş kullanılmadıysa geri konabilir. */
    fun geri(p: Int): String? {
        sirada(p, AT)?.let { return it }
        if (!yuzbir || alinan < 0 || alinan !in eller[p]) return "Geri konacak taş yok"
        eller[p].remove(alinan); atilan[sol(p)].add(alinan); alinan = -1; asama = CEK; haber = "${adlar[p]} taşı geri koydu"; no++
        return null
    }

    fun okeyAlir(t: Int) = masa.any { kural.degis(it, t) != null }
    fun islek(t: Int) = masa.any { kural.ekle(it, t) != null } || okeyAlir(t)

    fun at(p: Int, t: Int): String? {
        sirada(p, AT)?.let { return it }
        if (t !in eller[p]) return "Bu taş sende değil"
        if (yuzbir && alinan >= 0 && alinan in eller[p]) return "Yandan aldığın taşı kullan ya da geri koy"
        eller[p].remove(t); atilan[p].add(t); alinan = -1; islenen.clear()
        haber = "${adlar[p]} taş attı"
        if (yuzbir && eller[p].isEmpty()) { no++; bitir101(p, t); return null }
        if (yuzbir) {
            if (kural.okey(t)) { ceza[p] += 101; haber = "${adlar[p]} okey attı: 101 ceza" }
            else if (islek(t)) { ceza[p] += 101; haber = "${adlar[p]} işlek taş attı: 101 ceza" }
        }
        no++
        if (deste.isEmpty() && yuzbir && tur < EN_COK_TUR) karistir()
        if (deste.isEmpty()) { if (yuzbir) bitir101(-1, -1) else { elSonu(-1, "Taş bitti, el berabere") }; return null }
        sira = (p + 1) % 4; asama = CEK; tur++
        return null
    }

    /** 101'de ortadaki taş bitince el kapanmaz: herkesin son attığı kalır, alttakiler karışıp yeniden ortaya konur. */
    private fun karistir() {
        val t = ArrayList<Int>()
        for (a in atilan) while (a.size > 1) t.add(a.removeAt(0))
        if (t.isEmpty()) return
        deste = ArrayList(t.shuffled()); haber = "Taşlar karıştırıldı, oyun sürüyor"
    }

    // ---- 101 ----
    /** Seriyle açan, çiftlerini çiftle açmış birinin önüne işler; öyle biri yoksa -1. Eşi varsa önce o. */
    fun ciftci(p: Int) = (0..3).filter { it != p && acti[it] == 2 }.let { l -> l.firstOrNull { es(it, p) } ?: l.firstOrNull() ?: -1 }
    fun ac(p: Int, gruplar: List<List<Int>>): String? {
        sirada(p, AT)?.let { return it }
        if (!yuzbir) return "Okeyde el açılmaz"
        val hep = gruplar.flatten()
        if (gruplar.isEmpty() || hep.distinct().size != hep.size || !eller[p].containsAll(hep)) return "Geçersiz per"
        if (eller[p].size - hep.size < 1) return "Atmak için bir taş kalmalı"
        val cift = gruplar.all { it.size == 2 }
        val perler: List<Per> = if (cift) {
            if (acti[p] == 1 && ciftci(p) < 0) return "Seri açtın. Çift işlemek için birinin çiftle açması gerekir"
            if (gruplar.any { !kural.cift(it[0], it[1]) }) return "Çiftler aynı olmalı"
            if (acti[p] == 0 && gruplar.size < ciftSinir) return "En az $ciftSinir çift gerekiyor"
            gruplar.map { Per('C', it, 0, 0, if (acti[p] == 1) ciftci(p) else p) }
        } else {
            if (acti[p] == 2) return "Çift açtın, seri indiremezsin"
            val l = gruplar.map { kural.coz(it)?.copy(sahip = p) ?: return "Geçersiz per" }
            if (acti[p] == 0 && l.sumOf { it.toplam } < sinir) return "En az $sinir sayı gerekiyor, sende ${l.sumOf { it.toplam }}"
            l
        }
        if (acti[p] == 0 && alinan >= 0 && alinan !in hep) return "Yandan aldığın taşı kullanmalısın"
        eller[p].removeAll(hep.toSet()); masa.addAll(perler)
        if (acti[p] == 0) {
            acti[p] = if (cift) 2 else 1; acisTuru[p] = tur
            val s = perler.sumOf { it.toplam }
            haber = if (cift) "${adlar[p]} ${perler.size} çiftle açtı" else "${adlar[p]} $s ile açtı"
            if (katlamali) { if (cift) ciftSinir = perler.size + 1 else sinir = s + 1 }
        } else haber = "${adlar[p]} ${if (cift && acti[p] == 1) "çift işledi" else "per indirdi"}"
        if (alinan !in eller[p]) alinan = -1
        no++
        return null
    }

    fun isle(p: Int, t: Int, hangi: Int): String? {
        sirada(p, AT)?.let { return it }
        if (acti[p] == 0) return "Önce elini açmalısın"
        if (t !in eller[p]) return "Bu taş sende değil"
        masa.getOrNull(hangi)?.let { kural.degis(it, t) }?.let { (y, ok) ->
            masa[hangi] = y; eller[p].remove(t); eller[p].add(ok); if (alinan == t) alinan = -1
            haber = "${adlar[p]} yerdeki okeyi aldı"; no++
            return null
        }
        if (eller[p].size < 2) return "Son taşını atarak bitir"
        val y = masa.getOrNull(hangi)?.let { kural.ekle(it, t) } ?: return "Bu taş buraya uymuyor"
        if ((islenen[hangi] ?: 0) >= EN_COK_ISLE) return "Bir sırada aynı pere en çok $EN_COK_ISLE taş işlenir"
        islenen[hangi] = (islenen[hangi] ?: 0) + 1
        masa[hangi] = y; eller[p].remove(t); if (alinan == t) alinan = -1
        haber = "${adlar[p]} taş işledi"; no++
        return null
    }

    /** Kendiliğinden işlenecek taş ve per; yoksa null. [koru]: ıstakada per oluşturan taşlar. Önce yerdeki okeyi alan, sonra büyük taş; okeyin kendisi hiç gitmez. */
    fun otoIsle(p: Int, koru: Set<Int>): Pair<Int, Int>? {
        if (!yuzbir || durum != 0 || p != sira || asama != AT || acti[p] == 0) return null
        val l = eller[p].filter { it >= 0 && it !in koru && !kural.okey(it) }.sortedByDescending { kural.sayi(it) }
        for (t in l) masa.indexOfFirst { kural.degis(it, t) != null }.let { if (it >= 0) return t to it }
        if (eller[p].size < 2) return null
        for (t in l) masa.indices.firstOrNull { (islenen[it] ?: 0) < EN_COK_ISLE && kural.ekle(masa[it], t) != null }?.let { return t to it }
        return null
    }

    private fun bitir101(p: Int, sonTas: Int) {
        var kat = 1
        val ek = ArrayList<String>()
        if (p >= 0) {
            if (kural.okey(sonTas)) { kat *= 2; ek.add("okey atarak") }
            if (acti[p] == 2) { kat *= 2; ek.add("çiftten") }
            if (acisTuru[p] == tur) { kat *= 2; ek.add("elden") }
        }
        for (q in 0..3) {
            val kalan = eller[q].sumOf { if (kural.okey(it)) 101 else kural.sayi(it) }
            elPuan[q] = ceza[q] + when {
                q == p -> -101 * kat
                p >= 0 && es(p, q) -> 0
                acti[q] == 0 -> 202 * kat
                acti[q] == 2 -> kalan * 2 * kat
                else -> kalan * kat
            }
        }
        elSonu(p, if (p < 0) "Taş bitti" else "${adlar[p]} ${if (ek.isEmpty()) "" else ek.joinToString(" ") + " "}bitti")
    }

    // ---- okey ----
    fun goster(p: Int): String? {
        if (yuzbir || durum != 0 || gosterdi >= 0) return "Gösterge gösterilemez"
        if (p != sira || tur >= 4) return "Göstergeyi ilk sıranda gösterebilirsin"
        if (tur > 0 && asama != CEK) return "Göstergeyi taş çekmeden göstermelisin"
        if (eller[p].none { it < SAHTE && it % 52 == gosterge % 52 }) return "Gösterge sende değil"
        gosterdi = p; for (q in 0..3) if (q != p && !es(p, q)) puan[q] -= 1
        haber = "${adlar[p]} göstergeyi gösterdi"; no++
        return null
    }

    fun tamam(el: List<Int>) = kural.enIyi(el, false).sumOf { it.taslar.size } == el.size
    fun yediCift(el: List<Int>) = kural.ciftler(el).size == 7

    /** Atılınca elin bittiği taşlar (okey önce). */
    fun bitirenler(p: Int): List<Int> = if (yuzbir || eller[p].size != 15) emptyList() else
        eller[p].distinctBy { if (kural.okey(it)) -1 else kural.anahtar(it) }.filter { t -> val k = eller[p] - t; yediCift(k) || tamam(k) }.sortedByDescending { kural.okey(it) }

    fun bitir(p: Int, t: Int): String? {
        sirada(p, AT)?.let { return it }
        if (yuzbir || t !in eller[p] || eller[p].size != 15) return "Bitiremezsin"
        val k = eller[p] - t
        val cift = yediCift(k)
        if (!cift && !tamam(k)) return "Elin tamam değil"
        eller[p].remove(t); atilan[p].add(t)
        var d = 2
        if (kural.okey(t)) d *= 2
        if (cift) d *= 2
        for (q in 0..3) if (q != p && !es(p, q)) { elPuan[q] = -d; puan[q] -= d }
        elSonu(p, "${adlar[p]} ${if (kural.okey(t)) "okey atarak " else ""}${if (cift) "çiftten " else ""}bitti")
        return null
    }

    private fun elSonu(p: Int, s: String) {
        bitiren = p; bitisSekli = s; haber = s
        if (yuzbir) for (q in 0..3) puan[q] += elPuan[q]
        durum = if (if (yuzbir) elNo >= elSayisi else puan.any { it <= 0 }) 2 else 1
        no++
    }

    fun takimPuan(p: Int) = if (esli) (if (yuzbir) puan[p] + puan[(p + 2) % 4] else minOf(puan[p], puan[(p + 2) % 4])) else puan[p]
    fun kazananlar(): List<Int> { val e = if (yuzbir) (0..3).minOf { takimPuan(it) } else (0..3).maxOf { takimPuan(it) }; return (0..3).filter { takimPuan(it) == e } }

    // ---- yazıya çevirme (kayıt ve Wi-Fi) ----
    /** [kim] verilirse yalnızca onun gördükleri: diğer eller ve deste gizli. */
    fun yaz(kim: Int = -1): String {
        fun l(x: Iterable<Int>) = x.joinToString(",")
        fun giz(x: List<Int>, a: Boolean) = if (a) l(x) else l(x.map { -1 })
        val acikEl = kim < 0 || durum != 0
        return listOf("1", if (yuzbir) "1" else "0", if (esli) "1" else "0", "$elSayisi", if (katlamali) "1" else "0", "$zorluk",
            adlar.joinToString("\t") { it.replace(Regex("[\t|\n\r]"), " ") }, l(bot.map { if (it) 1 else 0 }), l(puan.asIterable()), "$elNo", "$bas", "$gosterge",
            (0..3).joinToString("/") { giz(eller[it], acikEl || it == kim) }, giz(deste, kim < 0), atilan.joinToString("/") { l(it) }, "$sira", "$asama",
            l(acti.asIterable()), l(acisTuru.asIterable()), masa.joinToString("/") { "${it.tur}:${it.renk}:${it.bas}:${it.sahip}:${l(it.taslar)}" }, "$alinan", l(ceza.asIterable()),
            "$sinir", "$ciftSinir", "$tur", "$gosterdi", "$durum", "$bitiren", bitisSekli.replace("|", " "), l(elPuan.asIterable()), haber.replace("|", " "), "$no", islenen.entries.joinToString(",") { "${it.key}:${it.value}" }).joinToString("|")
    }

    companion object {
        fun oku(s: String): Oyun? = runCatching {
            val a = s.split("|")
            fun l(x: String) = if (x.isEmpty()) emptyList() else x.split(",").map { it.toInt() }
            fun d(x: String, h: IntArray) = l(x).also { require(it.size == 4) }.forEachIndexed { i, v -> h[i] = v }
            fun taslar(x: String) = l(x).also { y -> require(y.all { it in -1..105 }) }
            require(a.size in 32..33 && a[0] == "1")
            val o = Oyun(a[1] == "1", a[2] == "1", a[3].toInt(), a[4] == "1", a[5].toInt(), a[6].split("\t").also { require(it.size == 4) }.toTypedArray(), l(a[7]).map { it == 1 }.toBooleanArray().also { require(it.size == 4) })
            d(a[8], o.puan); o.elNo = a[9].toInt(); o.bas = a[10].toInt(); o.kural = Kural(a[11].toInt().also { require(it in 0..103) }, o.yuzbir)
            a[12].split("/").also { require(it.size == 4) }.forEachIndexed { i, x -> o.eller[i].addAll(taslar(x)) }
            o.deste = ArrayList(taslar(a[13]))
            a[14].split("/").also { require(it.size == 4) }.forEachIndexed { i, x -> o.atilan[i].addAll(taslar(x)) }
            o.sira = a[15].toInt().also { require(it in 0..3) }; o.asama = a[16].toInt(); d(a[17], o.acti); d(a[18], o.acisTuru)
            if (a[19].isNotEmpty()) a[19].split("/").forEach { x -> val y = x.split(":"); o.masa.add(Per(y[0][0], taslar(y[4]), y[1].toInt(), y[2].toInt(), y[3].toInt())) }
            o.alinan = a[20].toInt(); d(a[21], o.ceza); o.sinir = a[22].toInt(); o.ciftSinir = a[23].toInt(); o.tur = a[24].toInt(); o.gosterdi = a[25].toInt()
            o.durum = a[26].toInt(); o.bitiren = a[27].toInt(); o.bitisSekli = a[28]; d(a[29], o.elPuan); o.haber = a[30]; o.no = a[31].toInt()
            a.getOrNull(32)?.takeIf { it.isNotEmpty() }?.split(",")?.forEach { x -> o.islenen[x.substringBefore(':').toInt()] = x.substringAfter(':').toInt() }
            o
        }.getOrNull()
    }
}
