package com.barslan.maclar

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/** İki görünüm: koyuda "Gece sahası" (yeşil), açıkta "Aydınlık" (kırmızı). */
class Renk(val koyu: Boolean) {
    val zemin = if (koyu) Color(0xFF0B0F12) else Color(0xFFF3F5F9)
    val kart = if (koyu) Color(0xFF181E22) else Color.White
    val kart2 = if (koyu) Color(0xFF232B30) else Color(0xFFEDF0F5)
    val yazi = if (koyu) Color.White else Color(0xFF11151D)
    val soluk = if (koyu) Color(0xFF9AA7B1) else Color(0xFF626B78)
    val vurgu = if (koyu) Color(0xFF38E07B) else Color(0xFFE30B2C)
    val vurguUstu = if (koyu) Color(0xFF06210F) else Color.White
    val cizgi = if (koyu) Color(0x14FFFFFF) else Color(0xFFE9ECF2)
    val yesil = if (koyu) Color(0xFF38E07B) else Color(0xFF128A4B)
    val kirmizi = if (koyu) Color(0xFFFF5B63) else Color(0xFFD3122A)
    val afis = if (koyu) Brush.linearGradient(listOf(Color(0xFF17432E), Color(0xFF10202B))) else Brush.linearGradient(listOf(Color(0xFF15181F), Color(0xFF343A48)))
}
val LocalRenk = staticCompositionLocalOf { Renk(true) }
val R_ @Composable get() = LocalRenk.current

@Composable
fun Tema(koyu: Boolean, icerik: @Composable () -> Unit) {
    val r = remember(koyu) { Renk(koyu) }
    CompositionLocalProvider(LocalRenk provides r) {
        MaterialTheme(colorScheme = if (koyu) darkColorScheme(primary = r.vurgu) else lightColorScheme(primary = r.vurgu)) {
            Box(Modifier.fillMaxSize().background(r.zemin)) {
                if (koyu) Canvas(Modifier.fillMaxSize()) { val o = Offset(size.width / 2, 0f); drawCircle(Brush.radialGradient(listOf(Color(0xFF1D3A2D), Color(0x001D3A2D)), o, size.width * 1.1f), size.width * 1.1f, o) }
                icerik()
            }
        }
    }
}

@Composable
fun Yazi(t: String, m: Modifier = Modifier, renk: Color = R_.yazi, boy: TextUnit = 15.sp, kalin: FontWeight = FontWeight.Normal, hiza: TextAlign? = null, satir: Int = 1) =
    Text(t, m, color = renk, fontSize = boy, fontWeight = kalin, textAlign = hiza, maxLines = satir, overflow = TextOverflow.Ellipsis, lineHeight = boy * 1.3f)

fun Modifier.kart(r: Renk, k: Dp = 22.dp) = clip(RoundedCornerShape(k)).background(r.kart)

@Composable
fun Cizgi() = Box(Modifier.fillMaxWidth().height(1.dp).background(R_.cizgi))

/** Takım logosu; resim gelmezse takımın kısa adı. */
@Composable
fun Logo(t: Takim, boy: Dp, m: Modifier = Modifier, koyu: Boolean = R_.koyu) = Resim(t.logo, boy, m, t.kisa.ifEmpty { t.ad.take(3) }.uppercase(TR), hale = true, koyuZemin = koyu)

/** Logo koyu zeminde nasıl çizilir: 0 olduğu gibi, 1 baştan sona koyu tek renk (beyaza boyanır), 2 çoğu koyu ama renkli (gri zemine oturur), 3 baştan sona beyaz (açık temada koyuya boyanır). Her logo bir kez ölçülür. */
object KoyuLogo { private val m = mutableStateMapOf<String, Int>(); operator fun get(u: String) = m[u] ?: 0
    fun bak(u: String, d: android.graphics.drawable.Drawable) { if (u in m) return
        m[u] = runCatching { val b = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888); val k = d.constantState?.newDrawable()?.mutate() ?: d; k.setBounds(0, 0, 32, 32); k.draw(android.graphics.Canvas(b)); val p = IntArray(1024); b.getPixels(p, 0, 32, 0, 0, 32, 32)
            var dolu = 0; var kara = 0; var ak = 0; for (x in p) if (x ushr 24 > 128) { dolu++; val l = ((x shr 16 and 255) * 3 + (x shr 8 and 255) * 6 + (x and 255)) / 10; if (l < 66) kara++; if (l > 232) ak++ }
            if (dolu == 0) 0 else if (kara > dolu * .9f && dolu < 760) 1 else if (kara > dolu * .55f) 2 else if (ak > dolu * .92f && dolu < 760) 3 else 0 }.getOrDefault(0) } }

