package com.barslan.ankara

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

@Composable
fun HatEtiketi(hat: String, buyuk: Boolean = false) = Row(
    Modifier.clip(RoundedCornerShape(10.dp)).background(hatRengi(hat)).padding(horizontal = 8.dp, vertical = if (buyuk) 6.dp else 4.dp), verticalAlignment = Alignment.CenterVertically
) {
    LineIcon(if (rayli(hat)) Line.TRAIN else Line.BUS, Color.White, 14.dp); Spacer(Modifier.width(4.dp))
    Text(hatAdi(hat), color = Color.White, fontSize = if (buyuk) 16.sp else 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

@Composable
fun Bekle(metin: String) = Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(20.dp), color = LocalPal.current.accent, strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)); Hint(metin)
}

@Composable
fun BosKart(metin: String, dugme: String? = null, tikla: () -> Unit = {}) = Column(Modifier.fillMaxWidth().glass(LocalPal.current).padding(20.dp)) {
    Text(metin, color = LocalPal.current.ink, fontSize = 15.sp, lineHeight = 21.sp)
    if (dugme != null) { Spacer(Modifier.height(14.dp)); Btn(dugme, onClick = tikla) }
}

@Composable
fun RotaEkrani(r: Rota, izin: Boolean, ac: (Sayfa) -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current
    var sec by remember { mutableIntStateOf(0) } // 1: nereden, 2: nereye

    LaunchedEffect(r.tur) {
        val son = r.son ?: return@LaunchedEffect
        if (r.sonuc != null && !r.araniyor) return@LaunchedEffect
        r.araniyor = true; r.hata = null; r.secili = null; r.acik = null
        try {
            val bas = r.bas ?: Konum.al(c)?.let { Yer("Konumum", it) }
            if (bas == null) r.hata = if (Konum.izin(c)) "Konumun bulunamadı. Telefonun konumunu aç ya da başlangıç yerini seç." else "Konum izni kapalı. Başlangıç yerini seç ya da izin ver."
            else {
                r.gercekBas = bas
                val x = withContext(Dispatchers.Default) { denet { Plan.ara(bas.nokta, son.nokta, r.zaman) } }
                if (x == null) r.hata = "EGO'ya ulaşılamadı. İnternetini kontrol edip yeniden dene."; r.sonuc = x
            }
        } finally { r.araniyor = false }
    }
    fun yenile() { r.sonuc = null; r.tur++ }

    if (sec != 0) {
        YerSec(if (sec == 1) "Nereden?" else "Nereye?", konumVar = sec == 1, kapat = { sec = 0 }) { y ->
            if (sec == 1) r.bas = y else { r.son = y; if (y != null) Depo.sonEkle(y) }
            sec = 0; yenile()
        }
        return
    }
    if (r.son == null) { AnaSayfa(r, izin, ac, sec = { sec = it }, yenile = ::yenile); return }
    BackHandler { r.son = null; r.sonuc = null; r.hata = null }
    val x = r.sonuc; val sonY = r.son!!; val basY = r.gercekBas ?: r.bas
    val secili = x?.secenekler?.let { l -> l.firstOrNull { it.kimlik == r.secili } ?: l.firstOrNull() }
    val yol = remember(secili, basY, sonY) { if (secili != null && basY != null) Sayfa.YolS(secili, basY, sonY) else null }
    val veri = remember(yol) { yol?.let(YolVeri::al) }
    LaunchedEffect(yol) { if (yol != null) { delay(250); veri?.yukle(yol) } }
    val cizgiler = remember(yol, veri?.bacaklar, veri?.yuru) { if (yol == null) emptyList() else yolCizgileri(yol, veri?.bacaklar, veri?.yuru.orEmpty()) }
    val isaretler = remember(yol, veri?.bacaklar, sonY) { if (yol == null) listOf(Isaret(sonY.nokta, Color(0xFF30B158), sonY.ad.substringBefore(',').take(28), buyuk = true)) else yolIsaretleri(yol, veri?.bacaklar) }
    val sinir = remember(basY, sonY) { listOfNotNull(basY?.nokta, sonY.nokta) }
    val liste = rememberLazyListState()
    val fav = remember(r.bas, sonY) { FavRota(r.bas, sonY) }; val favMi = Depo.rotalar.any { it.ayni(fav) }
    fun kapat() { r.son = null; r.sonuc = null; r.hata = null }

    Box(Modifier.fillMaxSize()) {
        // Harita listenin arkasında durur ve onunla birlikte yukarı kayar
        Harita(Modifier.fillMaxWidth().height(HARITA_BOY).graphicsLayer { translationY = if (liste.firstVisibleItemIndex == 0) -liste.firstVisibleItemScrollOffset.toFloat() else -size.height }.clip(RoundedCornerShape(bottomStart = 38.dp, bottomEnd = 38.dp)),
            isaretler, cizgiler, sinir, ben = basY?.nokta, etkilesim = false, altBosluk = 74.dp, duzBasla = true)
        LazyColumn(Modifier.fillMaxSize(), liste, contentPadding = PaddingValues(bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                    // Haritaya dokununca yolculuk tam haritayla açılır
                    Box(Modifier.fillMaxWidth().height(HARITA_BOY - 62.dp).clickable(remember { MutableInteractionSource() }, null, enabled = yol != null) { yol?.let(ac) })
                    Column(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundIcon(Line.GEAR) { ac(Sayfa.AyarS) }; RoundIcon(Line.WARNING, tint = Color(0xFFFFB800)) { ac(Sayfa.DuyuruS) }
                    }
                    Box(Modifier.padding(top = HARITA_BOY - 78.dp)) {
                        Row(Modifier.padding(top = 16.dp).fillMaxWidth().glass(p, RoundedCornerShape(30.dp)).background(p.bg.copy(alpha = .35f)).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                YerSatiri(Line.LOCATION, "Nereden", r.bas?.ad ?: "Konumum") { sec = 1 }
                                Box(Modifier.padding(start = 44.dp)) { Ayirici() }
                                YerSatiri(Line.PIN, "Nereye", sonY.ad) { sec = 2 }
                            }
                            RoundIcon(Line.SWAP) {
                                val a = r.bas ?: r.gercekBas; val b = r.son
                                if (b != null) { r.bas = b; r.son = a; if (a != null) yenile() else r.sonuc = null }
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Box(Modifier.align(Alignment.TopEnd).clip(CircleShape).background(p.bg)) { RoundIcon(Line.CLOSE, 34) { kapat() } }
                    }
                }
            }
            Takip.durum?.let { d -> item {
                Row(Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(p.accent).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.substringBefore('\n'), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(d.substringAfter('\n'), color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
                    }
                    Text("Bitir", Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).clickable { Takip.bitir(c) }.padding(horizontal = 14.dp, vertical = 9.dp), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            } }
            item {
                Row(Modifier.padding(start = 22.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Rota seçenekleri", Modifier.weight(1f), color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { Depo.rotaDegistir(fav); Toast.makeText(c, if (favMi) "Favorilerden çıkarıldı" else "Rota favorilere eklendi", Toast.LENGTH_SHORT).show() }, contentAlignment = Alignment.Center) { LineIcon(if (favMi) Line.HEART_ON else Line.HEART, if (favMi) p.red else p.muted, 23.dp) }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 18.dp).fillMaxWidth().glass(p, CircleShape).clickable {
                    val s = (r.zaman ?: Saat.simdi()) % 1440
                    TimePickerDialog(c, { _, h, m ->
                        val t = Saat.kaydir(h * 60 + m)
                        if (t < Saat.simdi() && !Saat.gece()) Toast.makeText(c, "Bu saat geçti. EGO yalnızca bugünün seferlerini veriyor.", Toast.LENGTH_LONG).show()
                        else { r.zaman = t; yenile() }
                    }, s / 60, s % 60, true).show()
                }.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(Line.CLOCK, p.ink, 19.dp); Spacer(Modifier.width(10.dp))
                    Text(r.zaman?.let { "Çıkış ${Saat.yaz(it)}" } ?: "Ne zaman çıksam?", Modifier.weight(1f), color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (r.zaman != null) Text("Şimdi", Modifier.clip(CircleShape).clickable { r.zaman = null; yenile() }.padding(horizontal = 8.dp), color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            when {
                r.araniyor -> item { Bekle("Seferler aranıyor") }
                r.hata != null -> item { Yanli { BosKart(r.hata!!, "Yeniden dene") { yenile() } } }
                x != null -> {
                    if (x.secenekler.isEmpty() && r.zaman == null && Saat.gece()) item { Yanli { BosKart("Bu saatte uygun sefer yok. Sabahın ilk seferlerine bakabilirsin.", "Sabah seferleri") { r.zaman = 6 * 60; yenile() } } }
                    else if (x.secenekler.isEmpty()) item { Yanli { BosKart("İki saat içinde doğrudan ya da tek aktarmalı sefer bulunamadı. Daha merkezî bir başlangıç ya da başka saat dene.") } }
                    val enAz = x.secenekler.minByOrNull { it.yurume }
                    itemsIndexed(x.secenekler, key = { _, s -> s.kimlik }) { i, s ->
                        Yanli {
                            SecenekKarti(s, if (i == 0) "En hızlı" else if (s === enAz && s.yurume < x.secenekler[0].yurume) "Az yürüme" else null, s === secili, r.acik == s.kimlik, r.zaman != null, basY?.ad ?: "Konumum", sonY.ad,
                                sec = { r.acik = if (r.acik == s.kimlik) null else s.kimlik; r.secili = s.kimlik },
                                git = { ac(Sayfa.YolS(s, r.gercekBas ?: return@SecenekKarti, r.son ?: return@SecenekKarti)) })
                        }
                    }
                    x.yuruyerek?.let { item { Yanli { Row(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.WALK, p.accent); Spacer(Modifier.width(12.dp)); Text("Yürüyerek yaklaşık $it dk", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } } } }
                    if (x.secenekler.isNotEmpty()) item { Hint("Yeşil saatler canlı otobüs konumundan, ~ işaretliler sefer çizelgesinden tahmindir.", Modifier.padding(horizontal = 24.dp)) }
                }
            }
        }
    }
}

private val HARITA_BOY = 340.dp

@Composable
private fun Yanli(icerik: @Composable () -> Unit) = Box(Modifier.padding(horizontal = 18.dp)) { icerik() }

@Composable
fun YerSatiri(i: Line, ust: String, ad: String, tikla: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = tikla).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(i, p.accent, 20.dp); Spacer(Modifier.width(12.dp))
        Column { Text(ust, color = p.muted, fontSize = 12.sp); Text(ad, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
fun YerKarti(i: Line, ad: String, alt: String = "", tikla: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable(onClick = tikla).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(i, p.accent, 20.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ad, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (alt.isNotEmpty()) Text(alt, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Hap(ad: String, on: Boolean, tikla: () -> Unit) {
    val p = LocalPal.current
    Text(ad, Modifier.glass(p, CircleShape).background(if (on) p.accent else Color.Transparent).clickable(onClick = tikla).padding(horizontal = 16.dp, vertical = 10.dp), color = if (on) Color.White else p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun canliRenk() = if (LocalPal.current.dark) Color(0xFF30D158) else Color(0xFF178A3A)

private val Secenek.yurume get() = yuruBas + aktarmaYuru + yuruSon

/** Bir rota: süresi, hareketli yol şeridi ve özeti. Dokununca haritada gösterilir, adımları açılır. */
@Composable
private fun SecenekKarti(s: Secenek, etiket: String?, secili: Boolean, acik: Boolean, ileri: Boolean, basAd: String, sonAd: String, sec: () -> Unit, git: () -> Unit) {
    val p = LocalPal.current; val b = s.bacaklar.first(); val l = remember(s) { asamalar(s) }
    Column(Modifier.fillMaxWidth().glass(p).clickable(onClick = sec).padding(16.dp).animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Saat.sure(s.sure), color = p.ink, fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (etiket != null) Text(etiket, Modifier.padding(start = 10.dp).clip(CircleShape).background(p.accent).padding(horizontal = 10.dp, vertical = 3.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text("Varış ~${Saat.yaz(s.varis)}", color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (Depo.kart != Kart.ABONMAN) Row(verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.CARD, p.red, 15.dp); Text(Ucret.yaz(Ucret.hesapla(s)), Modifier.padding(start = 5.dp), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
        }
        YolSeridi(l, secili, Modifier.padding(vertical = 12.dp))
        val kala = s.cikis - Saat.simdi()
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = p.ink, fontWeight = FontWeight.SemiBold)) { append(if (ileri || kala < -5) "Çıkış ${Saat.yaz(s.cikis)}" else if (kala <= 1) "Hemen çık" else if (kala < 60) "Yaklaşık $kala dk sonra çık" else "Çıkış ${Saat.yaz(s.cikis)}") }
            append(" · ${if (s.bacaklar.size > 1) "${s.bacaklar.size - 1} aktarma" else "Aktarmasız"} · ${s.yurume} dk yürüme")
        }, color = p.muted, fontSize = 14.sp, lineHeight = 20.sp)
        Text((if (b.canli) "" else "~") + "${Saat.yaz(b.kalkis)} · ${b.bin.ad}", Modifier.padding(top = 3.dp), color = if (b.canli) canliRenk() else p.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (s.sonSefer == b.kalkis) Text("Bu son sefer", color = p.red, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        if (acik) Column(Modifier.padding(top = 16.dp)) {
            fun yuru(dk: Int) = if (dk > 0) "$dk dk yürü" else "Hemen yanında"
            Cizelge(basAd, "~${Saat.yaz(s.cikis)}", YURU_RENK, true) { Hint(yuru(s.yuruBas), Modifier.padding(top = 4.dp, bottom = 14.dp)) }
            s.bacaklar.forEachIndexed { i, x ->
                Cizelge(x.bin.ad, (if (x.canli) "" else "~") + Saat.yaz(x.kalkis), hatRengi(x.hat), false) {
                    Row(Modifier.padding(top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) { HatEtiketi(x.hat); Text("${x.durakSayisi} durak · ${x.sure} dk", Modifier.padding(start = 10.dp), color = p.muted, fontSize = 14.sp) }
                }
                Cizelge(x.inis.ad, "~${Saat.yaz(x.varis)}", YURU_RENK, true) { Hint(yuru(if (i < s.bacaklar.lastIndex) s.aktarmaYuru else s.yuruSon), Modifier.padding(top = 4.dp, bottom = 14.dp)) }
            }
            Cizelge(sonAd, "~${Saat.yaz(s.varis)}", null, false) {}
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (acik) "Adımları gizle" else "Adımları gör", color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Spacer(Modifier.weight(1f))
            Row(Modifier.clip(CircleShape).background(p.accent).clickable(onClick = git).padding(horizontal = 22.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.ROUTE, Color.White, 17.dp); Spacer(Modifier.width(8.dp)); Text("Yolculuğu aç", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun AramaKutusu(q: String, ipucu: String, modifier: Modifier = Modifier, odakla: Boolean = false, degis: (String) -> Unit) {
    val p = LocalPal.current; val f = remember { FocusRequester() }
    if (odakla) LaunchedEffect(Unit) { delay(80); runCatching { f.requestFocus() } }
    Row(modifier.fillMaxWidth().glass(p, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(Line.SEARCH, p.muted, 20.dp); Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (q.isEmpty()) Text(ipucu, color = p.muted, fontSize = 16.sp, maxLines = 1)
            BasicTextField(q, degis, Modifier.fillMaxWidth().focusRequester(f), singleLine = true, textStyle = TextStyle(color = p.ink, fontSize = 16.sp), cursorBrush = SolidColor(p.accent))
        }
        if (q.isNotEmpty()) Box(Modifier.clip(CircleShape).clickable { degis("") }.padding(4.dp)) { LineIcon(Line.CLOSE, p.muted, 16.dp) }
    }
}

/** Yer seçici: ev/iş, son aramalar, EGO durakları, adresler ve harita. null = bulunduğum yer. */
@Composable
fun YerSec(baslik: String, konumVar: Boolean, kapat: () -> Unit, sec: (Yer?) -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current; val is_ = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var harita by remember { mutableStateOf(false) }
    var secili by remember { mutableStateOf<Nokta?>(null) }
    var duraklar by remember { mutableStateOf<List<Durak>>(emptyList()) }
    var adresler by remember { mutableStateOf<List<Yer>>(emptyList()) }
    var ariyor by remember { mutableStateOf(false) }
    BackHandler { if (harita) harita = false else kapat() }
    LaunchedEffect(q) {
        val t = q.trim(); if (t.length < 2) { duraklar = emptyList(); adresler = emptyList(); ariyor = false; return@LaunchedEffect }
        delay(400); ariyor = true
        coroutineScope {
            val a = async { denet { Ego.durakAra(t) }.orEmpty() }
            adresler = Konum.adresAra(c, t); duraklar = a.await().filter { it.nokta != null }.sortedByDescending { it.istasyon }
        }
        ariyor = false
    }
    if (harita) {
        var orta by remember { mutableStateOf(listOf(KIZILAY)) }
        LaunchedEffect(Unit) { Konum.al(c)?.let { if (it.metre(KIZILAY) < 90_000) orta = listOf(it) } }
        val isaret = remember(secili) { secili?.let { listOf(Isaret(it, RENK, buyuk = true)) } ?: emptyList() }
        Box(Modifier.fillMaxSize()) {
            Harita(Modifier.fillMaxSize(), isaret, sigdir = orta, yakinlik = 15.0) { secili = it }
            Row(Modifier.statusBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Line.BACK) { harita = false }; Spacer(Modifier.width(10.dp))
                Text(if (secili == null) "Yeri seçmek için haritaya basılı tut" else "Başka yer için yeniden basılı tut", Modifier.glass(p, CircleShape).background(p.bg.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 11.dp), color = p.ink, fontSize = 14.sp)
            }
            secili?.let { n -> Btn("Burayı seç", Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).fillMaxWidth()) { is_.launch { sec(Yer(Konum.adi(c, n), n)) } } }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Row(verticalAlignment = Alignment.CenterVertically) { RoundIcon(Line.BACK, onClick = kapat); Spacer(Modifier.width(12.dp)); Title(baslik) } }
        item { AramaKutusu(q, "Durak, adres ya da yer", odakla = true) { q = it } }
        if (q.trim().length < 2) {
            if (konumVar) item { YerKarti(Line.LOCATION, "Konumum") { sec(null) } }
            item { YerKarti(Line.GLOBE, "Haritadan seç") { harita = true } }
            Depo.ev?.let { y -> item { YerKarti(Line.HOME, "Ev", y.ad) { sec(y.copy(ad = "Ev")) } } }
            Depo.isYeri?.let { y -> item { YerKarti(Line.WORK, "İş", y.ad) { sec(y.copy(ad = "İş")) } } }
            items(Depo.sonlar) { y -> YerKarti(Line.CLOCK, y.ad) { sec(y) } }
        } else {
            if (ariyor) item { Bekle("Aranıyor") }
            else if (duraklar.isEmpty() && adresler.isEmpty()) item { BosKart("Sonuç yok. Yazımı değiştir ya da haritadan seç.", "Haritadan seç") { harita = true } }
            if (adresler.isNotEmpty()) { item { Label("Yerler") }; items(adresler) { y -> YerKarti(Line.LOCATION, y.ad) { sec(y) } } }
            if (duraklar.isNotEmpty()) { item { Label("Durak ve istasyonlar") }; items(duraklar) { d -> YerKarti(if (d.istasyon) Line.TRAIN else Line.BUS, d.ad, listOf(if (d.istasyon) "" else d.no, d.yer).filter { it.isNotBlank() }.joinToString(" · ")) { sec(Yer(d.ad, d.nokta!!)) } } }
        }
    }
}

