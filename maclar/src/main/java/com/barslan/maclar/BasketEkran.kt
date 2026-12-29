package com.barslan.maclar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import android.content.Context

/** Basketbolda seçili günün maçları; her lig kendi sitesinden, geldikçe eklenir. */
object BGun {
    val veri = mutableStateMapOf<BLig, List<BMac>>(); var gun by mutableLongStateOf(0L); private set; val hata = mutableStateMapOf<BLig, Boolean>(); val acik = mutableStateMapOf<BLig, Boolean>()
    suspend fun al(l: BLig, g: Long, omur: Long) {
        if (gun != g) { gun = g; veri.clear(); hata.clear() }
        try { val y = Depo.io { Basket.gun(l, g, omur) }; if (gun == g) { veri[l] = y; hata.remove(l) } } catch (e: CancellationException) { throw e } catch (e: Exception) { if (gun == g && l !in veri) hata[l] = true }
    }
}
private fun yakin(l: List<BMac>?): Boolean { val t = System.currentTimeMillis(); return l.orEmpty().any { it.canli || (it.durum == 0 && t > it.ts - 180_000 && t < it.ts + 3 * 3_600_000L) } }

/** Ligleri aynı anda yükler; canlı maçı olan lig yarım dakikada bir yenilenir. */
@Composable
fun BasketYukle(gun: Long, tur: Int) { val yasam = LocalLifecycleOwner.current
    BLig.entries.forEach { l -> LaunchedEffect(l, gun, tur) { yasam.repeatOnLifecycle(Lifecycle.State.STARTED) { BGun.al(l, gun, 60_000); while (true) { delay(if (yakin(BGun.veri[l])) 30_000 else 300_000); BGun.al(l, gun, 0) } } } } }

@Composable
fun BLogo(t: BTakim, boy: androidx.compose.ui.unit.Dp) = Logo(t.t, boy)

private fun kisaPeriyot(m: BMac) = if (m.saat == "Devre") "Devre" else listOf(if (m.periyot in 1..4) "${m.periyot}Ç" else if (m.periyot > 4) "UZ" else "Canlı", m.saat).filter { it.isNotEmpty() }.joinToString(" ")

@Composable
fun BasketGunu(simdi: Long, yenile: () -> Unit) { val r = R_
    // Ligler sırayla yüklenir; üste sonradan gelen lig, kullanıcı kaydırmadıysa listenin dışında kalmasın
    val kay = androidx.compose.foundation.lazy.rememberLazyListState(); val suruk by kay.interactionSource.collectIsDraggedAsState(); var elle by remember(Gun.secili) { mutableStateOf(false) }
    LaunchedEffect(suruk) { if (suruk) elle = true }; LaunchedEffect(Gun.secili, BGun.gun, BGun.veri.values.count { it.isNotEmpty() }) { if (!elle) { withFrameNanos { }; kay.scrollToItem(0) } }
    LazyColumn(Modifier.fillMaxSize(), kay, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val ayni = BGun.gun == Gun.secili; val hepsi = if (ayni) BLig.entries.associateWith { l -> BGun.veri[l].orEmpty().filter { !Gun.yalnizCanli || it.canli } } else emptyMap()
        val fav = hepsi.values.flatten().filter { bFavori(it.ev) || bFavori(it.dep) }.sortedBy { it.ts }
        if (fav.isNotEmpty()) item("fav") { AfisSirasi(fav.sortedBy { if (it.canli) 0 else if (it.bitti) 2 else 1 }) { m, mod -> BuyukAfis(listOf(m.lig.ad, m.hafta).filter { it.isNotEmpty() }.joinToString("  ·  "), m.ev.t, m.dep.t, if (m.skorlu) "${m.sEv}-${m.sDep}" else if (m.saatsiz) "Saat ?" else saat(m.ts), if (m.canli) kisaPeriyot(m) else if (m.bitti) "Maç bitti" else if (m.durum == 3) "Ertelendi" else gunYazi(m.ts, simdi), m.canli, mod, { Yol.git(Sayfa.BMacS(m)) }) } }
        BLig.entries.forEach { l -> val x = hepsi[l].orEmpty() - fav.toSet()
            if (x.isNotEmpty()) item(l.name) { Column(Modifier.kart(r)) {
                LigBasligi(l.logo, l.ad, x.size, x.count { it.canli }, Ik.ILERI) { Yol.git(Sayfa.BLigS(l)) }
                x.forEach { m -> TekSatir(m.ev.t, m.dep.t, m.sEv.takeIf { m.skorlu }, m.sDep.takeIf { m.skorlu }, if (m.canli) kisaPeriyot(m) else if (m.bitti) (if (m.cEv.size > 4 || m.periyot > 4) "MS (UZ)" else "MS") else if (m.durum == 3) "Ert." else if (m.saatsiz) "Saat ?" else saat(m.ts), m.canli, m.bitti) { Yol.git(Sayfa.BMacS(m)) } } } } }
        val bekleyen = !ayni || BLig.entries.any { it !in BGun.veri && BGun.hata[it] != true }; val hatali = if (ayni) BLig.entries.filter { BGun.hata[it] == true } else emptyList()
        if (bekleyen) item("bekle") { Bekle() } else if (hatali.size == BLig.entries.size) item("hata") { Bos("Maçlar alınamadı. İnternetini kontrol et.", dugme = "Tekrar dene", bas = yenile) }
        else { if (hepsi.values.all { it.isEmpty() }) item("bos") { if (Gun.yalnizCanli) Bos("Şu an oynanan basketbol maçı yok.", dugme = "Bütün maçlar") { Gun.yalnizCanli = false } else Bos("Bu gün için basketbol maçı yok.") }; if (hatali.isNotEmpty()) item("eksik") { Bos("Alınamadı: " + hatali.joinToString(", ") { it.ad }, dugme = "Tekrar dene", bas = yenile) } }
    }
}

