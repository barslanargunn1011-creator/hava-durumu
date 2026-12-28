package com.barslan.iptv

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Renkler: telefonda açık/koyu tema, TV'de hep koyu. */
object Renk {
    var koyu by mutableStateOf(true)
    val yazi get() = if (koyu) Color(0xFFF3F5FB) else Color(0xFF14192B)
    val soluk get() = if (koyu) Color(0xFFA9B0C6) else Color(0xFF5A6480)
    val vurgu get() = if (koyu) Color(0xFF7FA2FF) else Color(0xFF3B5BDB)
    val dolu = Color(0xFF4464E8)
    val cam get() = if (koyu) Color(0x17FFFFFF) else Color(0xC7FFFFFF)
    val kenar get() = if (koyu) Color(0x1FFFFFFF) else Color(0xFFFFFFFF)
    val panel get() = if (koyu) Color(0xFF1A2036) else Color(0xFFF7F9FE)
    val sayfa get() = Brush.verticalGradient(if (koyu) listOf(Color(0xFF161D38), Color(0xFF0E1325), Color(0xFF0A0D1A)) else listOf(Color(0xFFDDE5FC), Color(0xFFEBEFFB), Color(0xFFF6F8FD)))
    val kirmizi = Color(0xFFFF5A66)
    val sari = Color(0xFFFFC24B)
    val canliYesil = Color(0xFF3DDC97)
}

/** TV'de geri dönünce odak kaldığı öğeye döner. */
object Odak { var son: String? = null; var istek: String? = null }

val TV get() = Merkez.tv

@Composable
fun Yazi1(t: String, boy: TextUnit = 16.sp, renk: Color = Renk.yazi, kalin: FontWeight = FontWeight.Normal, m: Modifier = Modifier, satir: Int = Int.MAX_VALUE, sira: TextUnit = TextUnit.Unspecified) =
    Text(t, m, color = renk, fontSize = boy, fontWeight = kalin, maxLines = satir, overflow = TextOverflow.Ellipsis, lineHeight = sira)

/** Dokunma, kumanda tuşu, uzun basma ve TV odağı bir arada. */
@Composable
fun Kutu(m: Modifier = Modifier, sekil: Shape = RoundedCornerShape(18.dp), zemin: Color = Color.Transparent, odakAd: String? = null, ilk: Boolean = false, buyume: Float = 1.04f, uzun: (() -> Unit)? = null, odakta: (() -> Unit)? = null, tik: () -> Unit, icerik: @Composable BoxScope.(Boolean) -> Unit) {
    val src = remember { MutableInteractionSource() }; val odak by src.collectIsFocusedAsState(); val fr = remember { FocusRequester() }
    val gorunur = odak && TV; val b by animateFloatAsState(if (gorunur) buyume else 1f, label = "b")
    var uzunBasti by remember { mutableStateOf(false) }
    if (TV) LaunchedEffect(Unit) { if (odakAd != null && Odak.istek == odakAd) { delay(60); runCatching { fr.requestFocus() }; Odak.istek = null } else if (ilk && Odak.istek == null) { delay(60); runCatching { fr.requestFocus() } } }
    Box(m.scale(b).focusRequester(fr).onFocusChanged { if (it.isFocused) { if (odakAd != null) Odak.son = odakAd; odakta?.invoke() } }
        .onPreviewKeyEvent { e -> val n = e.nativeKeyEvent
            if (uzun == null || (n.keyCode != KeyEvent.KEYCODE_DPAD_CENTER && n.keyCode != KeyEvent.KEYCODE_ENTER && n.keyCode != KeyEvent.KEYCODE_MENU)) false
            else if (n.keyCode == KeyEvent.KEYCODE_MENU) { if (n.action == KeyEvent.ACTION_UP) uzun(); true }
            else if (n.action == KeyEvent.ACTION_DOWN && n.repeatCount > 0) { if (!uzunBasti) { uzunBasti = true; uzun() }; true }
            else if (n.action == KeyEvent.ACTION_UP && uzunBasti) { uzunBasti = false; true } else false }
        .clip(sekil).background(if (gorunur) Color.White.copy(alpha = 0.20f) else zemin).border(if (gorunur) 2.5.dp else 0.dp, if (gorunur) Color.White else Color.Transparent, sekil)
        .combinedClickable(src, if (TV) null else androidx.compose.material3.ripple(), onLongClick = uzun, onClick = tik)) { icerik(gorunur) }
}

