package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Takımın oynadığı maçların skorlarından telefonda hesaplanan istatistikler. [l] yeniden eskiye sıralı, biten maçlar. */
class SezonHesap(private val l: List<Mac>, private val id: Int) {
    val mac = l.size
    private fun yuzde(f: (Mac) -> Boolean): Int = if (mac == 0) 0 else Math.round(l.count(f) * 100f / mac)
    private fun ort(f: (Mac) -> Int): Double = if (mac == 0) 0.0 else l.sumOf(f).toDouble() / mac
    private fun at(x: Mac): Int = Kiyas.gol(x, id)
    private fun ye(x: Mac): Int = Kiyas.yenen(x, id)
    val g: Int = l.count { Kiyas.harf(it, id) == "W" }
    val b: Int = l.count { Kiyas.harf(it, id) == "D" }
    val m: Int = mac - g - b
    val atilan: Double = ort { at(it) }
    val yenen: Double = ort { ye(it) }
    val puan: Double = if (mac == 0) 0.0 else (g * 3 + b).toDouble() / mac
    // İlk yarı skoru yazılmamış maçlar bu hesaba girmez
    private val iy = l.filter { it.iyEv != null && it.iyDep != null }
    val iyVar = iy.isNotEmpty(); val iyGol = if (iy.isEmpty()) 0.0 else iy.sumOf { it.iyEv!! + it.iyDep!! }.toDouble() / iy.size
    val yuzdeler: List<Pair<String, Int>> = listOf("Galibiyet" to yuzde { at(it) > ye(it) }, "1,5 üst" to yuzde { at(it) + ye(it) > 1 }, "2,5 üst" to yuzde { at(it) + ye(it) > 2 }, "3,5 üst" to yuzde { at(it) + ye(it) > 3 }, "İki takım da gol attı" to yuzde { at(it) > 0 && ye(it) > 0 }, "Gol yemedi" to yuzde { ye(it) == 0 }, "Gol atamadı" to yuzde { at(it) == 0 })
    val seriler: List<String> = listOf("galip" to l.takeWhile { at(it) > ye(it) }.size, "yenilmiyor" to l.takeWhile { at(it) >= ye(it) }.size, "kazanamıyor" to l.takeWhile { at(it) <= ye(it) }.size, "gol atıyor" to l.takeWhile { at(it) > 0 }.size, "gol yemiyor" to l.takeWhile { ye(it) == 0 }.size)
        .filter { it.second >= 3 }.let { s -> if (s.any { it.first == "galip" }) s.filter { it.first != "yenilmiyor" } else s }.map { (a, n) -> if (a == "galip") "$n maçtır kazanıyor" else "$n maçtır $a" }
    val enFarkli: Mac? = l.filter { at(it) > ye(it) }.maxByOrNull { (at(it) - ye(it)) * 100 + at(it) }
    val enAgir: Mac? = l.filter { at(it) < ye(it) }.maxByOrNull { (ye(it) - at(it)) * 100 + ye(it) }
}
private fun s1(d: Double) = "%.2f".format(TR, d)