@Composable
fun BMacSatiri(m: BMac, simdi: Long, lig: Boolean = false, tarih: Boolean = false) { val r = R_
    Cizgi()
    Row(Modifier.fillMaxWidth().clickable { Yol.git(Sayfa.BMacS(m)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(62.dp)) {
            if (tarih) Yazi(bic(m.ts, "d MMM"), renk = r.soluk, boy = 12.sp)
            when { m.canli -> { Row(verticalAlignment = Alignment.CenterVertically) { Yazi(if (m.saat == "Devre") "Devre" else if (m.periyot in 1..4) "${m.periyot}Ç" else if (m.periyot > 4) "UZ" else "Canlı", renk = r.vurgu, boy = 13.sp, kalin = FontWeight.Bold); Spacer(Modifier.width(4.dp)); Nokta(r.vurgu, 5.dp) }; if (m.saat.isNotEmpty() && m.saat != "Devre") Yazi(m.saat, renk = r.vurgu, boy = 12.sp) }
                m.bitti -> Yazi(if (m.cEv.size > 4 || m.periyot > 4) "MS (UZ)" else "MS", renk = r.soluk, boy = 13.sp); m.durum == 3 -> Yazi("Ert.", renk = r.soluk, boy = 13.sp); else -> Yazi(if (m.saatsiz) "Saat ?" else saat(m.ts), boy = 13.sp, kalin = FontWeight.SemiBold) }
        }
        Column(Modifier.weight(1f)) { if (lig) Yazi(m.lig.ad, Modifier.padding(bottom = 2.dp), r.soluk, 11.sp)
            for ((t, s, k, c) in listOf(Dort(m.ev, m.sEv, m.sDep, m.cEv), Dort(m.dep, m.sDep, m.sEv, m.cDep))) { val yendi = m.bitti && m.skorlu && s!! > k!!
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) { BLogo(t, 23.dp); Spacer(Modifier.width(9.dp)); Yazi(t.ad, Modifier.weight(1f), if (m.bitti && !yendi) r.soluk else r.yazi, 15.sp, if (yendi) FontWeight.SemiBold else FontWeight.Normal)
                    if (m.skorlu) { if (!tarih && c.size in 1..4) c.forEach { Yazi("$it", Modifier.width(20.dp), r.soluk, 11.sp, hiza = TextAlign.End) }; Yazi("$s", Modifier.width(38.dp), if (m.canli) r.vurgu else if (m.bitti && !yendi) r.soluk else r.yazi, 17.sp, FontWeight.ExtraBold, TextAlign.End) } } } }
    }
}
private data class Dort(val t: BTakim, val s: Int?, val k: Int?, val c: List<Int>)

