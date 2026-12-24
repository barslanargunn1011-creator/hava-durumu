package com.barslan.muzik

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Çalan şarkının kapağından çıkarılan iki ton; arka plan, alt çubuk ve oynatıcı bunlarla renklenir. */
data class Tones(val main: Color, val second: Color)

val DEFAULT_TONES = Tones(Color(0xFF3A2A5E), Color(0xFF7A2E4A))
val LocalTones = compositionLocalOf { DEFAULT_TONES }

/** Bulanıklık kaynağı: sayfa içeriği bunu besler, üst ve alt cam çubuklar arkasındaki içeriği bulanıklaştırır. */
val LocalHaze = compositionLocalOf<HazeState?> { null }

/** Kapağı küçültüp üst-sol ve alt-sağ bölgelerin ortalamasını alır; çok koyu ya da soluk tonları canlandırır. */
fun tonesOf(b: Bitmap?): Tones {
    if (b == null) return DEFAULT_TONES
    val s = Bitmap.createScaledBitmap(b, 8, 8, true)
    fun avg(x0: Int, y0: Int, x1: Int, y1: Int): Color {
        var r = 0f; var g = 0f; var bl = 0f; var n = 0
        for (x in x0 until x1) for (y in y0 until y1) {
            val c = s.getPixel(x, y); r += (c shr 16) and 255; g += (c shr 8) and 255; bl += c and 255; n++
        }
        val col = Color(r / n / 255f, g / n / 255f, bl / n / 255f)
        // Okunur kalsın: çok parlak tonu koyulaştır, çok koyuyu biraz aç
        val lum = 0.3f * col.red + 0.59f * col.green + 0.11f * col.blue
        return when {
            lum > 0.55f -> lerp(col, Color.Black, 0.45f)
            lum < 0.12f -> lerp(col, Color(0xFF3A3A50), 0.5f)
            else -> col
        }
    }
    return Tones(avg(0, 0, 5, 5), avg(3, 3, 8, 8))
}

/** Kapak tonuyla renklenen buzlu cam: yarı saydam ton + üstten ışık + parlak ince kenar. */
fun Modifier.glass(tint: Color, shape: Shape = RoundedCornerShape(26.dp), elevation: Dp = 0.dp, strong: Boolean = false): Modifier = this
    .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.6f)) else Modifier)
    .clip(shape)
    .background(lerp(Color(0xFF101014), tint, 0.38f).copy(alpha = if (strong) 0.86f else 0.62f))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.02f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.05f))), shape)

/** Donuk cam: Haze ile arkadaki içeriği gerçekten bulanıklaştırır; kaynak yoksa kapak tonlu cama düşer. */
fun Modifier.frost(tint: Color, shape: Shape, state: HazeState?, elevation: Dp = 0.dp, border: Boolean = true): Modifier {
    if (state == null) return glass(tint, shape, elevation, strong = true)
    val edge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f)))
    return this
        .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.6f)) else Modifier)
        .clip(shape)
        .hazeEffect(state) {
            backgroundColor = Color(0xFF0B0B0F)
            tints = listOf(HazeTint(tint.copy(alpha = 0.40f)))
            blurRadius = 24.dp
            noiseFactor = 0.08f
        }
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent)))
        .then(if (border) Modifier.border(1.dp, edge, shape) else Modifier)
}

/** Uygulama arka planı: koyu zeminde kapak tonlarında yumuşak ışık bulutları. */
@Composable
fun ToneBackdrop(t: Tones) = Canvas(Modifier.fillMaxSize()) {
    drawRect(Color(0xFF060608))
    fun blob(c: Color, x: Float, y: Float, r: Float) {
        val center = Offset(size.width * x, size.height * y)
        drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.55f), Color.Transparent), center, size.width * r), size.width * r, center)
    }
    blob(t.main, 0.05f, 0.05f, 0.95f)
    blob(t.second, 1.0f, 0.45f, 0.8f)
    blob(t.main, 0.2f, 1.0f, 0.9f)
}

private fun DrawScope.seg(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, t: Float = 0.08f) {
    val w = size.width
    drawLine(c, Offset(w * x1, w * y1), Offset(w * x2, w * y2), w * t, StrokeCap.Round)
}

@Composable
private fun Ico(size: Dp, draw: DrawScope.(Float) -> Unit) = Canvas(Modifier.size(size).camIkon()) { draw(this.size.width) }

