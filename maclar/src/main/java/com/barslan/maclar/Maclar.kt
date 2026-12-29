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
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); Haberler.iste() }
    LaunchedEffect(Gun.secili, tur, Yol.spor, Depo.favoriler) {
        if (Yol.spor != 0 || Depo.favoriler.none { it.id < 0 }) return@LaunchedEffect
        yasam.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { Gun.altAl(Gun.secili); delay(120_000) } }
    }
    val veri = Gun.veri?.takeIf { it.first == Gun.secili }?.second?.let { v -> v + Gun.alt?.takeIf { it.first == Gun.secili }?.second.orEmpty().filter { a -> a.maclar.any { m -> Depo.favori(m.ev.id) || Depo.favori(m.dep.id) } } }
    val canliSay = if (Yol.spor == 1) (if (BGun.gun == Gun.secili) BGun.veri.values.sumOf { l -> l.count { it.canli } } else 0) else veri.orEmpty().sumOf { l -> l.maclar.count { it.canli } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) { SPORLAR.forEachIndexed { i, t -> Row(Modifier.clickable { Yol.spor = i }, verticalAlignment = Alignment.CenterVertically) { SporIkon(i, if (Yol.spor == i) 30.dp else 25.dp); Spacer(Modifier.width(7.dp)); Yazi(t, renk = if (Yol.spor == i) r.yazi else r.soluk.copy(alpha = .55f), boy = 20.sp, kalin = FontWeight.ExtraBold) } } }
            if (Yol.spor >= 3 || (Yol.spor == 2 && Gun.secili == bugun)) Unit else if (Gun.secili != bugun) Cip("Bugün", false) { Gun.secili = bugun } else
            Row(Modifier.clip(RoundedCornerShape(16.dp)).background(if (Gun.yalnizCanli) r.vurgu else r.kart).clickable { Gun.yalnizCanli = !Gun.yalnizCanli }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                val y = if (Gun.yalnizCanli) r.vurguUstu else if (canliSay > 0) r.vurgu else r.soluk
                if (canliSay > 0) { Nokta(y); Spacer(Modifier.width(7.dp)) }
                Yazi(if (canliSay > 0) "Canlı $canliSay" else "Canlı", renk = y, boy = 13.sp, kalin = FontWeight.Bold)
            }
        }
        if (Yol.spor >= 3) { key(Yol.spor) { DigerSpor(Yol.spor) }; return@Column }
        GunSeridi(bugun)
        if (Yol.spor == 2) { VoleyGunu(simdi); return@Column }
        if (Yol.spor == 1) { BasketGunu(simdi) { tur++ }; return@Column }
        // Takımın maçı sonradan gelirse listenin üstünde gizli kalmasın
        val kay = rememberLazyListState(); val favVar = veri.orEmpty().any { l -> l.maclar.any { Depo.favori(it.ev.id) || Depo.favori(it.dep.id) } }
        LaunchedEffect(Gun.secili) { kay.scrollToItem(0) }
        LaunchedEffect(Gun.secili, favVar) { if (favVar) { withFrameNanos { }; if (kay.firstVisibleItemIndex <= 1 && kay.firstVisibleItemScrollOffset < 40) kay.scrollToItem(0) } }
        LazyColumn(Modifier.fillMaxSize(), kay, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (Gun.secili == bugun && !Gun.yalnizCanli) {
                Haberler.liste?.firstOrNull { it.resim.isNotEmpty() && it.url !in Depo.kapali }?.takeIf { "haber" + bugun !in Depo.kapali }?.let { h -> item("haber") { HaberKarti(h) { Depo.kapat("haber" + bugun) } } }
                Dizin.veri?.transfer?.firstOrNull { it.eskiAd.isNotEmpty() && simdi - tarihTs(it.gun) < 4 * 86_400_000L }?.takeIf { "tr" + it.slug + it.gun !in Depo.kapali }?.let { t -> item("transfer") { TransferKarti(t, false) { Depo.kapat("tr" + t.slug + t.gun) } } }
            }
            if (veri == null) { item { if (Gun.hata) Bos("Maçlar alınamadı. İnternetini kontrol et.", dugme = "Tekrar dene") { tur++ } else Bekle() }; return@LazyColumn }
            val suz = if (Gun.yalnizCanli) veri.map { it.copy(maclar = it.maclar.filter { m -> m.canli }) }.filter { it.maclar.isNotEmpty() } else veri
            if (suz.isEmpty()) { item { if (Gun.yalnizCanli) Bos("Şu an oynanan maç yok.", dugme = "Bütün maçlar") { Gun.yalnizCanli = false } else Bos("Bu gün için maç yok.") }; return@LazyColumn }
            val fav = suz.flatMap { it.maclar }.filter { Depo.favori(it.ev.id) || Depo.favori(it.dep.id) }
            if (fav.isNotEmpty()) item("fav") { AfisSirasi(fav.sortedBy { if (it.canli) 0 else if (it.baslamadi) 1 else 2 }) { m, mod -> MacAfisi(m, simdi, mod) } }
            val kalan = suz.map { it.copy(maclar = it.maclar - fav.toSet()) }.filter { it.maclar.isNotEmpty() }
                .sortedBy { (if (it.lig.id in Depo.ligler) 0 else 1000) + (LIG_SIRA[it.lig.id] ?: 500) }
            items(kalan, key = { it.lig.id.toString() + it.lig.slug }) { l ->
                // Sayfası olan ligler hep açık, başlığı ligin sayfasına götürür; ötekiler başlığa dokununca açılır
                val sayfa = LIGLER.any { it.id == l.lig.id && !it.slug.startsWith(Hesap.ON) } || l.lig.slug.startsWith("tff:")
                val acik = sayfa || Gun.yalnizCanli || (Gun.acik[l.lig.id] ?: l.maclar.any { it.canli })
                Column(Modifier.animateItem().kart(r)) {
                    LigBasligi(l.lig.logo, l.lig.ad, l.maclar.size, l.maclar.count { it.canli }, if (sayfa) Ik.ILERI else if (acik) Ik.YUKARI else Ik.ASAGI) { if (sayfa) Yol.lig(l.lig) else Gun.acik[l.lig.id] = !acik }
                    if (acik) l.maclar.forEach { TekMac(it, simdi) }
                }
            }
        }
    }
}

