package com.barslan.kurgu

import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun EditorEkrani(e: Editor, cik: () -> Unit) {
    val o = e.oynat; var kaydet by remember { mutableStateOf(false) }; var yaziYaz by remember { mutableStateOf<Yazi?>(null) }; var cikartma by remember { mutableStateOf(false) }
    val ekle = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { e.ekle(it) }
    val muzik = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) e.muzikSec(it) }
    BackHandler { if (cikartma) cikartma = false else if (e.pano.isNotEmpty()) e.ac(e.pano) else if (e.klipSec != null || e.yaziSec != null) e.birak() else cik() }
    LaunchedEffect(e) { var son = 0L; while (true) withFrameNanos { n -> if (son != 0L) o.adim((n - son) / 1e6); son = n } }
    val sahip = LocalLifecycleOwner.current
    DisposableEffect(sahip) { val g = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) o.dur() }; sahip.lifecycle.addObserver(g); onDispose { sahip.lifecycle.removeObserver(g) } }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Tus(S.GERI, "Geri", tik = cik); Spacer(Modifier.weight(1f)); Tus(S.GERIAL, "Geri al", e.geriVar) { e.geriAl() }; Tus(S.ILERIAL, "Yinele", e.ileriVar) { e.ileriAl() }; Spacer(Modifier.width(8.dp))
            Row(Modifier.clip(RoundedCornerShape(22.dp)).background(Vurgu).clickable { o.dur(); kaydet = true }.padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Simge(S.INDIR, boy = 18.dp); Spacer(Modifier.width(7.dp)); Text("Kaydet", fontSize = 16.sp, fontWeight = FontWeight.Bold) }; Spacer(Modifier.width(8.dp)) }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp).pointerInput(Unit) { detectTapGestures { e.birak() } }, contentAlignment = Alignment.Center) { Onizleme(e) { yaziYaz = it }; if (e.mesgul) CircularProgressIndicator(color = Vurgu) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${sureYaz(o.t)} / ${sureYaz(e.p.toplam)}", Modifier.weight(1f), color = Soluk, fontSize = 13.sp); Box(Modifier.size(50.dp).clip(CircleShape).clickable(onClickLabel = if (o.oynuyor) "Duraklat" else "Oynat") { if (o.oynuyor) o.dur() else o.oyna() }, contentAlignment = Alignment.Center) { Simge(if (o.oynuyor) S.DUR else S.OYNAT, boy = 30.dp) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) { Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Kart).clickable { o.dur(); ekle.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }.padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Simge(S.ARTI, boy = 17.dp); Spacer(Modifier.width(5.dp)); Text("Klip ekle", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) } } }
        Cizelge(e)
        if (e.pano.isNotEmpty()) Pano(e, { muzik.launch(arrayOf("audio/*", "video/*")) }) { yaziYaz = it } else Araclar(e, { cikartma = true }) { yaziYaz = it }
    }
    if (kaydet) KaydetPenceresi(e) { kaydet = false }
    yaziYaz?.let { y -> YaziYaz(y, { yaziYaz = null }) { m -> yaziYaz = null; if (y.id == 0L) { if (m.isNotBlank()) e.yaziEkle(m, false) } else if (m.isBlank()) { e.yaziDokun(y.id); e.sil() } else e.degis(e.p.yazi(y.id) { it.copy(metin = m) }) } }
    if (cikartma) Cikartmalar({ cikartma = false }) { cikartma = false; e.yaziEkle(it, true) }
}
@Composable
private fun Tus(s: S, ad: String, acik: Boolean = true, tik: () -> Unit) = Box(Modifier.size(46.dp).clip(CircleShape).clickable(enabled = acik, onClickLabel = ad, onClick = tik).alpha(if (acik) 1f else .3f), contentAlignment = Alignment.Center) { Simge(s, boy = 23.dp) }

// ---------- Önizleme ----------

