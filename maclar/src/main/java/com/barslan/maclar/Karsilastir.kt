package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** İki takımın maç öncesi karnesi. Maçlar yeniden eskiye sıralıdır. */
class Karne(val ev: List<Mac>, val dep: List<Mac>, val evinde: List<Mac>, val deplasmanda: List<Mac>, val sezonEv: List<Mac>, val sezonDep: List<Mac>)

object Kiyas {
    /** Kaynaktaki en eski sezon. */
    private const val ILK_SEZON = 2011
    fun oynanan(l: List<Mac>) = yeni(l)
    /** Takımın bu sezonki resmî, biten maçları; yeniden eskiye. */
    fun buSezon(l: List<Mac>): List<Mac> { val s = Depo.sezon(System.currentTimeMillis()); return yeni(l).filter { !hazirlik(it) && Depo.sezon(it.ts) == s } }
    private fun hazirlik(m: Mac) = m.lig?.ad.orEmpty().lowercase(TR).let { "dostluk" in it || "hazırlık" in it }
    private fun <T> topla(l: List<() -> List<T>>): List<T> { val h = Executors.newFixedThreadPool(4) { r -> Thread(r).apply { priority = Thread.MIN_PRIORITY } }; try { return l.map { f -> h.submit(Callable { runCatching(f).getOrDefault(emptyList()) }) }.flatMap { it.get() } } finally { h.shutdown() } }
    private fun yeni(l: List<Mac>) = l.filter { it.bitti && it.skorlu }.distinctBy { it.id }.distinctBy { Triple(it.ts / 86_400_000L, it.ev.id, it.dep.id) }.sortedByDescending { it.ts }

    /** Bu maçtan önceki son beşer resmî maç. */
    fun karne(m: Mac): Karne {
        val s = Depo.sezon(m.ts)
        fun al(t: Takim): List<Mac> = yeni(if (t.id < 0) Tff.takimMaclari(t.id, m.lig?.slug.orEmpty(), 1_800_000) else topla(listOf({ Depo.takimSezon(t.id, s) }, { Depo.takimSezon(t.id, s - 1) }))).filter { it.id != m.id && it.ts < m.ts && !hazirlik(it) }
        val a = al(m.ev); val b = al(m.dep)
        return Karne(a.take(5), b.take(5), a.filter { it.ev.id == m.ev.id }.take(5), b.filter { it.dep.id == m.dep.id }.take(5), a.filter { Depo.sezon(it.ts) == s }, b.filter { Depo.sezon(it.ts) == s })
    }

    /** İki takımın kaynaktaki bütün maçları (bu maç dışında). */
    fun aralarinda(m: Mac, bilinen: List<Mac>): List<Mac> {
        val l = if (m.ev.id < 0) Tff.takimMaclari(m.ev.id, m.lig?.slug.orEmpty(), 1_800_000) else topla((Depo.sezon(System.currentTimeMillis()) downTo ILK_SEZON).map { y -> { Depo.takimSezon(m.ev.id, y) } })
        return yeni(l + bilinen).filter { x -> x.id != m.id && setOf(x.ev.id, x.dep.id) == setOf(m.ev.id, m.dep.id) }
    }
    fun gol(m: Mac, id: Int) = (if (m.ev.id == id) m.skorEv else m.skorDep) ?: 0
    fun yenen(m: Mac, id: Int) = (if (m.ev.id == id) m.skorDep else m.skorEv) ?: 0
    fun harf(m: Mac, id: Int) = gol(m, id).compareTo(yenen(m, id)).let { if (it > 0) "W" else if (it < 0) "L" else "D" }
    fun puan(l: List<Mac>, id: Int) = l.fold(0) { t, x -> t + when (harf(x, id)) { "W" -> 3; "D" -> 1; else -> 0 } }
}

private val MAVI = Color(0xFF3F7DE8)

