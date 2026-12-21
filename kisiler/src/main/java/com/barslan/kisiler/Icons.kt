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
enum class Glyph { PHONE, CHAT, MAIL, STAR, STAR_ON, CARD, BLOCK, VIDEO }

private fun DrawScope.p(points: Path.() -> Unit) = Path().apply(points)

/** Eski Glyph adlarını ortak çizgi ikon setine (LineIcons.kt) yönlendirir; dolu ikon yok, hepsi aynı çizgi stilinde. */
@Composable
fun Icon(glyph: Glyph, color: Color, size: Dp = 26.dp) = LineIcon(when (glyph) {
    Glyph.PHONE -> Line.PHONE; Glyph.CHAT -> Line.CHAT; Glyph.MAIL -> Line.MAIL; Glyph.STAR -> Line.STAR
    Glyph.STAR_ON -> Line.STAR_ON; Glyph.CARD -> Line.PERSON; Glyph.BLOCK -> Line.BLOCK; Glyph.VIDEO -> Line.VIDEO
}, color, size)
