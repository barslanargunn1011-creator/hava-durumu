package com.barslan.maclar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

@Composable
fun LiglerEkrani() { val r = R_
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp)) {
        item { Spacer(Modifier.height(8.dp)) }
        item("spor") { SporKutulari(Modifier.layout { o, c -> val e = 16.dp.roundToPx(); val q = o.measure(c.copy(maxWidth = c.maxWidth + 2 * e, minWidth = 0)); layout(c.maxWidth, q.height) { q.place(-e, 0) } }.padding(bottom = 16.dp)) { Yol.spor = it } }
        if (Yol.spor == 2) { item("voley") { VLigListesi() }; return@LazyColumn }
        if (Yol.spor >= 3) { item("diger") { Column(Modifier.kart(r)) { Row(Modifier.fillMaxWidth().clickable { Yol.sekme = 0 }.padding(14.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(listOf("Yarışlar, pilotlar ve takımlar", "Yarışlar, sürücüler ve markalar", "Maçlar, sıralama ve turnuvalar", "Dövüş geceleri ve sonuçlar", "Maçlar ve puan durumu", "Yarış programı ve sonuçları")[Yol.spor - 3], Modifier.weight(1f), kalin = FontWeight.SemiBold); Ikon(Ik.ILERI, r.soluk, 16.dp) } } }; return@LazyColumn }
        if (Yol.spor == 1) { item("basket") { Column(Modifier.kart(r).padding(vertical = 4.dp)) { BLig.entries.forEachIndexed { i, x -> if (i > 0) Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
            Row(Modifier.fillMaxWidth().clickable { Yol.git(Sayfa.BLigS(x)) }.padding(14.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) { if (x.logo.isNotEmpty()) LigLogo(x.logo, 34.dp) else Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(r.kart2), contentAlignment = Alignment.Center) { Ikon(Ik.LIG, r.soluk, 18.dp) }; Spacer(Modifier.width(12.dp)); Yazi(x.ad, Modifier.weight(1f), kalin = FontWeight.SemiBold); Ikon(Ik.ILERI, r.soluk, 16.dp) } } } }; return@LazyColumn }
        val ek = Dizin.ekLig; val sabit = (LIGLER + ek).filter { it.id in Depo.ligler }; val gr = listOf("Yıldızlı" to sabit, "Türkiye ve Avrupa kupaları" to LIGLER.filter { it.ulke == "Türkiye" || it.ulke == "Avrupa" } - sabit.toSet(), "Ülke ve kıta kupaları" to LIGLER.filter { it.id in Hesap.KUPA } - sabit.toSet(), "Avrupa ligleri" to LIGLER.filter { it.id !in Hesap.KUPA && it.ulke !in setOf("Türkiye", "Avrupa", "Milli takımlar") + Hesap.DUNYA + Hesap.ARAP_ULKE } - sabit.toSet(), "Arap ligleri" to LIGLER.filter { it.ulke in Hesap.ARAP_ULKE } - sabit.toSet(), "Dünya ligleri" to LIGLER.filter { it.id !in Hesap.KUPA && it.ulke in Hesap.DUNYA } - sabit.toSet(), "Milli takımlar" to LIGLER.filter { it.ulke == "Milli takımlar" } - sabit.toSet(), "Diğer ülkeler ve kupalar" to ek - sabit.toSet())
        item("transfer") { Row(Modifier.padding(bottom = 8.dp).fillMaxWidth().kart(r).clickable { Yol.git(Sayfa.TransferS) }.padding(14.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(r.vurgu.copy(alpha = .14f)), contentAlignment = Alignment.Center) { Ikon(Ik.TRANSFER, r.vurgu, 19.dp) }; Spacer(Modifier.width(12.dp)); Yazi("Transferler", Modifier.weight(1f), kalin = FontWeight.SemiBold); Ikon(Ik.ILERI, r.soluk, 16.dp) } }
        item("tarih") { Row(Modifier.padding(bottom = 16.dp).fillMaxWidth().kart(r).clickable { Yol.git(Sayfa.TarihS) }.padding(14.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(r.vurgu.copy(alpha = .14f)), contentAlignment = Alignment.Center) { Ikon(Ik.TAKVIM, r.vurgu, 19.dp) }; Spacer(Modifier.width(12.dp)); Yazi("Tarih", Modifier.weight(1f), kalin = FontWeight.SemiBold); Ikon(Ik.ILERI, r.soluk, 16.dp) } }
        gr.filter { it.second.isNotEmpty() }.forEach { (ad, l) -> item(ad) {

            Yazi(ad, Modifier.padding(start = 6.dp, bottom = 8.dp), r.soluk, 13.sp, FontWeight.SemiBold)
            Column(Modifier.padding(bottom = 16.dp).kart(r).padding(vertical = 4.dp)) { l.forEachIndexed { i, x -> if (i > 0) Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
                Row(Modifier.fillMaxWidth().clickable { Yol.lig(x) }.padding(start = 14.dp, end = 4.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (x.logo.isNotEmpty()) LigLogo(x.logo, 42.dp) else Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(r.kart2), contentAlignment = Alignment.Center) { Ikon(Ik.LIG, r.soluk, 20.dp) }
                    Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Yazi(x.ad, kalin = FontWeight.SemiBold); if (!x.basket) Yazi(x.ulke, renk = r.soluk, boy = 12.sp) }
                    val f = x.id in Depo.ligler; Box(Modifier.size(44.dp).clip(CircleShape).clickable { Depo.ligDegis(x.id) }, contentAlignment = Alignment.Center) { Ikon(if (f) Ik.YILDIZ_DOLU else Ik.YILDIZ, if (f) r.vurgu else r.soluk, 20.dp) }
                } } }
            if (ad.startsWith("Türkiye")) { Yazi("Türkiye'nin alt ligleri", Modifier.padding(start = 6.dp, bottom = 8.dp), r.soluk, 13.sp, FontWeight.SemiBold)
                Column(Modifier.padding(bottom = 16.dp).kart(r).padding(vertical = 4.dp)) { TFF_LIGLER.forEachIndexed { i, x -> if (i > 0) Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
                    Row(Modifier.fillMaxWidth().clickable { Yol.git(Sayfa.TffS(x)) }.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { if (x.logo.isNotEmpty()) LigLogo(x.logo, 42.dp) else Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(r.kart2), contentAlignment = Alignment.Center) { Ikon(Ik.LIG, r.soluk, 20.dp) }; Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Yazi(x.ad, kalin = FontWeight.SemiBold); Yazi(if (x.sayfa == 1596) "Eski BAL" else "Türkiye", renk = r.soluk, boy = 12.sp) }; Ikon(Ik.ILERI, r.soluk, 16.dp) } } } }
        } }
    }
}