@Composable
fun LigBasligi(logo: String, ad: String, sayi: Int, canli: Int, ikon: Ik, bas: () -> Unit) { val r = R_
    Row(Modifier.fillMaxWidth().clickable(onClick = bas).padding(14.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (logo.isNotEmpty()) { LigLogo(logo, 32.dp); Spacer(Modifier.width(9.dp)) }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Yazi(ad, Modifier.weight(1f, false), boy = 14.sp, kalin = FontWeight.Bold); Spacer(Modifier.width(8.dp))
            Yazi(if (canli > 0) "$canli canlı" else "$sayi", renk = if (canli > 0) r.vurgu else r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold)
        }
        Ikon(ikon, r.soluk, 16.dp)
    } }

/** Tek satırlık maç: takımlar iki yanda, skor ya da saat ortada. */
@Composable
fun TekSatir(ev: Takim, dep: Takim, se: Int?, sd: Int?, durum: String, canli: Boolean, bitti: Boolean, parla: Boolean = false, bas: () -> Unit) { val r = R_; val var_ = se != null && sd != null
    Box(Modifier.padding(horizontal = 14.dp)) { Cizgi() }
    Row(Modifier.fillMaxWidth().background(if (parla) r.vurgu.copy(alpha = .13f) else Color.Transparent).clickable(onClick = bas).padding(10.dp, 9.dp).heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun RowScope.ad(t: Takim, b: Int?, d: Int?, h: TextAlign) = Yazi(t.ad, Modifier.weight(1f), if (bitti && var_ && b!! < d!!) r.soluk else r.yazi, 13.5.sp, if (bitti && var_ && b!! > d!!) FontWeight.Bold else FontWeight.Medium, h, 2)
        ad(ev, se, sd, TextAlign.End); Spacer(Modifier.width(8.dp)); Logo(ev, 24.dp)
        Column(Modifier.widthIn(min = 68.dp).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (var_) { Yazi("$se - $sd", renk = if (canli) r.vurgu else r.yazi, boy = 17.sp, kalin = FontWeight.ExtraBold); Yazi(durum, renk = if (canli) r.vurgu else r.soluk, boy = 11.sp, kalin = FontWeight.SemiBold) }
            else Yazi(durum, renk = if (canli) r.vurgu else r.yazi, boy = 14.sp, kalin = FontWeight.Bold)
        }
        Logo(dep, 24.dp); Spacer(Modifier.width(8.dp)); ad(dep, sd, se, TextAlign.Start)
    } }

@Composable
fun TekMac(m: Mac, simdi: Long) { val gol = (Gun.gol[m.id] ?: 0) > simdi - 45_000
    TekSatir(m.ev, m.dep, m.skorEv.takeIf { m.skorlu }, m.skorDep.takeIf { m.skorlu }, if (gol) "GOL" else durumYazi(m, simdi), m.canli, m.bitti, gol) { Yol.mac(m) } }

/** Yıldızlı takımların günün maçı; birden çoksa yana kayar. */
@Composable
fun <T> AfisSirasi(l: List<T>, kart: @Composable (T, Modifier) -> Unit) {
    if (l.size == 1) kart(l[0], Modifier.fillMaxWidth()) else BoxWithConstraints { val en = maxWidth * .9f
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) { l.forEach { kart(it, Modifier.width(en)) } } } }

