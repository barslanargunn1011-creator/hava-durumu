package com.barslan.maclar

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap

/** Takım, lig ve kupa sayfasının renkli kapağı: logo, altındaki yazı ve elle verilmişse renkler. */
class Kapak(val logo: String, val alt: String, val yedek: String = "", val renk: Pair<Color, Color>? = null, val simge: Ik? = null,
    /** Oyuncu sayfasında ortadaki fotoğraf, ülkesi ve dokununca açılan kulübü. */
    val foto: (@Composable (androidx.compose.ui.unit.Dp) -> Unit)? = null, val bayrak: String = "", val ulke: String = "", val takim: Takim? = null)

/** Kapağın iki rengi logonun kendisinden okunur; logosu yanıltan büyük kulüpler ve kendi rengi zeminde kaybolan ligler elle yazılıdır. */
object KapakRenk {
    private val kasa = mutableMapOf<String, Pair<Color, Color>>()
    private val KOYU = Color(0xFF1C2330)
    val BOS = Color(0xFF2A303A) to Color(0xFF7C8798)
    private val TAKIM = listOf("Fenerbahçe" to (0xFF0A225C to 0xFFFFD600), "Galatasaray" to (0xFFA81426 to 0xFFFDB912), "Beşiktaş" to (0xFF16171B to 0xFFB9BDC6), "Trabzonspor" to (0xFF7B1530 to 0xFF4AA3DF),
        "Juventus" to (0xFF16171B to 0xFFD9DCE2), "Newcastle" to (0xFF16171B to 0xFF4FA9DD), "Tottenham" to (0xFF132257 to 0xFFB9C3DA), "Real Madrid" to (0xFF26397E to 0xFFF0B92B), "Barcelona" to (0xFF004D98 to 0xFFA50044),
        "Atletico Madrid" to (0xFFB81D28 to 0xFF2A3A8C), "Atlético Madrid" to (0xFFB81D28 to 0xFF2A3A8C), "Inter" to (0xFF0A3A9C to 0xFF16171B), "Liverpool" to (0xFFB3121F to 0xFF00A398), "Manchester City" to (0xFF3F86B8 to 0xFFFFFFFF))
    private val LIG = setOf("19", "34", "54", "55", "60", "65", "96", "100", "bBSL")

    fun elle(ad: String): Pair<Color, Color>? = TAKIM.firstOrNull { ad == it.first || ad.startsWith(it.first + " ") }?.second?.let { Color(it.first) to Color(it.second) }

    suspend fun bul(c: android.content.Context, url: String): Pair<Color, Color> = kasa[url] ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val b = if (url.startsWith(Hesap.BAYRAK)) Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).drawText(url.removePrefix(Hesap.BAYRAK), 2f, 52f, android.graphics.Paint(1).apply { textSize = 48f }) }
                else (coil.Coil.imageLoader(c).execute(coil.request.ImageRequest.Builder(c).data(url).size(64).allowHardware(false).transformations(BeyazSil).build()).drawable ?: return@runCatching null)?.toBitmap(64, 64, Bitmap.Config.ARGB_8888)
            b?.let { oku(it) }?.let { r -> if (url.removePrefix(Logolar.LIG).removeSuffix(".png") in LIG) KOYU to r.first else r }
        }.getOrNull()
    }?.also { kasa[url] = it } ?: BOS

    private fun oku(b: Bitmap): Pair<Color, Color> {
        val p = IntArray(4096); b.getPixels(p, 0, 64, 0, 0, 64, 64); val t = Array(18) { FloatArray(4) }; var n = 0; var kara = 0; val h = FloatArray(3)
        for (x in p) { if (x ushr 24 < 140) continue; n++; android.graphics.Color.colorToHSV(x, h); if (h[2] < .2f) { kara++; continue }; if (h[1] < .35f) continue
            val k = t[(h[0] / 20f).toInt() % 18]; val s = h[1]; k[0] += s; k[1] += (x shr 16 and 255) * s; k[2] += (x shr 8 and 255) * s; k[3] += (x and 255) * s }
        val l = t.withIndex().filter { it.value[0] > n * .05f }.sortedByDescending { it.value[0] }; if (l.isEmpty()) return BOS
        fun renk(k: FloatArray) = Color(k[1] / k[0] / 255f, k[2] / k[0] / 255f, k[3] / k[0] / 255f)
        val a = renk(l[0].value); val i = l[0].index; val iki = l.drop(1).firstOrNull { val f = kotlin.math.abs(it.index - i); minOf(f, 18 - f) >= 2 }?.value?.let { renk(it) }
        // Sarı zemin koyulaşınca kirli durur: sarı takımda zemin öteki renk (yoksa siyah), dalgalar sarı olur
        if (i in 2..3 && parlak(a) > .5f) return (iki?.takeIf { parlak(it) < .5f } ?: Color(0xFF1D1C18)) to a
        return a to (iki ?: if (kara > n * .15f) Color(0xFF14161C) else androidx.compose.ui.graphics.lerp(a, Color.White, .35f))
    }
    fun parlak(c: Color) = .2126f * c.red + .7152f * c.green + .0722f * c.blue
    /** Üstündeki beyaz yazı okunsun diye rengi istenen parlaklığa kadar koyulaştırır. */
    fun koy(c: Color, l: Float): Color { val k = minOf(1f, l / maxOf(parlak(c), .01f)); return Color(c.red * k, c.green * k, c.blue * k) }
}

