package com.barslan.klavye

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

/* Gboard tarzı tek renk çizgi simgeler. */

@Composable
private fun Ico(size: Dp, draw: DrawScope.(Float) -> Unit) = Canvas(Modifier.size(size)) { draw(this.size.width) }

private fun DrawScope.seg(c: Color, x1: Float, y1: Float, x2: Float, y2: Float) {
    val w = size.width
    drawLine(c, Offset(w * x1, w * y1), Offset(w * x2, w * y2), w * 0.085f, StrokeCap.Round)
}

@Composable
fun GridIcon(c: Color, size: Dp) = Ico(size) { w ->
    for (x in listOf(0.16f, 0.56f)) for (y in listOf(0.16f, 0.56f))
        drawRoundRect(c, Offset(w * x, w * y), Size(w * 0.28f, w * 0.28f), CornerRadius(w * 0.06f))
}

@Composable
fun MicIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.36f, w * 0.1f), Size(w * 0.28f, w * 0.46f), CornerRadius(w * 0.14f))
    drawArc(c, 0f, 180f, false, Offset(w * 0.24f, w * 0.28f), Size(w * 0.52f, w * 0.44f), style = Stroke(w * 0.08f, cap = StrokeCap.Round))
    seg(c, 0.5f, 0.72f, 0.5f, 0.88f)
}

@Composable
fun ClipIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.2f, w * 0.18f), Size(w * 0.6f, w * 0.7f), CornerRadius(w * 0.08f), style = Stroke(w * 0.08f))
    drawRoundRect(c, Offset(w * 0.36f, w * 0.1f), Size(w * 0.28f, w * 0.14f), CornerRadius(w * 0.05f))
    seg(c, 0.34f, 0.46f, 0.66f, 0.46f); seg(c, 0.34f, 0.62f, 0.58f, 0.62f)
}

@Composable
fun SmileIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawCircle(c, w * 0.38f, Offset(w * 0.5f, w * 0.5f), style = Stroke(w * 0.08f))
    drawCircle(c, w * 0.05f, Offset(w * 0.37f, w * 0.42f)); drawCircle(c, w * 0.05f, Offset(w * 0.63f, w * 0.42f))
    drawArc(c, 20f, 140f, false, Offset(w * 0.32f, w * 0.38f), Size(w * 0.36f, w * 0.3f), style = Stroke(w * 0.08f, cap = StrokeCap.Round))
}

@Composable
fun CursorIcon(c: Color, size: Dp) = Ico(size) { _ ->
    seg(c, 0.5f, 0.18f, 0.5f, 0.82f); seg(c, 0.38f, 0.18f, 0.62f, 0.18f); seg(c, 0.38f, 0.82f, 0.62f, 0.82f)
    seg(c, 0.12f, 0.5f, 0.3f, 0.5f); seg(c, 0.12f, 0.5f, 0.2f, 0.42f); seg(c, 0.12f, 0.5f, 0.2f, 0.58f)
    seg(c, 0.7f, 0.5f, 0.88f, 0.5f); seg(c, 0.88f, 0.5f, 0.8f, 0.42f); seg(c, 0.88f, 0.5f, 0.8f, 0.58f)
}

@Composable
fun GearIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawCircle(c, w * 0.22f, Offset(w * 0.5f, w * 0.5f), style = Stroke(w * 0.09f))
    for (i in 0 until 8) {
        val a = Math.toRadians(i * 45.0)
        val x = cos(a).toFloat(); val y = sin(a).toFloat()
        seg(c, 0.5f + x * 0.3f, 0.5f + y * 0.3f, 0.5f + x * 0.4f, 0.5f + y * 0.4f)
    }
}

@Composable
fun ThemeIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawCircle(c, w * 0.36f, Offset(w * 0.5f, w * 0.5f), style = Stroke(w * 0.08f))
    drawArc(c, 90f, 180f, true, Offset(w * 0.14f, w * 0.14f), Size(w * 0.72f, w * 0.72f))
}

@Composable
fun GlobeIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawCircle(c, w * 0.38f, Offset(w * 0.5f, w * 0.5f), style = Stroke(w * 0.07f))
    drawOval(c, Offset(w * 0.32f, w * 0.12f), Size(w * 0.36f, w * 0.76f), style = Stroke(w * 0.07f))
    seg(c, 0.14f, 0.5f, 0.86f, 0.5f)
}

@Composable
fun OneHandIcon(c: Color, size: Dp) = Ico(size) { w ->
    drawRoundRect(c, Offset(w * 0.14f, w * 0.26f), Size(w * 0.72f, w * 0.5f), CornerRadius(w * 0.08f), style = Stroke(w * 0.08f))
    drawRoundRect(c, Offset(w * 0.44f, w * 0.36f), Size(w * 0.32f, w * 0.3f), CornerRadius(w * 0.05f))
}