@Composable
fun SezonKarnesi(l: List<Mac>, id: Int) { val r = R_; var yer by rememberSaveable { mutableIntStateOf(0) }
    val h = remember(l, yer) { SezonHesap(l.filter { yer == 0 || (yer == 1) == (it.ev.id == id) }, id) }
    if (l.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Sekmeler(listOf("Genel", "İç saha", "Deplasman"), yer) { yer = it }
        if (h.mac == 0) { Bos("Maç yok."); return@Column }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("${h.mac}" to "Maç", "${h.g}" to "Galibiyet", "${h.b}" to "Beraberlik", "${h.m}" to "Mağlubiyet").forEach { (v, a) -> Sayi(v, a) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (listOf(s1(h.atilan) to "Attığı gol", s1(h.yenen) to "Yediği gol", s1(h.puan) to "Puan") + if (h.iyVar) listOf(s1(h.iyGol) to "İY toplam gol") else emptyList()).forEach { (v, a) -> Sayi(v, a) } }
        Yazi("Alttaki sıra maç başına ortalamadır.", Modifier.padding(horizontal = 6.dp), r.soluk, 11.sp)
        Column(Modifier.kart(r).padding(16.dp, 8.dp)) { h.yuzdeler.forEach { (a, v) -> Column(Modifier.padding(vertical = 7.dp)) { Row { Yazi(a, Modifier.weight(1f), boy = 14.sp); Yazi("%$v", boy = 14.sp, kalin = FontWeight.ExtraBold) }; Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(7.dp).clip(CircleShape).background(r.kart2)) { Box(Modifier.fillMaxHeight().fillMaxWidth(v / 100f).clip(CircleShape).background(r.vurgu)) } } } }
        val alt = h.seriler + listOfNotNull(h.enFarkli?.let { "En farklı galibiyet: ${skor(it)}" }, h.enAgir?.let { "En ağır yenilgi: ${skor(it)}" })
        if (alt.isNotEmpty()) Column(Modifier.kart(r).padding(16.dp, 6.dp)) { alt.forEachIndexed { i, t -> if (i > 0) Cizgi(); Yazi(t, Modifier.padding(vertical = 9.dp), boy = 14.sp, satir = 2) } }
    }
}
private fun skor(m: Mac) = "${m.ev.ad} ${m.skorEv}-${m.skorDep} ${m.dep.ad}"

@Composable
private fun RowScope.Sayi(v: String, a: String) = Column(Modifier.weight(1f).kart(R_, 16.dp).padding(4.dp, 11.dp), horizontalAlignment = Alignment.CenterHorizontally) { Yazi(v, boy = 19.sp, kalin = FontWeight.ExtraBold); Yazi(a, renk = R_.soluk, boy = 11.sp, hiza = TextAlign.Center) }

/** İki takımın sezon ortalamaları yan yana. */
@Composable
fun SezonKiyas(a: SezonHesap, b: SezonHesap) { val r = R_
    if (a.mac == 0 || b.mac == 0) return
    Column(Modifier.kart(r).padding(16.dp, 12.dp)) {
        Yazi("Bu sezon", boy = 15.sp, kalin = FontWeight.Bold); Yazi("${a.mac} ve ${b.mac} resmî maçtan hesaplandı", renk = r.soluk, boy = 11.sp)
        (listOf(Triple("Maç başı attığı gol", s1(a.atilan), s1(b.atilan)), Triple("Maç başı yediği gol", s1(a.yenen), s1(b.yenen)), Triple("Maç başı puan", s1(a.puan), s1(b.puan))) + a.yuzdeler.mapIndexed { i, (ad, v) -> Triple(ad, "%$v", "%${b.yuzdeler[i].second}") }).forEach { (ad, x, y) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(x, Modifier.width(60.dp), boy = 15.sp, kalin = FontWeight.ExtraBold); Yazi(ad, Modifier.weight(1f), r.soluk, 13.sp, hiza = TextAlign.Center); Yazi(y, Modifier.width(60.dp), boy = 15.sp, kalin = FontWeight.ExtraBold, hiza = TextAlign.End) } }
        if (a.seriler.isNotEmpty() || b.seriler.isNotEmpty()) { Cizgi(); Row(Modifier.fillMaxWidth().padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Column(Modifier.weight(1f)) { a.seriler.forEach { Yazi(it, boy = 12.sp, satir = 2) } }; Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { b.seriler.forEach { Yazi(it, boy = 12.sp, satir = 2, hiza = TextAlign.End) } } } }
    }
}

