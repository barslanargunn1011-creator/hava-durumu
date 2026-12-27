package com.barslan.iptv

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Typeface
import android.media.AudioManager
import android.provider.Settings
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Kayan küçük pencere (telefonda). */
object Pencere {
    var acik by mutableStateOf(false); var etkinlik: Activity? = null
    private fun p() = PictureInPictureParams.Builder().setAspectRatio(Motor.oran.let { val v = it.toFloat(); if (v > 2.39f) Rational(239, 100) else if (v < 0.42f) Rational(42, 100) else it }).apply { if (android.os.Build.VERSION.SDK_INT >= 31) { setAutoEnterEnabled(istenir()); setSeamlessResizeEnabled(true) } }.build()
    fun istenir() = !TV && Motor.acik && Motor.oynuyor && Merkez.ayar("pencere", "1") == "1"
    fun guncelle() { if (!TV) runCatching { etkinlik?.setPictureInPictureParams(p()) } }
    fun gir() { runCatching { etkinlik?.enterPictureInPictureMode(p()) } }
}

@Composable
fun Goruntu(x: ExoPlayer?, m: Modifier, sigdir: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT, altyazi: Boolean = true, kucuk: Boolean = false) {
    val boy = Merkez.ayar("yaziboy", "1").toFloatOrNull() ?: 1f; val zemin = Merkez.ayar("yazizemin", "0") == "1"
    AndroidView({ c -> (if (kucuk) android.view.LayoutInflater.from(c).inflate(R.layout.doku, null) as PlayerView else PlayerView(c)).apply { useController = false; isFocusable = false; descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS; setShutterBackgroundColor(android.graphics.Color.BLACK) } }, m, onRelease = { it.player = null }) { v ->
        if (v.player !== x) v.player = x; v.resizeMode = sigdir
        v.subtitleView?.apply { visibility = if (altyazi && Yazi.metin == null) android.view.View.VISIBLE else android.view.View.GONE; setFractionalTextSize(0.0533f * boy); setApplyEmbeddedStyles(false)
            setStyle(CaptionStyleCompat(android.graphics.Color.WHITE, if (zemin) 0xB0000000.toInt() else 0, 0, CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, Typeface.DEFAULT_BOLD)) }
    }
}

@Composable
fun BoxScope.CeviriYazi(ust: Boolean) { val t = Yazi.metin; if (t.isNullOrEmpty()) return
    val boy = (Merkez.ayar("yaziboy", "1").toFloatOrNull() ?: 1f) * (LocalConfiguration.current.screenHeightDp * 0.052f).coerceIn(16f, 30f)
    val ust2 = if (Yazi.cift && Yazi.ceviri && Yazi.ozgun.isNotEmpty() && Yazi.ozgun != t) Yazi.ozgun else null
    Text(androidx.compose.ui.text.buildAnnotatedString { if (ust2 != null) { pushStyle(androidx.compose.ui.text.SpanStyle(Color(0xFFFFE08A), (boy * 0.78f).sp, FontWeight.SemiBold)); append(ust2 + "\n"); pop() }; append(t) }, Modifier.align(Alignment.BottomCenter).padding(horizontal = 40.dp).padding(bottom = if (ust) 150.dp else 30.dp).then(if (Merkez.ayar("yazizemin", "0") == "1") Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xB0000000)).padding(horizontal = 10.dp, vertical = 4.dp) else Modifier),
        textAlign = TextAlign.Center, style = TextStyle(Color.White, boy.sp, FontWeight.Bold, lineHeight = (boy * 1.25f).sp, shadow = Shadow(Color.Black, blurRadius = 8f)))
}