// ---- Maç
@Composable
fun BMacEkrani(m0: BMac, geri: () -> Unit) { val r = R_; val yasam = LocalLifecycleOwner.current; val simdi = simdiki()
    var d by remember { mutableStateOf<BDetay?>(null) }; var hata by remember { mutableStateOf(false) }; var tur by remember { mutableIntStateOf(0) }; var sekme by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tur) { yasam.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { try { d = Depo.io { Basket.detay(d?.mac ?: m0) }; hata = false } catch (e: CancellationException) { throw e } catch (e: Exception) { hata = d == null }
        val m = d?.mac ?: m0; delay(if (m.canli) 20_000 else if (yakin(listOf(m))) 40_000 else 600_000) } } }
    val m = d?.mac ?: m0
    UstCubuk(m.lig.ad, geri, { SeritLogo(m.lig.logo) }) { Dugme(Ik.LIG) { Yol.git(Sayfa.BLigS(m.lig)) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp)) {
        item { BAfis(m, simdi) }
        item { Sekmeler(listOf("Oyuncular", "İstatistik", "Puan", "Bilgi"), sekme, Modifier.padding(vertical = 12.dp)) { sekme = it } }
        val x = d; if (x == null) { item { if (hata) Bos("Maç ayrıntısı alınamadı.", dugme = "Tekrar dene") { tur++ } else Bekle() }; return@LazyColumn }
        val yok = if (m.durum == 0) "İstatistikler maç başlayınca gelir." else if (m.lig == BLig.BSL) "Basketbol Süper Ligi'nin maç istatistikleri açık bir kaynakta yok. Sezon liderleri lig sayfasında." else "Bu maç için istatistik yok."
        when (sekme) {
            0 -> if (x.ev.isEmpty() && x.dep.isEmpty()) item { Bos(yok) } else item { var ev by rememberSaveable { mutableStateOf(true) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { Cip(m.ev.ad, ev) { ev = true }; Cip(m.dep.ad, !ev) { ev = false } }; OyuncuTablosu(if (ev) x.ev else x.dep) } }
            1 -> if (x.ista.isEmpty()) item { Bos(yok) } else item { IstaKarti(x.ista) }
            2 -> item { Goster(yukle(m.lig) { Depo.io { Basket.puan(m.lig) } }) { p -> val g = p.filter { (_, l) -> l.any { it.takim.kod == m.ev.kod || it.takim.kod == m.dep.kod } }; if (g.isEmpty()) Bos("Puan durumu yok.") else BPuan(m.lig, g, setOf(m.ev.kod, m.dep.kod)) } }
            else -> item { Column(Modifier.kart(r).padding(16.dp, 6.dp)) { listOf("Tarih" to bic(m.ts, if (m.saatsiz) "d MMMM yyyy EEEE" else "d MMMM yyyy EEEE, HH:mm"), "Tur" to m.hafta, "Salon" to m.salon, "Hakemler" to x.hakemler, "Seyirci" to if (x.seyirci > 0) "%,d".format(TR, x.seyirci) else "", "Koç" to listOf(x.hoca.first, x.hoca.second).filter { it.isNotEmpty() }.joinToString("\n")).filter { it.second.isNotEmpty() }.forEachIndexed { i, (a, b) -> if (i > 0) Cizgi(); Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) { Yazi(a, Modifier.width(92.dp), r.soluk, 14.sp); Yazi(b, Modifier.weight(1f), boy = 14.sp, kalin = FontWeight.SemiBold, satir = 3) } } } }
        }
    }
}