@Composable
private fun Onizleme(e: Editor, yaziYaz: (Yazi) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val c = LocalContext.current; val yog = LocalDensity.current; val p = e.p; val o = e.oynat; val (tw, th) = p.boyut(1080); val s = minOf(constraints.maxWidth.toFloat() / tw, constraints.maxHeight.toFloat() / th).coerceAtLeast(.01f); val w = tw * s; val h = th * s; fun dp(x: Float) = with(yog) { x.toDp() }
    val ki = if (e.kirpiliyor) p.klipler.indexOfFirst { it.id == e.klipSec } else o.gorunen.coerceIn(0, maxOf(0, p.klipler.lastIndex)); val k = p.klipler.getOrNull(ki) ?: return@BoxWithConstraints; val renk = remember(k.filtre, k.parlak, k.kontrast, k.doygun, k.sicak) { Renk.matris(k) }
    val tasi by rememberUpdatedState(k)
    Box(Modifier.size(dp(w), dp(h)).clip(RoundedCornerShape(6.dp)).clipToBounds().background(if (p.zemin == 0) Color.Black else Color(p.zemin)).pointerInput(w, h) {
        // Seçili klibi parmakla büyüt ve kaydır
        var basladi = 0L; detectTransformGestures { _, kay, z, _ -> if (e.klipSec == tasi.id && e.yaziSec == null) { val simdi = System.currentTimeMillis(); if (simdi - basladi > 700) e.anla(); basladi = simdi
            e.sessiz(e.p.klip(tasi.id) { it.copy(olcek = (it.olcek * z).coerceIn(.3f, 6f), kayX = (it.kayX + kay.x / w).coerceIn(-1f, 1f), kayY = (it.kayY + kay.y / h).coerceIn(-1f, 1f)) }) } }
    }.pointerInput(Unit) { detectTapGestures { if (e.yaziSec != null) e.birak() else if (e.klipSec == tasi.id) e.birak() else e.klipDokun(tasi.id) } }, contentAlignment = Alignment.Center) {
        val kucuk by produceState(Kareler.hazir(k, k.bas / 500 * 500, 160)?.let { bulanik(it) }, k.uri, k.bas, k.id) { value = withContext(Dispatchers.IO) { Kareler.al(c, k, k.bas / 500 * 500, 160)?.let { bulanik(it) } } }
        fun Modifier.yerlestir(k: Klip, ic: () -> Float): Modifier { val y0 = yer(k, w, h); return requiredSize(dp(y0.en), dp(y0.boy)).graphicsLayer { translationX = y0.x; translationY = y0.y; rotationZ = k.donus.toFloat(); val z = if (k.hareket) 1 + .12f * ic() else 1f; scaleX = z; scaleY = z; if (k.ters) { if (k.donus % 180 == 0) scaleX = -z else scaleY = -z } } }
        val cm = ColorFilter.colorMatrix(ColorMatrix(renk))
        if (p.zemin == 0) kucuk?.let { Image(it.asImageBitmap(), null, Modifier.yerlestir(k.copy(doldur = true, olcek = 1.02f, kayX = 0f, kayY = 0f, hareket = false)) { 0f }, contentScale = ContentScale.FillBounds, colorFilter = cm); Box(Modifier.fillMaxSize().background(Color(ZEMIN_KARART))) }
        val ic = { ((o.t - p.baslangic(ki)).toFloat() / k.sure).coerceIn(0f, 1f) }
        // Tek video yüzeyi; fotoğraf görünürken saydam durur ki yüzey kaybolmasın
        val vk = if (k.tur == Tur.VIDEO) k else p.klipler.firstOrNull { it.tur == Tur.VIDEO }
        if (vk != null) AndroidView({ TextureView(it).apply { isOpaque = false; o.bagla(this) } }, Modifier.yerlestir(vk, ic).graphicsLayer { alpha = if (k.tur == Tur.VIDEO && !e.kirpiliyor) 1f else 0f }, onRelease = { o.birak(it) }) { it.setLayerPaint(Paint().apply { colorFilter = ColorMatrixColorFilter(renk) }) }
        if (k.tur == Tur.FOTO) { val r by produceState(Kareler.hazir(k, 0, 1400), k.uri) { value = withContext(Dispatchers.IO) { Kareler.al(c, k, 0, 1400) } }; r?.let { Image(it.asImageBitmap(), null, Modifier.yerlestir(k, ic), contentScale = ContentScale.FillBounds, colorFilter = cm) } }
        else if (e.kirpiliyor) { val r by produceState<android.graphics.Bitmap?>(null, e.kirpAn / 250) { withContext(Dispatchers.IO) { Kareler.al(c, k, e.kirpAn / 250 * 250, 480) }?.let { value = it } }; r?.let { Image(it.asImageBitmap(), null, Modifier.yerlestir(k, ic), contentScale = ContentScale.FillBounds, colorFilter = cm) } }
        // Geçiş: önceki klibin son karesi
        val gi = ki - 1; val gs = p.gecisMs(gi)
        if (gs > 0 && !e.kirpiliyor && gecisHali(p.klipler[gi].gecis, 0f) != null) { val eski by produceState<android.graphics.Bitmap?>(null, p.klipler[gi], p.zemin, p.oran) { value = withContext(Dispatchers.IO) { sonKare(c, p, p.klipler[gi], tw / 2, th / 2) } }; val t0 = p.baslangic(ki)
            eski?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { val d = gecisHali(p.klipler[gi].gecis, (o.t - t0).toFloat() / gs); alpha = d?.saydam ?: 0f; if (d != null) { translationX = d.x * size.width; translationY = d.y * size.height; scaleX = d.olcek; scaleY = d.olcek; rotationZ = d.aci } }, contentScale = ContentScale.FillBounds) } }
        // Sıradaki fotoğraf ve zemin beklemeden gelsin
        p.klipler.getOrNull(ki + 1)?.let { s2 -> LaunchedEffect(s2.uri) { withContext(Dispatchers.IO) { if (s2.tur == Tur.FOTO) Kareler.al(c, s2, 0, 1400); Kareler.al(c, s2, s2.bas / 500 * 500, 160) } } }
        // Sonraki geçişin karesini önceden hazırla
        if (p.gecisMs(ki) > 0 && gecisHali(k.gecis, 0f) != null) LaunchedEffect(k) { withContext(Dispatchers.IO) { Kareler.al(c, k, k.son - 30, maxOf(tw / 2, th / 2), tam = true) } }
        if (p.klipler.any { it.gecis == Gecis.SIYAH || it.gecis == Gecis.BEYAZ }) { val r = perde(p, o.t); if (r.second > 0) Box(Modifier.fillMaxSize().background(Color(r.first).copy(alpha = r.second))) }
        p.yazilar.forEach { y -> key(y.id) { YaziOnizle(e, y, w, h, tw, s, yaziYaz) } }
        if (e.klipSec == k.id) Box(Modifier.fillMaxSize().border(2.dp, Vurgu, RoundedCornerShape(6.dp)))
        if (o.hata) Text("Bu video önizlenemiyor", Modifier.background(Color(0xCC000000), RoundedCornerShape(12.dp)).padding(12.dp), fontSize = 14.sp)
    }
}