@Composable
fun Resim(url: String, boy: Dp, m: Modifier = Modifier, yedek: String = "", hale: Boolean = false, koyuZemin: Boolean = R_.koyu, lig: Boolean = false) {
    if (url.startsWith(Hesap.BAYRAK)) { Box(m.size(boy), contentAlignment = Alignment.Center) { Text(url.removePrefix(Hesap.BAYRAK), fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (boy * .72f).toSp() }, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.wrapContentSize(unbounded = true), style = androidx.compose.ui.text.TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))) }; return }
    if (url.startsWith(Logolar.LIG)) { AsyncImage(Logolar.ligKoyu(url, koyuZemin), null, m.size(boy), contentScale = ContentScale.Fit); return }
    var yok by remember(url) { mutableStateOf(url.isEmpty()) }
    Box(m.size(boy), contentAlignment = Alignment.Center) {
        if (yok) { if (yedek.isNotEmpty()) Box(Modifier.fillMaxSize().clip(CircleShape).background(R_.kart2), contentAlignment = Alignment.Center) { Yazi(yedek.take(3), renk = R_.soluk, boy = (boy.value * .3f).sp, kalin = FontWeight.Bold) } }
        else {
            // Hiçbir logonun arkasında zemin yok: tek renk koyu logolar beyaza boyanır, koyu renkliler KoyudaAc ile seçilir
            val cesit = if (hale) KoyuLogo[url].let { if (koyuZemin) it % 3 else if (it == 3) 3 else 0 } else 0
            val c = androidx.compose.ui.platform.LocalContext.current
            AsyncImage(remember(url, hale, cesit) { coil.request.ImageRequest.Builder(c).data(url).allowHardware(!hale).transformations(if (cesit == 2) listOf(BeyazSil, KoyudaAc(lig)) else listOf(BeyazSil)).build() }, null,
                Modifier.fillMaxSize(), contentScale = ContentScale.Fit, colorFilter = if (cesit == 1) androidx.compose.ui.graphics.ColorFilter.tint(Color.White) else if (cesit == 3) androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFF1B2430)) else null,
                onSuccess = { if (hale) KoyuLogo.bak(url, it.result.drawable) }, onError = { yok = true })
        }
    }
}