@Composable
fun Karsilastir(d: Detay, m: Mac) { val r = R_
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Goster(yukle("karne", m.id) { Depo.io { Kiyas.karne(m) } }) { k -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { KarneKarti(k, m); SezonKiyas(remember(k) { SezonHesap(k.sezonEv, m.ev.id) }, remember(k) { SezonHesap(k.sezonDep, m.dep.id) }) } }
        val y = yukle("ara", m.id) { Depo.io { Kiyas.aralarinda(m, d.gecmis) } }
        when (val s = y.first) { Yuk.Hata -> Bos("Aralarındaki maçlar alınamadı.", dugme = "Tekrar dene", bas = y.second); is Yuk.Tamam -> AraKarti(s.v, m)
            Yuk.Bekliyor -> Column(Modifier.kart(r).padding(16.dp, 12.dp)) { Yazi("Aralarındaki maçlar", boy = 15.sp, kalin = FontWeight.Bold); Yazi("Geçmiş sezonlar getiriliyor…", Modifier.padding(top = 4.dp), r.soluk, 13.sp); Bekle() } }
        Column(Modifier.kart(r).padding(16.dp, 10.dp)) { (listOf("Tarih" to bic(m.ts, if (m.saatsiz) "d MMMM yyyy EEEE" else "d MMMM yyyy EEEE, HH:mm"), "Stadyum" to d.stat) + d.hakemler).filter { it.second.isNotEmpty() }.forEach { (a, b) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) { Yazi(a, Modifier.width(92.dp), r.soluk, 13.sp); Yazi(b, Modifier.weight(1f), boy = 13.sp, kalin = FontWeight.Medium, satir = 2) } } }
    }
}

@Composable
private fun KarneKarti(k: Karne, m: Mac) { val r = R_; var acik by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.kart(r).padding(14.dp, 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(m.ev, 26.dp); Yazi(m.ev.ad, Modifier.weight(1f).padding(start = 8.dp, end = 4.dp), boy = 14.sp, kalin = FontWeight.Bold, satir = 2)
            Yazi(m.dep.ad, Modifier.weight(1f).padding(start = 4.dp, end = 8.dp), boy = 14.sp, kalin = FontWeight.Bold, hiza = TextAlign.End, satir = 2); Logo(m.dep, 26.dp)
        }
        for ((no, ad, a, b) in listOf(Dizi(1, "Son 5 maç", k.ev, k.dep), Dizi(2, "Evinde / Dep.", k.evinde, k.deplasmanda))) {
            val on = acik == no
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) r.kart2 else Color.Transparent).clickable { acik = if (on) 0 else no }.padding(4.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Rozetler(a, m.ev.id)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Yazi(ad, renk = r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold); Ikon(if (on) Ik.YUKARI else Ik.ASAGI, r.vurgu, 13.dp) }
                Rozetler(b, m.dep.id)
            }
            if (on) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { KisaMaclar(a, m.ev.id, Modifier.weight(1f)); KisaMaclar(b, m.dep.id, Modifier.weight(1f)) }
        }
        val a = if (acik == 2) k.evinde else k.ev; val b = if (acik == 2) k.deplasmanda else k.dep; val ek = if (acik == 2) " (evinde / dep.)" else " (son 5)"
        Yaris("Attığı gol$ek", a.sumOf { Kiyas.gol(it, m.ev.id) }, b.sumOf { Kiyas.gol(it, m.dep.id) })
        Yaris("Yediği gol$ek", a.sumOf { Kiyas.yenen(it, m.ev.id) }, b.sumOf { Kiyas.yenen(it, m.dep.id) })
        Yaris("Topladığı puan$ek", Kiyas.puan(a, m.ev.id), Kiyas.puan(b, m.dep.id))
    }
}
private data class Dizi(val no: Int, val ad: String, val a: List<Mac>, val b: List<Mac>)

/** Soldan sağa yeniden eskiye. */
@Composable
private fun Rozetler(l: List<Mac>, id: Int) = if (l.isEmpty()) Yazi("Maç yok", renk = R_.soluk, boy = 12.sp) else FormCizgisi(l.map { Form(Kiyas.harf(it, id), "") }, 21)

@Composable
private fun KisaMaclar(l: List<Mac>, id: Int, mod: Modifier) = Column(mod) { val r = R_
    l.forEach { x -> val rakip = if (x.ev.id == id) x.dep else x.ev
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(x.detay) { Yol.mac(x) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(rakip, 22.dp); Column(Modifier.weight(1f).padding(horizontal = 7.dp)) { Yazi(rakip.ad, boy = 12.sp, kalin = FontWeight.Medium); Yazi(bic(x.ts, "d MMM") + if (x.ev.id == id) ", ev" else ", dep.", renk = r.soluk, boy = 10.sp) }
            Yazi("${Kiyas.gol(x, id)}-${Kiyas.yenen(x, id)}", boy = 14.sp, kalin = FontWeight.ExtraBold, renk = when (Kiyas.harf(x, id)) { "W" -> r.yesil; "L" -> r.kirmizi; else -> r.yazi })
        } }
}