@Composable
fun OynaticiEkran(git: (Ekran) -> Unit) {
    val c = LocalContext.current; val a = c as? Activity; val o = Motor.oge ?: return
    var kontrol by remember { mutableStateOf(true) }; var dokun by remember { mutableIntStateOf(0) }; var liste by remember { mutableStateOf(false) }; var kilit by remember { mutableStateOf(false) }; var sigdir by remember { mutableIntStateOf(0) }; var iz by remember { mutableStateOf<String?>(null) }; var sayi by remember { mutableStateOf("") }; var surgu by remember { mutableStateOf<Float?>(null) }
    var bilgi by remember { mutableStateOf(false) }; if (TV) HizEsle(a)
    val kok = remember { FocusRequester() }; val t = simdi(); val menu = Menu.acik != null
    val akis by oku(emptyList<Program>(), o.anahtar, t / 60_000) { if (o.tur != CANLI) emptyList() else Merkez.akis(o, t, t + 6 * 3_600_000) }
    val dizi by oku<Oge?>(null, o.ust) { if (o.ust.isEmpty()) null else Merkez.kat.bul(o.ust) }
    val dosya = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) runCatching { c.contentResolver.openInputStream(u)!!.use { it.readBytes() } }.onSuccess { if (!Yazi.disYukle(u.lastPathSegment.orEmpty().substringAfterLast('/'), it)) Merkez.ileti("Altyazı dosyası açılamadı") }.onFailure { Merkez.ileti("Dosya okunamadı") } }

    LaunchedEffect(kontrol, dokun, Motor.oynuyor, menu, surgu) { if (kontrol && Motor.oynuyor && !menu && surgu == null) { delay(if (TV) 5000 else 3800); kontrol = false } }
    LaunchedEffect(o.anahtar) { kontrol = true; dokun++ }
    LaunchedEffect(kontrol, liste, menu) { if (!kontrol && !liste && !menu) { delay(50); runCatching { kok.requestFocus() } } }
    LaunchedEffect(iz) { if (iz != null) { delay(900); iz = null } }
    LaunchedEffect(sayi) { if (sayi.isNotEmpty()) { delay(1500); val n = sayi.toInt(); sayi = ""; val k = Motor.kuyruk.firstOrNull { it.no == n } ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Merkez.kat.numara(n) }; if (k != null) Motor.oynat(k) else iz = "$n numaralı kanal yok" } }
    DisposableEffect(Unit) { val w = a?.window; val b = w?.let { WindowCompat.getInsetsController(it, it.decorView) }; b?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; b?.hide(WindowInsetsCompat.Type.systemBars()); Pencere.guncelle()
        onDispose { b?.show(WindowInsetsCompat.Type.systemBars()); if (w != null) w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }; if (!TV) a?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; Pencere.guncelle() } }
    DisposableEffect(Motor.oynuyor) { val w = a?.window; if (Motor.oynuyor) w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
    fun kapat() { if (TV || !Motor.oynuyor) Motor.kapat() else Motor.acik = false }
    BackHandler(!menu) { when { liste -> liste = false; kilit -> { kontrol = true; iz = "Önce kilidi aç" }; TV && kontrol && Motor.hata == null && Motor.oynuyor -> kontrol = false; else -> kapat() } }
    if (Pencere.acik) { Box(Modifier.fillMaxSize().background(Color.Black)) { Goruntu(Motor.oynatici, Modifier.fillMaxSize()); CeviriYazi(false) }; return }
    fun atla(ms: Long) { Motor.atla(ms); iz = (if (ms > 0) "+" else "−") + "${kotlin.math.abs(ms) / 1000} sn"; dokun++ }

    Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(kok).onPreviewKeyEvent { e -> val n = e.nativeKeyEvent; val asagi = n.action == KeyEvent.ACTION_DOWN; if (asagi) dokun++
        val r = n.keyCode - KeyEvent.KEYCODE_0
        when {
            n.keyCode == KeyEvent.KEYCODE_BACK -> false
            n.keyCode in listOf(KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_PAGE_UP) -> { if (asagi) Motor.gec(1); true }
            n.keyCode in listOf(KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_PAGE_DOWN) -> { if (asagi) Motor.gec(-1); true }
            n.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || n.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY || n.keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE || n.keyCode == KeyEvent.KEYCODE_SPACE -> { if (asagi) { Motor.durdurDevam(); kontrol = true }; true }
            n.keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (asagi && !Motor.canli) atla(30_000); true }
            n.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND -> { if (asagi && !Motor.canli) atla(-30_000); true }
            n.keyCode in RENKLI -> { if (asagi && n.repeatCount == 0) renkliTus(RENKLI.indexOf(n.keyCode), o, { liste = !liste; if (liste) kontrol = false }, { sigdir = (sigdir + 1) % 3; iz = listOf("Sığdır", "Kırparak doldur", "Esnet")[sigdir] }, { yaziMenu { } }, git); true }
            n.keyCode == KeyEvent.KEYCODE_CAPTIONS -> { if (asagi && n.repeatCount == 0) yaziMenu { }; true }
            n.keyCode == KeyEvent.KEYCODE_INFO -> { if (asagi && n.repeatCount == 0) bilgi = !bilgi; true }
            n.keyCode == KeyEvent.KEYCODE_LAST_CHANNEL -> { if (asagi) Motor.oncekine(); true }
            o.tur == CANLI && r in 0..9 -> { if (asagi && n.repeatCount == 0 && sayi.length < 5) sayi += r; true }
            kontrol || liste -> false
            n.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || n.keyCode == KeyEvent.KEYCODE_ENTER || n.keyCode == KeyEvent.KEYCODE_MENU -> { if (n.action == KeyEvent.ACTION_UP) kontrol = true; true }
            Motor.canli -> when (n.keyCode) { KeyEvent.KEYCODE_DPAD_UP -> { if (asagi) Motor.gec(1); true }; KeyEvent.KEYCODE_DPAD_DOWN -> { if (asagi) Motor.gec(-1); true }; KeyEvent.KEYCODE_DPAD_LEFT -> { if (!asagi) liste = true; true }; KeyEvent.KEYCODE_DPAD_RIGHT -> { if (!asagi) kontrol = true; true }; else -> false }
            n.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> { if (asagi) atla(-10_000); true }
            n.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> { if (asagi) atla(10_000); true }
            n.keyCode == KeyEvent.KEYCODE_DPAD_UP || n.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> { if (asagi) kontrol = true; true }
            else -> false
        } }.focusable()) {
        Goruntu(Motor.oynatici, Modifier.fillMaxSize(), listOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL)[sigdir])
        CeviriYazi(kontrol)
        if (!TV) Dokunma(a, kilit, { kontrol = !kontrol; dokun++ }, { if (!Motor.canli) atla(it) }) { iz = it }
        if (Motor.yukleniyor && Motor.hata == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(56.dp), Color.White)
        if (Motor.yalnizSes) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) { if (!kontrol) { Logo(o, Modifier.size(140.dp, 96.dp)); Yazi1("Yalnızca ses", 15.sp, Color(0xBBFFFFFF), m = Modifier.padding(top = 12.dp)) } }
        if (Motor.sureDoldu) { var sor by remember { mutableStateOf(false) }; Column(Modifier.align(Alignment.Center).widthIn(max = 460.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xF21A2036)).padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Outlined.Bedtime, null, Modifier.size(46.dp), tint = Renk.sari); Yazi1("Bugünlük bu kadar", 21.sp, Color.White, FontWeight.Bold, Modifier.padding(top = 12.dp)); Yazi1("Günlük izleme süresi doldu. Yarın yine izleyebilirsin.", 15.sp, Color(0xCCFFFFFF), m = Modifier.padding(vertical = 10.dp)); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Dugme("Tamam", dolu = true, ilk = true) { Motor.kapat() }; if (Merkez.pinVar) Dugme("30 dakika ekle", dolu = true, renk = Color(0x33FFFFFF)) { sor = true } } }
            if (sor) PinPaneli("Şifre", { sor = false }) { if (Merkez.kilitAc(it)) { Merkez.kilitle(); sor = false; Motor.sureUzat(); true } else false } }
        if (Motor.hata != null) Column(Modifier.align(Alignment.Center).widthIn(max = 460.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xE61A2036)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.SignalWifiStatusbarConnectedNoInternet4, null, Modifier.size(42.dp), tint = Renk.sari); Text(Motor.hata!!, Modifier.padding(vertical = 14.dp), Color.White, 16.sp, textAlign = TextAlign.Center, lineHeight = 22.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Dugme("Yeniden dene", Icons.Outlined.Refresh, true, ilk = true) { Motor.yenidenDene() }; if (o.tur == CANLI && Motor.komsu(1) != null) Dugme("Sonraki kanal", dolu = true, renk = Color(0x33FFFFFF)) { Motor.gec(1) } else Dugme("Başka oynatıcı", dolu = true, renk = Color(0x33FFFFFF)) { disOynat(o) } } }
        iz?.let { Box(Modifier.align(Alignment.TopCenter).padding(top = 60.dp).clip(RoundedCornerShape(50)).background(Color(0xB3000000)).padding(horizontal = 20.dp, vertical = 10.dp)) { Yazi1(it, 17.sp, Color.White, FontWeight.SemiBold) } }
        if (bilgi) BilgiKutusu(Modifier.align(if (TV) Alignment.CenterEnd else Alignment.TopStart).padding(if (TV) PaddingValues(40.dp) else PaddingValues(start = 16.dp, top = 110.dp)))
        if (sayi.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xCC000000)).padding(horizontal = 24.dp, vertical = 12.dp)) { Yazi1(sayi, 40.sp, Color.White, FontWeight.Bold) }
        if (Yazi.durum.isNotEmpty()) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) { Yazi1(Yazi.durum, 13.sp, Color.White) }
        Indir.kayitta(o)?.let { Row(Modifier.align(Alignment.TopEnd).padding(24.dp), verticalAlignment = Alignment.CenterVertically) { if (!kontrol) { Box(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(Renk.kirmizi)); Yazi1("Kayıt", 13.sp, Color.White, m = Modifier.padding(start = 6.dp)) } } }
        // Dizinin işaretlenmiş açılışı
        val ac = remember(Merkez.surum, o.ust) { if (o.tur == BOLUM) Merkez.acilis(o.ust) else null }
        if (ac != null && ac.bit > ac.bas && Motor.konum in ac.bas..(ac.bit - 2000)) { if (ac.oto) LaunchedEffect(o.anahtar) { Motor.git(ac.bit); iz = "Açılış geçildi" } else if (!kontrol) Box(Modifier.align(Alignment.BottomEnd).padding(28.dp)) { Dugme("Açılışı geç", Icons.Outlined.FastForward, true, ilk = true) { Motor.git(ac.bit) } } }
        // Bölümün sonunda sıradakine geçiş
        val sonra = if (o.tur == BOLUM) Motor.komsu(1) else null
        if (sonra != null && Motor.sure > 60_000 && Motor.sure - Motor.konum < 45_000 && !kontrol) Box(Modifier.align(Alignment.BottomEnd).padding(28.dp)) { Dugme("Sonraki bölüm", Icons.Outlined.SkipNext, true, ilk = true) { Motor.gec(1) } }

        AnimatedVisibility(kontrol && Motor.hata == null, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize()) {
            if (kilit) { Box(Modifier.align(Alignment.CenterStart).padding(24.dp)) { DB(Icons.Outlined.LockOpen, "Kilidi aç") { kilit = false } }; return@Box }
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))); Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(240.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000)))))
            val pad = if (TV) 40.dp else 16.dp; val simdiki = Motor.gecmis ?: akis.firstOrNull()
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().safeDrawingPadding().padding(horizontal = pad, vertical = if (TV) 28.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!TV) { DB(Icons.Outlined.KeyboardArrowDown, "Küçült") { kapat() }; Spacer(Modifier.width(10.dp)) }
                if (o.tur == CANLI) { Logo(o, Modifier.size(64.dp, 46.dp)); Spacer(Modifier.width(12.dp)) }
                Column(Modifier.weight(1f)) { Yazi1(if (dizi != null) Merkez.ad(dizi!!) else Merkez.ad(o), if (TV) 26.sp else 18.sp, Color.White, FontWeight.Bold, satir = 1); Yazi1(if (dizi != null) "${o.sezon}. sezon ${o.bolum}. bölüm · ${o.ad}" else listOf(if (o.tur == CANLI) "${o.no}" else "", o.grup, Motor.bicim).filter { it.isNotEmpty() }.joinToString(" · "), 13.sp, Color(0xCCFFFFFF), satir = 1); if (Motor.sesUyari) Yazi1("Bu cihaz yayının ses biçimini açamıyor; Diğer › Başka oynatıcıyla aç", 13.sp, Renk.sari, satir = 2) }
                if (!TV) { DB(Icons.Outlined.ScreenRotation, "Ekranı çevir") { a?.requestedOrientation = if (c.resources.configuration.orientation == 2) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }; Spacer(Modifier.width(8.dp)); DB(Icons.Outlined.PictureInPictureAlt, "Küçük pencere") { Pencere.gir() } }
            }
            if (!TV) Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(30.dp), verticalAlignment = Alignment.CenterVertically) {
                if (Motor.canli) DB(Icons.Outlined.SkipPrevious, "Önceki kanal", 54) { Motor.gec(-1) } else DB(Icons.Outlined.Replay10, "10 saniye geri", 54) { atla(-10_000) }
                DB(if (Motor.oynuyor) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (Motor.oynuyor) "Duraklat" else "Oynat", 74) { Motor.durdurDevam(); dokun++ }
                if (Motor.canli) DB(Icons.Outlined.SkipNext, "Sonraki kanal", 54) { Motor.gec(1) } else DB(Icons.Outlined.Forward10, "10 saniye ileri", 54) { atla(10_000) }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(horizontal = pad).padding(bottom = if (TV) 28.dp else 8.dp)) {
                if (simdiki != null && o.tur == CANLI) { Row(verticalAlignment = Alignment.CenterVertically) { Yazi1(simdiki.ad, if (TV) 20.sp else 16.sp, Color.White, FontWeight.SemiBold, Modifier.weight(1f, false), 1); Spacer(Modifier.width(10.dp)); if (Motor.canli && !Durak.aktif) Rozet("CANLI", Renk.kirmizi) else if (Durak.aktif) { Rozet("${((System.currentTimeMillis() - Durak.bas - (if (Motor.geride) Motor.konum else 0)) / 60_000).coerceAtLeast(0)} dk geride", Renk.sari); Spacer(Modifier.width(10.dp)); Dugme("Canlıya dön", dolu = true, renk = Renk.kirmizi) { Motor.canliya() } } else Dugme("Canlıya dön", dolu = true, renk = Renk.kirmizi) { Motor.canliya() } }
                    if (Motor.canli) { Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi1(saat(simdiki.bas), 13.sp, Color.White); Cubuk((t - simdiki.bas).toFloat() / (simdiki.bit - simdiki.bas), Modifier.weight(1f).padding(horizontal = 10.dp), Color.White); Yazi1(saat(simdiki.bit), 13.sp, Color.White) }; akis.getOrNull(1)?.let { Yazi1("Sonra ${saat(it.bas)}  ${it.ad}", 13.sp, Color(0xCCFFFFFF), satir = 1) } } }
                if (!Motor.canli && Motor.sure > 0) Row(verticalAlignment = Alignment.CenterVertically) { Yazi1(sureYazi(surgu?.let { (it * Motor.sure).toLong() } ?: Motor.konum), 13.sp, Color.White)
                    if (TV) Cubuk(Motor.konum.toFloat() / Motor.sure, Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp), Color.White, 6.dp) else Slider(surgu ?: (Motor.konum.toFloat() / Motor.sure).coerceIn(0f, 1f), { surgu = it }, Modifier.weight(1f).padding(horizontal = 10.dp), onValueChangeFinished = { surgu?.let { Motor.git((it * Motor.sure).toLong()) }; surgu = null }, colors = SliderDefaults.colors(Color.White, Color.White, inactiveTrackColor = Color(0x55FFFFFF)))
                    Yazi1(sureYazi(Motor.sure), 13.sp, Color.White) }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (TV) 14.dp else 8.dp, if (TV) Alignment.Start else Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    if (TV) { DB(if (Motor.oynuyor) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (Motor.oynuyor) "Duraklat" else "Oynat", 58, true) { Motor.durdurDevam() }; if (!Motor.canli) { DB(Icons.Outlined.Replay10, "10 saniye geri") { atla(-10_000) }; DB(Icons.Outlined.Forward10, "10 saniye ileri") { atla(10_000) } } }
                    if (o.tur == CANLI) DB(Icons.Outlined.FormatListBulleted, "Kanal listesi") { kontrol = false; liste = true }
                    if (o.tur == CANLI && Motor.onceki != null) DB(Icons.Outlined.SwapHoriz, "Önceki izlenen kanal") { Motor.oncekine() }
                    if (o.tur == BOLUM) { if (TV && Motor.komsu(-1) != null) DB(Icons.Outlined.SkipPrevious, "Önceki bölüm") { Motor.gec(-1) }; if (sonra != null) DB(Icons.Outlined.SkipNext, "Sonraki bölüm") { Motor.gec(1) } }
                    val fav = remember(Merkez.surum, o) { Merkez.favori(o) }; if (o.tur != BOLUM) DB(if (fav) Icons.Outlined.Star else Icons.Outlined.StarOutline, "Favori", renk = if (fav) Renk.sari else Color.White) { Merkez.favoriCevir(o) }
                    DB(Icons.Outlined.ClosedCaption, "Altyazı ve çeviri", renk = if (Yazi.ceviri) Renk.vurgu else Color.White) { yaziMenu { dosya.launch(arrayOf("*/*")) } }
                    DB(Icons.Outlined.Audiotrack, "Ses dili") { Menu.ac("Ses dili", Motor.sesler.map { z -> Sec(z.ad, secili = z.secili, alt = if (z.calisir) null else "Bu cihaz açamıyor") { Motor.izSec(z) } }.ifEmpty { listOf(Sec("Tek ses var") {}) }) }
                    if (!TV) DB(Icons.Outlined.Lock, "Ekranı kilitle") { kilit = true }
                    DB(Icons.Outlined.MoreHoriz, "Diğer") { digerMenu(o, sigdir, { sigdir = it }, bilgi, { bilgi = !bilgi }, git) }
                }
            } } }
        AnimatedVisibility(liste, enter = fadeIn(), exit = fadeOut()) { KanalListesi(o, t) { liste = false } }
    }
}

