package com.barslan.ankara

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.util.Locale

/** Ekran açıkken belirli aralıkla tekrarlar; arka planda durur. */
@Composable
fun Yinele(vararg anahtar: Any?, ms: Long = 20_000, is_: suspend () -> Unit) {
    val o = LocalLifecycleOwner.current
    LaunchedEffect(*anahtar) { o.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { is_(); delay(ms) } } }
}

@Composable
fun DurakKarti(d: Durak, ac: (Sayfa) -> Unit) = Box(Modifier.fillMaxWidth().glass(LocalPal.current, RoundedCornerShape(20.dp))) { DurakSatiri(d, ac) }

@Composable
fun Ayirici(bas: androidx.compose.ui.unit.Dp = 0.dp) = Box(Modifier.fillMaxWidth().padding(start = bas).height(1.dp).background(LocalPal.current.muted.copy(alpha = .16f)))

@Composable
fun DurakSatiri(d: Durak, ac: (Sayfa) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clickable { ac(Sayfa.DurakS(d)) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        TurSimge(durakTuru(d.no)); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(d.ad, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val h = d.hatlar.distinctBy(::hatAdi); val alt = d.yer
            if (h.isNotEmpty()) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                h.take(4).forEach { MiniEtiket(it) }; if (h.size > 4) Text("+${h.size - 4}", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            } else if (alt.isNotEmpty()) Text(alt, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(d.mesafe?.let(::uzaklik) ?: if (d.istasyon) "" else d.no, Modifier.padding(start = 10.dp), color = p.muted, fontSize = 13.sp)
    }
}

@Composable
fun AraEkrani(ac: (Sayfa) -> Unit) {
    val p = LocalPal.current; val tr = remember { Locale("tr", "TR") }
    var q by remember { mutableStateOf("") }
    var hatlar by remember { mutableStateOf<List<HatBilgi>?>(null) }
    var duraklar by remember { mutableStateOf<List<Durak>>(emptyList()) }
    var hata by remember { mutableStateOf(false) }
    var tur by remember { mutableIntStateOf(0) }
    LaunchedEffect(tur) { hata = false; val x = denet { Ego.hatlar() }; if (x == null) hata = true else hatlar = x }
    LaunchedEffect(q) { val t = q.trim(); duraklar = emptyList(); if (t.length < 3) return@LaunchedEffect; delay(350); duraklar = denet { Ego.durakAra(t) }.orEmpty() }
    val bulunan = remember(q, hatlar) {
        val t = q.trim().lowercase(tr)
        hatlar.orEmpty().filter { if (t.isEmpty()) rayli(it.kod) else it.kod.lowercase(tr).startsWith(t) || it.ad.lowercase(tr).contains(t) }
            .sortedBy { if (t.isNotEmpty() && it.kod.lowercase(tr) == t) 0 else if (it.kod.lowercase(tr).startsWith(t)) 1 else 2 }.take(60)
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { AramaKutusu(q, "Hat no, durak adı ya da durak no") { q = it } }
        if (hata) item { BosKart("Hat listesi alınamadı.", "Yeniden dene") { tur++ } }
        else if (hatlar == null) item { Bekle("Hatlar yükleniyor") }
        if (bulunan.isNotEmpty()) item { Label(if (q.isBlank()) "Raylı sistemler" else "Hatlar") }
        items(bulunan, key = { "h" + it.kod }) { h ->
            Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable { ac(Sayfa.HatS(h.kod, h.ad, null)) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                HatEtiketi(h.kod); Spacer(Modifier.width(12.dp)); Text(h.ad, color = p.ink, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (duraklar.isNotEmpty()) item { Label("Duraklar") }
        items(duraklar, key = { "d" + it.no }) { DurakKarti(it, ac) }
        if (hatlar != null && q.trim().length >= 3 && bulunan.isEmpty() && duraklar.isEmpty()) item { Hint("Sonuç yok.") }
    }
}

@Composable
fun MiniEtiket(h: String) = Text(hatAdi(h), Modifier.clip(RoundedCornerShape(7.dp)).background(hatRengi(h)).padding(horizontal = 7.dp, vertical = 2.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)

/** Şimdi ile 20 dakika arasında gelecek araçlar; her etiket kendi dakikasında durur. */
@Composable
fun DakikaCizgisi(gelen: List<Pair<String, Int>>, canli: Boolean = true) {
    val p = LocalPal.current; val l = gelen.distinct().filter { it.second in 0..20 }.sortedBy { it.second }.take(8)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val en = maxWidth; val etiket = 104.dp; val birim = (en - 8.dp) / 20
        // Üst üste binenler bir üst sıraya
        val sira = ArrayList<Float>(); val yer = l.map { (_, dk) -> val x = minOf(birim * dk, en - etiket).value; val s = sira.indexOfFirst { it <= x }.let { if (it < 0) sira.size.also { sira += 0f } else it }; sira[s] = x + etiket.value + 4; x to s }
        val kat = minOf(sira.size, 4)
        Column {
            Box(Modifier.fillMaxWidth().height(34.dp * kat)) {
                l.forEachIndexed { i, (h, dk) -> val (x, s) = yer[i]; if (s < kat) Row(Modifier.offset(x.dp, 34.dp * (kat - 1 - s)).height(30.dp).clip(CircleShape).background((if (canli) p.green else p.muted).copy(alpha = .2f)).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.fillMaxHeight().clip(CircleShape).background(hatRengi(h)).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) { Text(hatAdi(h), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    Text(if (dk == 0) "şimdi" else "$dk dk", Modifier.padding(start = 7.dp), color = p.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                } }
            }
            if (l.isNotEmpty()) AracResmi(turu(l[0].first), Modifier.padding(top = 4.dp).offset(x = minOf(birim * l[0].second, en - 74.dp)).width(74.dp)) else Hint("20 dakika içinde gelen yok", Modifier.padding(vertical = 8.dp))
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val y = size.height / 2; drawLine(p.muted.copy(alpha = .6f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 2.dp.toPx())
                for (i in 0..4) { val x = (size.width - 2.dp.toPx()) * i / 4 + 1.dp.toPx(); drawLine(p.muted, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 2.dp.toPx()) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) { listOf("Şimdi", "5", "10", "15", "20 dk").forEach { Text(it, color = p.muted, fontSize = 12.sp) } }
        }
    }
}

@Composable
private fun GelisSatiri(g: Gelis, tikla: () -> Unit) {
    val p = LocalPal.current; val o = g.otobusler.firstOrNull()
    Row(Modifier.fillMaxWidth().clickable(onClick = tikla).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        HatEtiketi(g.hat); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(g.ad, color = p.ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val alt = if (o == null) "" else listOfNotNull(o.kalan?.takeIf { it > 0 }?.let { "$it durak kaldı" }, o.doluluk?.replaceFirstChar { it.uppercase(Locale("tr", "TR")) }).joinToString(" · ")
            if (alt.isNotEmpty()) Text(alt, color = p.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (o != null) {
                Text(Saat.gelis(o.saniye), color = canliRenk(), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                g.otobusler.drop(1).take(2).takeIf { it.isNotEmpty() }?.let { Text("sonra " + it.joinToString(", ") { b -> Saat.gelis(b.saniye) }, color = p.muted, fontSize = 12.sp) }
            } else Text(g.not ?: "", Modifier.widthIn(max = 130.dp), color = p.muted, fontSize = 13.sp, maxLines = 2)
        }
    }
}

@Composable
fun DurakEkrani(d0: Durak, geri: () -> Unit, ac: (Sayfa) -> Unit, git: (Yer) -> Unit) {
    val p = LocalPal.current
    var d by remember { mutableStateOf(d0) }
    var l by remember { mutableStateOf<List<Gelis>?>(null) }
    var rayliL by remember { mutableStateOf<List<Triple<String, String, List<Int>>>?>(null) }
    var hata by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (d.nokta == null) denet { Ego.durakGetir(d.no) }?.let { d = it.copy(hatlar = d.hatlar, mesafe = d.mesafe) }
    }
    if (d0.istasyon) Yinele(ms = 30_000) {
        val h = d0.hatlar.filter(::rayli).ifEmpty { denet { Ego.durakHatlari(d0.no) }.orEmpty().map { it.kod } }
        val r = denet { Ego.rotalar(h) }.orEmpty(); val t = Saat.simdi()
        hata = r.isEmpty()
        rayliL = r.mapNotNull { (k, x) -> x.firstOrNull { it.no == d0.no }?.takeIf { x.last().no != d0.no }?.let { s -> Triple(k, x.last().ad, Saat.kalan(s.saatler, t)) } }.sortedBy { it.first }
    } else Yinele(ms = 15_000) { val x = denet { Ego.gelisler(d0.no) }; hata = x == null; if (x != null) l = x }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.weight(1f))
                val fav = Depo.duraklar.any { it.no == d.no }
                RoundIcon(if (fav) Line.STAR_ON else Line.STAR, tint = if (fav) Color(0xFFFFB800) else p.ink) { Depo.durakDegistir(d) }
            }
        }
        item {
            Text(d.ad, color = p.ink, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
            Hint(listOf(if (d.istasyon) "" else "Durak ${d.no}", d.yer).filter { it.isNotBlank() }.joinToString(" · "))
        }
        d.nokta?.let { n -> item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Buraya git", icon = Line.ROUTE, filled = false) { git(Yer(d.ad, n)) }; Btn("Haritada gör", icon = Line.LOCATION, filled = false) { ac(Sayfa.HaritaS(d.no)) } } } }
        val cizgi = if (d0.istasyon) rayliL?.flatMap { (k, _, x) -> x.take(3).map { k to it - Saat.simdi() } } else l?.flatMap { g -> g.otobusler.take(3).map { g.hat to it.saniye / 60 } }
        if (!cizgi.isNullOrEmpty()) item { Box(Modifier.fillMaxWidth().glass(p).padding(16.dp)) { DakikaCizgisi(cizgi, !d0.istasyon) } }
        if (hata) item { BosKart(if (l == null && rayliL.isNullOrEmpty()) "EGO'ya ulaşılamadı; birazdan yeniden denenecek." else "Bağlantı koptu, son bilinen süreler gösteriliyor.") }
        val x = l; val y = rayliL
        if (d0.istasyon) {
            if (y == null) item { Bekle("Saatler yükleniyor") }
            else items(y, key = { it.first }) { (k, yon, s) ->
                Column(Modifier.fillMaxWidth().glass(p).clickable { ac(Sayfa.HatS(k, "", d.no)) }.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { HatEtiketi(k); Spacer(Modifier.width(10.dp)); Text("$yon yönü", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(if (s.isEmpty()) "Bugün başka sefer yok" else "~" + s.take(4).joinToString("   ") { Saat.yaz(it) }, Modifier.padding(top = 10.dp), color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    s.lastOrNull()?.let { Hint("Son sefer ${Saat.yaz(it)}") }
                }
            }
        } else if (x == null) { if (!hata) item { Bekle("Otobüsler yükleniyor") } }
        else if (x.isEmpty()) item { BosKart("Bu durak için EGO bilgi vermiyor.") }
        else item { Column(Modifier.fillMaxWidth().glass(p)) { x.forEach { g -> GelisSatiri(g) { ac(Sayfa.HatS(g.hat, g.ad, d.no)) } } } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HatEkrani(s: Sayfa.HatS, geri: () -> Unit, ac: (Sayfa) -> Unit) {
    val p = LocalPal.current
    var ad by remember { mutableStateOf(s.ad) }
    var r by remember { mutableStateOf<List<HatDurak>?>(null) }
    var secili by remember { mutableStateOf(s.durak) }
    var otobusler by remember { mutableStateOf<List<Otobus>>(emptyList()) }
    var hata by remember { mutableStateOf(false) }
    var surum by remember { mutableIntStateOf(0) }
    var tur by remember { mutableIntStateOf(0) }
    LaunchedEffect(tur) {
        hata = false
        val x = denet { Ego.rota(s.kod) }
        if (x == null) { hata = true; return@LaunchedEffect }
        r = x; if (x.none { it.no == secili }) secili = x.firstOrNull()?.no
        if (ad.isEmpty()) denet { Ego.hatlar() }?.firstOrNull { it.kod == s.kod }?.let { ad = it.ad }
        Ego.konumlariTamamla(x) { surum++ }; surum++
    }
    // Yoldaki bütün otobüsler son durağa göre istenir; hiçbiri "geçti" sayılmaz
    if (!rayli(s.kod)) Yinele(r, ms = 15_000) { r?.lastOrNull()?.let { d -> denet { Ego.hattakiler(s.kod, d.no) }?.let { otobusler = it.filter { b -> b.nokta != null } } } }

    val noktalar = remember(r, surum) { r.orEmpty().mapNotNull { d -> Ego.bilinenKonum(d.no)?.let { d to it } } }
    val renk = hatRengi(s.kod)
    val isaretler = remember(noktalar, secili) {
        noktalar.map { (d, n) -> if (d.no == secili) Isaret(n, renk, d.ad, true, turu(s.kod)) { secili = d.no } else Isaret(n, renk) { secili = d.no } }
    }
    val aracL = remember(otobusler, noktalar) { araclar(otobusler, noktalar.map { it.second }, null, sureli = false) }
    // Bütün durakların yeri bilinince hat, yolların üstünden geçirilir
    var sekil by remember { mutableStateOf<List<Nokta>?>(null) }
    LaunchedEffect(noktalar.size, r) { val x = r ?: return@LaunchedEffect; if (!rayli(s.kod) && x.size > 1 && noktalar.size == x.size) sekil = YolSekli.al(noktalar.map { it.second }) }
    val cizgi = remember(noktalar, sekil) { listOf(Cizgi(sekil ?: noktalar.map { it.second }, renk.copy(alpha = 0.7f))) }
    val sigdir = remember(noktalar.size / 20, r != null) { noktalar.map { it.second } }
    // Durakta aktarma yapılabilen raylı hatlar
    var aktarma by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    LaunchedEffect(r) {
        val x = r ?: return@LaunchedEffect; val d = HashMap<String, MutableSet<String>>()
        denet { Ego.rotalar(Ego.hatlar().map { it.kod }.filter(::rayli)) }.orEmpty().forEach { (k, l) -> l.forEach { h -> d.getOrPut(h.no) { mutableSetOf() } += k; d.getOrPut(h.ad) { mutableSetOf() } += k } }
        aktarma = x.associate { h -> h.no to (d[h.no].orEmpty() + (if (rayli(s.kod)) d[h.ad].orEmpty() else emptySet()) + Ego.baglar[h.no].orEmpty().filter(::istasyonMu).flatMap { d[it].orEmpty() }).distinctBy(::hatAdi).filter { hatAdi(it) != hatAdi(s.kod) } }
    }
    // Her otobüs, geçtiği son durakla sıradaki durak arasında gösterilir
    val yolda = remember(otobusler, r, noktalar) {
        val x = r.orEmpty()
        if (x.size < 2) emptyMap() else otobusler.groupBy { o ->
            val i = o.sira?.let { n -> x.indexOfLast { it.sira <= n } } ?: noktalar.minByOrNull { it.second.metre(o.nokta!!) }?.let { x.indexOf(it.first) } ?: 0
            i.coerceIn(0, x.lastIndex - 1)
        }
    }
    val dens = LocalDensity.current; val kus = remember(dens) { kusbakisi(Tur.OTOBUS, dens, 0).asImageBitmap() }
    LaunchedEffect(Unit) { Duyurular.yenile() }
    PanelliHarita(.5f, { bos -> Harita(Modifier.fillMaxSize(), isaretler, cizgi, sigdir, araclar = aracL, altBosluk = bos, duzBasla = true) }, {
            Row(Modifier.statusBarsPadding().padding(16.dp)) {
                RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.weight(1f))
                val fav = Depo.hatlar.any { it.first == s.kod }
                RoundIcon(if (fav) Line.STAR_ON else Line.STAR, tint = if (fav) Color(0xFFFFB800) else p.ink) { Depo.hatDegistir(s.kod, ad) }
            }
    }) {
        val x = r; val d = x?.firstOrNull { it.no == secili }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 40.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) { HatEtiketi(s.kod, true); Spacer(Modifier.width(12.dp)); Text(ad, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                if (!rayli(s.kod) && x != null) Hint(if (otobusler.isEmpty()) "Şu anda yolda görünen otobüs yok" else "Yolda ${otobusler.size} otobüs", Modifier.padding(top = 8.dp))
            }
            Duyurular.hattin(s.kod).take(2).forEach { n -> item(key = "n" + n.id) { Box(Modifier.padding(top = 12.dp)) { DuyuruKarti(n, listOf(hatAdi(s.kod))) } } }
            if (hata) item { Spacer(Modifier.height(12.dp)); BosKart("Hat bilgisi alınamadı.", "Yeniden dene") { tur++ } }
            else if (x == null) item { Bekle("Hat yükleniyor") }
            else if (x.isEmpty()) item { Spacer(Modifier.height(12.dp)); BosKart("Bu hattın bugün seferi yok.") }
            if (d != null) item {
                val t = Saat.simdi(); val l = Saat.kalan(d.saatler, t)
                Label("Bugün ${d.ad} geçiş saatleri")
                Column(Modifier.fillMaxWidth().glass(p).padding(14.dp)) {
                    if (l.isEmpty()) Hint("Bugün başka sefer yok.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        l.take(24).forEachIndexed { i, m -> Text(Saat.yaz(m), color = if (i == 0) p.accent else p.ink, fontSize = 16.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Medium) }
                    }
                    if (l.size > 24) Hint("ve ${l.size - 24} sefer daha, son sefer ${Saat.yaz(l.last())}", Modifier.padding(top = 8.dp))
                }
                Label("Duraklar")
            }
            itemsIndexed(x.orEmpty()) { i, h ->
                val on = h.no == secili
                YolSatiri(h, i == 0, i == x!!.lastIndex, on, renk, rayli(s.kod), yolda[i].orEmpty(), x.getOrNull(i + 1)?.ad.orEmpty(), hatAdi(s.kod), aktarma[h.no].orEmpty(), kus) { if (on) ac(Sayfa.DurakS(Durak(h.no, h.ad))) else secili = h.no }
            }
        }
    }
}

/** Hattın yolunda bir durak ve sonrasındaki parça; o parçadaki otobüsler yolun üstünde durur. */
@Composable
private fun YolSatiri(h: HatDurak, ilk: Boolean, son: Boolean, on: Boolean, renk: Color, ray: Boolean, otobusler: List<Otobus>, sonraki: String, hat: String, aktarma: List<String>, kus: ImageBitmap, tikla: () -> Unit) {
    val p = LocalPal.current; val asfalt = if (p.dark) Color(0xFF3A3F4C) else Color(0xFF9AA1B0)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Canvas(Modifier.width(44.dp).fillMaxHeight()) {
            val x = size.width / 2; val dy = 27.dp.toPx(); val ust = if (ilk) dy else 0f; val alt = if (son) dy else size.height; val en = (if (ray) 10 else 26).dp.toPx()
            if (ilk || son) drawCircle(if (ray) renk else asfalt, en / 2, Offset(x, dy))
            drawRect(if (ray) renk else asfalt, Offset(x - en / 2, ust), Size(en, alt - ust))
            if (!ray) {
                drawLine(renk, Offset(x - en / 2, ust), Offset(x - en / 2, alt), 2.5.dp.toPx()); drawLine(renk, Offset(x + en / 2, ust), Offset(x + en / 2, alt), 2.5.dp.toPx())
                var y = ust; while (y < alt) { drawLine(Color.White.copy(alpha = .8f), Offset(x, y), Offset(x, minOf(y + 6.dp.toPx(), alt)), 1.5.dp.toPx()); y += 13.5.dp.toPx() }
            }
            val r = (if (ilk || son || on) 8 else 6).dp.toPx()
            drawCircle(if (on) renk else p.ink, r, Offset(x, dy)); drawCircle(Color.White, r * .55f, Offset(x, dy))
            otobusler.forEachIndexed { i, _ -> val y = 54.dp.toPx() + i * 44.dp.toPx() + 22.dp.toPx(); rotate(180f, Offset(x, y)) { drawImage(kus, Offset(x - kus.width / 2f, y - kus.height / 2f)) } }
        }
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(if (on) p.accent.copy(alpha = .12f) else Color.Transparent).clickable(onClick = tikla).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(h.ad, Modifier.weight(1f), color = p.ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = if (on || ilk || son) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { aktarma.take(3).forEach { MiniEtiket(it) } }
                if (on) Text("Aç", Modifier.padding(start = 10.dp), color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            otobusler.forEach { _ -> Box(Modifier.height(44.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) { Text("$hat · $sonraki durağına yaklaşıyor", color = canliRenk(), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) } }
        }
    }
}

@Composable
fun FavoriEkrani(ac: (Sayfa) -> Unit, git: (Yer) -> Unit, rotayaGit: (FavRota) -> Unit) {
    val p = LocalPal.current
    var sec by remember { mutableIntStateOf(0) } // 1: ev, 2: iş
    var canli by remember { mutableStateOf<Map<String, List<Gelis>>>(emptyMap()) }
    Yinele(Depo.duraklar) { canli = canli + denet { Ego.gelislerHepsi(Depo.duraklar.filter { !it.istasyon }.map { it.no }) }.orEmpty() }
    if (sec != 0) {
        YerSec(if (sec == 1) "Ev nerede?" else "İş nerede?", konumVar = false, kapat = { sec = 0 }) { y -> if (sec == 1) Depo.evYap(y) else Depo.isYap(y); sec = 0 }
        return
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Triple(1, Line.HOME, "Ev"), Triple(2, Line.WORK, "İş")).forEach { (k, i, ad) ->
            val y = if (k == 1) Depo.ev else Depo.isYeri
            item(key = ad) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { YerKarti(i, ad, y?.ad ?: "Dokunup yerini seç") { if (y == null) sec = k else git(y.copy(ad = ad)) } }
                    if (y != null) { Spacer(Modifier.width(8.dp)); RoundIcon(Line.COMPOSE) { sec = k } }
                }
            }
        }
        if (Depo.rotalar.isNotEmpty()) item { Label("Rotalar") }
        items(Depo.rotalar) { r -> RotaKarti(r) { rotayaGit(r) } }
        if (Depo.duraklar.isEmpty() && Depo.hatlar.isEmpty() && Depo.rotalar.isEmpty()) item { BosKart("Bir durağı ya da hattı açıp yıldıza, bir rotayı açıp kalbe dokun; burada görünür.") }
        if (Depo.duraklar.isNotEmpty()) item { Label("Duraklar") }
        items(Depo.duraklar, key = { "d" + it.no }) { d ->
            Column(Modifier.fillMaxWidth().glass(p).clickable { ac(Sayfa.DurakS(d)) }) {
                Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.ad, Modifier.weight(1f), color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis); if (!d.istasyon) Hint(d.no)
                }
                val l = canli[d.no]?.filter { it.otobusler.isNotEmpty() }?.take(4)
                if (l.isNullOrEmpty()) Hint(if (d.istasyon) "Saatler için dokun" else if (canli[d.no] == null) "Yükleniyor" else "Şu anda yaklaşan otobüs yok", Modifier.padding(start = 14.dp, bottom = 14.dp))
                else l.forEach { g -> GelisSatiri(g) { ac(Sayfa.HatS(g.hat, g.ad, d.no)) } }
            }
        }
        if (Depo.hatlar.isNotEmpty()) item { Label("Hatlar") }
        items(Depo.hatlar, key = { "h" + it.first }) { (k, ad) ->
            Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable { ac(Sayfa.HatS(k, ad, null)) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { HatEtiketi(k); Spacer(Modifier.width(12.dp)); Text(ad, color = p.ink, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
fun RotaKarti(r: FavRota, tikla: () -> Unit) = YerKarti(Line.HEART_ON, r.son.ad, "Nereden: " + (r.bas?.ad ?: "Konumum"), tikla)
