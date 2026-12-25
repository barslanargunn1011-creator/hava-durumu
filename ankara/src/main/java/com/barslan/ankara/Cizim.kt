package com.barslan.ankara

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** Uygulamanın kendi araç çizimleri; işletmelerin logoları kullanılmaz. */
val Tur.c get() = Color(renk)
private val CAM = Color(0xFF1B2540)
private val CAM2 = Color(0xFF3D4F7C)
private val BEYAZ = Color(0xFFFBFCFF)

/** Yandan görünüş, 100x30 birim; sağa bakar. */
fun DrawScope.aracYan(t: Tur) {
    val k = size.width / 100f
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, b: Brush) = drawRoundRect(b, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k))
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) = rr(x, y, w, h, r, SolidColor(c))
    val cam = Brush.verticalGradient(listOf(CAM2, CAM), 5 * k, 15 * k)
    drawOval(Color(0x26000000), Offset(3 * k, 27 * k), Size(94 * k, 3 * k))
    if (t == Tur.OTOBUS) {
        rr(2f, 2f, 96f, 23f, 4f, BEYAZ); rr(20f, .6f, 26f, 2.4f, 1f, Color(0xFFD4DAE6))
        rr(2f, 16f, 96f, 9f, 3f, t.c); drawRect(t.c, Offset(2 * k, 16 * k), Size(96 * k, 4 * k))
        for (i in 0..4) rr(5f + i * 14.6f, 5f, 13.2f, 9.5f, 1.4f, cam)
        rr(79f, 5f, 17f, 11f, 2.4f, cam)
        rr(48.6f, 5f, 13.6f, 18.6f, 1.2f, CAM); drawLine(BEYAZ, Offset(55.4f * k, 5 * k), Offset(55.4f * k, 23.4f * k), .8f * k)
        rr(94.6f, 18.5f, 3f, 2.6f, 1f, Color(0xFFFFD75E)); rr(2f, 18.5f, 1.6f, 3f, .6f, Color(0xFF8E0F26))
        for (x in listOf(20f, 77f)) { drawCircle(Color(0xFF20242E), 4.6f * k, Offset(x * k, 25 * k)); drawCircle(Color(0xFFC5CCDA), 2.2f * k, Offset(x * k, 25 * k)) }
    } else {
        val g = Path().apply { moveTo(2 * k, 3 * k); lineTo(80 * k, 3 * k); cubicTo(91 * k, 3 * k, 97 * k, 13 * k, 98 * k, 21 * k); quadraticTo(98 * k, 25 * k, 94 * k, 25 * k); lineTo(2 * k, 25 * k); close() }
        drawPath(g, BEYAZ)
        rr(2f, 17.5f, 95.4f, 3.6f, 0f, t.c)
        for (i in 0..4) rr(5f + i * 14.4f, 6f, 11.6f, 8.6f, 1.6f, cam)
        val on = Path().apply { moveTo(80 * k, 6 * k); lineTo(82 * k, 6 * k); cubicTo(88 * k, 6.6f * k, 92 * k, 11 * k, 93.6f * k, 15 * k); lineTo(80 * k, 15 * k); close() }
        drawPath(on, cam)
        rr(32.6f, 5.4f, 1f, 19f, .4f, Color(0xFFC5CCDA)); rr(61.4f, 5.4f, 1f, 19f, .4f, Color(0xFFC5CCDA))
        rr(2f, 25f, 92f, 1.8f, .8f, Color(0xFF596074)); rr(94f, 21.6f, 3f, 1.6f, .8f, Color(0xFFFFD75E))
    }
}

/** Önden görünüş, 24x24 birim. */
fun DrawScope.aracOn(t: Tur, govde: Color = t.c, cam: Color = Color.White) {
    val k = min(size.width, size.height) / 24f
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) = drawRoundRect(c, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k))
    when (t) {
        Tur.OTOBUS -> { rr(4f, 3f, 16f, 16f, 3.2f, govde); rr(5.4f, 17f, 3.2f, 4f, 1f, govde); rr(15.4f, 17f, 3.2f, 4f, 1f, govde); rr(2.2f, 8f, 1.3f, 4.4f, .6f, govde); rr(20.5f, 8f, 1.3f, 4.4f, .6f, govde); rr(6f, 6.6f, 12f, 6.4f, 1.4f, cam); rr(9f, 4.4f, 6f, 1.1f, .5f, cam) }
        else -> {
            rr(4.6f, 2.6f, 14.8f, 16f, if (t == Tur.METRO) 4f else if (t == Tur.ANKARAY) 6f else 7.2f, govde); rr(4.6f, 12f, 14.8f, 6.6f, 2.4f, govde)
            drawLine(govde, Offset(8 * k, 18.4f * k), Offset(5.8f * k, 21.6f * k), 1.6f * k, StrokeCap.Round); drawLine(govde, Offset(16 * k, 18.4f * k), Offset(18.2f * k, 21.6f * k), 1.6f * k, StrokeCap.Round)
            rr(7f, 6f, 10f, 6.6f, 2.4f, cam)
        }
    }
    drawCircle(cam, 1.1f * k, Offset(8 * k, 15.8f * k)); drawCircle(cam, 1.1f * k, Offset(16 * k, 15.8f * k))
}