@Composable
private fun BAfis(m: BMac, simdi: Long) { val r = R_; val ak = Color.White; val soluk = Color(0xCCFFFFFF)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(r.afis).padding(vertical = 18.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (m.hafta.isNotEmpty()) Yazi(m.hafta + if (m.grup.isNotEmpty()) " · ${m.grup.removePrefix("Group ")} Grubu" else "", Modifier.padding(bottom = 10.dp), soluk, 13.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            @Composable fun RowScope.takim(t: BTakim) = Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { Yol.git(Sayfa.BTakimS(t)) }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(76.dp).clip(CircleShape).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) { BLogo(t, 56.dp) }; Yazi(t.ad, Modifier.padding(top = 8.dp), ak, 15.sp, FontWeight.Bold, TextAlign.Center, 2) }
            takim(m.ev)
            Column(Modifier.widthIn(min = 124.dp).padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (m.skorlu) Yazi("${m.sEv}-${m.sDep}", renk = ak, boy = 36.sp, kalin = FontWeight.Black) else Yazi(if (m.saatsiz) "Saat ?" else saat(m.ts), Modifier.padding(vertical = 4.dp), ak, 32.sp, FontWeight.ExtraBold)
                if (m.canli) Row(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).background(if (r.koyu) r.vurgu else Color(0xFFE30B2C)).padding(10.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { val y = if (r.koyu) r.vurguUstu else ak; Nokta(y, 6.dp); Spacer(Modifier.width(6.dp)); Yazi(periyotYazi(m) + if (m.saat.isNotEmpty() && m.saat != "Devre") " ${m.saat}" else "", renk = y, boy = 13.sp, kalin = FontWeight.Bold) }
                else Yazi(if (m.bitti) "Maç bitti" else if (m.durum == 3) "Ertelendi" else gunYazi(m.ts, simdi), Modifier.padding(top = 2.dp), soluk, 13.sp, FontWeight.SemiBold)
            }
            takim(m.dep)
        }
        val n = maxOf(m.cEv.size, m.cDep.size)
        if (n > 0) Column(Modifier.padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x1AFFFFFF)).padding(14.dp, 8.dp)) {
            Row { Yazi("", Modifier.width(58.dp)); (1..n).forEach { Yazi(if (it <= 4) "$it" else "UZ", Modifier.width(36.dp), soluk, 12.sp, hiza = TextAlign.Center) }; Yazi("T", Modifier.width(44.dp), soluk, 12.sp, hiza = TextAlign.Center) }
            for ((t, c, d, s) in listOf(Ceyrek(m.ev, m.cEv, m.cDep, m.sEv), Ceyrek(m.dep, m.cDep, m.cEv, m.sDep))) Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(t.kisa, Modifier.width(58.dp), ak, 14.sp, FontWeight.Bold); (0 until n).forEach { val v = c.getOrNull(it); Yazi(v?.toString() ?: "-", Modifier.width(36.dp), if ((v ?: 0) >= (d.getOrNull(it) ?: 0)) ak else soluk, 14.sp, if ((v ?: 0) > (d.getOrNull(it) ?: 0)) FontWeight.Bold else FontWeight.Normal, TextAlign.Center) }; Yazi("${s ?: ""}", Modifier.width(44.dp), ak, 15.sp, FontWeight.ExtraBold, TextAlign.Center) }
        }
    }
}
private data class Ceyrek(val t: BTakim, val c: List<Int>, val d: List<Int>, val s: Int?)

/** Oyuncu tablosu: adlar yerinde durur, sayılar yana kayar. */
@Composable
private fun OyuncuTablosu(l: List<BOyuncu>) { val r = R_; val kay = rememberScrollState(); val sat = 50.dp; val ver = l.any { it.ver != null }
    val bas = listOf("SAY" to 38, "RİB" to 34, "AST" to 34, "DK" to 48, "2S" to 46, "3S" to 46, "SA" to 46, "TÇ" to 32, "BLK" to 34, "TK" to 32, "FA" to 32, "+/-" to 40) + if (ver) listOf("VER" to 38) else emptyList()
    val s = l.sortedWith(compareByDescending<BOyuncu> { it.ilk }.thenByDescending { it.say })
    Column(Modifier.kart(r).padding(vertical = 6.dp)) { Row {
        Column(Modifier.width(168.dp).padding(start = 12.dp)) { Box(Modifier.height(30.dp), contentAlignment = Alignment.CenterStart) { Yazi("Oyuncu", renk = r.soluk, boy = 12.sp, kalin = FontWeight.SemiBold) }
            s.forEach { o -> Cizgi(); Row(Modifier.height(sat), verticalAlignment = Alignment.CenterVertically) { Foto(o.foto, 34.dp, o.no.trim().toIntOrNull() ?: 0); Spacer(Modifier.width(8.dp)); Column(Modifier.weight(1f)) { Yazi(o.ad.substringBefore(" ").take(1) + ". " + o.ad.substringAfter(" "), boy = 13.sp, kalin = if (o.ilk) FontWeight.Bold else FontWeight.Medium); Yazi(listOf(if (o.no.isNotBlank()) "#${o.no.trim()}" else "", o.mevki).filter { it.isNotEmpty() }.joinToString(" · "), renk = r.soluk, boy = 11.sp) } } } }
        Column(Modifier.weight(1f).horizontalScroll(kay)) { Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) { bas.forEach { (a, w) -> Yazi(a, Modifier.width(w.dp), r.soluk, 11.sp, FontWeight.SemiBold, TextAlign.Center) } }
            s.forEach { o -> Box(Modifier.width(bas.sumOf { it.second }.dp).height(1.dp).background(r.cizgi)); Row(Modifier.height(sat), verticalAlignment = Alignment.CenterVertically) { listOf("${o.say}", "${o.rib}", "${o.ast}", o.sure, o.iki, o.uc, o.sa, "${o.tc}", "${o.blk}", "${o.tk}", "${o.faul}", if (o.arti > 0) "+${o.arti}" else "${o.arti}", "${o.ver ?: ""}").take(bas.size).forEachIndexed { i, v -> Yazi(v, Modifier.width(bas[i].second.dp), if (i < 3) r.yazi else r.soluk, if (i == 0) 16.sp else 13.sp, if (i == 0) FontWeight.ExtraBold else if (i < 3) FontWeight.SemiBold else FontWeight.Normal, TextAlign.Center) } } } }
    } }
    Yazi("Kalın yazılanlar ilk beş. Tabloyu yana kaydır.", Modifier.padding(6.dp, 8.dp), r.soluk, 12.sp)
}