@Composable private fun DB(i: androidx.compose.ui.graphics.vector.ImageVector, ad: String, boy: Int = 46, ilk: Boolean = false, renk: Color = Color.White, tik: () -> Unit) = YuvarlakDugme(i, ad, boy, renk, Color(0x40FFFFFF), ilk, tik = tik)

/** Sol yarı parlaklık, sağ yarı ses; çift dokunma 10 saniye. */
@Composable
private fun BoxScope.Dokunma(a: Activity?, kilit: Boolean, tek: () -> Unit, cift: (Long) -> Unit, goster: (String) -> Unit) {
    val c = LocalContext.current; val ses = remember { c.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val tk by rememberUpdatedState(tek); val cf by rememberUpdatedState(cift)
    Box(Modifier.fillMaxSize().pointerInput(kilit) { detectTapGestures(onTap = { tk() }, onDoubleTap = { p -> if (!kilit) { if (p.x < size.width * 0.35f) cf(-10_000) else if (p.x > size.width * 0.65f) cf(10_000) else Motor.durdurDevam() } }) }
        .pointerInput(kilit) { if (kilit) return@pointerInput; var sag = false; var v = 0f; val mx = ses.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            detectVerticalDragGestures(onDragStart = { p -> sag = p.x > size.width / 2; v = if (sag) ses.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / mx else a?.window?.attributes?.screenBrightness?.takeIf { it >= 0 } ?: runCatching { Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f) }) { ch, dy -> ch.consume(); v = (v - dy / size.height * 1.3f).coerceIn(0.01f, 1f)
                if (sag) { runCatching { ses.setStreamVolume(AudioManager.STREAM_MUSIC, (v * mx).roundToInt(), 0) }; goster("Ses %${(v * 100).roundToInt()}") } else { a?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = v } }; goster("Parlaklık %${(v * 100).roundToInt()}") } } })
}

