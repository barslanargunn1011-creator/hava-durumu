package com.barslan.ankara

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
        r.araniyor = true; r.hata = null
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
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Title("Ankara Ulaşım") }
        Takip.durum?.let { d -> item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(p.accent).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.substringBefore('\n'), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(d.substringAfter('\n'), color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
                }
                Text("Bitir", Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).clickable { Takip.bitir(c) }.padding(horizontal = 14.dp, vertical = 9.dp), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        } }
        item {
            Column(Modifier.fillMaxWidth().glass(p).padding(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        YerSatiri(Line.LOCATION, "Nereden", r.bas?.ad ?: "Konumum") { sec = 1 }
                        YerSatiri(Line.PIN, "Nereye", r.son?.ad ?: "Durak, adres ya da yer ara") { sec = 2 }
                    }
                    RoundIcon(Line.SWAP) {
                        val a = r.bas ?: r.gercekBas; val b = r.son
                        if (b != null) { r.bas = b; r.son = a; if (a != null) yenile() else r.sonuc = null }
                    }
                    Spacer(Modifier.width(8.dp))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Hap("Şimdi", r.zaman == null) { r.zaman = null; yenile() }
                Hap(r.zaman?.let { "Çıkış ${Saat.yaz(it)}" } ?: "Saat seç", r.zaman != null) {
                    val s = (r.zaman ?: Saat.simdi()) % 1440
                    TimePickerDialog(c, { _, h, m ->
                        val t = Saat.kaydir(h * 60 + m)
                        if (t < Saat.simdi() && !Saat.gece()) Toast.makeText(c, "Bu saat geçti. EGO yalnızca bugünün seferlerini veriyor.", Toast.LENGTH_LONG).show()
                        else { r.zaman = t; yenile() }
                    }, s / 60, s % 60, true).show()
                }
            }
        }
        val x = r.sonuc
        when {
            r.son == null -> {
                val l = listOfNotNull(Depo.ev?.let { Line.HOME to it.copy(ad = "Ev") }, Depo.isYeri?.let { Line.WORK to it.copy(ad = "İş") }) + Depo.sonlar.map { Line.CLOCK to it }
                if (l.isNotEmpty()) item { Label("Hızlı seç") }
                items(l) { (i, y) -> YerKarti(i, y.ad) { r.son = y; yenile() } }
                if (l.isEmpty()) item { BosKart("Gideceğin yeri seç; otobüs, metro, Ankaray ve Başkentray birlikte aranır.") }
            }
            r.araniyor -> item { Bekle("Seferler aranıyor") }
            r.hata != null -> item { BosKart(r.hata!!, "Yeniden dene") { yenile() } }
            x != null -> {
                x.yuruyerek?.let { item { Row(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.WALK, p.accent); Spacer(Modifier.width(12.dp)); Text("Yürüyerek yaklaşık $it dk", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } } }
                if (x.secenekler.isEmpty() && r.zaman == null && Saat.gece()) item { BosKart("Bu saatte uygun sefer yok. Sabahın ilk seferlerine bakabilirsin.", "Sabah seferleri") { r.zaman = 6 * 60; yenile() } }
                else if (x.secenekler.isEmpty()) item { BosKart("İki saat içinde doğrudan ya da tek aktarmalı sefer bulunamadı. Daha merkezî bir başlangıç ya da başka saat dene.") }
                items(x.secenekler, key = { it.kimlik }) { s ->
                    SecenekKarti(s, s === x.secenekler.first()) { ac(Sayfa.YolS(s, r.gercekBas ?: return@SecenekKarti, r.son ?: return@SecenekKarti)) }
                }
                if (x.secenekler.isNotEmpty()) item { Hint("Yeşil saatler canlı otobüs konumundan, ~ işaretliler sefer çizelgesinden tahmindir.", Modifier.padding(horizontal = 6.dp)) }
            }
        }
    }
}

