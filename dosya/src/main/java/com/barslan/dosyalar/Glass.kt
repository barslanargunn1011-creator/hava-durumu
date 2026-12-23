package com.barslan.dosyalar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Drive tarzı düz yüzey: koyu gri zemin, ince gölge, yuvarlak köşe. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), strong: Boolean = false, elevation: Dp = 10.dp): Modifier = this
    .shadow(elevation / 2, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.4f))
    .clip(shape)
    .background(if (strong) Color(0xFF3C4043) else Color(0xFF303134))

/** Cam yüzeylerin arkasındaki yumuşak renkli ışık lekeleri. */
@Composable
fun Aurora() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        fun blob(cx: Float, cy: Float, r: Float, c: Color) = drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
        blob(w * 0.1f, h * 0.1f, w * 0.75f, Color(0xFF7FA8F5).copy(alpha = 0.22f))
        blob(w * 0.95f, h * 0.5f, w * 0.8f, Color(0xFFFFB86B).copy(alpha = 0.14f))
        blob(w * 0.2f, h * 0.9f, w * 0.85f, Color(0xFFA99BFF).copy(alpha = 0.18f))
    }
}