@Composable
fun Foto(url: String, boy: Dp, no: Int = 0, halka: Color? = null) {
    var yok by remember(url) { mutableStateOf(url.isEmpty()) }
    Box(Modifier.size(boy).clip(CircleShape).background(halka ?: R_.kart2).padding(if (halka != null) 1.5.dp else 0.dp).clip(CircleShape).background(Color(0xFFDDE3EA)), contentAlignment = Alignment.Center) {
        if (yok && no <= 0) Ikon(Ik.KISI, Color(0xFF8A96A5), boy * .62f) else if (yok) Yazi("$no", renk = Color(0xFF39424E), boy = (boy.value * .38f).sp, kalin = FontWeight.Bold)
        else { val c = androidx.compose.ui.platform.LocalContext.current
            // Kaynağın kendi fotoğrafları zaten yüz; kulüp sitelerinden gelenler kırpılır
            AsyncImage(remember(url) { if ("beinsports" in url || "wikimedia" in url) url else coil.request.ImageRequest.Builder(c).data(url).size(coil.size.Size(520, 520)).scale(coil.size.Scale.FILL).transformations(YuzKirp).build() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, onError = { yok = true }) }
    }
}

@Composable
fun Sekmeler(l: List<String>, secili: Int, m: Modifier = Modifier, sec: (Int) -> Unit) {
    val r = R_; val cam = rememberSiviCam()
    Row(m.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(r.kart).padding(4.dp).siviCam(cam, secili, r.vurgu, r.koyu)) {
        l.forEachIndexed { i, t ->
            Box(Modifier.weight(if (l.size > 4) 4f + t.length else 1f).camYer(cam, i).clip(RoundedCornerShape(18.dp)).clickable { sec(i) }.padding(vertical = 11.dp, horizontal = 2.dp), contentAlignment = Alignment.Center) {
                Yazi(t, renk = if (i == secili) r.vurgu else r.soluk, boy = 13.sp, kalin = FontWeight.SemiBold)
            }
        }
    }
}

enum class Ik { TOP, LIG, YILDIZ, YILDIZ_DOLU, AYAR, GERI, ILERI, ASAGI, YUKARI, CANLI, ARTI, VIDEO, KURE, KONUM, TAKVIM, BOY, SAHA, KRAMPON, KALKAN, EURO, ARA, KAPAT, KISI, TRANSFER, HEDEF, PAS, KART, HABER, MIK, EL, KUPA }

/** Eğrili ikonlar (Lucide, ISC lisansı); ilk çizimde bir kez çözülür. */
private val EGRI by lazy { fun y(vararg p: String) = Path().apply { p.forEach { addPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString(it).toPath()) } }
    mapOf(Ik.EL to y("m11 17 2 2a1 1 0 1 0 3-3", "m14 14 2.5 2.5a1 1 0 1 0 3-3l-3.88-3.88a3 3 0 0 0-4.24 0l-.88.88a1 1 0 1 1-3-3l2.81-2.81a5.79 5.79 0 0 1 7.06-.87l.47.28a2 2 0 0 0 1.42.25L21 4", "m21 3 1 11h-2", "M3 3 2 14l6.5 6.5a1 1 0 1 0 3-3", "M3 4h8"),
        Ik.HABER to y("M15 18h-5", "M18 14h-8", "M4 22h16a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2H8a2 2 0 0 0-2 2v16a2 2 0 0 1-4 0v-9a2 2 0 0 1 2-2h2", "M10 6h8v4h-8z"),
        Ik.KUPA to y("M10 14.66v1.626a2 2 0 0 1-.976 1.696A5 5 0 0 0 7 21.978", "M14 14.66v1.626a2 2 0 0 0 .976 1.696A5 5 0 0 1 17 21.978", "M18 9h1.5a1 1 0 0 0 0-5H18", "M4 22h16", "M6 9a6 6 0 0 0 12 0V3a1 1 0 0 0-1-1H7a1 1 0 0 0-1 1z", "M6 9H4.5a1 1 0 0 1 0-5H6")) }

/** Sayfanın kendi simgesi, şeridin sağında büyük. */
@Composable
fun SeritSimge(i: Ik) = Ikon(i, if (i == Ik.YILDIZ_DOLU) Color(0xFFFFB800) else R_.vurgu, 48.dp, Modifier.rotate(-10f))

