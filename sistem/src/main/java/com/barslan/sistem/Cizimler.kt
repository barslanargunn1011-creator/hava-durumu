package com.barslan.sistem

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val MAVI = Color(0xFF0A84FF)
private val MOR = Color(0xFFBF5AF2)
private val YESIL = Color(0xFF30D158)
private val TURUNCU = Color(0xFFFF9F0A)
private val KIRMIZI = Color(0xFFFF453A)
private val TURKUAZ = Color(0xFF64D2FF)

private fun yukRengi(f: Float) = when { f < 0.6f -> YESIL; f < 0.85f -> TURUNCU; else -> KIRMIZI }

@Composable
private fun akici(v: Float): Float = animateFloatAsState(v.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "v").value

/** Çizimli kart: solda başlık, sağda değer, altında çizim. */
@Composable
internal fun Kart(title: String, value: String, p: Pal, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(value, color = p.muted, fontSize = 13.sp, style = tnum)
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun Etiket(sol: String, sag: String, p: Pal) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(sol, Modifier.weight(1f), color = p.muted, fontSize = 13.sp, style = tnum)
        Text(sag, color = p.muted, fontSize = 13.sp, style = tnum)
    }
}

/** İşlemci: ibreli hız göstergesi, çekirdek çubukları ve son bir dakikanın eğrisi. */
@Composable
internal fun CpuKart(cores: List<Core>, history: List<Float>, p: Pal) {
    val okunan = cores.filter { it.cur > 0 && it.max > 0 }
    if (okunan.isEmpty()) {
        Kart("İşlemci", "${cores.size} çekirdek", p) { Text("Bu telefon anlık işlemci hızını uygulamalarla paylaşmıyor.", color = p.muted, fontSize = 13.sp) }
        return
    }
    val yuk = okunan.map { it.frac }.average().toFloat()
    val tepe = okunan.maxOf { it.cur }
    val ibre = akici(yuk)
    Kart("İşlemci hızı", "${cores.size} çekirdek", p) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.width(250.dp).height(178.dp)) {
                val r = size.width / 2 - 6.dp.toPx()
                val o = Offset(size.width / 2, r + 6.dp.toPx())
                val n = 48
                for (i in 0..n) {
                    val f = i / n.toFloat()
                    val a = (160f + 220f * f) * PI.toFloat() / 180f
                    val buyuk = i % 8 == 0
                    val ic = r - (if (buyuk) 20.dp else 13.dp).toPx()
                    drawLine(if (f <= ibre) yukRengi(f) else p.track, o + Offset(cos(a) * ic, sin(a) * ic), o + Offset(cos(a) * r, sin(a) * r),
                        (if (buyuk) 4.dp else 3.dp).toPx(), StrokeCap.Round)
                }
                val a = (160f + 220f * ibre) * PI.toFloat() / 180f
                val d = Offset(cos(a), sin(a)); val dik = Offset(-d.y, d.x) * 5.dp.toPx()
                val uc = o + d * (r - 28.dp.toPx())
                drawPath(Path().apply { moveTo(uc.x, uc.y); lineTo(o.x + dik.x, o.y + dik.y); lineTo(o.x - dik.x, o.y - dik.y); close() }, KIRMIZI)
                drawCircle(p.ink, 9.dp.toPx(), o); drawCircle(p.card, 4.dp.toPx(), o)
            }
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ghz(tepe), color = p.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = tnum)
            }
        }
        Text("Ortalama, en yüksek hızın %${(yuk * 100).toInt()} kadarı", Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), color = p.muted, fontSize = 13.sp, style = tnum)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cores.forEach { k ->
                val f = akici(k.frac)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
                        val cr = CornerRadius(6.dp.toPx())
                        drawRoundRect(p.track, cornerRadius = cr)
                        val h = size.height * f
                        drawRoundRect(yukRengi(f), Offset(0f, size.height - h), Size(size.width, h), cr)
                    }
                    Text(if (k.cur > 0) String.format(Locale("tr"), "%.1f", k.cur / 1e6) else "–", color = p.muted, fontSize = 11.sp, style = tnum, maxLines = 1)
                }
            }
        }
        Egri(listOf(history to TURUNCU), 1f, p, Modifier.padding(top = 12.dp).height(54.dp))
    }
}

