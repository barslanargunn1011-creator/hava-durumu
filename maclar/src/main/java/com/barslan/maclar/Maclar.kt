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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

/** Günün maçları; ekran dönse, sekme değişse de durur. */
object Gun {
    var secili by mutableLongStateOf(gunBasi(System.currentTimeMillis()))
    var veri by mutableStateOf<Pair<Long, List<LigMac>>?>(null); private set
    var hata by mutableStateOf(false); private set
    var yalnizCanli by mutableStateOf(false)
    val acik = mutableStateMapOf<Int, Boolean>()
    var alt by mutableStateOf<Pair<Long, List<LigMac>>?>(null); private set
    suspend fun altAl(gun: Long) { if (alt?.first != gun) { val y = Depo.altGun(gun, true); if (y.isNotEmpty()) alt = gun to y }; val y = Depo.altGun(gun, false); alt = gun to y }
    val gol = mutableStateMapOf<Int, Long>() // az önce gol olan maçlar
    suspend fun al(gun: Long, omur: Long) {
        try {
            val y = Depo.gun(gun, omur); val eski = veri
            if (eski?.first == gun) { val e = eski.second.flatMap { it.maclar }.associateBy { it.id }
                for (m in y.flatMap { it.maclar }) { val o = e[m.id] ?: continue; if (m.canli && o.canli && (m.skorEv ?: 0) + (m.skorDep ?: 0) > (o.skorEv ?: 0) + (o.skorDep ?: 0)) gol[m.id] = System.currentTimeMillis() } }
            veri = gun to y; hata = false
        } catch (e: CancellationException) { throw e } catch (e: Exception) { hata = veri?.first != gun }
    }
}

@Composable
fun simdiki(ms: Long = 15_000): Long { var t by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(ms) { while (true) { delay(ms); t = System.currentTimeMillis() } }; return t }

