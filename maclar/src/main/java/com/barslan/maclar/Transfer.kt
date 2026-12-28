package com.barslan.maclar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Locale

private fun gunAdi(s: String) = runCatching { SimpleDateFormat("d MMMM yyyy", TR).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s)!!) }.getOrDefault(s)

/** Kadrolar arasındaki değişimlerden çıkan transferler; tarih, değişimin görüldüğü gündür. */
@Composable
fun TransferEkrani(geri: () -> Unit) {
    val r = R_; val hepsi = Dizin.veri?.transfer; var lig by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        UstCubuk("Transferler", geri)
        if (hepsi == null) { Bekle(); return@Column }
        if (hepsi.isEmpty()) { Bos("Henüz transfer yok. Kadrolar düzenli karşılaştırılır; takım değiştiren oyuncular burada çıkar."); return@Column }
        val sira = remember(hepsi) { hepsi.groupingBy { it.lig }.eachCount().entries.filter { it.key.isNotEmpty() }.sortedByDescending { it.value }.map { it.key } }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) { Cip("Hepsi", lig.isEmpty()) { lig = "" }; sira.forEach { x -> Cip(x.removePrefix("Trendyol "), lig == x) { lig = x } } }
        fun benim(t: Dizin.Transfer) = listOfNotNull(t.eski, t.yeni).any { Depo.favori(it.id) }
        val l = if (lig.isEmpty()) hepsi else hepsi.filter { it.lig == lig }; val fav = l.filter(::benim); val gunler = (l - fav.toSet()).groupBy { it.gun }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fav.isNotEmpty()) { item { Yazi("Yıldızlı takımların", Modifier.padding(start = 6.dp, top = 4.dp), r.soluk, 13.sp, FontWeight.SemiBold) }; items(fav) { TransferKarti(it, true) } }
            gunler.forEach { (g, x) -> item { Yazi(gunAdi(g), Modifier.padding(start = 6.dp, top = 8.dp), r.soluk, 13.sp, FontWeight.SemiBold) }; items(x) { TransferKarti(it, false) } }
        }
    }
}

@Composable
private fun TransferKarti(t: Dizin.Transfer, gun: Boolean) { val r = R_
    Column(Modifier.fillMaxWidth().kart(r, 18.dp).clickable { Yol.oyuncu(Kisi(0, t.ad, t.slug)) }.padding(14.dp, 12.dp)) {
        Row { Yazi(t.ad, Modifier.weight(1f), kalin = FontWeight.Bold, boy = 16.sp); if (gun) Yazi(gunAdi(t.gun), renk = r.soluk, boy = 12.sp) }
        Row(Modifier.padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (t.eskiAd.isEmpty()) Yazi("Kadroya katıldı", Modifier.weight(1f), r.soluk, 14.sp) else Taraf(t.eski, t.eskiAd, Modifier.weight(1f), false)
            Box(Modifier.padding(horizontal = 8.dp).size(26.dp).clip(RoundedCornerShape(13.dp)).background(r.vurgu.copy(alpha = .14f)), contentAlignment = Alignment.Center) { Ikon(Ik.ILERI, r.vurgu, 15.dp) }
            Taraf(t.yeni, t.yeniAd, Modifier.weight(1f), true)
        }
    } }

@Composable
private fun Taraf(t: Takim?, ad: String, m: Modifier, yeni: Boolean) = Row(m, verticalAlignment = Alignment.CenterVertically) {
    if (t != null) { Logo(t, 26.dp); Spacer(Modifier.width(8.dp)) }; Yazi(ad, renk = if (yeni) R_.yazi else R_.soluk, boy = 14.sp, kalin = if (yeni) FontWeight.SemiBold else FontWeight.Normal, satir = 2)
}
