package com.barslan.havadurumu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Ayın yaşı 0..1 arasında: 0 yeni ay, 0.5 dolunay. Ortalama ay süresiyle hesaplanır, birkaç saat oynayabilir. */
private const val AY_GUN = 29.530588853
private fun ayYasi(t: Instant): Double {
    val gun = Duration.between(Instant.parse("2000-01-06T18:14:00Z"), t).toMinutes() / 1440.0
    return ((gun / AY_GUN) % 1.0 + 1.0) % 1.0
}
private fun ayAdi(y: Double) = when {
    y < 0.034 || y > 0.966 -> "Yeni ay"
    y < 0.216 -> "Hilal"
    y < 0.284 -> "İlk dördün"
    y < 0.466 -> "Şişkin ay"
    y < 0.534 -> "Dolunay"
    y < 0.716 -> "Küçülen ay"
    y < 0.784 -> "Son dördün"
    else -> "Küçülen hilal"
}

private fun Modifier.cam() = clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.13f))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.4f), Color.White.copy(alpha = 0.06f))), RoundedCornerShape(26.dp))

@Composable
private fun Ay(yas: Double, boy: Dp) = Canvas(Modifier.size(boy)) {
    val r = size.minDimension / 2; val m = Offset(size.width / 2, size.height / 2)
    drawCircle(Color.White.copy(alpha = 0.16f), r, m)
    // Işıklı yüz: dış kenar yarım daire, iç kenar yarım elips. Kuzey yarımkürede büyüyen ayın sağı aydınlıktır.
    val k = cos(2 * PI * yas).toFloat(); val sag = yas < 0.5
    val yol = Path().apply {
        moveTo(m.x, m.y - r)
        for (i in 0..40) { val a = -PI / 2 + PI * i / 40; lineTo(m.x + (if (sag) 1 else -1) * r * cos(a).toFloat(), m.y + r * sin(a).toFloat()) }
        for (i in 40 downTo 0) { val a = -PI / 2 + PI * i / 40; lineTo(m.x + (if (sag) 1 else -1) * k * r * cos(a).toFloat(), m.y + r * sin(a).toFloat()) }
        close()
    }
    drawPath(yol, Color(0xFFFDF6DF))
}

/** Gün doğumu, gün batımı ve ayın evresi. Saatler, seçili yerin kendi saatidir. */
@Composable
fun GokKarti(w: Weather) {
    val soluk = Color.White.copy(alpha = 0.75f)
    val simdi = remember(w) { runCatching { LocalDateTime.parse(w.now) }.getOrNull() } ?: return
    val gunler = remember(w) { w.days.mapNotNull { d -> runCatching { LocalDateTime.parse(d.dogus) to LocalDateTime.parse(d.batis) }.getOrNull() } }
    val (dogus, batis) = gunler.firstOrNull() ?: return
    val saat = DateTimeFormatter.ofPattern("HH:mm")
    val uzun = Duration.between(dogus, batis).toMinutes()
    if (uzun <= 0) return
    val oran = Duration.between(dogus, simdi).toMinutes() / uzun.toFloat()
    Column(Modifier.fillMaxWidth().cam().padding(16.dp)) {
        Text("GÜNEŞ VE AY", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(92.dp)) {
            val x0 = 14.dp.toPx(); val x1 = size.width - x0; val taban = size.height - 8.dp.toPx(); val h = taban - 12.dp.toPx()
            val kutu = Rect(x0, taban - h, x1, taban + h)
            drawArc(Color.White.copy(alpha = 0.28f), 180f, 180f, false, kutu.topLeft, kutu.size, style = Stroke(3.dp.toPx()))
            val o = oran.coerceIn(0f, 1f)
            if (o > 0f) drawArc(Color(0xFFFFD54A), 180f, 180f * o, false, kutu.topLeft, kutu.size, style = Stroke(3.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, taban), Offset(size.width, taban), 1.dp.toPx())
            if (oran in 0f..1f) {
                val a = PI + PI * oran; val p = Offset(kutu.center.x + kutu.width / 2 * cos(a).toFloat(), taban + h * sin(a).toFloat())
                drawCircle(Color(0x55FFE08A), 15.dp.toPx(), p); drawCircle(Color(0xFFFFD54A), 8.dp.toPx(), p)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) { Text("Gün doğumu", fontSize = 13.sp, color = soluk); Text(dogus.format(saat), fontSize = 22.sp, fontWeight = FontWeight.SemiBold) }
            Column(horizontalAlignment = Alignment.End) { Text("Gün batımı", fontSize = 13.sp, color = soluk); Text(batis.format(saat), fontSize = 22.sp, fontWeight = FontWeight.SemiBold) }
        }
        val yarin = gunler.getOrNull(1)?.let { (d, b) -> Duration.between(d, b).toMinutes() - uzun }
        val kalan = when {
            oran < 0f -> "Doğmasına " + sure(Duration.between(simdi, dogus).toMinutes())
            oran <= 1f -> "Batmasına " + sure(Duration.between(simdi, batis).toMinutes())
            else -> gunler.getOrNull(1)?.let { "Yarın doğuş ${it.first.format(saat)}" } ?: ""
        }
        Text(listOfNotNull("Gündüz ${sure(uzun)}", kalan.ifEmpty { null }, yarin?.let { if (it == 0L) null else "yarın ${abs(it)} dk ${if (it > 0) "uzun" else "kısa"}" }).joinToString(" · "),
            Modifier.padding(top = 8.dp), fontSize = 13.sp, color = soluk)
        Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.18f)))
        val yas = remember(w) { ayYasi(Instant.now()) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ay(yas, 56.dp)
            Column(Modifier.padding(start = 16.dp)) {
                Text(ayAdi(yas), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text("%${((1 - cos(2 * PI * yas)) / 2 * 100).roundToInt()} aydınlık", fontSize = 14.sp, color = soluk)
                val dolu = ((0.5 - yas + 1) % 1.0) * AY_GUN; val yeni = ((1 - yas) % 1.0) * AY_GUN
                val f = DateTimeFormatter.ofPattern("d MMMM", Locale("tr"))
                fun gun(x: Double) = LocalDate.now().plusDays(x.roundToInt().toLong()).format(f)
                Text(if (dolu < yeni) "Dolunay ${gun(dolu)} · Yeni ay ${gun(yeni)}" else "Yeni ay ${gun(yeni)} · Dolunay ${gun(dolu)}", fontSize = 13.sp, color = soluk)
            }
        }
    }
}

private fun sure(dk: Long) = if (dk >= 60) "${dk / 60} sa ${dk % 60} dk" else "$dk dk"