@Composable
fun BPuan(lig: BLig, p: List<Pair<String, List<BSira>>>, one: Set<String> = emptySet()) { val r = R_
    val bas = when (lig) { BLig.NBA -> listOf("G", "M", "%"); BLig.EL, BLig.EC -> listOf("O", "G", "M", "AV", "%"); else -> listOf("O", "G", "M", "AV", "P") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { p.forEach { (ad, l) -> Column(Modifier.kart(r).padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(ad.ifEmpty { "Takım" }, Modifier.weight(1f), if (ad.isEmpty()) r.soluk else r.yazi, if (ad.isEmpty()) 12.sp else 14.sp, FontWeight.Bold); bas.forEach { Yazi(it, Modifier.width(if (it == "AV") 42.dp else 30.dp), r.soluk, 12.sp, FontWeight.SemiBold, TextAlign.Center) } }
        l.forEach { s -> Box(Modifier.padding(horizontal = 12.dp)) { Cizgi() }; val b = s.takim.kod in one || (one.isEmpty() && bFavori(s.takim))
            Row(Modifier.fillMaxWidth().background(if (b) r.vurgu.copy(alpha = .11f) else Color.Transparent).clickable { Yol.git(Sayfa.BTakimS(s.takim)) }.height(43.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(if (s.hak) Color(0xFF1C9A55) else Color.Transparent)); Yazi("${s.sira}", Modifier.width(28.dp), boy = 13.sp, kalin = FontWeight.Bold, hiza = TextAlign.Center); BLogo(s.takim, 24.dp); Spacer(Modifier.width(8.dp)); Yazi(s.takim.ad, Modifier.weight(1f), boy = 14.sp, kalin = if (b) FontWeight.Bold else FontWeight.Medium)
                bas.forEachIndexed { i, k -> val v = when (k) { "O" -> "${s.o}"; "G" -> "${s.g}"; "M" -> "${s.m}"; "AV" -> if (s.av > 0) "+${s.av}" else "${s.av}"; "%" -> "${s.yuzde}"; else -> "${s.p}" }; Yazi(v, Modifier.width(if (k == "AV") 42.dp else 30.dp), if (i == bas.lastIndex) r.yazi else r.soluk, if (i == bas.lastIndex) 15.sp else 13.sp, if (i == bas.lastIndex) FontWeight.ExtraBold else FontWeight.Normal, TextAlign.Center) } } } } }
        val not = when (lig) { BLig.NBA -> "Yeşil çizgi: doğrudan play-off. Tablo son maçların galibiyet sayılarından hesaplanır; eşitlikte sıra resmi sıradan farklı olabilir."; BLig.BCL -> "Tablo maç sonuçlarından hesaplanır; eşitlikte averaja bakılır."; else -> "" }
        if (not.isNotEmpty()) Yazi(not, Modifier.padding(horizontal = 6.dp), r.soluk, 12.sp, satir = 3)
    }
}

