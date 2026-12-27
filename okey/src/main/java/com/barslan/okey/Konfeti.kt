package com.barslan.okey

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val KONFETI = listOf(0xFFFFC83D, 0xFFFF5A5F, 0xFF4FC3F7, 0xFF7ED957, 0xFFBA8CFF, 0xFFFF9F43, 0xFFFFFFFF).map { Color(it) }

/** Ekran yüksekliğine göre ölçülü tek kâğıt: çıkış yeri, hız, dönüş. Konum süreden hesaplanır. */
private class Kagit(r: Random, val x0: Float, val y0: Float, aci: Float, hiz: Float, val gec: Float) {
    val vx = cos(aci) * hiz; val vy = sin(aci) * hiz
    val en = .012f + r.nextFloat() * .014f; val boy = en * (if (r.nextInt(3) == 0) 1f else 1.7f); val yuvarlak = r.nextInt(5) == 0
    val don = r.nextFloat() * 360; val donHiz = (r.nextFloat() - .5f) * 700; val cevir = 5 + r.nextFloat() * 9; val sal = r.nextFloat() * 6.28f; val renk = KONFETI[r.nextInt(KONFETI.size)]
}

/** Konfeti patlaması. [buyuk]: oyun kazanıldı (iki köşeden üç dalga), değilse el bitti (ortadan tek patlama). Dokunuşları engellemez. */
@Composable
fun Konfeti(buyuk: Boolean) {
    val sure = if (buyuk) 6.5f else 3f
    val l = remember(buyuk) { val r = Random(System.nanoTime()); val pi = Math.PI.toFloat()
        if (buyuk) List(330) { i -> val sol = i % 2 == 0; val a = pi * (.18f + r.nextFloat() * .27f); Kagit(r, if (sol) 0f else 1f, 1.02f, if (sol) -a else a - pi, 1.5f + r.nextFloat() * 1.7f, i % 3 * .65f + r.nextFloat() * .12f) }
        else List(90) { Kagit(r, .5f, .42f, r.nextFloat() * 2 * pi, .35f + r.nextFloat() * 1.0f, r.nextFloat() * .06f) } }
    var t by remember(buyuk) { mutableFloatStateOf(0f) }
    LaunchedEffect(buyuk) { val bas = withFrameNanos { it }; while (t < sure) withFrameNanos { t = (it - bas) / 1e9f } }
    if (t >= sure) return
    Canvas(Modifier.fillMaxSize()) {
        val h = size.height
        for (k in l) {
            val s = t - k.gec; if (s <= 0) continue
            // Havanın direnci: hız üstel azalır, kâğıt sonunda süzülerek iner
            val d = (1 - kotlin.math.exp(-1.9f * s)) / 1.9f
            val x = k.x0 * size.width + (k.vx * d + .018f * sin(k.sal + s * 4)) * h
            val y = (k.y0 + k.vy * d + .42f * (s - d)) * h
            if (y > h * 1.05f) continue
            val a = ((sure - t) / .8f).coerceIn(0f, 1f); val g = kotlin.math.abs(cos(k.sal + s * k.cevir)).coerceAtLeast(.12f); val w = k.en * h * 1.15f; val b = k.boy * h * g * 1.15f
            rotate(k.don + k.donHiz * s, Offset(x, y)) { if (k.yuvarlak) drawOval(k.renk, Offset(x - w / 2, y - w * g / 2), Size(w, w * g), a) else drawRect(k.renk, Offset(x - w / 2, y - b / 2), Size(w, b), a) }
        }
    }
}
