package com.barslan.magaza

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** HyperOS 4 "Soft Light Glass" renkleri. */
class Pal(val dark: Boolean) {
    val bg = if (dark) Color(0xFF0B0D14) else Color(0xFFEFF3FB)
    val ink = if (dark) Color.White else Color(0xFF12151C)
    val muted = if (dark) Color(0xFFA3AAB8) else Color(0xFF5B6473)
    val line = if (dark) Color(0x1FFFFFFF) else Color(0x14101828)
    val accent = if (dark) Color(0xFF7DB0FF) else Color(0xFF1F63E0)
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
fun Modifier.glass(p: Pal, shape: Shape = RoundedCornerShape(26.dp)): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(p.glassTop, p.glassBottom)))
    .border(1.dp, Brush.verticalGradient(listOf(p.edgeTop, p.edgeBottom)), shape)

/** Donuk cam: altından kayan içeriği gerçekten bulanıklaştırır (eski Android'de yarı saydam renge düşer). */
fun Modifier.frost(p: Pal, state: HazeState, shape: Shape, border: Boolean = true): Modifier = this
    .clip(shape)
    .hazeEffect(state) {
        backgroundColor = p.bg
        tints = listOf(HazeTint(p.bg.copy(alpha = if (p.dark) 0.45f else 0.50f)))
        fallbackTint = HazeTint(p.bg.copy(alpha = 0.93f))
        blurRadius = 26.dp
        noiseFactor = 0.04f
    }
    .then(if (border) Modifier
        .background(Brush.verticalGradient(listOf(p.glassBottom, Color.Transparent)))
        .border(1.dp, Brush.verticalGradient(listOf(p.edgeTop, p.edgeBottom)), shape) else Modifier)

/** Camların arkasındaki yumuşak ışık. */
@Composable
fun Aurora(p: Pal) = Canvas(Modifier.fillMaxSize()) {
    drawRect(p.bg)
    val w = size.width; val h = size.height; val k = if (p.dark) 0.9f else 1f
    fun blob(x: Float, y: Float, r: Float, c: Color, a: Float) = Offset(w * x, h * y).let {
        drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a * k), Color.Transparent), it, w * r), w * r, it)
    }
    blob(0.0f, 0.06f, 0.95f, Color(0xFF5B9BFF), 0.40f)
    blob(1.05f, 0.30f, 0.90f, Color(0xFF9B7BFF), 0.34f)
    blob(0.0f, 0.62f, 0.90f, Color(0xFF4FC3D9), 0.24f)
    blob(1.0f, 0.95f, 0.95f, Color(0xFF6D8BFF), 0.32f)
}

/** Uygulama simgesinin üstündeki ince cam kenarı. */
fun Modifier.iconEdge(shape: Shape): Modifier = this.clip(shape)
    .border(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.10f))), shape)