@Composable
fun AracResmi(t: Tur, modifier: Modifier = Modifier) = Canvas(modifier.aspectRatio(100f / 30f)) { aracYan(t) }

/** Liste satırlarındaki tür simgesi. */
@Composable
fun TurSimge(t: Tur, boy: Dp = 42.dp, secili: Boolean = false) = Box(
    Modifier.size(boy).clip(CircleShape).background(if (secili) t.c else t.c.copy(alpha = 0.15f)), contentAlignment = Alignment.Center
) { Canvas(Modifier.size(boy * 0.58f)) { if (secili) aracOn(t, Color.White, t.c) else aracOn(t, cam = if (t.c.luminance() > .5f) Color.Black else Color.White) } }

private fun resim(w: Int, h: Int, d: Density, dpi: Int, ciz: DrawScope.() -> Unit): Bitmap {
    val i = ImageBitmap(w, h)
    CanvasDrawScope().draw(d, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(i), Size(w.toFloat(), h.toFloat()), ciz)
    return i.asAndroidBitmap().also { it.density = dpi }
}

/** Harita iğnesi: ucu aşağıda. */
fun igne(t: Tur, buyuk: Boolean, d: Density, dpi: Int): Bitmap {
    val w = ((if (buyuk) 42 else 30) * d.density).toInt(); val h = (w * 1.28f).toInt()
    return resim(w, h, d, dpi) {
        val r = w * .46f; val o = Offset(w / 2f, r + w * .03f)
        val uc = Path().apply { moveTo(o.x - r * .72f, o.y + r * .62f); lineTo(o.x, h * .985f); lineTo(o.x + r * .72f, o.y + r * .62f); close() }
        drawCircle(Color(0x33000000), r * 1.06f, o + Offset(0f, w * .02f)); drawPath(uc, t.c); drawCircle(t.c, r, o); drawCircle(Color.White, r * .78f, o)
        val b = r * 1.12f
        translate(o.x - b / 2, o.y - b / 2) { val alt = this; CanvasDrawScope().draw(alt, LayoutDirection.Ltr, drawContext.canvas, Size(b, b)) { aracOn(t) } }
    }
}

/** Kuşbakışı otobüs; ön tarafı yukarıda. */
fun kusbakisi(t: Tur, d: Density, dpi: Int): Bitmap = resim((14 * d.density).toInt(), (34 * d.density).toInt(), d, dpi) {
    val w = size.width; val h = size.height
    drawRoundRect(Color(0x40000000), Offset(0f, 0f), size, CornerRadius(w * .3f))
    drawRoundRect(t.c, Offset(w * .08f, h * .03f), Size(w * .84f, h * .94f), CornerRadius(w * .26f))
    drawRoundRect(Color.White, Offset(w * .2f, h * .16f), Size(w * .6f, h * .74f), CornerRadius(w * .14f))
    drawRoundRect(CAM, Offset(w * .16f, h * .06f), Size(w * .68f, h * .09f), CornerRadius(w * .1f))
    drawRoundRect(Color(0xFFCDD4E2), Offset(w * .3f, h * .3f), Size(w * .4f, h * .14f), CornerRadius(w * .06f)); drawRoundRect(Color(0xFFCDD4E2), Offset(w * .3f, h * .6f), Size(w * .4f, h * .14f), CornerRadius(w * .06f))
}

fun noktaResmi(c: Color, buyuk: Boolean, d: Density, dpi: Int): Bitmap = ((if (buyuk) 24 else 13) * d.density).toInt().let { b ->
    resim(b, b, d, dpi) { drawCircle(Color(0x33000000), b / 2f); drawCircle(Color.White, b * .46f); drawCircle(c, b * (if (buyuk) .33f else .3f)) }
}