/** Gruplu federasyon ligi: grup seçimi, puan durumu ve haftalık fikstür. */
@Composable
fun TffEkrani(s: Sayfa.TffS, geri: () -> Unit) { val r = R_; var grup by rememberSaveable { mutableIntStateOf(s.grup) }; var hafta by rememberSaveable { mutableIntStateOf(0) }; var sekme by rememberSaveable { mutableIntStateOf(0) }; val simdi = simdiki()
    var son by remember { mutableStateOf<TffSayfa?>(null) }; val y = yukle(grup, if (sekme != 1) 0 else hafta) { Depo.io { Tff.sayfa(s.l, grup, if (sekme != 1) 0 else hafta, 60_000) }.also { son = it } }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        UstCubuk(s.l.ad, geri, { SeritLogo(s.l.logo) }, kapak = Kapak(s.l.logo, "Türkiye", simge = Ik.KUPA))
        son?.let { p -> if (p.gruplar.size > 1) LazyRow(Modifier.padding(vertical = 6.dp), rememberLazyListState((p.gruplar.indexOfFirst { it.first == p.grup } - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(7.dp)) { items(p.gruplar, key = { it.first }) { (i, ad) -> Cip(ad, i == (if (grup > 0) grup else p.grup)) { grup = i; hafta = 0 } } } }
        Sekmeler(listOf("Puan", "Fikstür", "Goller", "İstatistik"), sekme, Modifier.padding(vertical = 6.dp)) { sekme = it }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) { item {
            if (sekme == 1) son?.let { p -> val h = if (hafta > 0) hafta else p.hafta; Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Dugme(Ik.GERI, if (h > 1) r.yazi else r.soluk.copy(alpha = .4f)) { if (h > 1) hafta = h - 1 }; Box(Modifier.weight(1f).padding(horizontal = 8.dp).kart(r, 16.dp).padding(12.dp), contentAlignment = Alignment.Center) { Yazi("$h. hafta", kalin = FontWeight.Bold) }; Dugme(Ik.ILERI, if (h < p.haftalar) r.yazi else r.soluk.copy(alpha = .4f)) { if (h < p.haftalar) hafta = h + 1 } } }
            if (sekme == 3) Goster(yukle("gi", s.l.sayfa, son?.grup ?: grup) { Depo.io { Tff.grupMaclari(s.l, son?.grup ?: grup) } }) { LigIstatistik(it) } else Goster(y) { p -> if (sekme == 2) Kralliklar(listOf(p.goller).filter { it.satir.isNotEmpty() }, "Ligin bütün gruplarının en golcüleri") else if (sekme == 0) { if (p.puan.isEmpty()) Bos("Puan durumu yok.") else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { PuanTablosu(p.puan, Depo.favoriler.map { it.id }.toSet(), false); if (p.cezalar.isNotEmpty()) Yazi("Puan cezası: " + p.cezalar.joinToString(", ") { "${it.first} ${it.second}" }, Modifier.padding(horizontal = 6.dp), r.soluk, 12.sp, satir = 6) } }
                else if (p.maclar.isEmpty()) Bos("Bu haftanın maçları henüz belli değil.") else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { p.maclar.groupBy { gunBasi(it.ts) }.toSortedMap().forEach { (g, x) -> Column(Modifier.kart(r).padding(horizontal = 14.dp, vertical = 4.dp)) { Yazi(bic(g, "d MMMM EEEE"), Modifier.padding(vertical = 9.dp), r.soluk, 13.sp, FontWeight.Bold); x.sortedBy { it.ts }.forEach { MacSatiri(it, simdi) } } } } }
        } }
    }
}

