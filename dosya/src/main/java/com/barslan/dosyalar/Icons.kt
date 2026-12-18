package com.barslan.dosyalar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp

/** Yuvarlak hatlı, pastel tonlu dosya türü simgesi. */
@Composable
fun KindIcon(kind: Kind, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val top = h * 0.04f
        // Yumuşak köşeli kare zemin, üstten açık alta koyu pastel geçiş
        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(lighten(kind.color, 0.25f), kind.color)),
            Offset(w * 0.04f, h * 0.04f), Size(w * 0.92f, h * 0.92f), CornerRadius(w * 0.3f))
        drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(w * 0.04f, h * 0.04f), Size(w * 0.92f, h * 0.4f), CornerRadius(w * 0.3f))
        val white = Color.White
        val cx = w / 2
        val cy = h * 0.52f
        val g = w * 0.17f
        val stroke = w * 0.065f
        when (kind) {
            Kind.DOC -> {
                drawLine(white, Offset(cx - g, cy - g * 0.45f), Offset(cx + g, cy - g * 0.45f), stroke, StrokeCap.Round)
                drawLine(white, Offset(cx - g, cy + g * 0.45f), Offset(cx + g * 0.3f, cy + g * 0.45f), stroke, StrokeCap.Round)
            }
            Kind.IMAGE -> {
                drawPath(Path().apply {
                    moveTo(cx - g * 1.1f, cy + g * 0.8f); lineTo(cx - g * 0.3f, cy - g * 0.3f)
                    lineTo(cx + g * 0.2f, cy + g * 0.3f); lineTo(cx + g * 0.5f, cy)
                    lineTo(cx + g * 1.1f, cy + g * 0.8f); close()
                }, white)
                drawCircle(white, g * 0.28f, Offset(cx + g * 0.55f, cy - g * 0.6f))
            }
            Kind.VIDEO -> drawPath(Path().apply {
                moveTo(cx - g * 0.6f, cy - g * 0.9f); lineTo(cx + g * 0.9f, cy)
                lineTo(cx - g * 0.6f, cy + g * 0.9f); close()
            }, white)
            Kind.MUSIC -> {
                drawCircle(white, g * 0.45f, Offset(cx - g * 0.3f, cy + g * 0.55f))
                drawLine(white, Offset(cx + g * 0.12f, cy + g * 0.55f), Offset(cx + g * 0.12f, cy - g * 0.9f), stroke)
                drawLine(white, Offset(cx + g * 0.12f, cy - g * 0.9f), Offset(cx + g * 0.8f, cy - g * 0.45f), stroke, StrokeCap.Round)
            }
            Kind.APK -> drawIntoCanvas {
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE
                    textSize = w * 0.2f
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                }
                it.nativeCanvas.drawText("APK", cx, cy + w * 0.07f, paint)
            }
            Kind.ARCHIVE -> {
                for (i in 0 until 4) {
                    val x = cx + if (i % 2 == 0) -g * 0.3f else 0f
                    drawRect(white, Offset(x, top + h * 0.08f + i * h * 0.08f), Size(g * 0.3f, h * 0.055f))
                }
                drawRoundRect(white, Offset(cx - g * 0.35f, cy + g * 0.2f), Size(g * 0.7f, g * 0.7f), CornerRadius(g * 0.15f))
            }
            Kind.OTHER -> for (i in -1..1) drawCircle(white, g * 0.18f, Offset(cx + i * g * 0.6f, cy))
        }
    }
}

@Composable
fun FolderIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Pastel mavi, yuvarlak hatlı klasör
        val back = Color(0xFF7FA8F5)
        val front = Color(0xFFA9C6FF)
        drawRoundRect(back, Offset(w * 0.06f, h * 0.14f), Size(w * 0.42f, h * 0.22f), CornerRadius(w * 0.12f))
        drawRoundRect(back, Offset(w * 0.06f, h * 0.22f), Size(w * 0.88f, h * 0.64f), CornerRadius(w * 0.16f))
        drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(w * 0.14f, h * 0.29f), Size(w * 0.72f, h * 0.14f), CornerRadius(w * 0.06f))
        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(front, back)), Offset(w * 0.06f, h * 0.37f), Size(w * 0.88f, h * 0.49f), CornerRadius(w * 0.16f))
        drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(w * 0.06f, h * 0.37f), Size(w * 0.88f, h * 0.12f), CornerRadius(w * 0.16f))
    }
}

@Composable
fun ClockIcon(color: Color, size: Dp, background: Color) {
    Canvas(Modifier.size(size)) {
        val c = center
        val r = this.size.minDimension * 0.45f
        drawCircle(color, r, c)
        drawLine(background, c, Offset(c.x, c.y - r * 0.6f), r * 0.18f, StrokeCap.Round)
        drawLine(background, c, Offset(c.x + r * 0.45f, c.y), r * 0.18f, StrokeCap.Round)
    }
}

@Composable
fun PhoneIcon(color: Color, size: Dp, background: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(color, Offset(w * 0.24f, h * 0.06f), Size(w * 0.52f, h * 0.88f), CornerRadius(w * 0.1f))
        drawLine(background, Offset(w * 0.42f, h * 0.82f), Offset(w * 0.58f, h * 0.82f), w * 0.06f, StrokeCap.Round)
    }
}

