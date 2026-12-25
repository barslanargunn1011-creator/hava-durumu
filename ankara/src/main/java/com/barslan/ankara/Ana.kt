package com.barslan.ankara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

fun uzaklik(m: Int) = if (m < 1000) "$m m" else String.format(Locale("tr", "TR"), "%.1f km", m / 1000.0)

/** Açılış: harita, nereden-nereye ve yakındaki duraklar. */
@Composable
fun AnaSayfa(r: Rota, izin: Boolean, ac: (Sayfa) -> Unit, sec: (Int) -> Unit, yenile: () -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current
    var ben by remember { mutableStateOf<Nokta?>(null) }
    var merkez by remember { mutableStateOf<Nokta?>(null) }
    var l by remember { mutableStateOf<List<Durak>?>(null) }
    var hata by remember { mutableStateOf(false) }; var tur by remember { mutableIntStateOf(0) }
    LaunchedEffect(izin, tur) {
        ben = Konum.al(c)?.takeIf { it.metre(KIZILAY) < 90_000 }; val m = ben ?: KIZILAY; merkez = m
        val x = denet { Ego.yakin(m, 700) }; hata = x == null; l = x
    }
    val isaretler = remember(l) { l.orEmpty().take(14).filter { it.nokta != null }.mapIndexed { i, d -> Isaret(d.nokta!!, RENK, if (i < 3 || d.istasyon) d.ad else "", tur = durakTuru(d.no)) } }
    val sigdir = remember(merkez) { listOfNotNull(merkez) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 130.dp)) {
        Box {
            Harita(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(bottomStart = 38.dp, bottomEnd = 38.dp)), isaretler, sigdir = sigdir, yakinlik = 15.2, ben = ben, etkilesim = false, altBosluk = 60.dp)
            // Kaydırma sayfada kalsın; dokununca tam harita açılır
            Box(Modifier.matchParentSize().padding(bottom = 60.dp).clickable { ac(Sayfa.HaritaS(null)) })
            Row(Modifier.statusBarsPadding().padding(16.dp)) { Spacer(Modifier.weight(1f)); RoundIcon(Line.GEAR) { ac(Sayfa.AyarS) } }
        }
        Column(Modifier.offset(y = (-56).dp).padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(30.dp)).background(p.bg.copy(alpha = .75f)).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    YerSatiri(Line.LOCATION, "Nereden", r.bas?.ad ?: "Konumum") { sec(1) }
                    YerSatiri(Line.PIN, "Nereye", "Durak, adres ya da yer ara") { sec(2) }
                }
            }
            Takip.durum?.let { d ->
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(p.accent).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.substringBefore('\n'), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold); Text(d.substringAfter('\n'), color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
                    }
                    Text("Durdur", Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).clickable { Takip.bitir(c) }.padding(horizontal = 14.dp, vertical = 9.dp), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
            KartSeridi(Modifier.padding(top = 12.dp)) { ac(Sayfa.KartS) }
            Title("Nereye gidiyorsun?", Modifier.padding(top = 22.dp)); Hint("Yerini seç; otobüs, metro, Ankaray ve Başkentray birlikte aranır.", Modifier.padding(top = 4.dp))
            val hizli = listOfNotNull(Depo.ev?.let { Line.HOME to it.copy(ad = "Ev") }, Depo.isYeri?.let { Line.WORK to it.copy(ad = "İş") }) + Depo.sonlar.take(5).map { Line.CLOCK to it }
            if (Depo.rotalar.isNotEmpty() || hizli.isNotEmpty()) Row(Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Depo.rotalar.forEach { f -> Kisa(Line.HEART_ON, f.son.ad) { r.bas = f.bas; r.son = f.son; yenile() } }
                hizli.forEach { (i, y) -> Kisa(i, y.ad) { r.son = y; yenile() } }
            }
            if (Depo.arka != 2) SiluetBandi(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(24.dp)))
            Row(Modifier.padding(top = if (Depo.arka != 2) 8.dp else 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (ben == null && merkez != null) "Kızılay'daki duraklar" else "Yakınındaki duraklar", Modifier.weight(1f), color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Haritada gör", Modifier.clip(CircleShape).clickable { ac(Sayfa.HaritaS(null)) }.padding(8.dp), color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            val x = l
            if (hata) BosKart("EGO'ya ulaşılamadı.", "Yeniden dene") { tur++ }
            else if (x == null) Bekle("Duraklar yükleniyor")
            else if (x.isEmpty()) BosKart("700 metre içinde durak yok.", "Haritada bak") { ac(Sayfa.HaritaS(null)) }
            else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { x.take(8).forEach { DurakKarti(it, ac) } }
        }
    }
}