@Composable
private fun YaziOnizle(e: Editor, y: Yazi, w: Float, h: Float, tw: Int, s: Float, yaziYaz: (Yazi) -> Unit) {
    val secili = e.yaziSec == y.id; val d = yaziHali(y, e.oynat.t) ?: return; val simdi by rememberUpdatedState(y); val yog = LocalDensity.current
    val r = remember(y.metin, y.boyut, y.renk, y.zemin, y.font, tw) { yaziResmi(y, tw) }
    Image(r.asImageBitmap(), y.metin, Modifier.requiredSize(with(yog) { (r.width * s).toDp() }, with(yog) { (r.height * s).toDp() }).graphicsLayer { translationX = (y.x - .5f) * w; translationY = (y.y + d.y - .5f) * h; rotationZ = y.aci; scaleX = d.olcek; scaleY = d.olcek; alpha = if (secili && !e.oynat.oynuyor) 1f else d.saydam }
        .then(if (secili) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier)
        .pointerInput(y.id) { detectTapGestures { if (e.yaziSec == y.id && !simdi.cikartma) yaziYaz(simdi) else e.yaziDokun(y.id) } }
        .pointerInput(y.id, w) { var son = 0L; detectTransformGestures { _, kay, z, aci -> val n = System.currentTimeMillis(); if (e.yaziSec != y.id) e.yaziDokun(y.id); if (n - son > 700) e.anla(); son = n
            // Hareket, dönmüş öğenin kendi ekseninde gelir; ekrana çevir
            val a = simdi.aci * PI.toFloat() / 180; val dx = kay.x * cos(a) - kay.y * sin(a); val dy = kay.x * sin(a) + kay.y * cos(a)
            e.sessiz(e.p.yazi(y.id) { it.copy(x = (it.x + dx / w).coerceIn(-.1f, 1.1f), y = (it.y + dy / h).coerceIn(-.1f, 1.1f), boyut = (it.boyut * z).coerceIn(.025f, .8f), aci = (it.aci + aci).let { q -> if (z != 1f || aci != 0f) q else if (kotlin.math.abs(q) < 4) 0f else q }) }) } }, contentScale = ContentScale.FillBounds)
}