@Composable
fun LigEkrani(s: Sayfa.LigS, geri: () -> Unit) {
    val r = R_; var sekme by rememberSaveable { mutableIntStateOf(s.sekme) }; val lig = LIGLER.firstOrNull { it.id == s.lig.id } ?: s.lig; val y = yukle(s.lig.slug) { Depo.lig(s.lig.slug) }
    val arap = lig.id in Hesap.ARAP
    val sek = if (lig.basket) listOf("Puan", "Fikstür", "Takımlar") else if (arap) listOf("Puan", "Sonuçlar", "Krallık", "Takımlar") else if (lig.id in Hesap.KUPA) listOf("Fikstür", "İstatistik", "Takımlar") else if (lig.slug.startsWith(Hesap.ON)) listOf("Puan", "Fikstür", "İstatistik", "Takımlar") else listOf("Puan", "Fikstür", "Krallık", "İstatistik", "Takımlar")
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val f = lig.id in Depo.ligler
        UstCubuk(lig.ad, geri, { SeritLogo(lig.logo) }, kapak = Kapak(lig.logo, lig.ulke, simge = Ik.KUPA)) { Dugme(if (f) Ik.YILDIZ_DOLU else Ik.YILDIZ, if (f) r.vurgu else r.soluk) { Depo.ligDegis(lig.id) } }
        Sekmeler(sek, sekme, Modifier.padding(vertical = 6.dp)) { sekme = it }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) {
            when (sek[sekme.coerceIn(sek.indices)]) {
                "Puan" -> item { Goster(y) { b ->
                    var yer by rememberSaveable { mutableIntStateOf(0) }
                    if (b == null) Bos("Puan durumu bulunamadı.") else if (b.genel.isEmpty()) Column { Yazi("Bu kupada puan tablosu yok, maçlar:", Modifier.padding(start = 6.dp, top = 4.dp, bottom = 12.dp), r.soluk, 13.sp); if (b.haftalar.isNotEmpty()) Fikstur(b, lig) } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { listOf("Genel", "İç saha", "Dış saha").forEachIndexed { i, t -> Cip(t, yer == i) { yer = i } }; Spacer(Modifier.weight(1f)); Yazi(b.sezonAd, renk = r.soluk, boy = 12.sp) }
                        PuanTablosu(listOf(b.genel, b.ic, b.dis)[yer], Depo.favoriler.map { it.id }.toSet(), lig.basket, yer == 0 && !arap)
                        if (arap) Yazi("Veri: Vikipedi yazarları (CC BY-SA). Günde iki kez bakılır; canlı skor yok, son maç geç işlenebilir.", Modifier.padding(horizontal = 6.dp), r.soluk, 12.sp, satir = 3) else if (lig.id in Hesap.TABLO) Yazi("Tablo oynanan maçlardan hesaplandı. Ceza puanları ve ligin kendi eşitlik kuralı işlenmez.", Modifier.padding(horizontal = 6.dp), r.soluk, 12.sp, satir = 3)
                    } } }
                "Fikstür" -> item { Goster(y) { b -> if (b == null || b.haftalar.isEmpty()) Bos("Fikstür bulunamadı.") else Column { Fikstur(b, lig); if (lig.id >= Hesap.VIKI) Yazi("Veri: Vikipedi yazarları (CC BY-SA). Günde iki kez yenilenir.", Modifier.padding(6.dp, 12.dp), r.soluk, 12.sp, satir = 2) } } }
                "Sonuçlar" -> item { Goster(yukle("ar", lig.id) { Depo.io { Hesap.arap(lig.id) } }) { ArapSonuc(it) } }
                "Krallık" -> if (arap) item { Goster(yukle("ar", lig.id) { Depo.io { Hesap.arap(lig.id) } }) { Kralliklar(it.gol) } } else item { Goster(yukle("k" + lig.slug) { Depo.krallik(s.lig.slug) }) { Kralliklar(it) } }
                "İstatistik" -> item { Goster(y) { b -> if (b == null || b.haftalar.isEmpty()) Bos("Bu lig için istatistik yok.") else Goster(yukle("li", s.lig.slug, b.sezon) { Depo.ligMaclari(b) }) { LigIstatistik(it) } } }
                "Takımlar" -> item { Goster(y) { b -> val l = b?.takimlar.orEmpty(); if (l.isEmpty()) Bos("Takım listesi yok.") else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { l.chunked(3).forEach { s3 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { s3.forEach { t -> Column(Modifier.weight(1f).kart(r, 20.dp).clickable(!lig.basket) { Yol.takim(t) }.padding(8.dp, 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Logo(t, 48.dp); Yazi(t.ad, Modifier.padding(top = 8.dp), boy = 12.sp, kalin = FontWeight.SemiBold, hiza = TextAlign.Center) } }; repeat(3 - s3.size) { Spacer(Modifier.weight(1f)) } } } } } }
            }
        }
    }
}