@Composable
fun Ikon(i: Ik, renk: Color = R_.yazi, boy: Dp = 22.dp, m: Modifier = Modifier) = Canvas(m.size(boy)) {
    val s = size.width / 24f; val k = Stroke(1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun yol(vararg p: Float, kapa: Boolean = false, dolu: Boolean = false) { val y = Path(); for (n in p.indices step 2) if (n == 0) y.moveTo(p[0] * s, p[1] * s) else y.lineTo(p[n] * s, p[n + 1] * s); if (kapa) y.close(); if (dolu) drawPath(y, renk); drawPath(y, renk, style = k) }
    fun cember(x: Float, y: Float, r: Float) = drawCircle(renk, r * s, Offset(x * s, y * s), style = k)
    val yildiz = FloatArray(20) { n -> val a = Math.PI * (n / 2) / 5 - Math.PI / 2; val r = if (n / 2 % 2 == 0) 9.2 else 4.1; (if (n % 2 == 0) 12 + r * Math.cos(a) else 12.6 + r * Math.sin(a)).toFloat() }
    when (i) {
        Ik.TOP -> { cember(12f, 12f, 9f); yol(12f, 8.2f, 15.6f, 10.8f, 14.2f, 15f, 9.8f, 15f, 8.4f, 10.8f, kapa = true, dolu = true); yol(12f, 8f, 12f, 3.4f); yol(15.6f, 10.8f, 20.2f, 9.2f); yol(14.2f, 15f, 17f, 18.9f); yol(9.8f, 15f, 7f, 18.9f); yol(8.4f, 10.8f, 3.8f, 9.2f) }
        Ik.LIG -> { yol(4f, 20f, 4f, 13f, 9f, 13f, 9f, 20f); yol(9f, 20f, 9f, 6f, 15f, 6f, 15f, 20f); yol(15f, 20f, 15f, 10f, 20f, 10f, 20f, 20f); yol(3f, 20f, 21f, 20f) }
        Ik.YILDIZ -> yol(*yildiz, kapa = true); Ik.YILDIZ_DOLU -> yol(*yildiz, kapa = true, dolu = true)
        Ik.AYAR -> { yol(4f, 7f, 12f, 7f); yol(18f, 7f, 20f, 7f); cember(15f, 7f, 2.6f); yol(4f, 17f, 6f, 17f); yol(12f, 17f, 20f, 17f); cember(9f, 17f, 2.6f) }
        Ik.GERI -> yol(15f, 5f, 8f, 12f, 15f, 19f); Ik.ILERI -> yol(9f, 5f, 16f, 12f, 9f, 19f)
        Ik.ASAGI -> yol(6f, 9.5f, 12f, 15.5f, 18f, 9.5f); Ik.YUKARI -> yol(6f, 14.5f, 12f, 8.5f, 18f, 14.5f)
        Ik.CANLI -> { drawCircle(renk, 3f * s, Offset(12f * s, 12f * s)); for (r in listOf(6.5f, 10f)) for (a in listOf(-40f, 140f)) drawArc(renk, a, 80f, false, Offset((12 - r) * s, (12 - r) * s), androidx.compose.ui.geometry.Size(2 * r * s, 2 * r * s), style = k) }
        Ik.ARTI -> { yol(12f, 5f, 12f, 19f); yol(5f, 12f, 19f, 12f) }
        Ik.KURE -> { cember(12f, 12f, 9f); yol(3f, 12f, 21f, 12f); drawOval(renk, Offset(8f * s, 3f * s), androidx.compose.ui.geometry.Size(8f * s, 18f * s), style = k) }
        Ik.KONUM -> { drawArc(renk, 150f, 240f, false, Offset(5f * s, 3f * s), androidx.compose.ui.geometry.Size(14f * s, 14f * s), style = k); yol(5.9f, 13.5f, 12f, 21f, 18.1f, 13.5f); cember(12f, 10f, 2.4f) }
        Ik.TAKVIM -> { yol(4f, 6f, 20f, 6f, 20f, 20f, 4f, 20f, kapa = true); yol(4f, 10.5f, 20f, 10.5f); yol(8.5f, 3.5f, 8.5f, 7.5f); yol(15.5f, 3.5f, 15.5f, 7.5f) }
        Ik.BOY -> { yol(8f, 3f, 16f, 3f, 16f, 21f, 8f, 21f, kapa = true); for (y in listOf(7.5f, 12f, 16.5f)) yol(12.5f, y, 16f, y) }
        Ik.SAHA -> { yol(3f, 5.5f, 21f, 5.5f, 21f, 18.5f, 3f, 18.5f, kapa = true); yol(12f, 5.5f, 12f, 18.5f); cember(12f, 12f, 2.6f) }
        Ik.KRAMPON -> { yol(4f, 5f, 9.5f, 5f, 12f, 10f, 19f, 12f, 21f, 15.5f, 3f, 15.5f, kapa = true); for (x in listOf(5.5f, 10f, 14.5f, 18.5f)) yol(x, 16f, x, 19f) }
        Ik.KALKAN -> yol(12f, 3f, 20f, 6f, 19f, 14f, 12f, 21f, 5f, 14f, 4f, 6f, kapa = true)
        Ik.EURO -> { cember(12f, 12f, 9f); drawArc(renk, 50f, 260f, false, Offset(8.5f * s, 7.8f * s), androidx.compose.ui.geometry.Size(8.4f * s, 8.4f * s), style = k); yol(6.8f, 10.8f, 12.5f, 10.8f); yol(6.8f, 13.4f, 12f, 13.4f) }
        Ik.ARA -> { cember(10.5f, 10.5f, 6.8f); yol(15.6f, 15.6f, 20.5f, 20.5f) }
        Ik.TRANSFER -> { yol(4f, 8.5f, 20f, 8.5f, 16f, 4.5f); yol(20f, 15.5f, 4f, 15.5f, 8f, 19.5f) }
        Ik.HEDEF -> { cember(12f, 12f, 9f); cember(12f, 12f, 4.6f); drawCircle(renk, 1.5f * s, Offset(12f * s, 12f * s)) }
        Ik.PAS -> { cember(5.5f, 17f, 2.6f); cember(18.5f, 7f, 2.6f); yol(8f, 15.3f, 16f, 8.7f); yol(14.5f, 17f, 20.5f, 17f, 18f, 14.5f); yol(20.5f, 17f, 18f, 19.5f) }
        Ik.KART -> { yol(4.5f, 6.5f, 12f, 4.5f, 15.5f, 17.5f, 8f, 19.5f, kapa = true); yol(15f, 6f, 20f, 7f, 17.6f, 17.8f) }
        Ik.HABER, Ik.EL, Ik.KUPA -> androidx.compose.ui.graphics.drawscope.Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round).let { c -> drawContext.canvas.save(); drawContext.transform.scale(s, s, Offset.Zero); drawPath(EGRI.getValue(i), renk, style = c); drawContext.canvas.restore() }
        Ik.MIK -> { drawRoundRect(renk, Offset(9f * s, 3f * s), androidx.compose.ui.geometry.Size(6f * s, 11f * s), androidx.compose.ui.geometry.CornerRadius(3f * s)); drawArc(renk, 0f, 180f, false, Offset(5.5f * s, 5.5f * s), androidx.compose.ui.geometry.Size(13f * s, 12f * s), style = k); yol(12f, 17.5f, 12f, 21f); yol(8.5f, 21f, 15.5f, 21f) }
        Ik.KAPAT -> { yol(6f, 6f, 18f, 18f); yol(18f, 6f, 6f, 18f) }
        Ik.KISI -> { cember(12f, 8f, 4f); drawArc(renk, 180f, 180f, false, Offset(4.5f * s, 14.5f * s), androidx.compose.ui.geometry.Size(15f * s, 12f * s), style = k) }
        Ik.VIDEO -> { cember(12f, 12f, 9f); yol(10f, 8.4f, 16f, 12f, 10f, 15.6f, kapa = true, dolu = true) }
    }
}

