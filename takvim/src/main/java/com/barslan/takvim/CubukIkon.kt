package com.barslan.takvim

import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

/** Alt çubuğun dolgun ikonları: 0 ay, 1 hafta, 2 gün (bugünün sayısı), 3 maçlar, 4 ayarlar. [ust] takvim yaprağının üst şerididir. */
@Composable
fun CubukIkon(no: Int, renk: Color, ust: Color, boy: Dp) = Canvas(Modifier.size(boy).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
    val k = size.width / 24f; val sil = BlendMode.Clear
    fun o(x: Float, y: Float) = Offset(x * k, y * k)
    fun kutu(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color = renk, b: BlendMode = BlendMode.SrcOver) = drawRoundRect(c, o(x, y), Size(w * k, h * k), CornerRadius(r * k), blendMode = b)
    if (no < 3) {
        kutu(2.5f, 3.5f, 19f, 18f, 5f)
        drawRect(ust, o(2.5f, 3.5f), Size(19 * k, 4.9f * k), blendMode = BlendMode.SrcAtop)
        drawRect(Color.Black, o(2f, 8.4f), Size(20 * k, 1.3f * k), blendMode = sil)
        // Üstteki iki halka
        for (x in listOf(7.6f, 16.4f)) { drawLine(Color.Black, o(x, 2.6f), o(x, 5.2f), 4.2f * k, StrokeCap.Round, blendMode = sil); drawLine(ust, o(x, 2.4f), o(x, 5f), 2f * k, StrokeCap.Round) }
        when (no) {
            0 -> for (y in listOf(13.1f, 17.6f)) for (x in listOf(7.4f, 12f, 16.6f)) drawCircle(Color.Black, 1.25f * k, o(x, y), blendMode = sil)
            1 -> for (x in listOf(6.1f, 10.9f, 15.7f)) kutu(x, 12f, 2.2f, 7f, 1.1f, Color.Black, sil)
            else -> drawContext.canvas.nativeCanvas.drawText("${LocalDate.now().dayOfMonth}", 12 * k, 19.3f * k, Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 10.6f * k; typeface = Typeface.create(Typeface.DEFAULT, 800, false); xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        }
    } else if (no == 3) {
        drawCircle(renk, 9.8f * k, o(12f, 12f))
        fun n(a: Int, r: Float) = Math.toRadians(a * 72.0 - 90).let { o(12f + r * cos(it).toFloat(), 12f + r * sin(it).toFloat()) }
        val p = Path().apply { for (a in 0..4) n(a, 4f).let { if (a == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() }
        drawPath(p, Color.Black, blendMode = sil); drawPath(p, Color.Black, style = Stroke(.8f * k, join = StrokeJoin.Round), blendMode = sil)
        for (a in 0..4) { drawLine(Color.Black, n(a, 4f), n(a, 7.4f), 1.5f * k, StrokeCap.Round, blendMode = sil)
            // Kenardaki yarım beşgenler
            drawCircle(Color.Black, 2.5f * k, n(a, 10.2f), blendMode = sil) }
        drawCircle(renk, 9.2f * k, o(12f, 12f), style = Stroke(1.3f * k))
    } else {
        for (i in 0..7) { val a = Math.toRadians(i * 45.0); drawLine(renk, o(12f, 12f), o(12f + 8.3f * cos(a).toFloat(), 12f + 8.3f * sin(a).toFloat()), 4.3f * k, StrokeCap.Round) }
        drawCircle(renk, 7.6f * k, o(12f, 12f)); drawCircle(Color.Black, 3.3f * k, o(12f, 12f), blendMode = sil)
    }
}
