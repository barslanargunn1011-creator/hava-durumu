package com.barslan.magaza

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState

/** HyperOS 4 "Soft Light Glass" renkleri. */
class Pal(val dark: Boolean) {
    val bg = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val card = if (dark) Color(0xFF1C1C22) else Color.White
    val ink = if (dark) Color(0xFFF2F4F8) else Color(0xFF14161C)
    val muted = if (dark) Color(0xFF9AA1AE) else Color(0xFF6B7280)
    val line = if (dark) Color(0x0FFFFFFF) else Color(0x14000000)
    val accent = if (dark) Color(0xFF4D8DFF) else Color(0xFF2563EB)
    /** Dolu düğme (Yükle / Güncelle). */
    val fill = Color(0xFF2B6FEA)
    val good = if (dark) Color(0xFF5FD98A) else Color(0xFF1B8A45)
    val bad = if (dark) Color(0xFFFF7A70) else Color(0xFFD3302A)
    val glassTop = if (dark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.74f)
    val glassBottom = if (dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.48f)
    val edgeTop = if (dark) Color.White.copy(alpha = 0.30f) else Color.White
    val edgeBottom = if (dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.45f)
}

/** Şeffaf cam panel: arkadaki ışık görünür, üstten ışık alır, kenarı ince parlar. */
fun Modifier.glass(p: Pal, shape: Shape = RoundedCornerShape(28.dp)): Modifier = this
    .clip(shape)
    .background(p.card)
    .border(1.dp, p.line, shape)

/** Üst ve alt çubuklar: düz zemin, bulanıklık yok. */
fun Modifier.frost(p: Pal, state: HazeState, shape: Shape, border: Boolean = true): Modifier = this
    .clip(shape)
    .background(p.bg)
    .then(if (border) Modifier.border(1.dp, p.line, shape) else Modifier)

/** Düz arka plan. */
@Composable
fun Aurora(p: Pal) = Canvas(Modifier.fillMaxSize()) { drawRect(p.bg) }

/** Uygulama simgesi: düz köşe, ek kenar yok. */
fun Modifier.iconEdge(shape: Shape): Modifier = this.clip(shape)