// ---------- Araçlar ----------

@Composable
private fun Araclar(e: Editor, cikartma: () -> Unit, yaziYaz: (Yazi) -> Unit) = Row(Modifier.fillMaxWidth().height(84.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    val k = e.klip; val y = e.yazi; fun d(f: (Klip) -> Klip) { k?.let { e.degis(e.p.klip(it.id, f)) } }
    if (y != null) {
        if (!y.cikartma) { Arac(S.KALEM, "Yaz") { yaziYaz(y) }; Arac(S.FILTRE, "Biçim") { e.ac("yazibicim") } } else Arac(S.HAREKET, "Canlandır") { e.ac("yazibicim") }
        Arac(S.KOPYA, "Kopyala") { val n = y.copy(id = Depo.yeniId(), y = (y.y + .1f).coerceAtMost(.95f)); e.degis(e.p.copy(yazilar = e.p.yazilar + n)); e.yaziDokun(n.id) }; Arac(S.SURE, "Tüm video") { e.degis(e.p.yazi(y.id) { it.copy(bas = 0, son = e.p.toplam) }) }; Arac(S.COP, "Sil", Vurgu) { e.sil() }
    } else if (k != null) {
        Arac(S.BOL, "Böl") { e.bol() }; Arac(S.COP, "Sil", Vurgu) { e.sil() }
        if (k.tur == Tur.VIDEO) { Arac(S.HIZ, "Hız") { e.ac("hiz") }; if (k.sesli) Arac(S.SES, "Ses") { e.ac("ses") } } else { Arac(S.SURE, "Süre") { e.ac("sure") }; Arac(S.HAREKET, "Hareket", if (k.hareket) Vurgu else Color.White) { d { it.copy(hareket = !it.hareket) } } }
        Arac(S.FILTRE, "Filtre") { e.ac("filtre") }; Arac(S.AYAR, "Ayar") { e.ac("ayar") }; Arac(S.KIRP, if (k.doldur) "Sığdır" else "Doldur") { d { it.copy(doldur = !it.doldur, olcek = 1f, kayX = 0f, kayY = 0f) } }
        Arac(S.DONDUR, "Döndür") { d { it.copy(donus = (it.donus + 90) % 360) } }; Arac(S.CEVIR, "Çevir") { d { it.copy(ters = !it.ters) } }; Arac(S.KOPYA, "Kopyala") { e.degis(e.p.cogalt(k.id, Depo.yeniId())) }
        val i = e.p.klipler.indexOf(k); if (i > 0) Arac(S.SOL, "Öne al") { e.degis(e.p.tasi(k.id, -1)) }; if (i < e.p.klipler.lastIndex) Arac(S.SAG, "Arkaya al") { e.degis(e.p.tasi(k.id, 1)) }
    } else {
        Arac(S.ORAN, "Oran") { e.ac("oran") }; Arac(S.NOTA, "Müzik") { e.ac("muzik") }; Arac(S.YAZI, "Yazı") { yaziYaz(Yazi(0, "", 0, 0)) }; Arac(S.CIKARTMA, "Çıkartma", tik = cikartma); Arac(S.FILTRE, "Filtre") { e.ac("filtre") }
        if (e.p.klipler.size > 1) Arac(S.GECIS, "Geçiş") { e.gecisSec(e.p.sira(e.oynat.t).coerceIn(0, e.p.klipler.size - 2)) }; Arac(S.BOL, "Böl") { e.bol() }; Arac(S.ZEMIN, "Arka plan") { e.ac("zemin") }; Arac(S.AYAR, "Ayar") { e.ac("ayar") }
    }
}
@Composable
private fun Arac(s: S, ad: String, renk: Color = Color.White, tik: () -> Unit) = Column(Modifier.width(76.dp).fillMaxHeight().clip(RoundedCornerShape(16.dp)).clickable(onClick = tik), Arrangement.Center, Alignment.CenterHorizontally) { Simge(s, renk, 25.dp); Text(ad, Modifier.padding(top = 7.dp), color = renk, fontSize = 12.5.sp, maxLines = 1) }

@Composable
private fun Hap(t: String, on: Boolean, m: Modifier = Modifier, tik: () -> Unit) = Text(t, m.clip(RoundedCornerShape(18.dp)).background(if (on) Vurgu else Color(0xFF2A303C)).clickable(onClick = tik).padding(horizontal = 16.dp, vertical = 10.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)

@Composable
private fun Kaydirgac(ad: String, d: Float, a: ClosedFloatingPointRange<Float>, yaz: String, basla: () -> Unit, degis: (Float) -> Unit) { var tut by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(ad, Modifier.width(82.dp), fontSize = 14.sp, maxLines = 1); Slider(d, { if (!tut) { tut = true; basla() }; degis(it) }, Modifier.weight(1f).height(38.dp), valueRange = a, onValueChangeFinished = { tut = false }); Text(yaz, Modifier.width(56.dp), color = Soluk, fontSize = 13.sp, textAlign = TextAlign.End) } }

@Composable
private fun Pano(e: Editor, muzikAc: () -> Unit, yaziYaz: (Yazi) -> Unit) = Column(Modifier.fillMaxWidth().padding(8.dp).clip(RoundedCornerShape(24.dp)).background(Kart).padding(horizontal = 14.dp, vertical = 8.dp)) {
    val p = e.p; val k = e.hedef; val c = LocalContext.current; fun d(f: (Klip) -> Klip) { k?.let { e.degis(e.p.klip(it.id, f)) } }; fun s(f: (Klip) -> Klip) { k?.let { e.sessiz(e.p.klip(it.id, f)) } }
    Row(verticalAlignment = Alignment.CenterVertically) { Text(when (e.pano) { "oran" -> "Oran"; "muzik" -> "Müzik"; "filtre" -> "Filtre"; "ayar" -> "Ayar"; "gecis" -> "Geçiş"; "zemin" -> "Arka plan"; "hiz" -> "Hız"; "ses" -> "Ses"; "sure" -> "Süre"; else -> "Biçim" }, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold); Tus(S.TAMAM, "Tamam") { e.ac(e.pano) } }
    val aralik = Arrangement.spacedBy(8.dp)
    when (e.pano) {
        "oran" -> LazyRow(horizontalArrangement = aralik) { items(Oran.entries.toList()) { o -> Column(Modifier.clip(RoundedCornerShape(16.dp)).background(if (p.oran == o) Vurgu else Color(0xFF2A303C)).clickable { e.degis(p.copy(oran = o)) }.size(70.dp, 82.dp), Arrangement.Center, Alignment.CenterHorizontally) { val b = if (o.en == 0) 1f else o.en.toFloat() / o.boy; Box(Modifier.size(if (b >= 1) 30.dp else 30.dp * b, if (b >= 1) 30.dp / b else 30.dp).border(2.dp, Color.White, RoundedCornerShape(4.dp))); Text(o.ad, Modifier.padding(top = 8.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) } } }
        "muzik" -> { val m = p.muzik
            LazyRow(horizontalArrangement = aralik) { item { Hap("Telefondan seç", false, tik = muzikAc) }; itemsIndexed(HAZIR_MUZIK) { i, ad -> Hap(ad, m?.uri?.endsWith("hazir$i.wav") == true) { e.hazirMuzik(i) } } }
            if (m != null) { Kaydirgac("Müzik sesi", m.ses, 0f..1f, "%${(m.ses * 100).toInt()}", e::anla) { v -> e.sessiz(e.p.copy(muzik = e.p.muzik?.copy(ses = v))) }
                if (m.sure > 3000) Kaydirgac("Başlangıç", m.bas.toFloat(), 0f..(m.sure - 1000).toFloat(), sureYaz(m.bas), e::anla) { v -> e.sessiz(e.p.copy(muzik = e.p.muzik?.copy(bas = v.toLong() / 100 * 100))) }
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = aralik) { Hap("Sonda kısılsın", m.kis) { e.degis(p.copy(muzik = m.copy(kis = !m.kis))) }; Hap("Müziği kaldır", false) { e.degis(p.copy(muzik = null)) } } }
            else Text("Hazır müzikler telifsizdir, istediğin yerde paylaşabilirsin.", Modifier.padding(vertical = 10.dp), color = Soluk, fontSize = 13.sp) }
        "filtre" -> if (k != null) { val r by produceState<android.graphics.Bitmap?>(null, k.uri, k.bas) { value = withContext(Dispatchers.IO) { Kareler.al(c, k, k.bas / 500 * 500, 160) } }
            LazyRow(horizontalArrangement = aralik) { itemsIndexed(Renk.FILTRELER) { i, f -> Column(Modifier.width(66.dp).clickable { d { it.copy(filtre = i) } }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(66.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A303C)).then(if (k.filtre == i) Modifier.border(3.dp, Vurgu, RoundedCornerShape(14.dp)) else Modifier)) { r?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().padding(if (k.filtre == i) 3.dp else 0.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop, colorFilter = ColorFilter.colorMatrix(ColorMatrix(f.second))) } }; Text(f.first, Modifier.padding(top = 5.dp), fontSize = 11.sp, maxLines = 1, color = if (k.filtre == i) Color.White else Soluk) } } }
            if (p.klipler.size > 1) Hap("Bütün kliplere uygula", false, Modifier.padding(top = 10.dp)) { e.degis(p.copy(klipler = p.klipler.map { it.copy(filtre = k.filtre) })); e.mesaj("Hepsine uygulandı") } }
        "ayar" -> if (k != null) { fun y(v: Float) = "%+d".format((v * 100).toInt())
            Kaydirgac("Parlaklık", k.parlak, -1f..1f, y(k.parlak), e::anla) { v -> s { it.copy(parlak = v) } }; Kaydirgac("Kontrast", k.kontrast, -1f..1f, y(k.kontrast), e::anla) { v -> s { it.copy(kontrast = v) } }; Kaydirgac("Doygunluk", k.doygun, -1f..1f, y(k.doygun), e::anla) { v -> s { it.copy(doygun = v) } }; Kaydirgac("Sıcaklık", k.sicak, -1f..1f, y(k.sicak), e::anla) { v -> s { it.copy(sicak = v) } }
            Row(horizontalArrangement = aralik) { Hap("Sıfırla", false) { d { it.copy(parlak = 0f, kontrast = 0f, doygun = 0f, sicak = 0f) } }; if (p.klipler.size > 1) Hap("Bütün kliplere uygula", false) { e.degis(p.copy(klipler = p.klipler.map { it.copy(parlak = k.parlak, kontrast = k.kontrast, doygun = k.doygun, sicak = k.sicak) })); e.mesaj("Hepsine uygulandı") } } }
        "gecis" -> { val i = e.gecisNo.coerceIn(0, maxOf(0, p.klipler.lastIndex)); val g = p.klipler.getOrNull(i); Text("${i + 1}. ve ${i + 2}. klip arası", color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
            LazyRow(horizontalArrangement = aralik) { items(Gecis.entries.toList()) { x -> Hap(x.ad, g?.gecis == x) { if (g != null) { e.degis(p.klip(g.id) { it.copy(gecis = x) }); if (x != Gecis.YOK) { e.oynat.git((e.p.baslangic(i + 1) - 700).coerceAtLeast(0), true); e.oynat.oyna() } } } } }
            if (p.klipler.size > 2 && g != null) Hap("Bütün aralara uygula", false, Modifier.padding(top = 10.dp)) { e.degis(p.copy(klipler = p.klipler.mapIndexed { n, x -> if (n < p.klipler.lastIndex) x.copy(gecis = g.gecis) else x })); e.mesaj("Hepsine uygulandı") } }
        "zemin" -> LazyRow(horizontalArrangement = aralik) { items(ZEMINLER) { (ad, r) -> Column(Modifier.clickable { e.degis(p.copy(zemin = r)) }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(54.dp).clip(CircleShape).background(if (r == 0) Color(0xFF59657C) else Color(r)).border(if (p.zemin == r) 3.dp else 1.dp, if (p.zemin == r) Vurgu else Color(0x55FFFFFF), CircleShape)); Text(ad, Modifier.padding(top = 6.dp), fontSize = 11.sp, color = Soluk) } } }
        "hiz" -> if (k != null) { LazyRow(horizontalArrangement = aralik) { items(listOf(.25f, .5f, .75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)) { h -> Hap(hizYaz(h), k.hiz == h) { val oran = (e.oynat.t - p.baslangic(p.klipler.indexOf(k))).toFloat() / k.sure; e.degis(p.klip(k.id) { it.copy(hiz = h) }.topla()); e.oynat.git(e.p.baslangic(e.p.klipler.indexOfFirst { it.id == k.id }) + (oran.coerceIn(0f, .98f) * (e.p.klipler.first { it.id == k.id }.sure)).toLong(), true) } } }; Text("Yeni süre: ${sureYaz(k.sure)}", Modifier.padding(vertical = 10.dp), color = Soluk, fontSize = 13.sp) }
        "ses" -> if (k != null) { Kaydirgac("Klip sesi", k.ses, 0f..1f, "%${(k.ses * 100).toInt()}", e::anla) { v -> s { it.copy(ses = v) } }; Row(horizontalArrangement = aralik, modifier = Modifier.padding(vertical = 4.dp)) { Hap(if (k.ses < .01f) "Sesi aç" else "Sessize al", false) { d { it.copy(ses = if (it.ses < .01f) 1f else 0f) } }; if (p.klipler.size > 1) Hap("Bütün kliplere uygula", false) { e.degis(p.copy(klipler = p.klipler.map { it.copy(ses = k.ses) })); e.mesaj("Hepsine uygulandı") } } }
        "sure" -> if (k != null) { Kaydirgac("Süre", k.sure / 1000f, .5f..15f, "%.1f sn".format(k.sure / 1000f), e::anla) { v -> s { it.copy(son = it.bas + (v * 10).toInt() * 100L) } }; if (p.klipler.count { it.tur == Tur.FOTO } > 1) Hap("Bütün fotoğraflara uygula", false) { e.degis(p.copy(klipler = p.klipler.map { if (it.tur == Tur.FOTO) it.copy(son = it.bas + k.sure) else it }).topla()); e.mesaj("Hepsine uygulandı") } }
        "yazibicim" -> e.yazi?.let { y -> fun yd(f: (Yazi) -> Yazi) = e.degis(e.p.yazi(y.id, f))
            if (!y.cikartma) { LazyRow(horizontalArrangement = aralik) { itemsIndexed(FONTLAR) { i, f -> Text(f.first, Modifier.clip(RoundedCornerShape(18.dp)).background(if (y.font == i) Vurgu else Color(0xFF2A303C)).clickable { yd { it.copy(font = i) } }.padding(horizontal = 16.dp, vertical = 9.dp), fontSize = 15.sp, fontFamily = FontFamily(f.second)) } }
                LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = aralik) { items(listOf(-1, 0xFF000000.toInt(), 0xFFFFD60A.toInt(), 0xFFFF4D6D.toInt(), 0xFFFF9F0A.toInt(), 0xFF30D158.toInt(), 0xFF40C8E0.toInt(), 0xFF3D8BFF.toInt(), 0xFFB57BFF.toInt(), 0xFFFFB3C7.toInt())) { r -> Box(Modifier.size(38.dp).clip(CircleShape).background(Color(r)).border(if (y.renk == r) 3.dp else 1.dp, if (y.renk == r) Vurgu else Color(0x66FFFFFF), CircleShape).clickable { yd { it.copy(renk = r) } }) } }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = aralik) { listOf("Zeminsiz", "Dolu", "Saydam").forEachIndexed { i, ad -> Hap(ad, y.zemin == i) { yd { it.copy(zemin = i) } } } } }
            LazyRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = aralik) { items(Canlan.entries.toList()) { x -> Hap(if (x == Canlan.YOK) "Hareketsiz" else x.ad, y.canlan == x) { yd { it.copy(canlan = x) } } } } }
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun YaziYaz(y: Yazi, kapat: () -> Unit, tamam: (String) -> Unit) { var t by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(y.metin, androidx.compose.ui.text.TextRange(y.metin.length))) }; val odak = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); runCatching { odak.requestFocus() } }
    AlertDialog(kapat, { TextButton({ tamam(t.text.trimEnd()) }) { Text("Tamam", fontWeight = FontWeight.Bold) } }, dismissButton = { TextButton(kapat) { Text("Vazgeç") } }, title = { Text(if (y.id == 0L) "Yazı ekle" else "Yazıyı değiştir") }, text = { OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth().focusRequester(odak), placeholder = { Text("Buraya yaz") }, maxLines = 5) }) }

