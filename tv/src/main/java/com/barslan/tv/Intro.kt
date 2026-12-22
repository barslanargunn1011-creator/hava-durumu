package com.barslan.tv

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Açılış: iki yıldız buluşur, küçük yıldız aralarına iner. TV her yeniden başladığında bir kez. */
object Intro {
    var showing by mutableStateOf(false)

    fun maybeShow(ctx: Context) {
        val boot = Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val p = ctx.getSharedPreferences("intro", Context.MODE_PRIVATE)
        if (p.getInt("boot", -1) == boot) return
        p.edit().putInt("boot", boot).apply()
        showing = true
    }
}

private const val LENGTH = 3.9f

/** [t] saniyesinde [from]..[to] aralığının ne kadarı geçti; sona doğru yavaşlar. */
private fun part(t: Float, from: Float, to: Float): Float = 1f - (1f - ((t - from) / (to - from)).coerceIn(0f, 1f)).pow(3)

private fun DrawScope.star(c: Offset, r: Float, color: Color, alpha: Float, turn: Float) {
    if (alpha <= 0f || r <= 0f) return
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.45f * alpha), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
    val q = r * 0.16f
    val path = Path().apply {
        moveTo(c.x, c.y - r)
        quadraticTo(c.x + q, c.y - q, c.x + r, c.y)
        quadraticTo(c.x + q, c.y + q, c.x, c.y + r)
        quadraticTo(c.x - q, c.y + q, c.x - r, c.y)
        quadraticTo(c.x - q, c.y - q, c.x, c.y - r)
        close()
    }
    rotate(turn, c) { drawPath(path, color.copy(alpha = alpha)) }
}

@Composable
fun IntroScreen(name: String) {
    var t by remember { mutableFloatStateOf(0f) }
    val sky = remember { val r = Random(11); List(70) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    LaunchedEffect(Unit) {
        // Süre kare saatinden: TV yavaşsa kare atlar ama uzamaz.
        val start = withFrameNanos { it }
        while (t < LENGTH) t = withFrameNanos { (it - start) / 1e9f }
        Intro.showing = false
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - part(t, LENGTH - 0.6f, LENGTH) }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF0C1640), Color(0xFF2B45B0), Color(0xFF7CC4FF)), Offset.Zero, Offset(size.width * 0.7f, size.height * 1.15f)))
            sky.forEach { (x, y, k) ->
                drawCircle(Color.White.copy(alpha = (0.25f + 0.35f * sin(t * (1.5f + k * 2f) + k * 9f)).coerceIn(0f, 1f) * part(t, 0f, 0.8f)), 1f + k * 2f, Offset(x * size.width, y * size.height * 0.75f))
            }
            listOf(0.80f to 0.12f, 0.89f to 0.16f).forEach { (y, a) ->
                val top = size.height * (y + 0.12f * (1f - part(t, 0f, 1.2f)))
                drawPath(Path().apply {
                    moveTo(0f, top + size.height * 0.07f)
                    quadraticTo(size.width / 2, top - size.height * 0.07f, size.width, top + size.height * 0.07f)
                    lineTo(size.width, size.height); lineTo(0f, size.height); close()
                }, Color.White.copy(alpha = a))
            }
            val u = size.height / 100f
            val c = Offset(size.width / 2, size.height * 0.33f)
            val meet = part(t, 0.1f, 1.2f)
            fun from(x: Float, y: Float, end: Offset) = Offset(x + (end.x - x) * meet, y + (end.y - y) * meet)
            star(from(-20f * u, 60f * u, c + Offset(-10f * u, -2f * u)), 13f * u, Color.White, meet, -120f * (1f - meet))
            star(from(size.width + 20f * u, 10f * u, c + Offset(13f * u, -6f * u)), 10f * u, Color.White, meet, 120f * (1f - meet))
            // Küçük yıldız biraz büyüyüp yerine oturur.
            val land = part(t, 0.95f, 1.6f)
            val pop = 1f + 0.35f * sin(land * Math.PI.toFloat())
            star(c + Offset(4f * u, 13.5f * u - 45f * u * (1f - land)), 7f * u * pop, Color(0xFFFFE08A), land, 90f * (1f - land))
        }
        Column(Modifier.align(Alignment.Center).padding(top = 150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val a = part(t, 1.45f, 2.0f)
            Text("BuGök", Modifier.offset(y = (18 * (1f - a)).dp).alpha(a), fontSize = 58.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            val b = part(t, 1.9f, 2.4f)
            Text(if (name.isBlank()) "Buradasın" else "Buradasın, $name", Modifier.offset(y = (12 * (1f - b)).dp).alpha(b), fontSize = 24.sp, color = Color.White)
        }
    }
}