/** RAM modülü: sekiz yonga kullanıldıkça dolar. */
@Composable
internal fun RamKart(used: Long, total: Long, p: Pal) {
    val f = akici(if (total > 0) used.toFloat() / total else 0f)
    Kart("Bellek", "%${(f * 100).toInt()}", p) {
        Canvas(Modifier.fillMaxWidth().height(92.dp)) {
            val w = size.width; val ust = size.height - 14.dp.toPx(); val r = 8.dp.toPx()
            drawRoundRect(MOR.copy(alpha = 0.28f), Offset.Zero, Size(w, ust), CornerRadius(r))
            drawRoundRect(MOR.copy(alpha = 0.6f), Offset.Zero, Size(w, ust), CornerRadius(r), style = Stroke(1.5.dp.toPx()))
            // Altın uçlar; ortadan kaçık bir çentikle
            val pin = 4.dp.toPx(); val ara = 3.dp.toPx(); var x = 12.dp.toPx()
            while (x + pin < w - 12.dp.toPx()) {
                if (x < w * 0.42f || x > w * 0.46f) drawRoundRect(Color(0xFFE0B04A), Offset(x, ust - 2.dp.toPx()), Size(pin, 14.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                x += pin + ara
            }
            val n = 8; val bosluk = 7.dp.toPx(); val kw = (w - bosluk * (n + 1)) / n; val kh = ust - 26.dp.toPx()
            for (i in 0 until n) {
                val dol = (f * n - i).coerceIn(0f, 1f)
                val at = Offset(bosluk + i * (kw + bosluk), 11.dp.toPx())
                drawRoundRect(p.bg, at, Size(kw, kh), CornerRadius(4.dp.toPx()))
                if (dol > 0f) drawRoundRect(MOR, Offset(at.x, at.y + kh * (1 - dol)), Size(kw, kh * dol), CornerRadius(4.dp.toPx()))
            }
        }
        Etiket("${gb(used)} kullanılıyor", "${gb(total)} toplam", p)
    }
}

/** Depolama yongası: hücreler doldukça boyanır. */
@Composable
internal fun DepoKart(used: Long, total: Long, p: Pal) {
    val f = akici(if (total > 0) used.toFloat() / total else 0f)
    Kart("Depolama", "%${(f * 100).toInt()}", p) {
        Canvas(Modifier.fillMaxWidth().height(116.dp)) {
            val ayak = 8.dp.toPx(); val w = size.width - ayak * 2; val h = size.height
            for (i in 0 until 7) {
                val y = h * (i + 0.5f) / 7 - 3.dp.toPx()
                drawRoundRect(p.muted, Offset(0f, y), Size(ayak * 2, 6.dp.toPx()), CornerRadius(2.dp.toPx()))
                drawRoundRect(p.muted, Offset(size.width - ayak * 2, y), Size(ayak * 2, 6.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
            drawRoundRect(p.track, Offset(ayak, 0f), Size(w, h), CornerRadius(12.dp.toPx()))
            val sut = 20; val sat = 5; val g = 4.dp.toPx(); val ic = 12.dp.toPx()
            val cw = (w - ic * 2 - g * (sut - 1)) / sut; val ch = (h - ic * 2 - g * (sat - 1)) / sat
            for (i in 0 until sut * sat) {
                val dolu = i < f * sut * sat
                drawRoundRect(if (dolu) (if (f > 0.9f) KIRMIZI else MAVI) else p.card,
                    Offset(ayak + ic + (i / sat) * (cw + g), ic + (i % sat) * (ch + g)), Size(cw, ch), CornerRadius(2.5.dp.toPx()))
            }
        }
        Etiket("${gb(used)} dolu", "${gb(total - used)} boş", p)
    }
}

/** Pil: seviye kadar dolan, dalgalanan hücre. Dalga yalnızca şarj olurken hareket eder. */
@Composable
internal fun PilKart(b: Batt, durum: String, sarjda: Boolean, p: Pal) {
    val f = akici(b.level / 100f)
    val renk = when { sarjda -> YESIL; b.level <= 15 -> KIRMIZI; b.level <= 30 -> TURUNCU; else -> YESIL }
    val faz = if (sarjda) rememberInfiniteTransition(label = "dalga")
        .animateFloat(0f, 2 * PI.toFloat(), infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "faz").value else 0f
    Kart("Pil", durum, p) {
        Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val uc = 9.dp.toPx(); val w = size.width - uc - 4.dp.toPx(); val h = size.height; val k = 6.dp.toPx()
                drawRoundRect(p.muted, Offset(w + 4.dp.toPx(), h * 0.32f), Size(uc, h * 0.36f), CornerRadius(4.dp.toPx()))
                drawRoundRect(p.muted, Offset(1.5.dp.toPx(), 1.5.dp.toPx()), Size(w - 3.dp.toPx(), h - 3.dp.toPx()), CornerRadius(20.dp.toPx()), style = Stroke(3.dp.toPx()))
                val kap = Path().apply { addRoundRect(RoundRect(Rect(k, k, w - k, h - k), CornerRadius(15.dp.toPx()))) }
                clipPath(kap) {
                    val x0 = k + (w - 2 * k) * f; val gen = if (f in 0.02f..0.98f) 5.dp.toPx() else 0f
                    drawPath(Path().apply {
                        moveTo(k, 0f)
                        for (i in 0..40) { val y = h * i / 40; lineTo(x0 + sin(y / h * 2 * PI.toFloat() * 1.5f + faz) * gen, y) }
                        lineTo(k, h); close()
                    }, Brush.verticalGradient(listOf(renk, renk.copy(alpha = 0.7f))))
                }
            }
            Text((if (sarjda) "⚡︎ " else "") + "%${b.level}", color = p.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, style = tnum)
        }
        Etiket(String.format(Locale("tr"), "%.1f °C · %.2f V", b.tempC, b.voltageMv / 1000f), b.chargeMah?.let { "$it mAh kaldı" } ?: "", p)
    }
}

/** Ağ: son bir dakikanın indirme ve yükleme eğrisi. */
@Composable
internal fun AgKart(baslik: String, history: List<Net>, p: Pal) {
    val son = history.lastOrNull() ?: Net(0, 0)
    val tepe = history.maxOfOrNull { maxOf(it.down, it.up) }?.coerceAtLeast(20_000)?.toFloat() ?: 1f
    Kart("Ağ trafiği", baslik, p) {
        Row {
            Text("↓ ${speed(son.down)}", Modifier.weight(1f), color = TURKUAZ, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, style = tnum)
            Text("↑ ${speed(son.up)}", color = MOR, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, style = tnum)
        }
        Egri(listOf(history.map { it.down / tepe } to TURKUAZ, history.map { it.up / tepe } to MOR), 1f, p, Modifier.padding(top = 10.dp).height(80.dp))
        Etiket("Son 1 dakika", "En yüksek ${speed(tepe.toLong())}", p)
    }
}

/** Isı ve çalışma süresi: yedi basamaklı ısı şeridi, uyanık ve derin uyku payları. */
@Composable
internal fun IsiKart(level: Int, up: Long, sleep: Long, p: Pal) {
    Kart("Isı ve çalışma", if (level >= 0) thermalText(level) else "", p) {
        if (level >= 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0..6) Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (i <= level) when { level <= 1 -> YESIL; level == 2 -> TURUNCU; else -> KIRMIZI } else p.track))
            }
            Spacer(Modifier.height(16.dp))
        }
        val uyku = if (up > 0) (sleep.toFloat() / up).coerceIn(0f, 1f) else 0f
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(size.height / 2))) }) {
                drawRect(TURUNCU)
                drawRect(Color(0xFF5E5CE6), size = Size(size.width * uyku, size.height))
            }
        }
        Etiket("Derin uyku ${sure(sleep)}", "Açık ${sure(up)}", p)
    }
}