val DILLER = listOf("tr" to "Türkçe", "en" to "İngilizce", "de" to "Almanca", "fr" to "Fransızca", "ar" to "Arapça", "ru" to "Rusça", "es" to "İspanyolca", "it" to "İtalyanca")
fun yaziMenu(dosyaAc: () -> Unit) { Menu.ac("Altyazı ve çeviri", buildList {
    add(Sec("Kapalı", Icons.Outlined.ClosedCaptionDisabled, secili = Motor.yazilar.none { it.secili } && Yazi.dis == null) { Motor.altyaziKapat() })
    Motor.yazilar.forEach { z -> add(Sec(z.ad, Icons.Outlined.ClosedCaption, secili = z.secili && Yazi.dis == null) { Yazi.disSil(); Motor.izSec(z) }) }
    if (Yazi.dis != null) add(Sec(Yazi.disAd.ifEmpty { "Altyazı dosyası" }, Icons.Outlined.Subtitles, secili = true) {})
    if (!TV) add(Sec("Altyazı dosyası aç", Icons.Outlined.FolderOpen, alt = "SRT, VTT ya da ASS") { dosyaAc() })
    add(Sec(if (Yazi.ceviri) "Çeviriyi kapat" else "${DILLER.firstOrNull { it.first == Yazi.hedef }?.second ?: "Türkçe"} diline çevir", Icons.Outlined.Translate, secili = Yazi.ceviri, alt = "Yazılı altyazıyı izlerken çevirir. Resim olarak gelen altyazılar çevrilemez.") { Yazi.ceviriYap(!Yazi.ceviri) })
    add(Sec("Çift altyazı", Icons.Outlined.ClosedCaption, secili = Yazi.cift, alt = "Özgün dil ve çeviri birlikte görünür") { val a = !Yazi.cift; Merkez.ayarYaz("cift", if (a) "1" else "0"); if (a && !Yazi.ceviri) Yazi.ceviriYap(true) })
    add(Sec("Çeviri dili", Icons.Outlined.Language, alt = DILLER.firstOrNull { it.first == Yazi.hedef }?.second, kapat = false) { Menu.ac("Çeviri dili", DILLER.map { (k, a) -> Sec(a, secili = k == Yazi.hedef) { Merkez.ayarYaz("cevdil", k); Yazi.ceviriYap(true) } }) })
    if (Yazi.dis != null) { add(Sec("Altyazıyı geciktir (+0,5 sn)", Icons.Outlined.Add, alt = "Şu an %.1f sn".format(Metin.TR, Yazi.kayma / 1000f), kapat = false) { Yazi.kayma += 500; yaziMenu(dosyaAc) }); add(Sec("Altyazıyı öne al (−0,5 sn)", Icons.Outlined.Remove, kapat = false) { Yazi.kayma -= 500; yaziMenu(dosyaAc) }) }
    add(Sec("Yazı boyutu", Icons.Outlined.FormatSize, kapat = false) { Menu.ac("Yazı boyutu", listOf("0.75" to "Küçük", "1" to "Normal", "1.3" to "Büyük", "1.6" to "Çok büyük").map { (k, a) -> Sec(a, secili = Merkez.ayar("yaziboy", "1") == k) { Merkez.ayarYaz("yaziboy", k) } }) })
    val z = Merkez.ayar("yazizemin", "0") == "1"; add(Sec("Siyah zemin", Icons.Outlined.FormatColorFill, secili = z) { Merkez.ayarYaz("yazizemin", if (z) "0" else "1") })
}) }