@Composable
fun Dugme(i: Ik, renk: Color = R_.yazi, bas: () -> Unit) = if (LocalSerit.current) SeritDugme(i, if (renk == R_.vurgu) Color(0xFFFFD54A) else Color.White, bas = bas) else Box(Modifier.size(44.dp).clip(CircleShape).background(R_.kart).clickable(onClick = bas), contentAlignment = Alignment.Center) { Ikon(i, renk) }
/** Şeridin içindeyken düğmeler saydam camdır. */
val LocalSerit = staticCompositionLocalOf { false }
@Composable
fun SeritDugme(i: Ik, renk: Color = Color.White, zemin: Color = Color(0x5C0C1016), bas: () -> Unit) = Box(Modifier.size(42.dp).clip(CircleShape).background(zemin).border(1.dp, Color(0x55FFFFFF), CircleShape).clickable(onClick = bas), contentAlignment = Alignment.Center) { Ikon(i, renk, 20.dp) }

/** İçerideki sayfanın sabit şeritte görünen başlığı ve düğmeleri. */
class SayfaBasligi(val ad: String, val geri: () -> Unit, val ara: Boolean, val logo: (@Composable () -> Unit)? = null, val sag: (@Composable RowScope.() -> Unit)?, val kapak: Kapak? = null)
object Baslik { var su by mutableStateOf<SayfaBasligi?>(null) }
/** Kendisi çizilmez: adı, geri ve sağ düğmeleri üstteki sabit şeride verir. */
@Composable
fun UstCubuk(baslik: String, geri: () -> Unit, resim: (@Composable () -> Unit)? = null, ara: Boolean = true, kapak: Kapak? = null, sag: (@Composable RowScope.() -> Unit)? = null) { SideEffect { Baslik.su = SayfaBasligi(baslik, geri, ara, resim, sag, kapak) }; Spacer(Modifier.height(8.dp)) }

