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

/** Köşesi kıvrık kâğıt şeklinde, türüne göre renkli dosya ikonu. */
@Composable
fun KindIcon(kind: Kind, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val left = w * 0.16f
        val right = w * 0.84f
        val top = h * 0.06f
        val bottom = h * 0.94f
        val r = w * 0.1f
        val fold = w * 0.22f
        val body = Path().apply {
            moveTo(left, top + r)
            quadraticBezierTo(left, top, left + r, top)
            lineTo(right - fold, top)
            lineTo(right, top + fold)
            lineTo(right, bottom - r)
            quadraticBezierTo(right, bottom, right - r, bottom)
            lineTo(left + r, bottom)
            quadraticBezierTo(left, bottom, left, bottom - r)
            close()
        }
        drawPath(body, kind.color)
        drawPath(
            Path().apply {
                moveTo(right - fold, top)
                lineTo(right - fold, top + fold * 0.8f)
                quadraticBezierTo(right - fold, top + fold, right - fold * 0.8f, top + fold)
                lineTo(right, top + fold)
                close()
            },
            Color.White.copy(alpha = 0.45f)
        )
        val white = Color.White
        val cx = w / 2
        val cy = h * 0.6f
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
                    drawRect(white, Offset(x, top + h * 0.1f + i * h * 0.09f), Size(g * 0.3f, h * 0.06f))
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
        val back = Color(0xFFF5A623)
        val front = Color(0xFFFFC23D)
        drawRoundRect(back, Offset(w * 0.06f, h * 0.16f), Size(w * 0.4f, h * 0.2f), CornerRadius(w * 0.06f))
        drawRoundRect(back, Offset(w * 0.06f, h * 0.24f), Size(w * 0.88f, h * 0.6f), CornerRadius(w * 0.08f))
        drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(w * 0.14f, h * 0.3f), Size(w * 0.72f, h * 0.14f), CornerRadius(w * 0.03f))
        drawRoundRect(front, Offset(w * 0.06f, h * 0.38f), Size(w * 0.88f, h * 0.46f), CornerRadius(w * 0.08f))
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