/** Tarihi bilinmeyen sonuçlar: seçilen takımın iç sahada ve deplasmandaki maçları. */
@Composable
private fun ArapSonuc(a: Hesap.Arap) { val r = R_; val l = a.bilgi.genel.map { it.takim }; if (l.isEmpty() || a.sonuc.isEmpty()) { Bos("Sonuç bulunamadı."); return }; var id by rememberSaveable { mutableIntStateOf(l.first().id) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { t -> val s = t.id == id
            Column(Modifier.width(78.dp).clip(RoundedCornerShape(18.dp)).background(if (s) r.vurgu.copy(alpha = .16f) else r.kart).clickable { id = t.id }.padding(6.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Logo(t, 34.dp); Yazi(t.ad, Modifier.padding(top = 5.dp), if (s) r.vurgu else r.yazi, 11.sp, if (s) FontWeight.Bold else FontWeight.Medium, TextAlign.Center) } } }
        for ((b, ev) in listOf("İç saha" to true, "Deplasman" to false)) { val x = a.sonuc.filter { (if (ev) it.ev else it.dep).id == id }; if (x.isNotEmpty()) Column(Modifier.kart(r).padding(14.dp, 4.dp)) { Yazi(b, Modifier.padding(vertical = 9.dp), r.soluk, 13.sp, FontWeight.Bold)
            x.forEach { m -> val o = if (ev) m.dep else m.ev; val biz = (if (ev) m.skorEv else m.skorDep) ?: 0; val on = (if (ev) m.skorDep else m.skorEv) ?: 0; Cizgi()
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Logo(o, 25.dp); Yazi(o.ad, Modifier.weight(1f).padding(start = 10.dp), kalin = FontWeight.Medium); Yazi("${m.skorEv} - ${m.skorDep}", Modifier.padding(end = 12.dp), boy = 16.sp, kalin = FontWeight.ExtraBold); FormCizgisi(listOf(Form(if (biz > on) "W" else if (biz == on) "D" else "L", "")), 18) } } } }
    } }

private fun hakRengi(h: String): Color? = when { h.isEmpty() -> null; "Relegation" in h -> Color(0xFFD63A45); "Champions" in h -> if ("Qual" in h) Color(0xFF5AA9F0) else Color(0xFF2C6BE0); "Europa" in h || "UEFA_Cup" in h -> Color(0xFFF08A24); "Conference" in h -> Color(0xFF1C9A55); "Promotion" in h -> if ("Play" in h) Color(0xFF5AA9F0) else Color(0xFF2C6BE0); else -> Color(0xFF8C7AE6) }

@Composable
fun PuanTablosu(l: List<Sira>, one: Set<Int>, basket: Boolean, form: Boolean = false) {
    val gr = l.groupBy { it.grup }
    if (gr.size > 1) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { gr.toSortedMap().filter { (_, x) -> !form || one.isEmpty() || x.isNotEmpty() }.forEach { (g, x) -> Yazi(if (g.length == 1) "$g Grubu" else g, Modifier.padding(start = 6.dp), kalin = FontWeight.Bold); PuanTablosu(x.map { it.copy(grup = "") }.sortedBy { it.sira }, one, basket, form) } }; return }
    val r = R_; var genis by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.kart(r).padding(vertical = 6.dp)) {
        val bas = if (basket) listOf("O", "G", "M", "AV", "P") else if (genis) listOf("O", "G", "B", "M", "A", "Y", "AV", "P") else listOf("O", "AV", "P")
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Yazi(if (basket) "Takım" else if (genis) "Kısa göster" else "Ayrıntılı göster", Modifier.weight(1f).clickable(!basket) { genis = !genis }, if (basket) r.soluk else r.vurgu, 12.sp, FontWeight.Bold)
            if (form && !genis && !basket) Yazi("Son 5", Modifier.width(86.dp), r.soluk, 12.sp, hiza = TextAlign.Center)
            bas.forEach { Yazi(it, Modifier.width(if (it == "AV") 34.dp else 25.dp), r.soluk, 12.sp, FontWeight.SemiBold, TextAlign.Center) }
        }
        l.forEach { s -> Box(Modifier.padding(horizontal = 12.dp)) { Cizgi() }
            Row(Modifier.fillMaxWidth().background(if (s.takim.id in one) r.vurgu.copy(alpha = .11f) else Color.Transparent).clickable(!basket) { Yol.takim(s.takim) }.height(43.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(hakRengi(s.hak) ?: Color.Transparent))
                Yazi("${s.sira}", Modifier.width(28.dp), boy = 13.sp, kalin = FontWeight.Bold, hiza = TextAlign.Center); Logo(s.takim, 23.dp); Spacer(Modifier.width(8.dp))
                Yazi(if (genis) s.takim.kisa else s.takim.ad, Modifier.weight(1f), boy = 14.sp, kalin = if (s.takim.id in one) FontWeight.Bold else FontWeight.Medium)
                if (form && !genis && !basket) Box(Modifier.width(86.dp), contentAlignment = Alignment.Center) { FormCizgisi(s.form, 14) }
                bas.forEach { k -> val v = when (k) { "O" -> s.o; "G" -> s.g; "B" -> s.b; "M" -> s.m; "A" -> s.at; "Y" -> s.ye; "AV" -> s.av; else -> s.p }
                    Yazi(if (k == "AV" && v > 0) "+$v" else "$v", Modifier.width(if (k == "AV") 34.dp else 25.dp), if (k == "P") r.yazi else r.soluk, if (k == "P") 15.sp else 13.sp, if (k == "P") FontWeight.ExtraBold else FontWeight.Normal, TextAlign.Center) }
            } }
        val hak = l.filter { it.hakAd.isNotEmpty() }.distinctBy { it.hakAd }
        if (hak.isNotEmpty()) Column(Modifier.padding(14.dp, 10.dp)) { hak.forEach { Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(hakRengi(it.hak) ?: r.soluk)); Spacer(Modifier.width(8.dp)); Yazi(it.hakAd, renk = r.soluk, boy = 12.sp) } } }
    }
}

