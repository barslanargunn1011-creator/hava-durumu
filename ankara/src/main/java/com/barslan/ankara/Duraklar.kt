package com.barslan.ankara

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
private fun Yinele(vararg anahtar: Any?, ms: Long = 20_000, is_: suspend () -> Unit) {
    val o = LocalLifecycleOwner.current
    LaunchedEffect(*anahtar) { o.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { is_(); delay(ms) } } }
}

@Composable
private fun DurakKarti(d: Durak, ac: (Sayfa) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(20.dp)).clickable { ac(Sayfa.DurakS(d)) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(if (d.istasyon) Line.TRAIN else Line.BUS, if (d.istasyon) hatRengi("${d.no[0]}1-D") else p.accent, 22.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(d.ad, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val alt = d.hatlar.map(::hatAdi).distinct().joinToString(", ").ifEmpty { d.yer }
            if (alt.isNotEmpty()) Text(alt, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(d.mesafe?.let { "$it m" } ?: if (d.istasyon) "" else d.no, Modifier.padding(start = 10.dp), color = p.muted, fontSize = 13.sp)
    }
}

@Composable
fun YakinEkrani(izin: Boolean, ac: (Sayfa) -> Unit, git: (Yer) -> Unit) {
    val c = LocalContext.current
    var ben by remember { mutableStateOf<Nokta?>(null) }
    var merkez by remember { mutableStateOf<Nokta?>(null) }
    var l by remember { mutableStateOf<List<Durak>?>(null) }
    var hata by remember { mutableStateOf(false) }
    var tur by remember { mutableIntStateOf(0) }
    LaunchedEffect(izin, tur) { ben = Konum.al(c); merkez = ben?.takeIf { it.metre(KIZILAY) < 90_000 } ?: KIZILAY }
    LaunchedEffect(merkez, tur) { val m = merkez ?: return@LaunchedEffect; l = null; hata = false; l = denet { Ego.yakin(m, 700) }; hata = l == null }
    val isaretler = remember(l, ben) {
        l.orEmpty().filter { it.nokta != null }.map { d -> Isaret(d.nokta!!, if (d.istasyon) hatRengi("${d.no[0]}1-D") else RENK, if (d.istasyon) d.no.take(1) else "") { ac(Sayfa.DurakS(d)) } } + listOfNotNull(ben?.let { Isaret(it, Color(0xFF2F7BF6), buyuk = true) })
    }
    val sigdir = remember(merkez) { listOfNotNull(merkez) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(0.45f)) {
            Harita(Modifier.fillMaxSize(), isaretler, sigdir = sigdir) { merkez = it }
            Box(Modifier.align(Alignment.BottomStart).padding(14.dp)) { RoundIcon(Line.LOCATION) { tur++ } }
        }
        LazyColumn(Modifier.weight(0.55f), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ben == null && merkez != null) item { Hint("Konumun alınamadı; Kızılay çevresi gösteriliyor. Başka yer için haritaya basılı tut.") }
            val x = l
            when {
                hata -> item { BosKart("EGO'ya ulaşılamadı.", "Yeniden dene") { tur++ } }
                x == null -> item { Bekle("Duraklar yükleniyor") }
                x.isEmpty() -> item { BosKart("700 metre içinde durak yok. Haritada başka bir yere basılı tut.") }
                else -> items(x, key = { it.no }) { DurakKarti(it, ac) }
            }
        }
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
        item { Title("Ara") }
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
        d.nokta?.let { n -> item { Btn("Buraya git", icon = Line.ROUTE, filled = false) { git(Yer(d.ad, n)) } } }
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
    val isaretler = remember(noktalar, otobusler, secili) {
        noktalar.map { (d, n) -> Isaret(n, if (d.no == secili) Color(0xFF2F7BF6) else renk, buyuk = d.no == secili) { secili = d.no } } + otobusler.map { Isaret(it.nokta!!, Color(0xFF178A3A), hatAdi(s.kod)) }
    }
    val cizgi = remember(noktalar) { listOf(Cizgi(noktalar.map { it.second }, renk.copy(alpha = 0.7f))) }
    val sigdir = remember(noktalar.size / 20, r != null) { noktalar.map { it.second } }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(0.42f)) {
            Harita(Modifier.fillMaxSize(), isaretler, cizgi, sigdir)
            Row(Modifier.statusBarsPadding().padding(16.dp)) {
                RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.weight(1f))
                val fav = Depo.hatlar.any { it.first == s.kod }
                RoundIcon(if (fav) Line.STAR_ON else Line.STAR, tint = if (fav) Color(0xFFFFB800) else p.ink) { Depo.hatDegistir(s.kod, ad) }
            }
        }
        val x = r; val d = x?.firstOrNull { it.no == secili }
        LazyColumn(Modifier.weight(0.58f).navigationBarsPadding(), contentPadding = PaddingValues(18.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) { HatEtiketi(s.kod, true); Spacer(Modifier.width(12.dp)); Text(ad, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                if (!rayli(s.kod) && x != null) Hint(if (otobusler.isEmpty()) "Şu anda yolda görünen otobüs yok" else "Yolda ${otobusler.size} otobüs", Modifier.padding(top = 8.dp))
            }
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
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) p.accent.copy(alpha = 0.14f) else Color.Transparent).clickable { if (on) ac(Sayfa.DurakS(Durak(h.no, h.ad))) else secili = h.no }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(if (i == 0 || i == x!!.lastIndex) 12.dp else 8.dp).clip(CircleShape).background(renk)); Spacer(Modifier.width(14.dp))
                    Text(h.ad, Modifier.weight(1f), color = p.ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (on) Text("Durağı aç", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) else if (!istasyonMu(h.no)) Text(h.no, color = p.muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun FavoriEkrani(ac: (Sayfa) -> Unit, git: (Yer) -> Unit) {
    val p = LocalPal.current
    var sec by remember { mutableIntStateOf(0) } // 1: ev, 2: iş
    var canli by remember { mutableStateOf<Map<String, List<Gelis>>>(emptyMap()) }
    Yinele(Depo.duraklar) { canli = canli + denet { Ego.gelislerHepsi(Depo.duraklar.filter { !it.istasyon }.map { it.no }) }.orEmpty() }
    if (sec != 0) {
        YerSec(if (sec == 1) "Ev nerede?" else "İş nerede?", konumVar = false, kapat = { sec = 0 }) { y -> if (sec == 1) Depo.evYap(y) else Depo.isYap(y); sec = 0 }
        return
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Title("Favoriler") }
        listOf(Triple(1, Line.HOME, "Ev"), Triple(2, Line.WORK, "İş")).forEach { (k, i, ad) ->
            val y = if (k == 1) Depo.ev else Depo.isYeri
            item(key = ad) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { YerKarti(i, ad, y?.ad ?: "Dokunup yerini seç") { if (y == null) sec = k else git(y.copy(ad = ad)) } }
                    if (y != null) { Spacer(Modifier.width(8.dp)); RoundIcon(Line.COMPOSE) { sec = k } }
                }
            }
        }
        if (Depo.duraklar.isEmpty() && Depo.hatlar.isEmpty()) item { BosKart("Bir durağı ya da hattı açıp yıldıza dokun; canlı süreleri burada görünür.") }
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
        item { Label("Uygulama simgesi"); SimgeSecici() }
    }
}
