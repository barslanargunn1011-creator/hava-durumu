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
    val bg = if (dark) Color(0xFF0E1015) else Color(0xFFF3F4F7)
    val card = if (dark) Color(0xFF191C24) else Color.White
    val ink = if (dark) Color(0xFFF2F4F8) else Color(0xFF14161C)
    val muted = if (dark) Color(0xFF9AA1AE) else Color(0xFF6B7280)
    val line = if (dark) Color(0x14FFFFFF) else Color(0x12000000)
    val accent = if (dark) Color(0xFF8AB4FF) else Color(0xFF2563EB)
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
fun Modifier.glass(p: Pal, shape: Shape = RoundedCornerShape(22.dp)): Modifier = this
    .clip(shape)
    .background(p.card)
    .border(1.dp, p.line, shape)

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
    // Tek ve silik bir vurgu: arka plan sade kalsın diye yalnızca üst köşede
    val w = size.width; val h = size.height
    val merkez = Offset(w * 0.95f, h * 0.02f)
    drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = if (p.dark) 0.10f else 0.07f), Color.Transparent), merkez, w * 0.8f), w * 0.8f, merkez)
}

/** Uygulama simgesinin üstündeki ince cam kenarı. */
fun Modifier.iconEdge(shape: Shape): Modifier = this.clip(shape)
    .border(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.10f))), shape)