@Composable
fun MaclarEkrani() {
    val r = R_; val simdi = simdiki(); val bugun = gunBasi(simdi); val yasam = LocalLifecycleOwner.current; var tur by remember { mutableIntStateOf(0) }
    if (Yol.spor == 1) BasketYukle(Gun.secili, tur)
    LaunchedEffect(Gun.secili, tur, Yol.spor) {
        if (Yol.spor == 1) return@LaunchedEffect
        yasam.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val g = Gun.secili; Gun.al(g, 60_000)
            while (true) {
                val t = System.currentTimeMillis(); val l = Gun.veri?.second.orEmpty().flatMap { it.maclar }
                val yakin = l.any { it.canli || (it.durum == "preMatch" && t > it.ts - 180_000 && t < it.ts + 5_400_000) }
                delay(if (yakin) 25_000 else 180_000); Gun.al(g, 0)
            }
        }
    }
    LaunchedEffect(Gun.secili, tur, Yol.spor, Depo.favoriler) {
        if (Yol.spor == 1 || Depo.favoriler.none { it.id < 0 }) return@LaunchedEffect
        yasam.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { Gun.altAl(Gun.secili); delay(120_000) } }
    }
    val veri = Gun.veri?.takeIf { it.first == Gun.secili }?.second?.let { v -> v + Gun.alt?.takeIf { it.first == Gun.secili }?.second.orEmpty().filter { a -> a.maclar.any { m -> Depo.favori(m.ev.id) || Depo.favori(m.dep.id) } } }
    val canliSay = if (Yol.spor == 1) (if (BGun.gun == Gun.secili) BGun.veri.values.sumOf { l -> l.count { it.canli } } else 0) else veri.orEmpty().sumOf { l -> l.maclar.count { it.canli } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) { listOf("Futbol", "Basketbol").forEachIndexed { i, t -> Yazi(t, Modifier.clickable { Yol.spor = i }, if (Yol.spor == i) r.yazi else r.soluk.copy(alpha = .55f), 24.sp, FontWeight.ExtraBold) } }
            if (Gun.secili != bugun) Cip("Bugün", false) { Gun.secili = bugun } else
            Row(Modifier.clip(RoundedCornerShape(16.dp)).background(if (Gun.yalnizCanli) r.vurgu else r.kart).clickable { Gun.yalnizCanli = !Gun.yalnizCanli }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                val y = if (Gun.yalnizCanli) r.vurguUstu else if (canliSay > 0) r.vurgu else r.soluk
                if (canliSay > 0) { Nokta(y); Spacer(Modifier.width(7.dp)) }
                Yazi(if (canliSay > 0) "Canlı $canliSay" else "Canlı", renk = y, boy = 13.sp, kalin = FontWeight.Bold)
            }
        }
        GunSeridi(bugun)
        if (Yol.spor == 1) { BasketGunu(simdi) { tur++ }; return@Column }
        // Takımın maçı sonradan gelirse listenin üstünde gizli kalmasın
        val kay = rememberLazyListState(); val favVar = veri.orEmpty().any { l -> l.maclar.any { Depo.favori(it.ev.id) || Depo.favori(it.dep.id) } }
        LaunchedEffect(Gun.secili) { kay.scrollToItem(0) }
        LaunchedEffect(Gun.secili, favVar) { if (favVar) { withFrameNanos { }; if (kay.firstVisibleItemIndex <= 1 && kay.firstVisibleItemScrollOffset < 40) kay.scrollToItem(0) } }
        LazyColumn(Modifier.fillMaxSize(), kay, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (veri == null) { item { if (Gun.hata) Bos("Maçlar alınamadı. İnternetini kontrol et.", dugme = "Tekrar dene") { tur++ } else Bekle() }; return@LazyColumn }
            val suz = if (Gun.yalnizCanli) veri.map { it.copy(maclar = it.maclar.filter { m -> m.canli }) }.filter { it.maclar.isNotEmpty() } else veri
            if (suz.isEmpty()) { item { if (Gun.yalnizCanli) Bos("Şu an oynanan maç yok.", dugme = "Bütün maçlar") { Gun.yalnizCanli = false } else Bos("Bu gün için maç yok.") }; return@LazyColumn }
            val fav = suz.flatMap { it.maclar }.filter { Depo.favori(it.ev.id) || Depo.favori(it.dep.id) }
            if (fav.isNotEmpty()) item("fav") { Column(Modifier.kart(r).padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Ikon(Ik.YILDIZ_DOLU, r.vurgu, 14.dp); Spacer(Modifier.width(7.dp)); Yazi(if (Depo.favoriler.size > 1) "Takımların" else "Takımın", renk = r.soluk, boy = 13.sp, kalin = FontWeight.Bold) }
                fav.forEach { MacSatiri(it, simdi, lig = true) } } }
            val kalan = suz.map { it.copy(maclar = it.maclar - fav.toSet()) }.filter { it.maclar.isNotEmpty() }
                .sortedBy { (if (it.lig.id in Depo.ligler) 0 else 1000) + (LIG_SIRA[it.lig.id] ?: 500) }
            items(kalan, key = { it.lig.id.toString() + it.lig.slug }) { l ->
                val acik = Gun.yalnizCanli || (Gun.acik[l.lig.id] ?: (l.lig.id in Depo.ligler || (LIG_SIRA[l.lig.id] ?: 99) < 11 || l.maclar.any { it.canli }))
                Column(Modifier.animateItem().kart(r).padding(horizontal = 14.dp, vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth().clickable { Gun.acik[l.lig.id] = !acik }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (l.lig.logo.isNotEmpty()) { LigLogo(l.lig.logo, 24.dp); Spacer(Modifier.width(9.dp)) }
                        val c = l.maclar.count { it.canli }
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { Yazi(l.lig.ad, Modifier.weight(1f, false), boy = 14.sp, kalin = FontWeight.Bold); Spacer(Modifier.width(8.dp)); Yazi(if (c > 0) "$c canlı" else "${l.maclar.size}", renk = if (c > 0) r.vurgu else r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold) }
                        if (LIGLER.any { it.id == l.lig.id }) Yazi("Puan durumu", Modifier.clip(RoundedCornerShape(10.dp)).clickable { Yol.lig(l.lig) }.padding(8.dp, 4.dp), r.soluk, 12.sp, FontWeight.SemiBold)
                        Ikon(if (acik) Ik.YUKARI else Ik.ASAGI, r.soluk, 16.dp)
                    }
                    if (acik) l.maclar.forEach { MacSatiri(it, simdi) }
                }
            }
        }
    }
}