@Composable
private fun Kisa(i: Line, ad: String, tikla: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.glass(p, CircleShape).clickable(onClick = tikla).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(i, p.accent, 17.dp); Text(ad.substringBefore(','), Modifier.padding(start = 7.dp).widthIn(max = 150.dp), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Tam ekran harita: duraklar, seçilen durağa gelen canlı otobüsler ve dakika çizgisi. */
@Composable
fun HaritaEkrani(durak: String?, izin: Boolean, geri: () -> Unit, ac: (Sayfa) -> Unit) {
    val c = LocalContext.current; val p = LocalPal.current
    var ben by remember { mutableStateOf<Nokta?>(null) }
    var odak by remember { mutableStateOf<List<Nokta>>(emptyList()) }
    var orta by remember { mutableStateOf<Nokta?>(null) }
    var duraklar by remember { mutableStateOf<Map<String, Durak>>(emptyMap()) }
    var secili by remember { mutableStateOf<Durak?>(null) }
    var gelen by remember { mutableStateOf<List<Gelis>?>(null) }
    var rayli by remember { mutableStateOf<List<Pair<String, Int>>?>(null) }
    var tur by remember { mutableIntStateOf(0) }; var panel by remember { mutableStateOf(250.dp) }; val yog = LocalDensity.current
    LaunchedEffect(izin, tur) {
        ben = Konum.al(c)?.takeIf { it.metre(KIZILAY) < 90_000 }
        val ilk = if (tur == 0 && durak != null) denet { Ego.durakGetir(durak) } else null
        if (ilk != null) secili = ilk
        val m = ilk?.nokta ?: ben ?: KIZILAY; odak = listOf(Nokta(m.lat + tur * 1e-9, m.lng)); if (orta == null) orta = m }
    LaunchedEffect(orta) { val m = orta ?: return@LaunchedEffect; denet { Ego.yakin(m, 900) }?.let { l -> duraklar = (if (duraklar.size > 500) emptyMap() else duraklar) + l.associateBy { it.no }; if (secili == null && l.isNotEmpty()) secili = l.first() } }
    val s = secili
    LaunchedEffect(s?.no) { gelen = null; rayli = null }
    if (s != null) Yinele(s.no, ms = 15_000) {
        if (s.istasyon) {
            val t = Saat.simdi(); val h = s.hatlar.filter(::rayli).ifEmpty { denet { Ego.durakHatlari(s.no) }.orEmpty().map { it.kod } }
            rayli = denet { Ego.rotalar(h) }.orEmpty().flatMap { (k, x) -> if (x.last().no == s.no) emptyList() else x.firstOrNull { it.no == s.no }?.saatler.orEmpty().filter { it >= t }.take(3).map { k to it - t } }
        } else denet { Ego.gelisler(s.no) }?.let { gelen = it }
    }
    val isaretler = remember(duraklar, secili) { duraklar.values.filter { it.nokta != null }.map { d -> Isaret(d.nokta!!, RENK, if (d.no == secili?.no || d.istasyon) d.ad else "", d.no == secili?.no, durakTuru(d.no)) { secili = d } } }
    val aracL = remember(gelen) { araclar(gelen.orEmpty().flatMap { it.otobusler.take(2) }.distinctBy { it.plaka }, emptyList(), s?.nokta) }
    Box(Modifier.fillMaxSize()) {
        Harita(Modifier.fillMaxSize(), isaretler, sigdir = odak, yakinlik = 16.2, araclar = aracL, ben = ben, altBosluk = if (s != null) panel else 20.dp, bana = { tur++ },
            durdu = { n, z -> if (z > 13.5 && (orta?.metre(n) ?: 9999) > 450) orta = n })
        Box(Modifier.statusBarsPadding().padding(16.dp)) { RoundIcon(Line.BACK, onClick = geri) }
        if (s != null) Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { panel = with(yog) { it.height.toDp() } }.navigationBarsPadding().padding(12.dp).fillMaxWidth().glass(p, RoundedCornerShape(32.dp)).background(p.bg.copy(alpha = .82f)).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { ac(Sayfa.DurakS(s)) }) {
                    Text(s.ad, color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Hint(listOfNotNull(if (s.istasyon) "${durakTuru(s.no).ad} istasyonu" else "Otobüs durağı ${s.no}", ben?.let { b -> s.nokta?.let { uzaklik(it.metre(b)) } }).joinToString(" · "))
                }
                Text("Aç", Modifier.clip(CircleShape).background(p.accent).clickable { ac(Sayfa.DurakS(s)) }.padding(horizontal = 18.dp, vertical = 10.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            val l = if (s.istasyon) rayli else gelen?.flatMap { g -> g.otobusler.take(3).map { g.hat to it.saniye / 60 } }
            if (l == null) Bekle("Yükleniyor") else DakikaCizgisi(l, !s.istasyon)
        }
    }
}
