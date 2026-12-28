package com.barslan.ankara

import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.Canvas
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
            Harita(Modifier.fillMaxWidth().height(410.dp).clip(RoundedCornerShape(bottomStart = 38.dp, bottomEnd = 38.dp)), isaretler, sigdir = sigdir, yakinlik = 15.2, ben = ben, etkilesim = false, altBosluk = 60.dp)
            // Kaydırma sayfada kalsın; dokununca tam harita açılır
            Box(Modifier.matchParentSize().padding(bottom = 60.dp).clickable { ac(Sayfa.HaritaS(null)) })
            IsimSeridi("Durak", l?.let { x -> if (x.isEmpty()) "Ankara toplu taşıma" else "Yakınında ${x.size} durak" } ?: "Ankara toplu taşıma", 0xFFC01F3E, 0xFFE8485F, Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) { SeritDugme({ ac(Sayfa.AyarS) }) { LineIcon(Line.GEAR, Color.White, 20.dp) } }
        }
        Column(Modifier.offset(y = (-56).dp).padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(30.dp)).background(p.bg.copy(alpha = .75f)).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.padding(start = 12.dp).size(24.dp, 92.dp)) {
                    val x = size.width / 2; val b = size.width
                    inset(0f, 6.dp.toPx(), 0f, size.height - b - 6.dp.toPx()) { aracOn(Tur.OTOBUS) }
                    for (i in 0..2) drawCircle(p.muted.copy(alpha = .6f), 1.7.dp.toPx(), Offset(x, 38.dp.toPx() + i * 8.dp.toPx()))
                    val y = 72.dp.toPx(); val g = 7.dp.toPx()
                    drawPath(Path().apply { moveTo(x - g * .8f, y + g * .55f); lineTo(x, y + g * 2); lineTo(x + g * .8f, y + g * .55f); close() }, Color(0xFF30B158)); drawCircle(Color(0xFF30B158), g, Offset(x, y)); drawCircle(Color.White, g * .42f, Offset(x, y))
                }
                Column(Modifier.weight(1f)) {
                    Uc("Nereden", r.bas?.ad ?: "Konumum") { sec(1) }
                    Ayirici(14.dp)
                    Uc("Nereye", "Durak, adres ya da yer ara") { sec(2) }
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
            DuyuruSeridi(Modifier.padding(top = 12.dp)) { ac(Sayfa.DuyuruS) }
            KartSeridi(Modifier.padding(top = 12.dp)) { ac(Sayfa.KartS) }
            Title("Nereye gidiyorsun?", Modifier.padding(top = 22.dp)); Hint("İki yer seç; otobüs, metro, Ankaray ve Başkentray'ı biz bulalım.", Modifier.padding(top = 4.dp))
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
            else Column(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(28.dp))) { x.take(10).forEachIndexed { i, d -> if (i > 0) Ayirici(68.dp); DurakSatiri(d, ac) } }
        }
    }
}