@Composable
private fun Fikstur(b: LigBilgi, lig: Lig) {
    val r = R_; val simdi = simdiki(); var i by rememberSaveable { mutableIntStateOf(b.haftalar.indexOfLast { it.simdi }.coerceAtLeast(0)) }; val h = b.haftalar[i.coerceIn(b.haftalar.indices)]; var sec by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Dugme(Ik.GERI, if (i > 0) r.yazi else r.soluk.copy(alpha = .4f)) { if (i > 0) i-- }
            Row(Modifier.weight(1f).padding(horizontal = 8.dp).kart(r, 16.dp).clickable { sec = !sec }.padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { Yazi(h.ad, kalin = FontWeight.Bold); Spacer(Modifier.width(6.dp)); Ikon(if (sec) Ik.YUKARI else Ik.ASAGI, r.soluk, 16.dp) }
            Dugme(Ik.ILERI, if (i < b.haftalar.lastIndex) r.yazi else r.soluk.copy(alpha = .4f)) { if (i < b.haftalar.lastIndex) i++ }
        }
        if (sec) Column(Modifier.fillMaxWidth().kart(r).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { b.haftalar.indices.chunked(6).forEach { s -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { s.forEach { k -> Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (k == i) r.vurgu else r.kart2).clickable { i = k; sec = false }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Yazi("${b.haftalar[k].no}", renk = if (k == i) r.vurguUstu else r.yazi, boy = 14.sp, kalin = FontWeight.SemiBold) } }; repeat(6 - s.size) { Spacer(Modifier.weight(1f)) } } } }
        Goster(yukle(b.lig, h) { Depo.hafta(b, h) }) { l ->
            if (l.isEmpty()) Bos("Bu haftanın maçları henüz belli değil.") else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { l.groupBy { gunBasi(it.ts) }.toSortedMap().forEach { (g, x) -> Column(Modifier.kart(r).padding(horizontal = 14.dp, vertical = 4.dp)) { Yazi(if (kotlin.math.abs(g - simdi) < 2 * 86_400_000L) gunYazi(g, simdi) else bic(g, "d MMMM EEEE"), Modifier.padding(vertical = 9.dp), r.soluk, 13.sp, FontWeight.Bold); x.forEach { MacSatiri(it.copy(lig = it.lig ?: lig), simdi) } } } }
        }
    }
}