@Composable
fun Cam(m: Modifier = Modifier, kose: Dp = 24.dp, ic: Dp = 16.dp, icerik: @Composable ColumnScope.() -> Unit) =
    Column(m.clip(RoundedCornerShape(kose)).background(Renk.cam).border(1.dp, Renk.kenar, RoundedCornerShape(kose)).padding(ic), content = icerik)

@Composable
fun Dugme(yazi: String, ikon: ImageVector? = null, dolu: Boolean = false, renk: Color = Renk.dolu, ilk: Boolean = false, m: Modifier = Modifier, tik: () -> Unit) =
    Kutu(m, RoundedCornerShape(50), if (dolu) renk else Renk.cam, ilk = ilk, tik = tik) {
        Row(Modifier.align(Alignment.Center).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ikon != null) { Icon(ikon, null, Modifier.size(22.dp), tint = if (dolu) Color.White else Renk.yazi); Spacer(Modifier.width(8.dp)) }
            Yazi1(yazi, 15.sp, if (dolu) Color.White else Renk.yazi, FontWeight.SemiBold, satir = 1)
        }
    }

@Composable
fun YuvarlakDugme(ikon: ImageVector, ad: String, boy: Int = 48, renk: Color = Renk.yazi, zemin: Color = Renk.cam, ilk: Boolean = false, m: Modifier = Modifier, tik: () -> Unit) { val serit = LocalSerit.current // şeritte ikonun üstünde koyu saydam durur
    Kutu(m.size(if (serit) 42.dp else boy.dp), RoundedCornerShape(50), if (serit) Color(0x5C0C1016) else zemin, ilk = ilk, buyume = 1.1f, tik = tik) { Icon(ikon, ad, Modifier.align(Alignment.Center).size(if (serit) 22.dp else (boy * 0.52f).dp), tint = if (serit && renk == Renk.yazi) Color.White else renk) } }

@Composable
fun Cip(yazi: String, secili: Boolean, odakAd: String? = null, ilk: Boolean = false, uzun: (() -> Unit)? = null, tik: () -> Unit) =
    Kutu(Modifier, RoundedCornerShape(50), if (secili) Renk.dolu else Renk.cam, odakAd, ilk, uzun = uzun, tik = tik) { Yazi1(yazi, 14.sp, if (secili) Color.White else Renk.yazi, if (secili) FontWeight.SemiBold else FontWeight.Medium, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), 1) }

@Composable
fun Baslik(t: String, sag: (@Composable () -> Unit)? = null) = Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Yazi1(t, 20.sp, kalin = FontWeight.Bold, m = Modifier.weight(1f), satir = 1); sag?.invoke() }

@Composable
fun SayfaBasi(t: String, alt: String? = null, geri: (() -> Unit)? = null, sag: (@Composable RowScope.() -> Unit)? = null) = if (!TV && (sag == null || geri == null)) IsimSeridi(t, alt ?: "", 0xFF4348D8, 0xFF38A8E8, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), geri) { sag?.invoke(this) } else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    if (geri != null) { YuvarlakDugme(Icons.Outlined.ArrowBackIosNew, "Geri", 44, tik = geri); Spacer(Modifier.width(12.dp)) }
    Column(Modifier.weight(1f)) { Yazi1(t, if (geri == null) 30.sp else 23.sp, kalin = FontWeight.Bold, satir = 1); if (alt != null) Yazi1(alt, 14.sp, Renk.soluk, satir = 1) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { sag?.invoke(this) }
}

@Composable
fun Cubuk(oran: Float, m: Modifier = Modifier, renk: Color = Renk.vurgu, kalinlik: Dp = 4.dp) = Box(m.height(kalinlik).clip(RoundedCornerShape(50)).background(Renk.soluk.copy(alpha = 0.3f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(oran.coerceIn(0f, 1f)).background(renk)) }

@Composable
fun Rozet(t: String, renk: Color = Renk.soluk) { if (t.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(6.dp)).background(renk.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 2.dp)) { Yazi1(t, 11.sp, renk, FontWeight.Bold, satir = 1) } }

