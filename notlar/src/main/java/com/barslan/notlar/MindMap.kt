package com.barslan.notlar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val INK_N = Color(0xFF1C1B1A)
val MUTED_N = Color(0xFF8C8A85)
val ACCENT_N = Color(0xFFF2A516)

/** Açık temalı buzlu cam: yarı saydam beyaz, üstten ışık, parlak kenar ve yumuşak gölge. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), elevation: Dp = 8.dp, strong: Boolean = false): Modifier = this
    .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, ambientColor = Color(0x22000000), spotColor = Color(0x33000000)) else Modifier)
    .clip(shape)
    .background(Color.White.copy(alpha = if (strong) 0.9f else 0.62f))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.06f))), shape)

/** Krem zeminde yumuşak pastel ışık bulutları. */
@Composable
fun Aurora() = Canvas(Modifier.fillMaxSize()) {
    drawRect(Color(0xFFF6F3EC))
    fun blob(c: Color, x: Float, y: Float, r: Float) {
        val center = Offset(size.width * x, size.height * y)
        drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), center, size.width * r), size.width * r, center)
    }
    blob(Color(0x77FFD79A), 0.05f, 0.05f, 0.85f)
    blob(Color(0x5590E0C8), 1.0f, 0.45f, 0.75f)
    blob(Color(0x55C7B8FF), 0.15f, 1.0f, 0.85f)
}

private val BRANCH = listOf(Color(0xFFF2A516), Color(0xFF4E9BFF), Color(0xFF34C38F), Color(0xFFFF6F91), Color(0xFF9B7BFF), Color(0xFF2EC4B6), Color(0xFFFF8A4C), Color(0xFF6C8CA5))

/** Zihin haritası: ortada konu, çevresinde dallar ve yapraklar. İki parmakla yakınlaştır, sürükleyerek gez. */
@Composable
fun MindMapScreen(map: MindNode, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val measurer = rememberTextMeasurer()
    var zoom by remember { mutableFloatStateOf(0.85f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize()) {
        Aurora()
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
            detectTransformGestures { _, p, z, _ -> zoom = (zoom * z).coerceIn(0.3f, 3f); pan += p }
        }) {
            val n = map.children.size.coerceAtLeast(1)
            val r1 = 300f
            val r2 = 560f
            fun node(text: String, at: Offset, fill: Color, ink: Color, bold: Boolean, maxW: Int) {
                val layout = measurer.measure(text, TextStyle(color = ink, fontSize = if (bold) 17.sp else 13.sp,
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium), constraints = Constraints(maxWidth = maxW), maxLines = 3)
                val w = layout.size.width + 36f
                val h = layout.size.height + 22f
                val tl = Offset(at.x - w / 2, at.y - h / 2)
                drawRoundRect(Color(0x22000000), tl + Offset(0f, 6f), Size(w, h), CornerRadius(h / 2))
                drawRoundRect(fill, tl, Size(w, h), CornerRadius(h / 2))
                drawRoundRect(Color.White.copy(alpha = 0.9f), tl, Size(w, h), CornerRadius(h / 2), style = Stroke(2f))
                drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f))
            }
            translate(size.width / 2 + pan.x, size.height / 2 + pan.y) {
                scale(zoom, pivot = Offset.Zero) {
                    val spots = map.children.mapIndexed { i, _ ->
                        val a = 2 * PI * i / n - PI / 2
                        Offset((cos(a) * r1).toFloat(), (sin(a) * r1).toFloat()) to a
                    }
                    // Önce bağlantı çizgileri
                    map.children.forEachIndexed { i, b ->
                        val (p, a) = spots[i]
                        val color = BRANCH[i % BRANCH.size]
                        drawPath(Path().apply { moveTo(0f, 0f); quadraticTo(p.x * 0.5f, p.y * 0.1f, p.x, p.y) }, color.copy(alpha = 0.7f), style = Stroke(6f))
                        val m = b.children.size
                        b.children.forEachIndexed { j, _ ->
                            val spread = (PI / n).coerceAtMost(0.9)
                            val la = a + if (m == 1) 0.0 else spread * (j / (m - 1.0) - 0.5)
                            val q = Offset((cos(la) * r2).toFloat(), (sin(la) * r2).toFloat())
                            drawLine(color.copy(alpha = 0.45f), p, q, 3f)
                        }
                    }
                    // Sonra düğümler
                    map.children.forEachIndexed { i, b ->
                        val (p, a) = spots[i]
                        val color = BRANCH[i % BRANCH.size]
                        val m = b.children.size
                        b.children.forEachIndexed { j, leaf ->
                            val spread = (PI / n).coerceAtMost(0.9)
                            val la = a + if (m == 1) 0.0 else spread * (j / (m - 1.0) - 0.5)
                            val q = Offset((cos(la) * r2).toFloat(), (sin(la) * r2).toFloat())
                            node(leaf.text, q, Color.White.copy(alpha = 0.92f), INK_N, false, 300)
                        }
                        node(b.text, p, color.copy(alpha = 0.92f), Color.White, true, 320)
                    }
                    node(map.text, Offset.Zero, INK_N, Color.White, true, 380)
                }
            }
        }
        Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).glass(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) { Text("‹", fontSize = 28.sp, color = INK_N) }
            Text("Zihin haritası", Modifier.padding(start = 12.dp).glass(RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 9.dp),
                color = INK_N, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("Ortala", Modifier.glass(RoundedCornerShape(22.dp)).clickable { zoom = 0.85f; pan = Offset.Zero }.padding(horizontal = 16.dp, vertical = 9.dp),
                color = INK_N, fontSize = 14.sp)
        }
        if (map.children.isEmpty()) Text("Harita için notta biraz daha metin olmalı.", Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(24.dp)
            .glass().padding(16.dp), color = MUTED_N)
    }
}