// ---- Lig
@Composable
fun BLigEkrani(l: BLig, geri: () -> Unit) { val r = R_; var sekme by rememberSaveable { mutableIntStateOf(0) }; val sek = listOf("Puan", "Fikstür") + if (l == BLig.EL || l == BLig.EC || l == BLig.BSL) listOf("Liderler") else emptyList()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        UstCubuk(l.ad, geri, { SeritLogo(l.logo) }, kapak = Kapak(l.logo, "Basketbol", simge = Ik.KUPA)); Sekmeler(sek, sekme, Modifier.padding(vertical = 6.dp)) { sekme = it }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) { item { when (sek[sekme]) {
            "Puan" -> Goster(yukle("p", l) { Depo.io { Basket.puan(l) } }) { p -> if (p.all { it.second.isEmpty() }) Bos("Puan durumu yok.") else BPuan(l, p) }
            "Liderler" -> Goster(yukle("l", l) { Depo.io { Basket.lider(l) } }) { Kralliklar(it, "Maç başına ortalama") }
            else -> when (l) { BLig.NBA -> NbaFikstur(); BLig.BSL -> BslFikstur(); else -> Goster(yukle("f", l) { Depo.io { Basket.sezonMaclari(l) } }) { SezonFikstur(it) } }
        } } }
    }
}
@Composable
private fun Secici(ad: String, geri: Boolean, ileri: Boolean, m: (Int) -> Unit) { val r = R_; Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Dugme(Ik.GERI, if (geri) r.yazi else r.soluk.copy(alpha = .4f)) { if (geri) m(-1) }; Box(Modifier.weight(1f).padding(horizontal = 8.dp).kart(r, 16.dp).padding(12.dp), contentAlignment = Alignment.Center) { Yazi(ad, kalin = FontWeight.Bold) }; Dugme(Ik.ILERI, if (ileri) r.yazi else r.soluk.copy(alpha = .4f)) { if (ileri) m(1) } } }
@Composable
private fun GunKartlari(l: List<BMac>) { val r = R_; val simdi = simdiki(); if (l.isEmpty()) Bos("Maç yok.") else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { l.groupBy { gunBasi(it.ts) }.toSortedMap().forEach { (g, x) -> Column(Modifier.kart(r).padding(horizontal = 14.dp, vertical = 4.dp)) { Yazi(bic(g, "d MMMM EEEE"), Modifier.padding(vertical = 9.dp), r.soluk, 13.sp, FontWeight.Bold); x.forEach { BMacSatiri(it, simdi) } } } } }
@Composable
private fun SezonFikstur(l: List<BMac>) { val h = remember(l) { l.groupBy { it.hafta }.entries.sortedBy { e -> e.value.minOf { it.ts } }.let { e -> if (e.any { it.key == "Normal sezon" }) e.flatMap { x -> if (x.key != "Normal sezon") listOf(x.key to x.value) else x.value.groupBy { gunBasi(it.ts) }.toSortedMap().values.fold(ArrayList<ArrayList<BMac>>()) { a, g -> if (a.isEmpty() || g[0].ts - a.last()[0].ts > 4 * 86_400_000L) a.add(ArrayList(g)) else a.last().addAll(g); a }.mapIndexed { i, g -> "${i + 1}. hafta" to g } } else e.map { it.key to it.value } } }
    if (h.isEmpty()) { Bos("Fikstür bulunamadı."); return }; var i by rememberSaveable { mutableIntStateOf(h.indexOfFirst { e -> e.second.any { !it.bitti && it.ts > System.currentTimeMillis() - 4 * 3_600_000L } }.let { if (it < 0) h.lastIndex else it }) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Secici(h[i.coerceIn(h.indices)].first, i > 0, i < h.lastIndex) { i += it }; GunKartlari(h[i.coerceIn(h.indices)].second) } }
