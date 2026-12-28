package com.barslan.havadurumu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun OneriSatiri(o: Oneri) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(renk(o.tur).copy(alpha = 0.26f)), contentAlignment = Alignment.Center) { OneriSimge(o.tur) }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(o.ad, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(o.neden, color = Color.White.copy(alpha = 0.82f), fontSize = 13.5.sp, lineHeight = 18.sp)
        }
    }
}

private fun renk(t: OneriTur) = when (t) {
    OneriTur.SEMSIYE, OneriTur.ARABA_YOK, OneriTur.CAMASIR_YOK, OneriTur.SU -> Color(0xFF4FC3F7)
    OneriTur.GUNES, OneriTur.TISORT -> Color(0xFFFFD54F)
    OneriTur.ARABA, OneriTur.CAMASIR, OneriTur.YURUYUS -> Color(0xFF81E08A)
    OneriTur.BUZ, OneriTur.BOT -> Color(0xFFE1F5FE)
    OneriTur.HAVA -> Color(0xFFFF8A65)
    else -> Color.White
}

/** 24'lük ızgarada, uygulamanın çizgi ikonlarıyla aynı kalınlıkta. */
@Composable
private fun OneriSimge(t: OneriTur) = Canvas(Modifier.size(24.dp)) {
    val k = size.width / 24f; val c = Color.White; val st = Stroke(1.9f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun ln(a: Float, b: Float, x: Float, y: Float) = drawLine(c, Offset(a * k, b * k), Offset(x * k, y * k), 1.9f * k, StrokeCap.Round)
    fun ring(x: Float, y: Float, r: Float) = drawCircle(c, r * k, Offset(x * k, y * k), style = st)
    fun yol(b: Path.() -> Unit) = drawPath(Path().apply(b), c, style = st)
    fun Path.m(x: Float, y: Float) = moveTo(x * k, y * k)
    fun Path.l(vararg p: Float) { for (i in p.indices step 2) lineTo(p[i] * k, p[i + 1] * k) }
    fun Path.q(a: Float, b: Float, x: Float, y: Float) = quadraticTo(a * k, b * k, x * k, y * k)
    fun Path.cu(a: Float, b: Float, d: Float, e: Float, x: Float, y: Float) = cubicTo(a * k, b * k, d * k, e * k, x * k, y * k)
    fun araba() {
        yol { m(4.5f, 16.5f); l(4.5f, 12.5f, 6.8f, 7.5f, 17.2f, 7.5f, 19.5f, 12.5f, 19.5f, 16.5f); close() }
        ln(4.5f, 12.5f, 19.5f, 12.5f); ln(6.5f, 16.5f, 6.5f, 18.8f); ln(17.5f, 16.5f, 17.5f, 18.8f)
    }
    fun tisort() = yol { m(8.5f, 4.5f); q(12f, 8f, 15.5f, 4.5f); l(20.5f, 7.5f, 18.5f, 11.5f, 16.5f, 10.5f, 16.5f, 19.5f, 7.5f, 19.5f, 7.5f, 10.5f, 5.5f, 11.5f, 3.5f, 7.5f); close() }
    when (t) {
        OneriTur.SEMSIYE -> { yol { m(3f, 12.5f); cu(3.8f, 1f, 20.2f, 1f, 21f, 12.5f); close() }; yol { m(12f, 12.5f); l(12f, 18.5f); cu(12f, 21.5f, 16f, 21.5f, 16f, 18.5f) }; ln(12f, 2.8f, 12f, 3.9f) }
        OneriTur.MONT, OneriTur.CEKET -> {
            yol { m(8.5f, 3.8f); l(4.5f, 6.5f, 3.2f, 17f, 6.5f, 17.5f, 7.3f, 12f); l(7.3f, 20.2f, 16.7f, 20.2f, 16.7f, 12f, 17.5f, 17.5f, 20.8f, 17f, 19.5f, 6.5f, 15.5f, 3.8f); q(12f, 6.5f, 8.5f, 3.8f) }
            ln(12f, 5.6f, 12f, 20.2f); if (t == OneriTur.MONT) { ln(7.3f, 10.8f, 16.7f, 10.8f); ln(7.3f, 15.4f, 16.7f, 15.4f) }
        }
        OneriTur.TISORT -> tisort()
        OneriTur.BOT -> { yol { m(7f, 3.8f); l(7f, 18.8f, 19.8f, 18.8f); cu(19.8f, 14.5f, 15.2f, 14.8f, 14f, 12.2f); l(14f, 3.8f); close() }; ln(7f, 8f, 14f, 8f); ln(6.2f, 20.6f, 20.4f, 20.6f) }
        OneriTur.ARABA -> { araba(); ln(9f, 2.8f, 9f, 4.6f); ln(12f, 2.2f, 12f, 4.6f); ln(15f, 2.8f, 15f, 4.6f) }
        OneriTur.ARABA_YOK -> { araba(); ln(3.8f, 3.8f, 20.2f, 20.2f) }
        OneriTur.CAMASIR, OneriTur.CAMASIR_YOK -> {
            ln(2.5f, 5f, 21.5f, 5f); yol { m(6f, 5f); l(6f, 17f, 13f, 17f, 13f, 5f) }; yol { m(16f, 5f); l(16f, 12f, 19.5f, 12f, 19.5f, 5f) }
            if (t == OneriTur.CAMASIR_YOK) { ln(16f, 15.5f, 15.2f, 18f); ln(19.5f, 15.5f, 18.7f, 18f); ln(17.4f, 19f, 16.6f, 21.4f) }
        }
        OneriTur.GUNES -> { ring(12f, 12f, 4.2f); for (i in 0 until 8) { val a = Math.toRadians(i * 45.0); val x = Math.cos(a).toFloat(); val y = Math.sin(a).toFloat(); ln(12 + 7f * x, 12 + 7f * y, 12 + 9.2f * x, 12 + 9.2f * y) } }
        OneriTur.BUZ -> for (i in 0 until 3) { val a = Math.toRadians(i * 60.0 + 90); val x = Math.cos(a).toFloat() * 8.8f; val y = Math.sin(a).toFloat() * 8.8f; ln(12 - x, 12 - y, 12 + x, 12 + y)
            for (s in listOf(-1, 1)) for (y2 in listOf(-28.0, 28.0)) { val b = a + Math.toRadians(y2); ln(12 + s * x * .58f, 12 + s * y * .58f, 12 + s * Math.cos(b).toFloat() * 8.4f, 12 + s * Math.sin(b).toFloat() * 8.4f) } }
        OneriTur.RUZGAR -> { yol { m(3f, 9f); l(13.5f, 9f); cu(17.5f, 9f, 17f, 3.8f, 13.6f, 4.6f) }; yol { m(3f, 13f); l(18f, 13f); cu(22f, 13f, 21.5f, 18.6f, 17.8f, 17.6f) }; yol { m(5f, 17f); l(11f, 17f); cu(14f, 17f, 13.4f, 21f, 10.8f, 20.2f) } }
        OneriTur.HAVA -> { ring(12f, 12f, 8.6f); ln(6f, 6f, 18f, 18f) }
        OneriTur.YURUYUS -> { drawCircle(c, 2f * k, Offset(13.2f * k, 4f * k)); yol { m(12.4f, 8f); l(10.8f, 14f, 14.2f, 16.6f, 15f, 21f) }; ln(10.8f, 14f, 8f, 21f); yol { m(7.6f, 12.4f); l(9f, 9f, 12.4f, 8f, 14.6f, 11.2f, 17.4f, 12f) } }
        OneriTur.SU -> { yol { m(6f, 4f); l(7.6f, 20f, 16.4f, 20f, 18f, 4f); close() }; ln(6.8f, 10.5f, 17.2f, 10.5f) }
        OneriTur.SIS -> { ln(4f, 7f, 16f, 7f); ln(8f, 11f, 20f, 11f); ln(4f, 15f, 17f, 15f); ln(8f, 19f, 18f, 19f) }
    }
}