@Composable
fun SearchIcon(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, w * 0.3f, Offset(w * 0.42f, w * 0.42f), style = Stroke(w * 0.08f))
        drawLine(color, Offset(w * 0.64f, w * 0.64f), Offset(w * 0.88f, w * 0.88f), w * 0.09f, StrokeCap.Round)
    }
}


private fun lighten(c: Color, f: Float) = Color(c.red + (1 - c.red) * f, c.green + (1 - c.green) * f, c.blue + (1 - c.blue) * f, c.alpha)


@Composable
fun TrashIcon(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val st = Stroke(w * 0.075f, cap = StrokeCap.Round)
        fun l(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(w * x1, w * y1), Offset(w * x2, w * y2), w * 0.075f, StrokeCap.Round)
        l(0.16f, 0.26f, 0.84f, 0.26f); l(0.4f, 0.14f, 0.6f, 0.14f)
        drawPath(Path().apply { moveTo(w * 0.24f, w * 0.3f); lineTo(w * 0.3f, w * 0.86f); lineTo(w * 0.7f, w * 0.86f); lineTo(w * 0.76f, w * 0.3f) }, color, style = st)
        l(0.43f, 0.42f, 0.44f, 0.72f); l(0.57f, 0.42f, 0.56f, 0.72f)
    }
}

@Composable
fun RestoreIcon(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawArc(color, 200f, 290f, false, Offset(w * 0.18f, w * 0.18f), Size(w * 0.64f, w * 0.64f), style = Stroke(w * 0.075f, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.2f, w * 0.18f), Offset(w * 0.2f, w * 0.4f), w * 0.075f, StrokeCap.Round)
        drawLine(color, Offset(w * 0.2f, w * 0.4f), Offset(w * 0.42f, w * 0.4f), w * 0.075f, StrokeCap.Round)
    }
}


private fun androidx.compose.ui.graphics.drawscope.DrawScope.seg(c: Color, x1: Float, y1: Float, x2: Float, y2: Float) {
    val w = size.width
    drawLine(c, Offset(w * x1, w * y1), Offset(w * x2, w * y2), w * 0.08f, StrokeCap.Round)
}

@Composable
fun ShareIcon(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    seg(color, 0.26f, 0.46f, 0.26f, 0.84f); seg(color, 0.26f, 0.84f, 0.74f, 0.84f); seg(color, 0.74f, 0.84f, 0.74f, 0.46f)
    seg(color, 0.5f, 0.14f, 0.5f, 0.6f); seg(color, 0.34f, 0.3f, 0.5f, 0.14f); seg(color, 0.66f, 0.3f, 0.5f, 0.14f)
}

@Composable
fun CopyIcon(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width
    drawRoundRect(color, Offset(w * 0.34f, w * 0.34f), Size(w * 0.5f, w * 0.5f), CornerRadius(w * 0.1f), style = Stroke(w * 0.08f))
    seg(color, 0.18f, 0.64f, 0.18f, 0.24f); seg(color, 0.18f, 0.18f, 0.6f, 0.18f)
}

@Composable
fun MoveIcon(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    seg(color, 0.16f, 0.5f, 0.8f, 0.5f); seg(color, 0.6f, 0.3f, 0.8f, 0.5f); seg(color, 0.6f, 0.7f, 0.8f, 0.5f)
}

@Composable
fun PencilIcon(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    seg(color, 0.22f, 0.78f, 0.68f, 0.32f); seg(color, 0.68f, 0.32f, 0.8f, 0.44f); seg(color, 0.8f, 0.44f, 0.34f, 0.9f)
    seg(color, 0.22f, 0.78f, 0.2f, 0.9f); seg(color, 0.2f, 0.9f, 0.34f, 0.9f)
}

@Composable
fun CheckCircleIcon(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width
    drawCircle(color, w * 0.38f, Offset(w * 0.5f, w * 0.5f), style = Stroke(w * 0.08f))
    seg(color, 0.33f, 0.52f, 0.45f, 0.64f); seg(color, 0.45f, 0.64f, 0.68f, 0.38f)
}

@Composable
fun TvIcon(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    drawRoundRect(color, Offset(w * 0.08f, h * 0.18f), Size(w * 0.84f, h * 0.56f), CornerRadius(w * 0.08f), style = Stroke(w * 0.09f))
    drawLine(color, Offset(w * 0.32f, h * 0.88f), Offset(w * 0.68f, h * 0.88f), w * 0.09f, StrokeCap.Round)
}

@Composable
fun ArchiveIcon(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    seg(color, 0.22f, 0.2f, 0.78f, 0.2f); seg(color, 0.78f, 0.2f, 0.78f, 0.82f); seg(color, 0.78f, 0.82f, 0.22f, 0.82f); seg(color, 0.22f, 0.82f, 0.22f, 0.2f)
    seg(color, 0.5f, 0.2f, 0.5f, 0.34f); seg(color, 0.5f, 0.44f, 0.5f, 0.56f); seg(color, 0.5f, 0.66f, 0.5f, 0.74f)
}