/** Kart içi bölüm başlığı: renkli zemin, ikon ve ad. */
@Composable
fun BolumBasligi(ad: String, ik: Ik, renk: Color) = Row(Modifier.fillMaxWidth().background(renk.copy(alpha = if (R_.koyu) .20f else .11f)).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(renk), contentAlignment = Alignment.Center) { Ikon(ik, Color.White, 18.dp) }
    Yazi(ad, Modifier.padding(start = 11.dp), if (R_.koyu) androidx.compose.ui.graphics.lerp(renk, Color.White, .45f) else androidx.compose.ui.graphics.lerp(renk, Color.Black, .22f), 15.sp, FontWeight.ExtraBold)
}

/** Yanıp sönen canlı noktası. */
@Composable
fun Nokta(renk: Color, boy: Dp = 7.dp) {
    // Sürekli değil, aralıklarla: ekran boş yere saniyede altmış kez çizilmez
    var acik by remember { mutableStateOf(true) }; LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1_200); acik = !acik } }
    val a by animateFloatAsState(if (acik) 1f else .3f, tween(280), label = "canli")
    Box(Modifier.size(boy).alpha(a).clip(CircleShape).background(renk))
}

@Composable
fun Bos(t: String, m: Modifier = Modifier, dugme: String? = null, bas: () -> Unit = {}) = Column(m.fillMaxWidth().padding(vertical = 44.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Yazi(t, renk = R_.soluk, hiza = TextAlign.Center, satir = 5)
    if (dugme != null) Box(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(16.dp)).background(R_.vurgu).clickable(onClick = bas).padding(horizontal = 22.dp, vertical = 11.dp)) { Yazi(dugme, renk = R_.vurguUstu, kalin = FontWeight.SemiBold) }
}

@Composable
fun Bekle() = Box(Modifier.fillMaxWidth().padding(vertical = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(34.dp), color = R_.vurgu, strokeWidth = 3.dp) }

/** Bir kez yüklenen veri: null iken bekler, hata olursa tekrar dener. */
sealed interface Yuk<out T> { data object Bekliyor : Yuk<Nothing>; data class Tamam<T>(val v: T) : Yuk<T>; data object Hata : Yuk<Nothing> }
@Composable
fun <T> yukle(vararg k: Any?, al: suspend () -> T): Pair<Yuk<T>, () -> Unit> {
    var tur by remember(*k) { mutableIntStateOf(0) }
    var s by remember(*k) { mutableStateOf<Yuk<T>>(Yuk.Bekliyor) }
    LaunchedEffect(*k, tur) { s = try { Yuk.Tamam(al()) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Yuk.Hata } }
    return s to { s = Yuk.Bekliyor; tur++ }
}
@Composable
fun <T> Goster(y: Pair<Yuk<T>, () -> Unit>, icerik: @Composable (T) -> Unit) = when (val s = y.first) {
    Yuk.Bekliyor -> Bekle(); Yuk.Hata -> Bos("Veri alınamadı. İnternetini kontrol et.", dugme = "Tekrar dene", bas = y.second); is Yuk.Tamam -> icerik(s.v)
}

/** Şeritteki lig logosu; logosu olmayan ligde kupa. */
@Composable
fun SeritLogo(url: String) = if (url.isEmpty()) SeritSimge(Ik.KUPA) else Resim(url, if (url.startsWith(Logolar.LIG)) 56.dp else 52.dp, hale = true)