@Composable
fun BuyukAfis(ust: String, ev: Takim, dep: Takim, orta: String, durum: String, canli: Boolean, m: Modifier, bas: () -> Unit, alt: @Composable () -> Unit = {}) { val r = R_; val ak = Color.White; val soluk = Color(0xCCFFFFFF)
    Column(m.clip(RoundedCornerShape(26.dp)).background(r.afis).clickable(onClick = bas).padding(10.dp, 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Yazi(ust, Modifier.padding(horizontal = 8.dp), soluk, 12.sp)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun RowScope.takim(t: Takim) = Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) { Logo(t, 48.dp) }; Yazi(t.ad, Modifier.padding(top = 6.dp), ak, 14.sp, FontWeight.Bold, TextAlign.Center, 2) }
            takim(ev)
            Column(Modifier.widthIn(min = 104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Yazi(orta, renk = ak, boy = if (orta.length > 5) 30.sp else 38.sp, kalin = FontWeight.Black)
                if (canli) Yazi(durum, Modifier.padding(top = 3.dp).clip(RoundedCornerShape(11.dp)).background(if (r.koyu) r.vurgu else Color(0xFFE30B2C)).padding(11.dp, 3.dp), if (r.koyu) r.vurguUstu else ak, 13.sp, FontWeight.Bold) else Yazi(durum, renk = soluk, boy = 13.sp, kalin = FontWeight.SemiBold)
            }
            takim(dep)
        }
        alt()
    } }

@Composable
fun MacAfisi(m: Mac, simdi: Long, mod: Modifier) {
    // Golleri atanlar için ayrıntı yalnızca skor değişince yeniden okunur
    val d by produceState<Detay?>(null, m.id, m.skorEv, m.skorDep, m.bitti) { if (m.skorlu && (m.skorEv ?: 0) + (m.skorDep ?: 0) > 0) try { value = if ((m.lig?.id ?: 0) < 0) Depo.io { Tff.detay(m.id, m) } else Depo.detay(m.id, m.ev.id, m.dep.id, if (m.bitti) 1_800_000 else 0) } catch (e: CancellationException) { throw e } catch (e: Exception) { } }
    BuyukAfis(listOf(m.lig?.ad.orEmpty(), if (m.hafta > 0) "${m.hafta}. hafta" else "").filter { it.isNotEmpty() }.joinToString("  ·  "), m.ev, m.dep, if (m.skorlu) "${m.skorEv}-${m.skorDep}" else if (m.saatsiz) "Saat ?" else saat(m.ts),
        when { m.canli -> if (m.durum == "halfTime") "Devre arası" else dakikaYazi(m, simdi); m.bitti -> "Maç bitti"; m.durum == "postponed" -> "Ertelendi"; m.durum == "canceled" -> "İptal"; else -> gunYazi(m.ts, simdi) }, m.canli, mod, { Yol.mac(m) }) { GolSatiri(d, Color(0xCCFFFFFF)) }
}

/** Lig amblemleri koyu renkli; koyu görünümde açık bir zemine konur. */
@Composable
fun LigLogo(url: String, boy: androidx.compose.ui.unit.Dp) { if (url.isNotEmpty()) Resim(url, boy, hale = true, lig = true) }

@Composable
fun Cip(t: String, secili: Boolean, spor: Int = -1, bas: () -> Unit) { val r = R_; Row(Modifier.clip(RoundedCornerShape(16.dp)).background(if (secili) r.vurgu else r.kart).clickable(onClick = bas).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { if (spor >= 0) { SporIkon(spor, 20.dp); Spacer(Modifier.width(7.dp)) }; Yazi(t, renk = if (secili) r.vurguUstu else r.soluk, boy = 13.sp, kalin = FontWeight.SemiBold) } }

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
        item { Spacer(Modifier.height(1.dp)) }
        if (Depo.favoriler.isEmpty()) item { Bos("Takımını ekle; maçları en üstte görünür, golleri bildirim olarak gelir.", dugme = "Takım seç") { Yol.git(Sayfa.TakimSec) } }
        item("basket") { val b by produceState<List<BMac>>(emptyList(), Depo.bFav, Depo.favoriler) { value = try { Depo.io { Basket.yaklasan() } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() } }
            if (b.isNotEmpty()) Column(Modifier.kart(r).padding(14.dp, 6.dp)) { Yazi("Basketbol, bugün ve yarın", Modifier.padding(vertical = 8.dp), r.soluk, 13.sp, FontWeight.Bold); b.forEach { BMacSatiri(it, simdi, lig = true, tarih = true) } } }
        item("yildiz") { YildizListesi() }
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
        UstCubuk("Takım seç", geri, { SeritSimge(Ik.KALKAN) })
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