/** Bir ligin ya da grubun oynanmış maçlarından: genel ortalamalar, sıralamalar, form ve iç saha / deplasman tabloları. */
@Composable
fun LigIstatistik(maclar: List<Mac>) { val r = R_; var sec by rememberSaveable { mutableIntStateOf(0) }
    val l = remember(maclar) { Kiyas.oynanan(maclar) }; if (l.isEmpty()) { Bos("Henüz oynanmış maç yok."); return }
    val takimlar = remember(l) { l.flatMap { listOf(it.ev, it.dep) }.distinctBy { it.id }.map { t -> val x = l.filter { it.ev.id == t.id || it.dep.id == t.id }; Triple(t, x, SezonHesap(x, t.id)) } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val n = l.size; val gol = l.sumOf { it.skorEv!! + it.skorDep!! }; fun y(f: (Mac) -> Boolean) = "%${Math.round(l.count(f) * 100f / n)}"
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Sayi("$n", "Maç"); Sayi("$gol", "Gol"); Sayi(s1(gol.toDouble() / n), "Maç başı gol") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Sayi(y { it.skorEv!! > it.skorDep!! }, "Ev sahibi kazandı"); Sayi(y { it.skorEv == it.skorDep }, "Beraberlik"); Sayi(y { it.skorEv!! < it.skorDep!! }, "Deplasman kazandı") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Sayi(y { it.skorEv!! + it.skorDep!! > 2 }, "2,5 üst"); Sayi(y { it.skorEv!! > 0 && it.skorDep!! > 0 }, "İki takım da gol attı"); Sayi(y { it.skorEv!! + it.skorDep!! == 0 }, "Golsüz") }
        Sekmeler(listOf("Son 5", "İç saha", "Deplasman"), sec) { sec = it }
        val tablo = remember(l, sec) { takimlar.map { (t, x, _) -> t to x.filter { sec == 0 || (sec == 1) == (it.ev.id == t.id) }.let { if (sec == 0) it.take(5) else it } }.filter { it.second.isNotEmpty() }.map { (t, x) -> val h = SezonHesap(x, t.id); val a = x.sumOf { Kiyas.gol(it, t.id) }; val b = x.sumOf { Kiyas.yenen(it, t.id) }
            Sira(t, 0, 0, h.mac, h.g, h.b, h.m, a, b, a - b, h.g * 3 + h.b, x.take(5).reversed().map { Form(Kiyas.harf(it, t.id), "") }, "", "") }.sortedWith(compareByDescending<Sira> { it.p }.thenByDescending { it.av }.thenByDescending { it.at }).mapIndexed { i, s -> s.copy(sira = i + 1) } }
        PuanTablosu(tablo, Depo.favoriler.map { it.id }.toSet(), false, true)
        for ((ad, sirali) in listOf<Pair<String, List<Pair<Takim, String>>>>(
            "En çok gol atan (maç başı)" to takimlar.sortedByDescending { it.third.atilan }.map { it.first to s1(it.third.atilan) }, "En az gol yiyen (maç başı)" to takimlar.sortedBy { it.third.yenen }.map { it.first to s1(it.third.yenen) },
            "En çok 2,5 üst biten" to takimlar.sortedByDescending { it.third.yuzdeler[2].second }.map { it.first to "%${it.third.yuzdeler[2].second}" }, "Kalesini en çok gole kapatan" to takimlar.sortedByDescending { it.third.yuzdeler[5].second }.map { it.first to "%${it.third.yuzdeler[5].second}" }))
            Column(Modifier.kart(r).padding(14.dp, 6.dp)) { Yazi(ad, Modifier.padding(vertical = 8.dp), r.soluk, 13.sp, FontWeight.Bold)
                sirali.take(5).forEachIndexed { i, (t, v) -> Cizgi(); Row(Modifier.fillMaxWidth().clickable { Yol.takim(t) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("${i + 1}", Modifier.width(24.dp), r.soluk, 13.sp, FontWeight.Bold); Logo(t, 24.dp); Yazi(t.ad, Modifier.weight(1f).padding(horizontal = 9.dp), boy = 14.sp); Yazi(v, boy = 15.sp, kalin = FontWeight.ExtraBold) } } }
        val seri = takimlar.flatMap { (t, _, h) -> h.seriler.map { t to it } }.sortedByDescending { it.second.substringBefore(" ").toIntOrNull() ?: 0 }.take(8)
        if (seri.isNotEmpty()) Column(Modifier.kart(r).padding(14.dp, 6.dp)) { Yazi("Süren seriler", Modifier.padding(vertical = 8.dp), r.soluk, 13.sp, FontWeight.Bold); seri.forEach { (t, v) -> Cizgi(); Row(Modifier.fillMaxWidth().clickable { Yol.takim(t) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Logo(t, 24.dp); Yazi(t.ad, Modifier.weight(1f).padding(horizontal = 9.dp), boy = 14.sp); Yazi(v, renk = r.soluk, boy = 13.sp) } } }
    }
}