@Composable
private fun NbaFikstur() { var g by rememberSaveable { mutableLongStateOf(gunBasi(System.currentTimeMillis())) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Secici(gunYazi(g) + if (gunYazi(g).any { it.isDigit() }) "" else ", " + bic(g, "d MMMM"), true, true) { g = gunBasi(gunEkle(g + 43_200_000, it)) }; Goster(yukle("n", g) { Depo.io { Basket.gun(BLig.NBA, g, 60_000) } }) { GunKartlari(it) } } }
@Composable
private fun BslFikstur() = Goster(yukle("b") { Depo.io { Basket.bslHaftalar() } }) { b -> if (b == null || b.haftalar.isEmpty()) Bos("Fikstür bulunamadı.") else { var i by rememberSaveable { mutableIntStateOf(b.haftalar.indexOfLast { it.simdi }.coerceAtLeast(0)) }; val h = b.haftalar[i.coerceIn(b.haftalar.indices)]
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Secici(h.ad, i > 0, i < b.haftalar.lastIndex) { i += it }; Goster(yukle("bh", h) { Depo.io { Basket.bslHafta(b, h) } }) { GunKartlari(it) } } } }

// ---- Takım
@Composable
fun BTakimEkrani(t: BTakim, geri: () -> Unit) { val r = R_; val c: Context = LocalContext.current; val simdi = simdiki(); var sekme by rememberSaveable { mutableIntStateOf(0) }; val f = bFavori(t); val el = t.lig == BLig.EL || t.lig == BLig.EC
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        UstCubuk(t.ad, geri, { BLogo(t, 52.dp) }, kapak = Kapak(t.logo, t.lig.ad, t.kisa)) { Dugme(if (f) Ik.YILDIZ_DOLU else Ik.YILDIZ, if (f) r.vurgu else r.soluk) { Depo.bFavDegis(c, t) } }
        if (el) Sekmeler(listOf("Maçlar", "Kadro"), sekme, Modifier.padding(vertical = 6.dp)) { sekme = it }
        if (t.lig == BLig.NBA) Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { Yazi("Son ve sıradaki maçları", Modifier.padding(start = 6.dp), r.soluk, 13.sp, FontWeight.SemiBold)
            Goster(yukle("nt", t.kod) { Depo.io { val b = System.currentTimeMillis(); (-6..5).flatMap { g -> runCatching { Basket.gun(BLig.NBA, gunBasi(gunEkle(b, g)), 30 * 60_000L) }.getOrDefault(emptyList()) }.filter { it.ev.kod == t.kod || it.dep.kod == t.kod } } }) { l -> LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) { item { if (l.isEmpty()) Bos("Yakında maçı yok.") else Column(Modifier.kart(r).padding(14.dp, 4.dp)) { l.forEach { BMacSatiri(it, simdi, tarih = true) } } } } } }
        else if (sekme == 1) Goster(yukle("k", t.kod) { Depo.io { Basket.eKadro(t) } }) { l -> LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) { item { if (l.isEmpty()) Bos("Kadro bulunamadı.") else Column(Modifier.kart(r).padding(14.dp, 4.dp)) { l.forEachIndexed { i, o -> if (i > 0) Cizgi(); Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Foto(o.foto, 46.dp, o.no); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Yazi(o.kisi.ad, kalin = FontWeight.SemiBold); Yazi(listOf("#${o.no}", o.mevki, o.ulke, if (o.yas > 0) "${o.yas} yaş" else "").filter { it.isNotEmpty() }.joinToString(" · "), renk = r.soluk, boy = 12.sp) }; if (o.mac > 0) Yazi("${o.mac} cm", renk = r.soluk, boy = 13.sp, kalin = FontWeight.SemiBold) } } } } } }
        else Goster(yukle("bm", t.kod) { Depo.io { Basket.takimMaclari(t) } }) { l -> val ay = l.groupBy { bic(it.ts, "LLLL yyyy") }.entries.toList(); val ilk = l.firstOrNull { !it.bitti && it.ts > System.currentTimeMillis() - 4 * 3_600_000L }; val s = rememberLazyListState(if (ilk == null) maxOf(0, ay.lastIndex) else ay.indexOfFirst { ilk in it.value }.coerceAtLeast(0))
            if (l.isEmpty()) Bos("Bu sezon için maç bulunamadı.") else LazyColumn(state = s, contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { items(ay, key = { it.key }) { (a, x) -> Column(Modifier.kart(r).padding(horizontal = 14.dp, vertical = 4.dp)) { Yazi(a.replaceFirstChar { it.titlecase(TR) }, Modifier.padding(vertical = 9.dp), r.soluk, 13.sp, FontWeight.Bold); x.forEach { BMacSatiri(it, simdi, tarih = true) } } } } }
    }
}