@Composable
private fun YerSatiri(i: Line, ust: String, ad: String, tikla: () -> Unit) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecenekKarti(s: Secenek, enHizli: Boolean, tikla: () -> Unit) {
    val p = LocalPal.current; val b = s.bacaklar.first()
    Column(Modifier.fillMaxWidth().glass(p).clickable(onClick = tikla).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Saat.sure(s.sure), color = p.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (enHizli) Text("En hızlı", Modifier.padding(start = 10.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp), color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("${Saat.yaz(s.cikis)} – ~${Saat.yaz(s.varis)}", color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        FlowRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Yuru(s.yuruBas)
            s.bacaklar.forEachIndexed { i, x -> if (i > 0 && s.aktarmaYuru > 0) Yuru(s.aktarmaYuru); HatEtiketi(x.hat) }
            Yuru(s.yuruSon)
        }
        Text((if (b.canli) "" else "~") + "${Saat.yaz(b.kalkis)} · ${b.bin.ad}", color = if (b.canli) canliRenk() else p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (s.sonSefer == b.kalkis) Text("Bu son sefer", color = p.red, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Yuru(dk: Int) = Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.WALK, LocalPal.current.muted, 16.dp); Text(" $dk dk", color = LocalPal.current.muted, fontSize = 13.sp) }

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

/** Seçilen yolculuğun adımları, haritası ve takibi. */
@Composable
fun YolEkrani(y: Sayfa.YolS, geri: () -> Unit, ac: (Sayfa) -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current; val s = y.s
    var bacaklar by remember { mutableStateOf<List<TakipBacak>?>(null) }
    LaunchedEffect(Unit) {
        suspend fun kur() = s.bacaklar.map { b ->
            val r = denet { Ego.rota(b.hat) }.orEmpty()
            val j = r.indices.firstOrNull { it >= b.durakSayisi && r[it].no == b.inis.no && r[it - b.durakSayisi].no == b.bin.no }
            val l = if (j == null) emptyList() else r.subList(j - b.durakSayisi, j + 1)
            b to l
        }
        val k = kur()
        fun yaz() { bacaklar = k.map { (b, l) ->
            TakipBacak(b, if (l.isEmpty()) listOf(b.bin.ad to b.bin.nokta, b.inis.ad to b.inis.nokta) else l.map { it.ad to Ego.bilinenKonum(it.no) }) } }
        yaz()
        for ((_, l) in k) if (l.isNotEmpty()) Ego.konumlariTamamla(l, ::yaz)
        yaz()
    }
    val b = bacaklar
    val cizgiler = remember(b) {
        val l = b.orEmpty().map { t -> Cizgi(t.duraklar.mapNotNull { it.second }, hatRengi(t.b.hat)) }
        val u = listOf(y.bas.nokta) + l.flatMap { listOfNotNull(it.noktalar.firstOrNull(), it.noktalar.lastOrNull()) } + y.son.nokta
        l + u.chunked(2).filter { it.size == 2 }.map { Cizgi(it, Color(0xFF8A94A6), kesikli = true) }
    }
    val isaretler = remember(b) {
        listOf(Isaret(y.bas.nokta, Color(0xFF2F7BF6), buyuk = true), Isaret(y.son.nokta, Color(0xFF30B158), buyuk = true)) +
            b.orEmpty().flatMap { t -> listOfNotNull(t.duraklar.first().second?.let { Isaret(it, hatRengi(t.b.hat), hatAdi(t.b.hat)) }, t.duraklar.last().second?.let { Isaret(it, hatRengi(t.b.hat)) }) }
    }
    val sinir = remember { listOf(y.bas.nokta, y.son.nokta) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(0.42f)) {
            Harita(Modifier.fillMaxSize(), isaretler, cizgiler, sinir)
            Box(Modifier.statusBarsPadding().padding(16.dp)) { RoundIcon(Line.BACK, onClick = geri) }
        }
        Column(Modifier.weight(0.58f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title(Saat.sure(s.sure), Modifier.weight(1f))
                Text("${Saat.yaz(s.cikis)} – ~${Saat.yaz(s.varis)}", color = p.muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Btn("Yolculuğu başlat", Modifier.fillMaxWidth(), Line.PLAY, enabled = b != null) {
                if (!Konum.tamIzin(c)) Toast.makeText(c, "Yolculuk takibi için kesin konum izni gerekiyor", Toast.LENGTH_LONG).show()
                else { Takip.basla(c, s, b!!); Toast.makeText(c, "Takip kilit ekranında; inmeden önce titreşir", Toast.LENGTH_LONG).show() }
            }
            s.sonSefer?.let { son ->
                Btn("Son seferi hatırlat (${Saat.yaz(son)})", Modifier.fillMaxWidth(), Line.ALARM, filled = false) {
                    val t = SonSefer.kur(c, s)
                    Toast.makeText(c, if (t != null) "Saat $t'de hatırlatılacak" else "Son sefer için vakit çok az", Toast.LENGTH_LONG).show()
                }
            }
            Column(Modifier.fillMaxWidth().glass(p).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Adim(Line.WALK, "${s.yuruBas} dk yürü", s.bacaklar.first().bin.ad + giris(s.girBas, true))
                s.bacaklar.forEachIndexed { i, x ->
                    if (i > 0) Adim(if (s.aktarmaYuru > 0) Line.WALK else Line.CLOCK, if (s.aktarmaYuru > 0) "${s.aktarmaYuru} dk yürüyerek aktarma" else "Aynı durakta aktarma", "${x.bin.ad} · toplam ${s.bekleme} dk ara")
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { ac(Sayfa.HatS(x.hat, "", x.bin.no)) }) {
                        HatEtiketi(x.hat, true); Spacer(Modifier.width(12.dp))
                        Column {
                            Text((if (x.canli) "" else "~") + "${Saat.yaz(x.kalkis)} · ${x.yon} yönü", color = if (x.canli) canliRenk() else p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("${x.durakSayisi} durak, ~${x.sure} dk", color = p.muted, fontSize = 14.sp)
                            Text("İn: ${x.inis.ad} · ~${Saat.yaz(x.varis)}", color = p.ink, fontSize = 14.sp)
                        }
                    }
                }
                Adim(Line.WALK, "${s.yuruSon} dk yürü", y.son.ad + giris(s.cikSon, false))
            }
        }
    }
}

private fun giris(g: Giris?, gir: Boolean) = g?.ad?.let { " (${if (gir) "giriş" else "çıkış"}: $it)" } ?: ""

@Composable
private fun Adim(i: Line, ad: String, alt: String) = Row {
    val p = LocalPal.current
    LineIcon(i, p.muted, 22.dp); Spacer(Modifier.width(12.dp))
    Column { Text(ad, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(alt, color = p.muted, fontSize = 14.sp) }
}