private val KARO = listOf(0xFF4464E8, 0xFF7A5AE0, 0xFF1E8FB8, 0xFFB4497D, 0xFF2B8C6B, 0xFFB36A2E).map { Color(it) }
/** Logo; yoksa adın baş harfleri. */
@Composable
fun Logo(o: Oge, m: Modifier, kose: Dp = 14.dp) {
    val ad = Merkez.ad(o)
    Box(m.clip(RoundedCornerShape(kose)).background(if (Renk.koyu) Color(0x14FFFFFF) else Color(0xFFE9EDF8)), contentAlignment = Alignment.Center) {
        val harf: @Composable () -> Unit = { Box(Modifier.fillMaxSize().background(KARO[Math.floorMod(ad.hashCode(), KARO.size)].copy(alpha = 0.75f)), contentAlignment = Alignment.Center) { Yazi1(ad.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1) }.uppercase(Metin.TR), 17.sp, Color.White, FontWeight.Bold, satir = 1) } }
        if (!o.logo.startsWith("http")) harf() else SubcomposeAsyncImage(o.logo, ad, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit, error = { harf() })
    }
}

/** Film/dizi afişi, altında adı. */
@Composable
fun Afis(o: Oge, en: Dp?, odakAd: String, oran: Float = 0f, alt: String? = null, ilk: Boolean = false, uzun: (() -> Unit)? = null, tik: () -> Unit) {
    val ad = Merkez.ad(o)
    Column(if (en != null) Modifier.width(en) else Modifier.fillMaxWidth()) {
        Kutu(Modifier.fillMaxWidth().aspectRatio(0.68f), RoundedCornerShape(18.dp), Renk.cam, odakAd, ilk, 1.06f, uzun, tik = tik) {
            Box(Modifier.fillMaxSize().background(KARO[Math.floorMod(ad.hashCode(), KARO.size)].copy(alpha = 0.45f)), contentAlignment = Alignment.Center) { Yazi1(ad, 15.sp, Color.White, FontWeight.SemiBold, Modifier.padding(10.dp), 4) }
            if (o.logo.startsWith("http")) AsyncImage(o.logo, ad, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            val p = o.puan.toFloatOrNull() ?: 0f
            if (p > 0) Box(Modifier.align(Alignment.TopStart).padding(7.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xB3000000)).padding(horizontal = 6.dp, vertical = 3.dp)) { Yazi1("★ %.1f".format(Metin.TR, p), 11.sp, Renk.sari, FontWeight.Bold) }
            if (Merkez.favori(o)) Icon(Icons.Outlined.Star, "Favori", Modifier.align(Alignment.TopEnd).padding(7.dp).size(20.dp), tint = Renk.sari)
            if (oran > 0) Cubuk(oran, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp), Color.White)
        }
        Yazi1(ad, 13.sp, kalin = FontWeight.Medium, m = Modifier.padding(top = 7.dp, start = 2.dp), satir = if (alt == null) 2 else 1); if (alt != null) Yazi1(alt, 12.sp, Renk.soluk, m = Modifier.padding(start = 2.dp), satir = 1)
    }
}

@Composable
fun Alan(etiket: String, deger: String, m: Modifier = Modifier.fillMaxWidth(), gizli: Boolean = false, tur: KeyboardType = KeyboardType.Text, ilk: Boolean = false, tamam: (() -> Unit)? = null, degis: (String) -> Unit) {
    var odak by remember { mutableStateOf(false) }; val fr = remember { FocusRequester() }
    if (ilk) LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
    BasicTextField(deger, degis, m.focusRequester(fr).onFocusChanged { odak = it.isFocused }, singleLine = true, textStyle = TextStyle(Renk.yazi, 17.sp), cursorBrush = SolidColor(Renk.vurgu),
        visualTransformation = if (gizli) PasswordVisualTransformation() else VisualTransformation.None, keyboardOptions = KeyboardOptions(keyboardType = tur, autoCorrectEnabled = false, imeAction = if (tamam != null) ImeAction.Done else ImeAction.Next), keyboardActions = if (tamam != null) KeyboardActions(onDone = { tamam() }) else KeyboardActions.Default) { ic ->
        Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Renk.cam).border(if (odak) 2.dp else 1.dp, if (odak) Renk.vurgu else Renk.kenar, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 15.dp)) { if (deger.isEmpty()) Yazi1(etiket, 16.sp, Renk.soluk, satir = 1); ic() }
    }
}

