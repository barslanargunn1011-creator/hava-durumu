package com.barslan.magaza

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
import androidx.compose.ui.unit.Dp

/** Yalnızca Store'un alt menüsü için çizilen simgeler (paylaşılan LineIcons'a dokunmaz). */
enum class Nav { IZGARA, ARA, INDIRME }

@Composable
fun NavIkon(tur: Nav, renk: Color, boyut: Dp) = Canvas(Modifier.size(boyut)) {
    val s = this.size.width / 24f
    val kalin = 2.4f * s
    when (tur) {
        Nav.IZGARA -> {
            val r = CornerRadius(3f * s)
            listOf(Offset(3f * s, 3f * s), Offset(13f * s, 3f * s), Offset(3f * s, 13f * s), Offset(13f * s, 13f * s))
                .forEach { drawRoundRect(renk, it, Size(8f * s, 8f * s), r) }
        }
        Nav.ARA -> {
            drawCircle(renk, 6.5f * s, Offset(10.5f * s, 10.5f * s), style = Stroke(kalin))
            drawLine(renk, Offset(15.5f * s, 15.5f * s), Offset(21f * s, 21f * s), kalin, StrokeCap.Round)
        }
        Nav.INDIRME -> {
            drawLine(renk, Offset(12f * s, 3f * s), Offset(12f * s, 15f * s), kalin, StrokeCap.Round)
            val ok = Path().apply { moveTo(6.5f * s, 10.5f * s); lineTo(12f * s, 16f * s); lineTo(17.5f * s, 10.5f * s) }
            drawPath(ok, renk, style = Stroke(kalin, cap = StrokeCap.Round))
            drawLine(renk, Offset(4f * s, 20.5f * s), Offset(20f * s, 20.5f * s), kalin, StrokeCap.Round)
        }
    }
}