/** Lig amblemleri koyu renkli; koyu görünümde açık bir zemine konur. */
@Composable
fun LigLogo(url: String, boy: androidx.compose.ui.unit.Dp) { if (url.isNotEmpty()) Box(Modifier.size(boy).clip(RoundedCornerShape(boy * .28f)).background(if (R_.koyu) Color(0xFFF1F4F7) else Color(0xFFF3F5F9)).padding(boy * .1f)) { Resim(url, boy * .8f) } }

@Composable
fun Cip(t: String, secili: Boolean, bas: () -> Unit) { val r = R_; Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (secili) r.vurgu else r.kart).clickable(onClick = bas).padding(horizontal = 14.dp, vertical = 9.dp)) { Yazi(t, renk = if (secili) r.vurguUstu else r.soluk, boy = 13.sp, kalin = FontWeight.SemiBold) } }

@Composable
private fun GunSeridi(bugun: Long) {
    val r = R_; val gunler = remember(bugun) { (-30..60).map { gunBasi(gunEkle(bugun + 43_200_000, it)) } }
    val s = rememberLazyListState((gunler.indexOf(Gun.secili) - 2).coerceAtLeast(0))
    LaunchedEffect(Gun.secili) { if (Gun.secili != bugun) Gun.yalnizCanli = false; gunler.indexOf(Gun.secili).let { if (it >= 0) s.animateScrollToItem((it - 2).coerceAtLeast(0)) } }
    BoxWithConstraints { val en = (maxWidth - 32.dp - 28.dp) / 5
        LazyRow(state = s, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(gunler, key = { it }) { g -> val on = g == Gun.secili
                Column(Modifier.width(en).clip(RoundedCornerShape(16.dp)).background(if (on) r.vurgu else r.kart).clickable { Gun.secili = g }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Yazi(if (g == bugun) "Bugün" else bic(g, "EEE"), renk = if (on) r.vurguUstu else r.soluk, boy = 12.sp, kalin = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    Yazi(bic(g, "d"), renk = if (on) r.vurguUstu else r.yazi, boy = 17.sp, kalin = FontWeight.Bold)
                    Yazi(bic(g, "MMM"), renk = if (on) r.vurguUstu else r.soluk, boy = 10.sp)
                }
            }
        } }
}

@Composable
fun MacSatiri(m: Mac, simdi: Long, lig: Boolean = false, tarih: Boolean = false) {
    val r = R_; val gol = (Gun.gol[m.id] ?: 0) > simdi - 45_000
    Cizgi()
    Row(Modifier.fillMaxWidth().background(if (gol) r.vurgu.copy(alpha = .13f) else Color.Transparent).clickable { Yol.mac(m) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(if (tarih) 62.dp else 48.dp)) {
            if (tarih) Yazi(gunYazi(m.ts, simdi).substringBeforeLast(" ".takeIf { gunYazi(m.ts, simdi).count { it == ' ' } > 1 } ?: "¤"), renk = r.soluk, boy = 12.sp)
            if (m.canli) Row(verticalAlignment = Alignment.CenterVertically) { Yazi(if (gol) "GOL" else durumYazi(m, simdi), renk = r.vurgu, boy = 13.sp, kalin = FontWeight.Bold); Spacer(Modifier.width(4.dp)); Nokta(r.vurgu, 5.dp) }
            else Yazi(durumYazi(m, simdi), renk = if (m.bitti || tarih) r.soluk else r.yazi, boy = 13.sp, kalin = if (m.bitti || tarih) FontWeight.Normal else FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f)) {
            if (lig && m.lig != null) Yazi(m.lig.ad, Modifier.padding(bottom = 2.dp), r.soluk, 11.sp)
            for ((t, sk, dig) in listOf(Triple(m.ev, m.skorEv, m.skorDep), Triple(m.dep, m.skorDep, m.skorEv))) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                val yendi = m.bitti && m.skorlu && sk!! > dig!!
                Logo(t, 23.dp); Spacer(Modifier.width(9.dp))
                Yazi(t.ad, Modifier.weight(1f), if (m.bitti && !yendi && sk != dig) r.soluk else r.yazi, 15.sp, if (yendi) FontWeight.SemiBold else FontWeight.Normal)
                if (m.skorlu) Yazi("$sk", Modifier.padding(start = 8.dp), if (m.canli) r.vurgu else if (m.bitti && !yendi && sk != dig) r.soluk else r.yazi, 17.sp, FontWeight.ExtraBold)
            }
        }
    }
}