private fun digerMenu(o: Oge, sigdir: Int, sd: (Int) -> Unit, bilgi: Boolean, bilgiCevir: () -> Unit, git: (Ekran) -> Unit) = Menu.ac("Diğer", buildList {
    Ag.esler.filter { it.tv != TV }.forEach { e -> add(Sec("${e.ad} cihazında sürdür", if (TV) Icons.Outlined.PhoneAndroid else Icons.Outlined.Tv) { tvdeOynat(e, o, Motor.konum.takeIf { !Motor.canli }, Motor.gecmis); Motor.kapat(); if (!TV) git(Kumanda) }) }
    if (o.tur == CANLI) { add(Sec("Yayın akışı", Icons.Outlined.CalendarViewDay) { Motor.acik = false; git(Akis(o)) }); add(kayitSec(o)); add(Sec("Çoklu ekran", Icons.Outlined.GridView) { CokluDurum.ekle(o); Motor.kapat(); git(Coklu) }) }
    if (o.tur != CANLI && !o.anahtar.startsWith("kayit:")) add(Sec("İndir", Icons.Outlined.Download) { Indir.film(o) })
    add(Sec("Görüntü boyutu", Icons.Outlined.AspectRatio, alt = listOf("Sığdır", "Kırparak doldur", "Esnet")[sigdir], kapat = false) { Menu.ac("Görüntü boyutu", listOf("Sığdır", "Kırparak doldur", "Esnet").mapIndexed { i, a -> Sec(a, secili = i == sigdir) { sd(i) } }) })
    if (!Motor.canli) add(Sec("Oynatma hızı", Icons.Outlined.Speed, alt = "${Motor.hiz}x", kapat = false) { Menu.ac("Oynatma hızı", listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).map { h -> Sec("${h}x".replace('.', ','), secili = h == Motor.hiz) { Motor.hizYap(h) } }) })
    if (o.tur == BOLUM) { val x = Merkez.acilis(o.ust); add(Sec("Açılışı geç", Icons.Outlined.FastForward, alt = if (x == null) "Bir kez işaretle, sonraki bölümlerde düğme çıksın" else if (x.bit > x.bas) "${sureYazi(x.bas)} – ${sureYazi(x.bit)}" else "Bitişini işaretle", kapat = false) { val k = Motor.konum; Menu.ac("Açılışı geç", buildList {
        add(Sec("Açılış şu an başlıyor (${sureYazi(k)})", Icons.Outlined.FirstPage) { Merkez.acilisYaz(o.ust, Merkez.Acilis(k, 0, x?.oto ?: false)); Merkez.ileti("Şimdi açılışın bittiği yerde bitişi işaretle") })
        add(Sec("Açılış şu an bitiyor (${sureYazi(k)})", Icons.Outlined.LastPage) { Merkez.acilisYaz(o.ust, Merkez.Acilis(x?.bas?.takeIf { it < k } ?: 0, k, x?.oto ?: false)); Merkez.ileti("Bu dizide artık açılışı geçebilirsin") })
        if (x != null) { add(Sec("Kendiliğinden geç", Icons.Outlined.AutoMode, x.oto) { Merkez.acilisYaz(o.ust, x.copy(oto = !x.oto)) }); add(Sec("İşareti sil", Icons.Outlined.DeleteOutline, renk = Renk.kirmizi) { Merkez.acilisYaz(o.ust, null) }) } }) }) }
    add(Sec("Uyku zamanlayıcısı", Icons.Outlined.Bedtime, alt = if (Motor.uykuBitis > 0) "${saat(Motor.uykuBitis)} saatinde duracak" else null, kapat = false) { Menu.ac("Uyku zamanlayıcısı", listOf(0, 15, 30, 45, 60, 90, 120).map { d -> Sec(if (d == 0) "Kapalı" else "$d dakika", secili = d == 0 && Motor.uykuBitis == 0L) { Motor.uykuBitis = if (d == 0) 0 else System.currentTimeMillis() + d * 60_000L } }) })
    val sm = Merkez.yerel("sesmod", "0").toInt(); val sa = listOf("Kapalı", "Konuşmayı öne çıkar", "Gece modu", "Sesi yükselt")
    add(Sec("Ses düzeltme", Icons.Outlined.GraphicEq, alt = sa[sm], kapat = false) { Menu.ac("Ses düzeltme", sa.mapIndexed { i, a -> Sec(a, secili = i == sm, alt = if (i == 2) "Ani yüksek sesleri kısar, konuşma duyulur kalır" else null) { Motor.sesModu(i) } }) })
    add(Sec("Yalnızca ses", Icons.Outlined.Headphones, Motor.yalnizSes, "Görüntüyü kapatır; ekran kapalıyken de sürer") { Motor.yalnizSesYap(!Motor.yalnizSes) })
    add(Sec("Yayın bilgisi", Icons.Outlined.Info, secili = bilgi, alt = "Çözünürlük, bit hızı, ön yükleme") { bilgiCevir() })
    add(Sec("Başka oynatıcıyla aç", Icons.Outlined.OpenInNew) { disOynat(o); Motor.kapat() })
    if (!TV) add(Sec("Kapat", Icons.Outlined.Close, renk = Renk.kirmizi) { Motor.kapat() })
})

