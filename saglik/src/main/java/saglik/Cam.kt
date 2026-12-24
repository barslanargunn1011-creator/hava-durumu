package com.barslan.saglik

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Galeri'deki "Soft Light Glass" yüzeyi, daire biçiminde.
fun Modifier.camIkon(): Modifier = this
    .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.6f))
    .clip(CircleShape)
    .background(Color(0xB31B1B21))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.02f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.08f))), CircleShape)
    .padding(3.dp)

// Metin sembollerinin yerine çizilen ikonlar.
@Composable
fun Glif(tur: String, renk: Color, boyut: Dp, modifier: Modifier = Modifier, cam: Boolean = true) {
    Canvas(if (cam) modifier.size(boyut).camIkon() else modifier.size(boyut)) {
        val k = this.size.width / 24f
        val w = 2f * k
        val st = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun o(x: Float, y: Float) = Offset(x * k, y * k)
        fun ln(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(renk, o(x1, y1), o(x2, y2), w, StrokeCap.Round)
        fun pt(x: Float, y: Float, r: Float) = drawCircle(renk, r * k, o(x, y))
        fun Path.m(x: Float, y: Float) = moveTo(x * k, y * k)
        fun Path.l(x: Float, y: Float) = lineTo(x * k, y * k)
        fun pl(b: Path.() -> Unit) = drawPath(Path().apply(b), renk, style = st)
        when (tur) {
            "sol" -> pl { m(15f, 5f); l(8f, 12f); l(15f, 19f) }
            "sag" -> pl { m(9f, 5f); l(16f, 12f); l(9f, 19f) }
            "eksi" -> ln(5f, 12f, 19f, 12f)
            "arti" -> { ln(5f, 12f, 19f, 12f); ln(12f, 5f, 12f, 19f) }
            "tik" -> pl { m(5f, 12.5f); l(10f, 17.5f); l(19f, 7f) }
            "uc_nokta" -> { pt(5f, 12f, 2f); pt(12f, 12f, 2f); pt(19f, 12f, 2f) }
            "nota" -> { ln(10f, 18f, 10f, 6f); ln(10f, 6f, 19f, 4f); pt(7.5f, 18f, 3f); pt(16.5f, 16f, 3f) }
            "oynat" -> drawPath(Path().apply { moveTo(8f * k, 5f * k); lineTo(19f * k, 12f * k); lineTo(8f * k, 19f * k); close() }, renk)
            "ara" -> { drawCircle(renk, 6.5f * k, o(10.5f, 10.5f), style = st); ln(15.3f, 15.3f, 20f, 20f) }
            "karistir" -> { pl { m(3f, 7f); l(8f, 7f); l(16f, 17f); l(21f, 17f) }; pl { m(3f, 17f); l(8f, 17f); l(16f, 7f); l(21f, 7f) } }
            else -> {}
        }
    }
}
