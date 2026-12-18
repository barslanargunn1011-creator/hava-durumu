package com.barslan.kisiler

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Uygulamanın kendi çizgi ikonları: hepsi aynı kalınlık ve ölçüde. */
enum class Glyph { PHONE, CHAT, MAIL, STAR, STAR_ON, CARD, BLOCK }

private fun DrawScope.p(points: Path.() -> Unit) = Path().apply(points)

@Composable
fun Icon(glyph: Glyph, color: Color, size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val stroke = Stroke(w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun x(v: Float) = v * w / 24f
        when (glyph) {
            Glyph.PHONE -> drawPath(p {
                moveTo(x(6.6f), x(10.8f)); cubicTo(x(8f), x(13.6f), x(10.4f), x(15.9f), x(13.2f), x(17.4f))
                lineTo(x(15.4f), x(15.2f)); cubicTo(x(15.7f), x(14.9f), x(16.1f), x(14.8f), x(16.4f), x(15f))
                cubicTo(x(17.5f), x(15.4f), x(18.7f), x(15.6f), x(20f), x(15.6f)); lineTo(x(20f), x(20f))
                cubicTo(x(11f), x(20f), x(4f), x(13f), x(4f), x(4f)); lineTo(x(8.4f), x(4f))
                cubicTo(x(8.4f), x(5.3f), x(8.6f), x(6.5f), x(9f), x(7.6f)); cubicTo(x(9.1f), x(7.9f), x(9f), x(8.3f), x(8.8f), x(8.6f)); close()
            }, color)
            Glyph.CHAT -> drawPath(p {
                moveTo(x(12f), x(4f)); cubicTo(x(6.9f), x(4f), x(3f), x(7.4f), x(3f), x(11.5f))
                cubicTo(x(3f), x(13.8f), x(4.2f), x(15.8f), x(6.2f), x(17.2f)); lineTo(x(5.6f), x(20.5f)); lineTo(x(9.2f), x(18.6f))
                cubicTo(x(10.1f), x(18.9f), x(11f), x(19f), x(12f), x(19f)); cubicTo(x(17.1f), x(19f), x(21f), x(15.6f), x(21f), x(11.5f))
                cubicTo(x(21f), x(7.4f), x(17.1f), x(4f), x(12f), x(4f)); close()
            }, color)
            Glyph.MAIL -> {
                drawRoundRect(color, Offset(x(3f), x(5.5f)), androidx.compose.ui.geometry.Size(x(18f), x(13f)),
                    androidx.compose.ui.geometry.CornerRadius(x(2.5f)), style = stroke)
                drawPath(p { moveTo(x(4f), x(7f)); lineTo(x(12f), x(12.6f)); lineTo(x(20f), x(7f)) }, color, style = stroke)
            }
            Glyph.STAR, Glyph.STAR_ON -> {
                val star = p {
                    val cx = x(12f); val cy = x(12.6f)
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) x(9.5f) else x(4.2f)
                        val a = Math.toRadians((-90 + i * 36).toDouble())
                        val px = cx + (r * Math.cos(a)).toFloat(); val py = cy + (r * Math.sin(a)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                if (glyph == Glyph.STAR_ON) drawPath(star, color) else drawPath(star, color, style = stroke)
            }
            Glyph.CARD -> {
                drawCircle(color, x(3.6f), Offset(x(12f), x(8.5f)), style = stroke)
                drawPath(p { moveTo(x(5f), x(20f)); cubicTo(x(5.5f), x(15.5f), x(8.5f), x(14f), x(12f), x(14f)); cubicTo(x(15.5f), x(14f), x(18.5f), x(15.5f), x(19f), x(20f)) }, color, style = stroke)
            }
            Glyph.BLOCK -> {
                drawCircle(color, x(8.5f), Offset(x(12f), x(12f)), style = stroke)
                drawLine(color, Offset(x(6f), x(6f)), Offset(x(18f), x(18f)), x(2f), StrokeCap.Round)
            }
        }
    }
}