private val RENKLI = listOf(KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_PROG_BLUE)
val TUS_ADI = listOf("Kırmızı tuş", "Yeşil tuş", "Sarı tuş", "Mavi tuş")
val TUS_RENK = listOf(Color(0xFFFF5A66), Color(0xFF3DDC97), Color(0xFFFFC24B), Color(0xFF5B8CFF))
val TUS_ILK = listOf("favori", "onceki", "yazi", "akis")
val TUS_IS = listOf("favori" to "Favorilere ekle ya da çıkar", "onceki" to "Önceki kanala dön", "yazi" to "Altyazı ve çeviri", "ceviri" to "Çeviriyi aç ya da kapat", "akis" to "Yayın akışı", "liste" to "Kanal listesi", "kayit" to "Kaydı başlat ya da bitir", "boyut" to "Görüntü boyutu", "duraklat" to "Durdur ya da sürdür", "yok" to "Boş")
private fun renkliTus(i: Int, o: Oge, liste: () -> Unit, boyut: () -> Unit, yazi: () -> Unit, git: (Ekran) -> Unit) { when (Merkez.yerel("tus$i", TUS_ILK[i])) {
    "favori" -> { val f = Merkez.favori(o); Merkez.favoriCevir(o); Merkez.ileti(if (f) "Favorilerden çıkarıldı" else "Favorilere eklendi") }
    "onceki" -> Motor.oncekine(); "yazi" -> yazi(); "ceviri" -> { Yazi.ceviriYap(!Yazi.ceviri); Merkez.ileti(if (Yazi.ceviri) "Çeviri açık" else "Çeviri kapalı") }
    "akis" -> if (o.tur == CANLI) { Motor.kapat(); git(Akis(o)) }; "liste" -> if (o.tur == CANLI) liste(); "boyut" -> boyut(); "duraklat" -> Motor.durdurDevam()
    "kayit" -> if (o.tur == CANLI) { val k = Indir.kayitta(o); if (k != null) Indir.durdur(k) else { val t = System.currentTimeMillis(); Indir.kaydet(o, Merkez.ad(o) + " · " + gun(t) + " " + saat(t), t, t + 2 * 3_600_000L) } }
} }