// ---- menü: telefonda alttan, TV'de sağdan açılır ----
class Sec(val yazi: String, val ikon: ImageVector? = null, val secili: Boolean = false, val alt: String? = null, val renk: Color? = null, val kapat: Boolean = true, val tik: () -> Unit)
class MenuVeri(val baslik: String, val alt: String?, val secenek: List<Sec>)
object Menu { var acik by mutableStateOf<MenuVeri?>(null); fun ac(b: String, l: List<Sec>, alt: String? = null) { acik = MenuVeri(b, alt, l) } }

@Composable
fun MenuKat() {
    val v = Menu.acik ?: return
    Panel({ if (Menu.acik === v) Menu.acik = null }) {
        Yazi1(v.baslik, 20.sp, kalin = FontWeight.Bold, m = Modifier.padding(horizontal = 22.dp), satir = 2); if (v.alt != null) Yazi1(v.alt, 14.sp, Renk.soluk, m = Modifier.padding(horizontal = 22.dp, vertical = 4.dp), satir = 6)
        Spacer(Modifier.height(10.dp)); val s = v.secenek.indexOfFirst { it.secili }.coerceAtLeast(0)
        LazyColumn(Modifier.weight(1f, false), rememberLazyListState0(s), contentPadding = PaddingValues(horizontal = 12.dp)) { itemsIndexed(v.secenek) { i, x -> Kutu(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), ilk = i == s, buyume = 1.02f, tik = { if (x.kapat && Menu.acik === v) Menu.acik = null; x.tik() }) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                if (x.ikon != null) { Icon(x.ikon, null, Modifier.size(24.dp), tint = x.renk ?: Renk.yazi); Spacer(Modifier.width(14.dp)) }
                Column(Modifier.weight(1f)) { Yazi1(x.yazi, 16.sp, x.renk ?: Renk.yazi, if (x.secili) FontWeight.Bold else FontWeight.Normal, satir = 2); if (x.alt != null) Yazi1(x.alt, 13.sp, Renk.soluk, satir = 2) }
                if (x.secili) Icon(Icons.Outlined.Check, "Seçili", Modifier.size(22.dp), tint = Renk.vurgu)
            } } } }
    }
}
@Composable private fun rememberLazyListState0(i: Int) = androidx.compose.foundation.lazy.rememberLazyListState((i - 3).coerceAtLeast(0))

@Composable
fun Panel(kapat: () -> Unit, icerik: @Composable ColumnScope.() -> Unit) = Dialog(kapat, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val src = remember { MutableInteractionSource() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val yan = TV || maxWidth > 620.dp
        Box(Modifier.fillMaxSize().focusProperties0().combinedClickable(src, null, onClick = kapat))
        val sekil = if (yan) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column((if (yan) Modifier.align(Alignment.CenterEnd).padding(18.dp).width(400.dp).fillMaxHeight() else Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = maxHeight * 0.82f)).shadow(24.dp, sekil).clip(sekil).background(Renk.panel)
            .combinedClickableYok().focusGroup().imePadding().then(if (yan) Modifier else Modifier.navigationBarsPadding()).padding(vertical = 20.dp), content = icerik)
    }
}
private fun Modifier.focusProperties0() = this.then(Modifier.focusProperties1())
@Composable private fun Modifier.combinedClickableYok(): Modifier { return this.pointerYut() }

fun saat(ms: Long): String = SimpleDateFormat("HH:mm", Metin.TR).format(Date(ms))
fun gun(ms: Long): String { val b = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate(); return when (java.time.LocalDate.now().until(b, java.time.temporal.ChronoUnit.DAYS)) { 0L -> "Bugün"; 1L -> "Yarın"; -1L -> "Dün"; else -> b.format(java.time.format.DateTimeFormatter.ofPattern("d MMM EEE", Metin.TR)) } }
fun sureYazi(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

/** Her 30 saniyede bir değişen saat; "şimdi" çubukları buna bağlı. */
@Composable fun simdi(): Long { var t by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(Unit) { while (true) { delay(30_000); t = System.currentTimeMillis() } }; return t }

/** Veritabanından arka planda okur. */
@Composable fun <T> oku(ilk: T, vararg k: Any?, f: suspend () -> T): State<T> = produceState(ilk, *k) { value = withContext(Dispatchers.IO) { runCatching { f() }.getOrDefault(ilk) } }
