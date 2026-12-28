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
import androidx.compose.ui.graphics.Color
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
        UstCubuk("Transferler", geri, { SeritSimge(Ik.EL) })
        if (hepsi == null) { Bekle(); return@Column }
        if (hepsi.isEmpty()) { Bos("Henüz transfer yok. Kadrolar düzenli karşılaştırılır; takım değiştiren oyuncular burada çıkar."); return@Column }
        val sira = remember(hepsi) { hepsi.groupingBy { it.lig }.eachCount().entries.filter { it.key.isNotEmpty() }.sortedByDescending { it.value }.map { it.key } }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) { Cip("Hepsi", lig.isEmpty()) { lig = "" }; sira.forEach { x -> Cip(x.removePrefix("Trendyol "), lig == x) { lig = x } } }
        fun benim(t: Dizin.Transfer) = listOfNotNull(t.eski, t.yeni).any { Depo.favori(it.id) }
        val l = if (lig.isEmpty()) hepsi else hepsi.filter { it.lig == lig }; val fav = l.filter(::benim); val gunler = (l - fav.toSet()).groupBy { it.gun }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fav.isNotEmpty()) { item { Yazi("Yıldızladığın takımlar", Modifier.padding(start = 6.dp, top = 4.dp), r.soluk, 13.sp, FontWeight.SemiBold) }; items(fav) { TransferKarti(it, true) } }
            gunler.forEach { (g, x) -> item { Yazi(gunAdi(g), Modifier.padding(start = 6.dp, top = 8.dp), r.soluk, 13.sp, FontWeight.SemiBold) }; items(x) { TransferKarti(it, false) } }
        }
    }
}

fun tarihTs(s: String): Long = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s)!!.time }.getOrDefault(0L)

/** Solda oyuncu, üstte adı, altında eski kulüpten yeniye geçiş. */
@Composable
fun TransferKarti(t: Dizin.Transfer, gun: Boolean, kapat: (() -> Unit)? = null) { val r = R_
    Box(Modifier.fillMaxWidth().kart(r, 22.dp).clickable { Yol.oyuncu(Kisi(0, t.ad, t.slug)) }) {
        Column {
            Row(Modifier.fillMaxWidth().height(42.dp).background(if (r.koyu) Color(0xFF0C1014) else Color(0xFF1B222B)).padding(start = 88.dp, end = if (kapat == null) 14.dp else 46.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(t.ad, Modifier.weight(1f), Color.White, 16.sp, FontWeight.Bold); if (gun) Yazi(gunAdi(t.gun), renk = Color(0xB3FFFFFF), boy = 12.sp) }
            Row(Modifier.fillMaxWidth().padding(start = 84.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Taraf(t.eski, t.eskiAd.ifEmpty { "Serbest" }, Modifier.weight(1f))
                Row(Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE7C98A)).padding(10.dp, 7.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("Transfer", renk = Color(0xFF3A2C0C), boy = 12.sp, kalin = FontWeight.Bold); Ikon(Ik.ILERI, Color(0xFF3A2C0C), 13.dp, Modifier.padding(start = 3.dp)) }
                Taraf(t.yeni, t.yeniAd, Modifier.weight(1f))
            }
        }
        Box(Modifier.padding(start = 12.dp, top = 10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(r.kart).padding(3.dp)) { OyuncuFoto(t.slug, 62.dp) }
        if (kapat != null) Box(Modifier.align(Alignment.TopEnd).size(42.dp).clickable(onClick = kapat), contentAlignment = Alignment.Center) { Ikon(Ik.KAPAT, Color.White, 15.dp) }
    } }

@Composable
private fun Taraf(t: Takim?, ad: String, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
    if (t != null) Logo(t, 40.dp) else Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(R_.kart2), contentAlignment = Alignment.Center) { Ikon(Ik.KALKAN, R_.soluk, 20.dp) }
    Yazi(ad, Modifier.padding(top = 5.dp), boy = 12.sp, kalin = FontWeight.SemiBold, hiza = androidx.compose.ui.text.style.TextAlign.Center, satir = 2) }