// ---- Favoriler
@Composable
fun FavorilerEkrani() {
    val r = R_; val simdi = simdiki()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi("Favoriler", Modifier.weight(1f), boy = 27.sp, kalin = FontWeight.ExtraBold); Dugme(Ik.ARTI, r.vurgu) { Yol.git(Sayfa.TakimSec) } } }
        if (Depo.favoriler.isEmpty()) item { Bos("Takımını ekle; maçları en üstte görünür, golleri bildirim olarak gelir.", dugme = "Takım seç") { Yol.git(Sayfa.TakimSec) } }
        item("basket") { val b by produceState<List<BMac>>(emptyList(), Depo.bFav, Depo.favoriler) { value = try { Depo.io { Basket.yaklasan() } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() } }
            if (b.isNotEmpty()) Column(Modifier.kart(r).padding(14.dp, 6.dp)) { Yazi("Basketbol, bugün ve yarın", Modifier.padding(vertical = 8.dp), r.soluk, 13.sp, FontWeight.Bold); b.forEach { BMacSatiri(it, simdi, lig = true, tarih = true) } } }
        items(Depo.favoriler, key = { it.id }) { t ->
            Column(Modifier.kart(r).padding(14.dp, 10.dp)) {
                Row(Modifier.fillMaxWidth().clickable { Yol.takim(t) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Logo(t, 40.dp); Spacer(Modifier.width(12.dp)); Yazi(t.ad, Modifier.weight(1f), boy = 18.sp, kalin = FontWeight.Bold); Ikon(Ik.ILERI, r.soluk, 18.dp) }
                Goster(yukle(t.id) { Depo.takimMaclari(t.id) }) { l ->
                    val canli = l.filter { it.canli }; val son = l.filter { it.skorlu && !it.canli }.takeLast(2); val gelen = l.filter { it.baslamadi && it.ts > simdi - 3 * 3_600_000L }.take(3)
                    for ((ad, x) in listOf("Şimdi" to canli, "Sıradaki" to gelen, "Son" to son.reversed())) if (x.isNotEmpty()) { Yazi(ad, Modifier.padding(top = 10.dp, bottom = 6.dp), r.soluk, 12.sp, FontWeight.Bold); x.forEach { MacSatiri(it, simdi, lig = true, tarih = true) } }
                    if (l.isEmpty()) Yazi("Bu sezon için maç bulunamadı.", Modifier.padding(vertical = 10.dp), r.soluk, 13.sp)
                }
            }
        }
    }
}

@Composable
fun TakimSecEkrani(geri: () -> Unit) {
    val r = R_; val c = LocalContext.current; var lig by rememberSaveable { mutableIntStateOf(0) }; var ara by rememberSaveable { mutableStateOf("") }
    val sec = remember { LIGLER.filter { !it.basket } }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        UstCubuk("Takım seç", geri)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) { sec.forEachIndexed { i, l -> Cip(l.ad.removePrefix("Trendyol ").removePrefix("UEFA ").removePrefix("Ziraat "), i == lig) { lig = i } } }
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).kart(r, 16.dp).padding(14.dp, 12.dp)) { if (ara.isEmpty()) Yazi("Bu ligde ara", renk = r.soluk); BasicTextField(ara, { ara = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(r.yazi, 15.sp), cursorBrush = SolidColor(r.vurgu)) }
        Goster(yukle(lig) { Depo.lig(sec[lig].slug, 24 * 3_600_000L) }) { b ->
            val l = b?.takimlar.orEmpty().filter { ara.lowercase(TR) in it.ad.lowercase(TR) }.sortedWith(compareBy(java.text.Collator.getInstance(TR)) { it.ad })
            LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                if (l.isEmpty()) item { Bos("Takım bulunamadı.") }
                items(l, key = { it.id }) { t -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { Depo.favoriDegis(c, t) }.padding(8.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Logo(t, 34.dp); Spacer(Modifier.width(12.dp)); Yazi(t.ad, Modifier.weight(1f), boy = 16.sp); val f = Depo.favori(t.id); Ikon(if (f) Ik.YILDIZ_DOLU else Ik.YILDIZ, if (f) r.vurgu else r.soluk) } }
            }
        }
    }
}