@Composable
private fun BilgiKutusu(m: Modifier) { var l by remember { mutableStateOf(Motor.bilgi()) }; LaunchedEffect(Unit) { while (true) { delay(1000); l = Motor.bilgi() } }
    Column(m.clip(RoundedCornerShape(20.dp)).background(Color(0xCC10131F)).padding(16.dp)) { l.forEach { (a, d) -> Row(Modifier.padding(vertical = 3.dp)) { Yazi1(a, 13.sp, Color(0x99FFFFFF), m = Modifier.width(98.dp)); Yazi1(d, 13.sp, Color.White, FontWeight.Medium) } } } }

/** TV ekranının yenileme hızını yayına eşler (25/50 kare yayında 60 Hz ekran takılır). */
@Composable
private fun HizEsle(a: Activity?) { if (Merkez.yerel("hizesle", "0") != "1" || a == null) return
    LaunchedEffect(Motor.bicim, Motor.oge) { if (Motor.bicim.isEmpty()) return@LaunchedEffect; delay(1200); val f = Motor.oynatici?.videoFormat?.frameRate?.takeIf { it > 10 } ?: if (Motor.canli) 50f else return@LaunchedEffect
        @Suppress("DEPRECATION") val e = a.windowManager.defaultDisplay; val s = e.mode; fun uyar(h: Float) = kotlin.math.abs(h / f - (h / f).roundToInt()) < 0.012f && h / f > 0.9f
        if (!uyar(s.refreshRate)) e.supportedModes.filter { it.physicalWidth == s.physicalWidth && it.physicalHeight == s.physicalHeight && uyar(it.refreshRate) }.maxByOrNull { it.refreshRate }?.let { k -> a.window.attributes = a.window.attributes.apply { preferredDisplayModeId = k.modeId } } }
    DisposableEffect(Unit) { onDispose { a.window.attributes = a.window.attributes.apply { preferredDisplayModeId = 0 } } } }

/** Oynatırken açılan kanal listesi. */
@Composable
private fun KanalListesi(o: Oge, t: Long, kapat: () -> Unit) {
    val l = remember(Motor.kuyrukSurum) { Motor.kuyruk }; val i = l.indexOfFirst { it.anahtar == o.anahtar }.coerceAtLeast(0); val st = rememberLazyListState((i - 3).coerceAtLeast(0)); val prog by oku(emptyMap<String, List<Program>>(), l, t / 60_000) { Merkez.kat.akislar(l.take(2000).map { it.epg }, t, t + 1) }
    Box(Modifier.fillMaxSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = kapat).focusProperties1()) {}
    Column(Modifier.padding(if (TV) 28.dp else 10.dp).width(if (TV) 400.dp else 320.dp).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(Color(0xE0141A30)).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(26.dp)).padding(10.dp)) { Yazi1(o.grup, 17.sp, Color.White, FontWeight.Bold, Modifier.padding(10.dp), 1)
        LazyColumn(state = st, verticalArrangement = Arrangement.spacedBy(4.dp)) { itemsIndexed(l) { n, k -> Kutu(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), if (n == i) Renk.dolu else Color.Transparent, ilk = n == i, buyume = 1.01f, tik = { if (n == i) kapat() else Motor.oynat(k) }) { Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) { Yazi1("${k.no}", 13.sp, Color(0xAAFFFFFF), m = Modifier.width(38.dp), satir = 1); Logo(k, Modifier.size(46.dp, 34.dp), 9.dp); Spacer(Modifier.width(10.dp)); Column { Yazi1(Merkez.ad(k), 15.sp, Color.White, FontWeight.Medium, satir = 1); prog[k.epg]?.firstOrNull()?.let { Yazi1(it.ad, 12.sp, Color(0xBBFFFFFF), satir = 1) } } } } } } }
}