@Composable
fun Kralliklar(l: List<Krallik>, not: String = "") { val r = R_; if (l.isEmpty()) { Bos("Kaynak bu lig için istatistik vermiyor."); return }
    val sirali = l.sortedBy { listOf("Gol Krallığı", "Asist Krallığı", "En Çok Kart").indexOf(it.ad).let { i -> if (i < 0) 9 else i } }; var i by rememberSaveable { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) { sirali.forEachIndexed { k, x -> Cip(x.ad, i == k) { i = k } } }
        val k = sirali[i.coerceIn(sirali.indices)]; val enCok = k.satir.maxOfOrNull { it.sayi.replace(",", ".").toFloatOrNull() ?: 0f }?.takeIf { it > 0 } ?: 1f
        Column(Modifier.kart(r).padding(14.dp, 4.dp)) { k.satir.forEachIndexed { n, s -> if (n > 0) Cizgi(); val oy = "/players/" in s.resim
            Row(Modifier.fillMaxWidth().clickable(oy && s.slug.isNotEmpty()) { Yol.oyuncu(Kisi(0, s.ad, s.slug)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Yazi("${n + 1}", Modifier.width(26.dp), r.soluk, 14.sp, FontWeight.Bold); if (oy) Foto(s.resim, 42.dp) else Resim(s.resim, 34.dp); Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) { Yazi(Coz.takimAd(s.ad), kalin = FontWeight.SemiBold); if (s.alt.isNotEmpty()) Yazi(s.alt, renk = r.soluk, boy = 12.sp); Box(Modifier.padding(top = 6.dp, end = 14.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(r.kart2)) { Box(Modifier.fillMaxHeight().fillMaxWidth(((s.sayi.replace(",", ".").toFloatOrNull() ?: 0f) / enCok).coerceIn(0f, 1f)).clip(CircleShape).background(r.vurgu)) } }
                Yazi(s.sayi, boy = 19.sp, kalin = FontWeight.ExtraBold)
            } } }
        if (not.isNotEmpty()) Yazi(not, Modifier.padding(horizontal = 6.dp), r.soluk, 12.sp)
    }
}

/** Federasyon liglerinden bir takım: sıradaki yeri ve sezonun bütün maçları. */
@Composable
fun TffTakimEkrani(t: Takim, geri: () -> Unit) { val r = R_; val c = LocalContext.current; val simdi = simdiki(); val f = Depo.favori(t.id); val p = t.slug.split(":"); val l = TFF_LIGLER.first { it.sayfa == p[1].toInt() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        UstCubuk(t.ad, geri, { Logo(t, 52.dp) }, kapak = Kapak(t.logo, l.ad, t.kisa.ifEmpty { t.ad.take(3) }.uppercase(TR))) { Dugme(if (f) Ik.YILDIZ_DOLU else Ik.YILDIZ, if (f) r.vurgu else r.soluk) { Depo.favoriDegis(c, t) } }
        var sekme by rememberSaveable { mutableIntStateOf(0) }; Sekmeler(listOf("Maçlar", "İstatistik"), sekme, Modifier.padding(vertical = 6.dp)) { sekme = it }
        Goster(yukle(t.id) { Depo.io { Tff.sayfa(l, p[2].toInt(), 0, 120_000) to Tff.takimMaclari(t.id, t.slug, 120_000) } }) { (s, m) ->
            if (sekme == 1) { val b = remember(m) { Kiyas.buSezon(m) }; if (b.isEmpty()) Bos("Henüz oynanmış maç yok.") else LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) { item { SezonKarnesi(b, t.id) } }; return@Goster }
            val ay = m.groupBy { bic(it.ts, "LLLL yyyy") }.entries.toList(); val ilk = m.firstOrNull { it.baslamadi && it.ts > System.currentTimeMillis() - 86_400_000L }; val sira = s.puan.firstOrNull { it.takim.id == t.id }
            LazyColumn(state = rememberLazyListState(if (ilk == null) ay.size else ay.indexOfFirst { ilk in it.value } + 1), contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Row(Modifier.fillMaxWidth().kart(r).clickable { Yol.git(Sayfa.TffS(l, p[2].toInt())) }.padding(16.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Yazi("${l.ad}, ${s.gruplar.firstOrNull { it.first == s.grup }?.second.orEmpty()}", kalin = FontWeight.SemiBold); if (sira != null) Yazi("${sira.sira}. sıra, ${sira.p} puan  ·  ${sira.g} galibiyet, ${sira.b} beraberlik, ${sira.m} mağlubiyet", Modifier.padding(top = 3.dp), r.soluk, 12.sp, satir = 2) }; Ikon(Ik.ILERI, r.soluk, 16.dp) } }
                if (m.isEmpty()) item { Bos("Maçları bulunamadı.") }
                items(ay, key = { it.key }) { (a, x) -> Column(Modifier.kart(r).padding(horizontal = 14.dp, vertical = 4.dp)) { Yazi(a.replaceFirstChar { it.titlecase(TR) }, Modifier.padding(vertical = 9.dp), r.soluk, 13.sp, FontWeight.Bold); x.forEach { MacSatiri(it, simdi, tarih = true) } } }
            }
        }
    }
}