/** 60 noktalık eğri; yeni değer sağdan girer. */
@Composable
private fun Egri(seriler: List<Pair<List<Float>, Color>>, tavan: Float, p: Pal, modifier: Modifier) {
    Canvas(modifier.fillMaxWidth()) {
        for (i in 0..2) drawLine(p.line, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1f)
        val adim = size.width / 59
        seriler.forEach { (v, renk) ->
            if (v.size < 2) return@forEach
            val bas = size.width - (v.size - 1) * adim
            fun y(f: Float) = size.height * (1 - (f / tavan).coerceIn(0f, 1f) * 0.96f)
            val yol = Path().apply { v.forEachIndexed { i, f -> if (i == 0) moveTo(bas, y(f)) else lineTo(bas + i * adim, y(f)) } }
            drawPath(Path().apply { addPath(yol); lineTo(size.width, size.height); lineTo(bas, size.height); close() },
                Brush.verticalGradient(listOf(renk.copy(alpha = 0.3f), Color.Transparent)))
            drawPath(yol, renk, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Ekran, gerçek en-boy oranıyla; köşegen ve kenar ölçüleriyle. */
@Composable
internal fun EkranKart(e: Ekran, p: Pal) {
    fun s(v: Float) = String.format(Locale("tr"), "%.1f", v)
    Kart("Ekran", "${e.wPx}×${e.hPx}", p) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val yuk = if (e.hPx >= e.wPx) 190f else 190f * e.hPx / e.wPx
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size((yuk * e.wPx / e.hPx).dp, yuk.dp)) {
                    val cr = CornerRadius(12.dp.toPx()); val k = 3.dp.toPx()
                    drawRoundRect(Brush.linearGradient(listOf(MAVI.copy(alpha = 0.35f), MOR.copy(alpha = 0.35f))), cornerRadius = cr)
                    drawRoundRect(p.ink, Offset(k / 2, k / 2), Size(size.width - k, size.height - k), cr, style = Stroke(k))
                    val i = 12.dp.toPx()
                    drawLine(p.ink, Offset(i, size.height - i), Offset(size.width - i, i), 1.5.dp.toPx(), StrokeCap.Round,
                        PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
                }
                Text("${s(e.wCm)} cm", Modifier.padding(top = 6.dp), color = p.muted, fontSize = 12.sp)
            }
            Text("${s(e.hCm)} cm", Modifier.padding(start = 8.dp), color = p.muted, fontSize = 12.sp)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("${s(e.inch)} inç", color = p.ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("${e.ppi} ppi", color = p.muted, fontSize = 15.sp)
                Text("${e.hz} Hz", color = p.muted, fontSize = 15.sp)
            }
        }
    }
}