@Composable
private fun Uc(ust: String, ad: String, tikla: () -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = tikla).padding(horizontal = 14.dp, vertical = 9.dp)) { Text(ust, color = p.muted, fontSize = 12.sp); Text(ad, color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
    var komsular by remember { mutableStateOf<List<Durak>>(emptyList()) }; val sayfa = rememberPagerState { komsular.size }; val is_ = rememberCoroutineScope()
    var tur by remember { mutableIntStateOf(0) }; var panel by remember { mutableStateOf(250.dp) }; val yog = LocalDensity.current
    LaunchedEffect(izin, tur) {
        ben = Konum.al(c)?.takeIf { it.metre(KIZILAY) < 90_000 }
        val ilk = if (tur == 0 && durak != null) denet { Ego.durakGetir(durak) } else null
        if (ilk != null) secili = ilk
        val m = ilk?.nokta ?: ben ?: KIZILAY; odak = listOf(Nokta(m.lat + tur * 1e-9, m.lng)); if (orta == null) orta = m }
    LaunchedEffect(orta) { val m = orta ?: return@LaunchedEffect; denet { Ego.yakin(m, 900) }?.let { l -> duraklar = (if (duraklar.size > 500) emptyMap() else duraklar) + l.associateBy { it.no }; if (secili == null && l.isNotEmpty()) secili = l.first() } }
    val s = secili
    // Panel, seçilen durakla ona en yakın durakları yan yana dizer; kaydırınca harita da o durağa gider
    fun dizi(d: Durak) { val n = d.nokta; komsular = listOf(d) + if (n == null) emptyList() else duraklar.values.filter { it.no != d.no && it.nokta != null }.sortedBy { it.nokta!!.metre(n) }.take(7) }
    LaunchedEffect(s?.no, duraklar.size) { if (s != null && (komsular.none { it.no == s.no } || (komsular.size < 8 && sayfa.currentPage == 0))) dizi(s) }
    LaunchedEffect(sayfa) { snapshotFlow { sayfa.settledPage }.collect { i -> komsular.getOrNull(i)?.let { d -> if (d.no != secili?.no && i > 0 || d.no != secili?.no && komsular.any { it.no == secili?.no }) { secili = d; d.nokta?.let { odak = listOf(it) } } } } }
    LaunchedEffect(s?.no) { gelen = null; rayli = null }
    if (s != null) Yinele(s.no, ms = 15_000) {
        if (s.istasyon) {
            val t = Saat.simdi(); val h = s.hatlar.filter(::rayli).ifEmpty { denet { Ego.durakHatlari(s.no) }.orEmpty().map { it.kod } }
            rayli = denet { Ego.rotalar(h) }.orEmpty().flatMap { (k, x) -> if (x.last().no == s.no) emptyList() else x.firstOrNull { it.no == s.no }?.saatler.orEmpty().filter { it >= t }.take(3).map { k to it - t } }
        } else denet { Ego.gelisler(s.no) }?.let { gelen = it }
    }
    val isaretler = remember(duraklar, secili) { duraklar.values.filter { it.nokta != null }.map { d -> Isaret(d.nokta!!, RENK, if (d.no == secili?.no || d.istasyon) d.ad else "", d.no == secili?.no, durakTuru(d.no)) { dizi(d); secili = d; is_.launch { sayfa.scrollToPage(0) } } } }
    val aracL = remember(gelen) { araclar(gelen.orEmpty().flatMap { it.otobusler.take(2) }.distinctBy { it.plaka }, emptyList(), s?.nokta) }
    Box(Modifier.fillMaxSize()) {
        Harita(Modifier.fillMaxSize(), isaretler, sigdir = odak, yakinlik = 16.2, araclar = aracL, ben = ben, altBosluk = if (s != null) panel else 20.dp, bana = { tur++ },
            durdu = { n, z -> if (z > 13.5 && (orta?.metre(n) ?: 9999) > 450) orta = n })
        Row(Modifier.statusBarsPadding().padding(16.dp)) { RoundIcon(Line.BACK, onClick = geri); Spacer(Modifier.weight(1f)); RoundIcon(Line.GEAR) { ac(Sayfa.AyarS) } }
        if (s != null && komsular.isNotEmpty()) Column(Modifier.align(Alignment.BottomCenter).onSizeChanged { panel = with(yog) { it.height.toDp() } }.fillMaxWidth().shadow(14.dp, PANEL_SEKLI).clip(PANEL_SEKLI).background(p.bg.copy(alpha = .97f))
            .pointerInput(s.no) { var t = 0f; detectVerticalDragGestures(onDragStart = { t = 0f }, onDragEnd = { if (t < -50.dp.toPx()) ac(Sayfa.DurakS(s)) }) { _, dy -> t += dy } }.navigationBarsPadding().padding(bottom = 12.dp)) {
            Tutamac()
            HorizontalPager(sayfa, key = { komsular.getOrNull(it)?.no ?: it }, verticalAlignment = Alignment.Bottom) { i ->
                val d = komsular.getOrNull(i) ?: return@HorizontalPager
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { ac(Sayfa.DurakS(d)) }) {
                            Text(d.ad, color = p.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Hint(listOfNotNull(if (d.istasyon) "${durakTuru(d.no).ad} istasyonu" else "Otobüs durağı ${d.no}", ben?.let { b -> d.nokta?.let { uzaklik(it.metre(b)) } }).joinToString(" · "))
                        }
                        RoundIcon(Line.UP) { ac(Sayfa.DurakS(d)) }
                    }
                    Spacer(Modifier.height(12.dp))
                    val l = if (d.no != s.no) null else if (d.istasyon) rayli else gelen?.flatMap { g -> g.otobusler.take(3).map { g.hat to it.saniye / 60 } }
                    Box(Modifier.fillMaxWidth().heightIn(min = 128.dp), contentAlignment = Alignment.BottomCenter) { if (l == null) Bekle("Yükleniyor") else DakikaCizgisi(l, !d.istasyon) }
                }
            }
            if (komsular.size > 1) Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                repeat(komsular.size) { i -> Box(Modifier.size(7.dp).clip(CircleShape).background(if (i == sayfa.currentPage) p.accent else p.muted.copy(alpha = .35f))) }
            }
        }
    }
}