private val EMOJI = "😀 😂 🤣 😍 🥰 😘 😎 🤩 🥳 😇 🤗 🤔 😱 😭 😡 😴 🤯 🥶 👍 👏 🙏 💪 👌 ✌️ 🤞 👉 👈 👆 👇 ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💕 💖 💔 🔥 ✨ ⭐ 🌟 💥 💯 🎉 🎊 🎂 🎁 🎈 🏆 ⚽ 🎵 🎶 📸 🎬 🚗 ✈️ 🏖️ 🏔️ 🌍 🌈 ☀️ 🌙 ❄️ 🌸 🌹 🌻 🍀 🐶 🐱 🦁 🦅 🐻 🦋 🍕 🍔 ☕ 🍰 👶 👑 💎 ⏰ 📍 ✅ ❌ ❗ ❓ ➡️ ⬅️ ⬆️ ⬇️ 🇹🇷".split(" ")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Cikartmalar(kapat: () -> Unit, sec: (String) -> Unit) = ModalBottomSheet(kapat, containerColor = Kart) { LazyVerticalGrid(GridCells.Fixed(6), Modifier.height(360.dp), contentPadding = PaddingValues(12.dp)) { items(EMOJI) { x -> Text(x, Modifier.clip(RoundedCornerShape(12.dp)).clickable { sec(x) }.padding(vertical = 9.dp), fontSize = 32.sp, textAlign = TextAlign.Center) } } }
