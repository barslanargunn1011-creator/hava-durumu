package com.barslan.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Buzlu cam görünümü: yarı saydam koyu zemin, üstten hafif ışık, parlak ince kenar. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), strong: Boolean = false): Modifier = this
    .clip(shape)
    .background(Color(if (strong) 0xC0181A20 else 0x8C181A20))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.06f))), shape)

/** Kütüphane arka planı: koyu zeminde yumuşak renk ışıkları. */
@Composable
fun Aurora() = Canvas(Modifier.fillMaxSize()) {
    drawRect(Color(0xFF0B0B10))
    fun blob(c: Color, x: Float, y: Float, r: Float) =
        drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), Offset(size.width * x, size.height * y), size.width * r), size.width * r, Offset(size.width * x, size.height * y))
    blob(Color(0x553D5AFE), 0.1f, 0.08f, 0.8f)
    blob(Color(0x44FF6FB5), 0.95f, 0.3f, 0.7f)
    blob(Color(0x3322D1B0), 0.3f, 0.85f, 0.8f)
}

private fun DrawScope.seg(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, t: Float = 0.085f) {
    val w = size.width
    drawLine(c, Offset(w * x1, w * y1), Offset(w * x2, w * y2), w * t, StrokeCap.Round)
}

@Composable
private fun Ico(size: Dp, draw: DrawScope.(Float) -> Unit) = Canvas(Modifier.size(size).camIkon()) { draw(this.size.width) }

@Composable
fun PlayIcon(c: Color, size: Dp) = Ico(size) { w ->
    val p = Path().apply { moveTo(w * 0.32f, w * 0.2f); lineTo(w * 0.8f, w * 0.5f); lineTo(w * 0.32f, w * 0.8f); close() }
    drawPath(p, c)
    drawPath(p, c, style = Stroke(w * 0.1f, join = StrokeJoin.Round))
}

@Composable
fun PauseIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.26f, w * 0.2f), Size(w * 0.16f, w * 0.6f), CornerRadius(w * 0.06f))
    drawRoundRect(c, Offset(w * 0.58f, w * 0.2f), Size(w * 0.16f, w * 0.6f), CornerRadius(w * 0.06f))
}

/** İleri sarma oku (geri sarma için yatay aynalanır). */
@Composable
fun SeekArc(c: Color, size: Dp) = Ico(size) { w ->
    drawArc(c, -90f, 300f, false, Offset(w * 0.14f, w * 0.14f), Size(w * 0.72f, w * 0.72f), style = Stroke(w * 0.075f, cap = StrokeCap.Round))
    seg(c, 0.5f, 0.14f, 0.38f, 0.04f, 0.075f); seg(c, 0.5f, 0.14f, 0.38f, 0.24f, 0.075f)
}

@Composable
fun BackIcon(c: Color, size: Dp) = Ico(size) { _ -> seg(c, 0.62f, 0.18f, 0.32f, 0.5f, 0.1f); seg(c, 0.32f, 0.5f, 0.62f, 0.82f, 0.1f) }

@Composable
fun LockIcon(c: Color, size: Dp, open: Boolean) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.22f, w * 0.44f), Size(w * 0.56f, w * 0.42f), CornerRadius(w * 0.1f), style = Stroke(w * 0.08f))
    val shift = if (open) -w * 0.14f else 0f
    drawArc(c, 180f, 180f, false, Offset(w * 0.32f + shift, w * 0.16f), Size(w * 0.36f, w * 0.4f), style = Stroke(w * 0.08f, cap = StrokeCap.Round))
    drawCircle(c, w * 0.05f, Offset(w * 0.5f, w * 0.64f))
}

@Composable
fun AspectIcon(c: Color, size: Dp) = Ico(size) { _ ->
    seg(c, 0.14f, 0.36f, 0.14f, 0.2f); seg(c, 0.14f, 0.2f, 0.32f, 0.2f)
    seg(c, 0.68f, 0.2f, 0.86f, 0.2f); seg(c, 0.86f, 0.2f, 0.86f, 0.36f)
    seg(c, 0.86f, 0.64f, 0.86f, 0.8f); seg(c, 0.86f, 0.8f, 0.68f, 0.8f)
    seg(c, 0.32f, 0.8f, 0.14f, 0.8f); seg(c, 0.14f, 0.8f, 0.14f, 0.64f)
}

@Composable
fun VolumeIcon(c: Color, size: Dp, muted: Boolean) = Ico(size) { w ->
    drawPath(Path().apply {
        moveTo(w * 0.14f, w * 0.38f); lineTo(w * 0.3f, w * 0.38f); lineTo(w * 0.5f, w * 0.2f)
        lineTo(w * 0.5f, w * 0.8f); lineTo(w * 0.3f, w * 0.62f); lineTo(w * 0.14f, w * 0.62f); close()
    }, c)
    if (muted) { seg(c, 0.64f, 0.38f, 0.86f, 0.62f); seg(c, 0.86f, 0.38f, 0.64f, 0.62f) }
    else {
        drawArc(c, -45f, 90f, false, Offset(w * 0.42f, w * 0.34f), Size(w * 0.32f, w * 0.32f), style = Stroke(w * 0.075f, cap = StrokeCap.Round))
        drawArc(c, -50f, 100f, false, Offset(w * 0.34f, w * 0.2f), Size(w * 0.56f, w * 0.6f), style = Stroke(w * 0.075f, cap = StrokeCap.Round))
    }
}

@Composable
fun SunIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawCircle(c, w * 0.16f, Offset(w * 0.5f, w * 0.5f))
    for (i in 0 until 8) {
        val a = Math.toRadians(i * 45.0)
        val x = kotlin.math.cos(a).toFloat(); val y = kotlin.math.sin(a).toFloat()
        seg(c, 0.5f + x * 0.28f, 0.5f + y * 0.28f, 0.5f + x * 0.4f, 0.5f + y * 0.4f, 0.075f)
    }
}

@Composable
fun RotateIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.18f, w * 0.34f), Size(w * 0.64f, w * 0.38f), CornerRadius(w * 0.08f), style = Stroke(w * 0.075f))
    drawArc(c, 200f, 120f, false, Offset(w * 0.2f, w * 0.06f), Size(w * 0.6f, w * 0.4f), style = Stroke(w * 0.07f, cap = StrokeCap.Round))
    seg(c, 0.74f, 0.16f, 0.76f, 0.3f, 0.07f); seg(c, 0.76f, 0.3f, 0.62f, 0.28f, 0.07f)
}

@Composable
fun PipIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.12f, w * 0.2f), Size(w * 0.76f, w * 0.6f), CornerRadius(w * 0.1f), style = Stroke(w * 0.075f))
    drawRoundRect(c, Offset(w * 0.48f, w * 0.48f), Size(w * 0.3f, w * 0.22f), CornerRadius(w * 0.05f))
}