// ---- Takım
@Composable
fun TakimEkrani(t0: Takim, geri: () -> Unit) {
    val r = R_; val c = LocalContext.current; val simdi = simdiki(); var sekme by rememberSaveable { mutableIntStateOf(0) }; val k = yukle(t0.slug) { Depo.kadro(t0.slug) }; val t = (k.first as? Yuk.Tamam)?.v?.first?.takeIf { it.id > 0 } ?: t0; val f = Depo.favori(t.id)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        UstCubuk(t.ad, geri, { Logo(t, 52.dp) }, kapak = Kapak(t.logo, remember(t.id, Dizin.veri) { Dizin.altAd(t.id) }, t.kisa.ifEmpty { t.ad.take(3) }.uppercase(TR))) { Dugme(if (f) Ik.YILDIZ_DOLU else Ik.YILDIZ, if (f) r.vurgu else r.soluk) { Depo.favoriDegis(c, t) } }
        Sekmeler(listOf("Maçlar", "Kadro", "İstatistik"), sekme, Modifier.padding(vertical = 6.dp)) { sekme = it }
        when (sekme) {
            0 -> Goster(yukle("m", t.id) { Depo.takimMaclari(t.id) }) { l ->
                val ilk = remember(l) { l.indexOfFirst { !it.bitti && it.ts > System.currentTimeMillis() - 4 * 3_600_000L } }
                val ay = l.groupBy { bic(it.ts, "LLLL yyyy") }.entries.toList(); val s = rememberLazyListState(if (ilk < 0) maxOf(0, ay.lastIndex) else ay.indexOfFirst { l[ilk] in it.value }.coerceAtLeast(0))
                if (l.isEmpty()) Bos("Bu sezon için maç bulunamadı.") else LazyColumn(state = s, contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { items(ay, key = { it.key }) { (a, x) -> Column(Modifier.kart(r).padding(horizontal = 14.dp, vertical = 4.dp)) { Yazi(a.replaceFirstChar { it.titlecase(TR) }, Modifier.padding(vertical = 9.dp), r.soluk, 13.sp, FontWeight.Bold); x.forEach { MacSatiri(it, simdi, lig = true, tarih = true) } } } }
            }
            1 -> Goster(k) { (_, l) -> if (l.isEmpty()) Bos("Kaynakta bu takımın kadrosu yok.") else LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(listOf("K" to "Kaleciler", "D" to "Defans", "O" to "Orta saha", "F" to "Forvet", "" to "Diğer").map { (h, a) -> a to l.filter { if (h.isEmpty()) it.mevki !in setOf("K", "D", "O", "F") else it.mevki == h } }.filter { it.second.isNotEmpty() }) { (a, x) ->
                    Column(Modifier.kart(r).padding(14.dp, 4.dp)) { Row(Modifier.padding(vertical = 9.dp)) { Yazi(a, Modifier.weight(1f), r.soluk, 13.sp, FontWeight.Bold); if (l.any { it.mac >= 0 }) for (b in listOf("Maç", "Gol", "Ast")) Yazi(b, Modifier.width(36.dp), r.soluk, 12.sp, hiza = TextAlign.Center) }
                        x.sortedWith(compareByDescending<KadroOyuncu> { it.mac }.thenBy { if (it.no == 0) 100 else it.no }).forEach { o -> Cizgi(); Row(Modifier.fillMaxWidth().clickable(o.kisi.slug.isNotEmpty()) { Yol.oyuncu(o.kisi) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Foto(Fotolar.sec(o.kisi.slug, o.foto), 42.dp, o.no); Spacer(Modifier.width(11.dp)); Column(Modifier.weight(1f)) { Yazi(o.kisi.ad, kalin = FontWeight.SemiBold); Row(verticalAlignment = Alignment.CenterVertically) { if (o.no > 0) Yazi("#${o.no}  ", renk = r.vurgu, boy = 12.sp, kalin = FontWeight.Bold); if (o.bayrak.isNotEmpty()) { Resim(o.bayrak, 14.dp); Spacer(Modifier.width(5.dp)) }; Yazi(listOf(o.ulke, if (o.yas > 0) "${o.yas} yaş" else "").filter { it.isNotEmpty() }.joinToString(", "), renk = r.soluk, boy = 12.sp) } }
                            if (o.mac >= 0) for (v in listOf(o.mac, o.gol, o.asist)) Yazi("$v", Modifier.width(36.dp), if (v == 0) r.soluk else r.yazi, 14.sp, FontWeight.SemiBold, TextAlign.Center)
                        } } }
                } } }
            else -> LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) { item { Goster(yukle("sk", t.id) { Depo.takimMaclari(t.id) }) { l -> SezonKarnesi(remember(l) { Kiyas.buSezon(l) }, t.id) } }; item { Box(Modifier.padding(top = 14.dp)) { Goster(yukle("i", t.slug) { Depo.takimIsta(t.slug) }) { Kralliklar(it) } } } }
        }
    }
}