/** Telefonda uygulamada gezerken altta süren küçük oynatıcı. */
@Composable
fun MiniOynatici(m: Modifier) { val o = Motor.oge ?: return; if (Motor.acik) return
    Row(m.padding(horizontal = 12.dp).fillMaxWidth().height(66.dp).clip(RoundedCornerShape(22.dp)).background(Renk.panel).border(1.dp, Renk.kenar, RoundedCornerShape(22.dp)).clickable { Motor.acik = true }.padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Goruntu(Motor.oynatici, Modifier.size(92.dp, 52.dp).clip(RoundedCornerShape(14.dp)), altyazi = false, kucuk = true); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Yazi1(Merkez.ad(o), 15.sp, kalin = FontWeight.SemiBold, satir = 1); Yazi1(o.grup, 12.sp, Renk.soluk, satir = 1) }
        YuvarlakDugme(if (Motor.oynuyor) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "Oynat ya da duraklat", 42, zemin = Color.Transparent) { Motor.durdurDevam() }; YuvarlakDugme(Icons.Outlined.Close, "Kapat", 42, zemin = Color.Transparent) { Motor.kapat() } }
}

// ---------- Çoklu ekran ----------
object CokluDurum { var l by mutableStateOf<List<Oge>>(emptyList()); fun ekle(o: Oge) { if (l.none { it.anahtar == o.anahtar }) l = (l + o).takeLast(4) } }
@Composable
fun CokluSayfa(geri: () -> Unit) {
    val c = LocalContext.current; var ses by remember { mutableIntStateOf(0) }; val l = CokluDurum.l; val s = Merkez.surum
    LaunchedEffect(Unit) { if (Motor.oge != null) Motor.kapat() }
    DisposableEffect(Unit) { val w = (c as? Activity)?.window; w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
    fun sec() = Menu.ac("Kanal ekle", (Merkez.favoriler(CANLI) + Merkez.sonlar().map { it.oge }.filter { it.tur == CANLI }).distinctBy { it.anahtar }.filter { x -> l.none { it.anahtar == x.anahtar } }.take(40).map { o -> Sec(Merkez.ad(o), Icons.Outlined.LiveTv) { CokluDurum.ekle(o) } }.ifEmpty { listOf(Sec("Önce kanalları favorilere ekle") {}) }, "Favorilerin ve son izlediklerin. Her ekran sağlayıcında ayrı bir bağlantı sayılır.")
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) { DB(Icons.Outlined.ArrowBackIosNew, "Geri", 42, tik = geri); Yazi1("Çoklu ekran", 19.sp, Color.White, FontWeight.Bold, Modifier.weight(1f).padding(start = 12.dp)); if (l.size < 4) Dugme("Kanal ekle", Icons.Outlined.Add, true, ilk = l.isEmpty()) { sec() } }
        val dik = LocalConfiguration.current.let { it.screenHeightDp > it.screenWidthDp }; val sutun = if (dik || l.size < 2) 1 else 2
        if (l.isEmpty()) Bos(Icons.Outlined.GridView, "Dört kanala kadar aynı anda", "Kanal ekle ya da canlı listede bir kanala uzun bas.") else
        l.withIndex().chunked(sutun).forEach { sira -> Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { sira.forEach { (i, o) -> key(o.anahtar) {
            val x = remember { Motor.yeniOynatici(o, false) }; LaunchedEffect(Unit) { val u = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Merkez.adres(o) }.getOrNull() }; if (u != null) { x.setMediaItem(Motor.medya(o, u)); x.prepare(); x.play() } }; DisposableEffect(Unit) { onDispose { x.release() } }; LaunchedEffect(ses, l.size) { x.volume = if (i == ses.coerceAtMost(l.size - 1)) 1f else 0f }
            Kutu(Modifier.weight(1f).fillMaxHeight().padding(3.dp), RoundedCornerShape(16.dp), Color(0xFF10131F), ilk = i == 0, buyume = 1f, uzun = { Menu.ac(Merkez.ad(o), listOf(Sec("Tam ekran aç", Icons.Outlined.Fullscreen) { geri(); Motor.oynat(o) }, Sec("Kaldır", Icons.Outlined.Close, renk = Renk.kirmizi) { CokluDurum.l = CokluDurum.l.filter { it.anahtar != o.anahtar } })) }, tik = { ses = i }) {
                Goruntu(x, Modifier.fillMaxSize(), altyazi = false, kucuk = true); Row(Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50)).background(Color(0xB3000000)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { if (i == ses) Icon(Icons.Outlined.VolumeUp, "Ses bunda", Modifier.size(17.dp), tint = Renk.canliYesil); Yazi1(Merkez.ad(o), 13.sp, Color.White, m = Modifier.padding(start = 5.dp), satir = 1) } }
        } } } }
        if (l.isNotEmpty()) Yazi1("Sesi almak için dokun, tam ekran ya da kaldırmak için uzun bas", 12.sp, Color(0x99FFFFFF), m = Modifier.align(Alignment.CenterHorizontally).padding(6.dp))
    }
}