/** Kapağın ne kadar kapandığı: 0 büyük kapak, 1 ince şerit. Sayfa kaydıkça önce kapak küçülür, sonra liste kayar. */
class KapakHal(private val yol: Float, ilk: Float) : NestedScrollConnection {
    var px by mutableFloatStateOf(ilk); val oran get() = (px / yol).coerceIn(0f, 1f); var acik = false
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (!acik || available.y >= 0f) return Offset.Zero; val y = (px - available.y).coerceIn(0f, yol); val d = px - y; px = y; return Offset(0f, d) }
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (!acik || available.y <= 0f) return Offset.Zero; val y = (px - available.y).coerceIn(0f, yol); val d = px - y; px = y; return Offset(0f, d) }
}
@Composable
fun kapakHali(): KapakHal { val yol = with(androidx.compose.ui.platform.LocalDensity.current) { 92.dp.toPx() }
    return rememberSaveable(saver = androidx.compose.runtime.saveable.Saver({ it.px }, { KapakHal(yol, it) })) { KapakHal(yol, 0f) } }

@Composable
fun KapakSeridi(s: SayfaBasligi, k: Kapak, hal: KapakHal, m: Modifier = Modifier) {
    val c = LocalContext.current; val hazir = k.renk ?: KapakRenk.elle(s.ad); var rk by remember(k.logo, s.ad) { mutableStateOf(hazir) }
    LaunchedEffect(k.logo, s.ad) { if (rk == null) rk = if (k.logo.isEmpty()) KapakRenk.BOS else KapakRenk.bul(c, k.logo) }
    val a by animateColorAsState((rk ?: KapakRenk.BOS).first, tween(220), label = "a"); val b by animateColorAsState((rk ?: KapakRenk.BOS).second, tween(220), label = "b")
    val o = hal.oran; val lig = k.logo.startsWith(Logolar.LIG)
    @Composable fun Gorsel(boy: androidx.compose.ui.unit.Dp) { if (k.logo.isEmpty() && k.simge != null) Ikon(k.simge, Color(0xFFFFD66B), boy * .8f) else Resim(k.logo, boy, yedek = k.yedek, hale = !lig, koyuZemin = true) }
    BoxWithConstraints(m.fillMaxWidth().height(lerp(164.dp, 72.dp, o)).clip(RoundedCornerShape(lerp(28.dp, 24.dp, o))).background(Brush.linearGradient(listOf(KapakRenk.koy(a, .22f), KapakRenk.koy(a, .065f)))).drawBehind {
        dalga(b)
    }) {
        val w = maxWidth
        Box(Modifier.align(Alignment.CenterEnd).wrapContentSize(Alignment.CenterEnd, unbounded = true).offset(lerp(26.dp, (-64).dp, o)).graphicsLayer { alpha = .13f; rotationZ = -14f }) { Gorsel(if (lig) 200.dp else 216.dp) }
        // Logo büyük kapakta solda, şeritte düğmelerin solunda durur
        val sag = 118.dp + if (s.sag == null) (-50).dp else 0.dp
        Box(Modifier.offset(lerp(16.dp, w - sag - 65.dp, o), lerp(74.dp, (-2).dp, o)).size(76.dp).graphicsLayer { val z = 1f + (.70f - 1f) * o; scaleX = z; scaleY = z }, contentAlignment = Alignment.Center) { if (k.foto != null) k.foto.invoke(76.dp) else Gorsel(76.dp) }
        if (o < .6f) Column(Modifier.padding(start = 106.dp, end = if (k.takim != null) 68.dp else 14.dp, top = 74.dp).height(76.dp).graphicsLayer { alpha = (1f - o * 2f).coerceIn(0f, 1f); translationY = -40f * o }, verticalArrangement = Arrangement.Center) {
            Text(s.ad, color = Color.White, fontSize = if (k.foto != null) (if (s.ad.length > 17) 16.sp else 20.sp) else if (s.ad.length > 30) 17.sp else if (s.ad.length > 14) 20.sp else 25.sp, lineHeight = if (k.foto != null) (if (s.ad.length > 17) 19.sp else 25.sp) else if (s.ad.length > 30) 21.sp else if (s.ad.length > 14) 24.sp else 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (k.alt.isNotEmpty()) Text(k.alt, color = Color(0xD9FFFFFF), fontSize = 13.5.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (k.ulke.isNotEmpty()) Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) { if (k.bayrak.isNotEmpty()) { Resim(k.bayrak, 17.dp); Spacer(Modifier.width(6.dp)) }; Text(k.ulke, color = Color(0xD9FFFFFF), fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (k.takim != null && o < .5f) Box(Modifier.align(Alignment.TopEnd).padding(top = 90.dp, end = 16.dp).graphicsLayer { alpha = 1f - o * 2f }.clip(androidx.compose.foundation.shape.CircleShape).clickable { Yol.takim(k.takim) }) { Logo(k.takim, 44.dp, koyu = true) }
        Row(Modifier.align(Alignment.TopStart).padding(start = 13.dp, top = lerp(13.dp, 15.dp, o)).height(42.dp), verticalAlignment = Alignment.CenterVertically) {
            SeritDugme(Ik.GERI, Color.White, bas = s.geri)
            if (o > .5f) Text(s.ad, Modifier.padding(start = 11.dp).width(w - sag - 134.dp).graphicsLayer { alpha = (o * 2f - 1f).coerceIn(0f, 1f) }, color = Color.White, fontSize = if (s.ad.length > 24) 13.sp else if (s.ad.length > 14) 15.sp else 18.sp, lineHeight = if (s.ad.length > 24) 16.sp else if (s.ad.length > 14) 18.sp else 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        CompositionLocalProvider(LocalSerit provides true) { Row(Modifier.align(Alignment.TopEnd).padding(end = 13.dp, top = lerp(13.dp, 15.dp, o)), horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (s.ara) SeritDugme(Ik.ARA) { Yol.git(Sayfa.AraS) }; s.sag?.invoke(this) } }
    }
}

/** Bayrak gibi dalgalanan ikinci renk. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.dalga(b: Color) {
    val d = KapakRenk.koy(b, .55f); val h = 164.dp.toPx(); val en = 36.dp.toPx(); val e = 28.dp.toPx()
    for ((x, s0) in listOf(.38f to .12f, .56f to .22f, .74f to .15f, .92f to .25f)) { val x0 = size.width * x
        drawPath(Path().apply { moveTo(x0, 0f); cubicTo(x0 + e, h * .25f, x0 - e, h * .55f, x0, h); lineTo(x0 + en, h); cubicTo(x0 + en - e, h * .55f, x0 + en + e, h * .25f, x0 + en, 0f); close() }, d, alpha = s0) }
}