@Composable
fun PlayIcon(c: Color, size: Dp) = Ico(size) { w ->
    val p = Path().apply { moveTo(w * 0.32f, w * 0.2f); lineTo(w * 0.8f, w * 0.5f); lineTo(w * 0.32f, w * 0.8f); close() }
    drawPath(p, c); drawPath(p, c, style = Stroke(w * 0.1f, join = StrokeJoin.Round))
}

@Composable
fun PauseIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.26f, w * 0.2f), Size(w * 0.16f, w * 0.6f), CornerRadius(w * 0.06f))
    drawRoundRect(c, Offset(w * 0.58f, w * 0.2f), Size(w * 0.16f, w * 0.6f), CornerRadius(w * 0.06f))
}

@Composable
fun NextIcon(c: Color, size: Dp, back: Boolean = false) = Ico(size) { w ->
    fun x(v: Float) = if (back) 1f - v else v
    val p = Path().apply { moveTo(w * x(0.2f), w * 0.22f); lineTo(w * x(0.66f), w * 0.5f); lineTo(w * x(0.2f), w * 0.78f); close() }
    drawPath(p, c); drawPath(p, c, style = Stroke(w * 0.08f, join = StrokeJoin.Round))
    seg(c, x(0.78f), 0.22f, x(0.78f), 0.78f, 0.1f)
}

@Composable
fun ShuffleIcon(c: Color, size: Dp) = Ico(size) { _ ->
    seg(c, 0.14f, 0.3f, 0.34f, 0.3f); seg(c, 0.34f, 0.3f, 0.66f, 0.7f); seg(c, 0.66f, 0.7f, 0.86f, 0.7f)
    seg(c, 0.14f, 0.7f, 0.34f, 0.7f); seg(c, 0.34f, 0.7f, 0.66f, 0.3f); seg(c, 0.66f, 0.3f, 0.86f, 0.3f)
    seg(c, 0.76f, 0.2f, 0.86f, 0.3f); seg(c, 0.86f, 0.3f, 0.76f, 0.4f)
    seg(c, 0.76f, 0.6f, 0.86f, 0.7f); seg(c, 0.86f, 0.7f, 0.76f, 0.8f)
}

@Composable
fun RepeatIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.16f, w * 0.3f), Size(w * 0.68f, w * 0.42f), CornerRadius(w * 0.16f), style = Stroke(w * 0.08f))
    seg(c, 0.58f, 0.2f, 0.7f, 0.3f); seg(c, 0.7f, 0.3f, 0.58f, 0.4f)
}

@Composable
fun HeartIcon(c: Color, size: Dp, filled: Boolean) = Ico(size) { w ->
    val p = Path().apply {
        moveTo(w * 0.5f, w * 0.84f)
        cubicTo(w * 0.1f, w * 0.58f, w * 0.06f, w * 0.3f, w * 0.26f, w * 0.2f)
        cubicTo(w * 0.38f, w * 0.14f, w * 0.48f, w * 0.22f, w * 0.5f, w * 0.3f)
        cubicTo(w * 0.52f, w * 0.22f, w * 0.62f, w * 0.14f, w * 0.74f, w * 0.2f)
        cubicTo(w * 0.94f, w * 0.3f, w * 0.9f, w * 0.58f, w * 0.5f, w * 0.84f)
        close()
    }
    if (filled) drawPath(p, c) else drawPath(p, c, style = Stroke(w * 0.08f, join = StrokeJoin.Round))
}

@Composable
fun HomeIcon(c: Color, size: Dp) = Ico(size) { _ ->
    seg(c, 0.16f, 0.46f, 0.5f, 0.18f); seg(c, 0.5f, 0.18f, 0.84f, 0.46f)
    seg(c, 0.26f, 0.4f, 0.26f, 0.84f); seg(c, 0.26f, 0.84f, 0.74f, 0.84f); seg(c, 0.74f, 0.84f, 0.74f, 0.4f)
}

@Composable
fun SearchIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawCircle(c, w * 0.26f, Offset(w * 0.44f, w * 0.44f), style = Stroke(w * 0.08f))
    seg(c, 0.64f, 0.64f, 0.84f, 0.84f)
}

@Composable
fun LibraryIcon(c: Color, size: Dp) = Ico(size) { _ ->
    seg(c, 0.2f, 0.18f, 0.2f, 0.84f); seg(c, 0.38f, 0.18f, 0.38f, 0.84f)
    seg(c, 0.56f, 0.22f, 0.8f, 0.82f)
}

@Composable
fun ChevronDown(c: Color, size: Dp) = Ico(size) { _ -> seg(c, 0.22f, 0.38f, 0.5f, 0.64f, 0.1f); seg(c, 0.5f, 0.64f, 0.78f, 0.38f, 0.1f) }