// ---- Oyuncu
@Composable
fun OyuncuEkrani(s: Sayfa.OyuncuS, geri: () -> Unit) { val r = R_; var n by rememberSaveable { mutableIntStateOf(0) }
    // Geri, arama, fotoğraf, ad ve kulüp tek kapakta durur; ayrı bir kart yoktur
    var bilgi by remember(s.slug) { mutableStateOf<OyuncuBilgi?>(null) }; val b = bilgi
    UstCubuk(b?.ad ?: s.ad, geri, kapak = Kapak(b?.takim?.logo.orEmpty(), b?.let { o -> listOf(if (o.no > 0) "#${o.no}" else "", o.mevki, if (o.yas > 0) "${o.yas} yaş" else "").filter { it.isNotEmpty() }.joinToString("  ·  ") }.orEmpty(),
        renk = b?.takim?.let { KapakRenk.elle(it.ad) }, foto = { boy -> if (b != null) Foto(Fotolar.sec(s.slug, b.foto), boy, b.no, Color.White) else OyuncuFoto(s.slug, boy) },
        bayrak = b?.bayrak.orEmpty(), ulke = b?.let { o -> listOf(o.ulke, if (o.takim?.logo.isNullOrEmpty()) o.takim?.ad.orEmpty() else "").filter { it.isNotEmpty() }.joinToString("  ·  ") }.orEmpty(), takim = b?.takim?.takeIf { it.logo.isNotEmpty() }))
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Goster(yukle(s.slug) { Depo.oyuncu(s.slug) }) { o0 -> val o = remember(o0, Dizin.veri) { o0?.let { Dizin.kulupluHali(it, s.slug) } }; if (o == null) Bos("Bu oyuncunun sayfası yok.") else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SideEffect { bilgi = o }
            OyuncuKunyesi(o, s.slug)
            Fotolar.kulupten(s.slug)?.let { Yazi("Fotoğraf: ${it.second} resmî sitesi", Modifier.padding(6.dp, 3.dp), r.soluk, 12.sp) } ?: Fotolar.commons(s.slug)?.let { d -> val c = LocalContext.current; Yazi("Fotoğraf: Wikimedia Commons, yazarı ve lisansı", Modifier.clip(RoundedCornerShape(10.dp)).clickable { runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://commons.wikimedia.org/wiki/File:" + android.net.Uri.encode(d)))) } }.padding(6.dp, 3.dp), r.soluk, 12.sp) }
            if (o.sezonlar.isEmpty()) { if (o.kariyer.isEmpty()) Bos("Bu oyuncu için istatistik yok.") } else {
                val yillar = o.sezonlar.map { sezonYili(it.ad) }.distinct(); val yil = sezonYili(o.sezonlar[n.coerceIn(o.sezonlar.indices)].ad)
                val buYil = o.sezonlar.withIndex().filter { sezonYili(it.value.ad) == yil }
                fun ligAdi(x: SezonIsta) = x.lig.replace("Trendyol ", "").replace("Ziraat ", "") + if (buYil.count { it.value.lig == x.lig } > 1) " (${x.takim})" else ""
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Secici("Sezon", yil, yillar, Modifier.weight(.8f)) { k -> n = o.sezonlar.indexOfFirst { sezonYili(it.ad) == yillar[k] } }
                    Secici("Lig", ligAdi(o.sezonlar[n.coerceIn(o.sezonlar.indices)]), buYil.map { ligAdi(it.value) }, Modifier.weight(1.2f)) { k -> n = buYil[k].index }
                }
                val x = o.sezonlar[n.coerceIn(o.sezonlar.indices)]
                Column(Modifier.fillMaxWidth().kart(r).padding(6.dp, 4.dp)) { x.ozet.chunked(if (x.ozet.size in 4..6) x.ozet.size else 5).forEach { s3 -> Row(Modifier.padding(vertical = 9.dp).height(IntrinsicSize.Min)) { s3.forEachIndexed { q, (a, v) -> if (q > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(r.soluk.copy(alpha = .16f))); Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Yazi(v, boy = 18.sp, kalin = FontWeight.ExtraBold); Yazi(a.replace("Oynanan Maç", "Maç").replace(" Kart", ""), renk = r.soluk, boy = 11.sp) } } } } }
                x.gruplar.forEach { (a, l) -> Column(Modifier.kart(r)) { val (ik, rn) = when (a) { "Hücum" -> Ik.HEDEF to Color(0xFFE0303F); "Takım oyunu" -> Ik.PAS to Color(0xFF2B6FE0); "Savunma" -> Ik.KALKAN to Color(0xFF16915A); else -> Ik.KART to Color(0xFFE08A12) }
                    BolumBasligi(a, ik, rn); Column(Modifier.padding(16.dp, 2.dp)) { l.forEachIndexed { sira, (b, v) -> if (sira > 0) Cizgi(); Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) { Yazi(b, Modifier.weight(1f), boy = 14.sp); Yazi((if ("Yüzde" in b) "%" else "") + v, boy = 14.sp, kalin = FontWeight.Bold) } } } } }
            } } } }
    }
}

/** "2026 Dünya Kupası" gibi adlardan yalnızca yıl kalır. */
private fun sezonYili(ad: String) = Regex("\\d{4}(/\\d{2,4})?").find(ad)?.value ?: ad

/** Dokununca liste açan küçük kutu; tek seçenek varsa yalnızca yazıdır. */
@Composable
private fun Secici(baslik: String, secili: String, secenek: List<String>, m: Modifier, sec: (Int) -> Unit) {
    val r = R_; var acik by remember { mutableStateOf(false) }; val cok = secenek.size > 1
    Box(m) {
        Row(Modifier.fillMaxWidth().kart(r, 16.dp).clickable(enabled = cok) { acik = true }.padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Yazi(baslik, renk = r.soluk, boy = 11.sp); Yazi(secili, boy = 14.sp, kalin = FontWeight.Bold) }
            if (cok) Ikon(Ik.ASAGI, r.vurgu, 16.dp)
        }
        androidx.compose.material3.DropdownMenu(acik, { acik = false }, Modifier.heightIn(max = 380.dp), shape = RoundedCornerShape(18.dp), containerColor = r.kart2) {
            secenek.forEachIndexed { i, t -> androidx.compose.material3.DropdownMenuItem({ Yazi(t, renk = if (t == secili) r.vurgu else r.yazi, boy = 15.sp, kalin = if (t == secili) FontWeight.Bold else FontWeight.Normal) }, { acik = false; sec(i) }) }
        }
    }
}