@Composable
private fun Yaris(ad: String, a: Int, b: Int) { val r = R_
    Column(Modifier.padding(top = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Yazi("$a", Modifier.width(40.dp), boy = 16.sp, kalin = FontWeight.ExtraBold); Yazi(ad, Modifier.weight(1f), r.soluk, 12.sp, hiza = TextAlign.Center); Yazi("$b", Modifier.width(40.dp), boy = 16.sp, kalin = FontWeight.ExtraBold, hiza = TextAlign.End) }
        Cubuk(listOf(a to r.vurgu, b to MAVI))
    }
}

@Composable
private fun Cubuk(l: List<Pair<Int, Color>>) = Row(Modifier.padding(top = 5.dp).fillMaxWidth().height(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { val r = R_
    if (l.all { it.first == 0 }) Box(Modifier.fillMaxSize().clip(CircleShape).background(r.kart2)) else l.filter { it.first > 0 }.forEach { (n, c) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().clip(CircleShape).background(c)) } }

@Composable
private fun AraKarti(l: List<Mac>, m: Mac) { val r = R_; var hepsi by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.kart(r).padding(vertical = 12.dp)) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            Yazi(if (l.isEmpty()) "Aralarındaki maçlar" else "Aralarındaki ${l.size} maç", boy = 15.sp, kalin = FontWeight.Bold)
            if (l.isEmpty()) { Yazi(if (m.ev.id < 0) "Bu sezon başka maçları yok." else "2011'den beri kayıtlı maçları yok.", Modifier.padding(top = 5.dp), r.soluk, 13.sp); return@Column }
            val g = l.count { Kiyas.harf(it, m.ev.id) == "W" }; val b = l.count { Kiyas.harf(it, m.ev.id) == "D" }; val k = l.size - g - b
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) { for ((n, ad) in listOf(g to m.ev.ad, b to "Beraberlik", k to m.dep.ad)) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Yazi("$n", boy = 25.sp, kalin = FontWeight.ExtraBold); Yazi(ad, renk = r.soluk, boy = 12.sp, hiza = TextAlign.Center) } }
            Cubuk(listOf(g to r.vurgu, b to r.soluk.copy(alpha = .5f), k to MAVI))
            Yazi("Attığı goller: ${l.sumOf { Kiyas.gol(it, m.ev.id) }} - ${l.sumOf { Kiyas.gol(it, m.dep.id) }}", Modifier.fillMaxWidth().padding(top = 8.dp), r.soluk, 12.sp, hiza = TextAlign.Center)
        }
        (if (hepsi) l else l.take(5)).forEach { x ->
            Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
            Row(Modifier.fillMaxWidth().clickable(x.detay) { Yol.mac(x) }.padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(66.dp)) { Yazi(bic(x.ts, "d MMM yy"), renk = r.soluk, boy = 11.sp); Yazi(x.lig?.ad.orEmpty().removePrefix("Trendyol ").removePrefix("Ziraat "), renk = r.soluk, boy = 9.sp) }
                Yazi(x.ev.ad, Modifier.weight(1f), boy = 13.sp, hiza = TextAlign.End, satir = 2); Yazi("${x.skorEv}-${x.skorDep}", Modifier.width(46.dp), boy = 15.sp, kalin = FontWeight.ExtraBold, hiza = TextAlign.Center); Yazi(x.dep.ad, Modifier.weight(1f), boy = 13.sp, satir = 2)
                FormCizgisi(listOf(Form(Kiyas.harf(x, m.ev.id), "")), 20)
            }
        }
        if (l.size > 5) Column { Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }; Yazi(if (hepsi) "Kapat" else "Tüm maçları gör (${l.size})", Modifier.fillMaxWidth().clickable { hepsi = !hepsi }.padding(top = 12.dp, bottom = 4.dp), r.vurgu, 14.sp, FontWeight.Bold, TextAlign.Center) }
    }
}
