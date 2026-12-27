package com.barslan.ankara

import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Yolculuğun bir parçası: [hat] null ise yürüyüş. */
data class Asama(val dk: Int, val hat: String? = null)

fun asamalar(s: Secenek): List<Asama> = buildList {
    if (s.yuruBas > 0) add(Asama(s.yuruBas))
    s.bacaklar.forEachIndexed { i, b -> if (i > 0 && s.aktarmaYuru > 0) add(Asama(s.aktarmaYuru)); add(Asama(b.sure, b.hat)) }
    if (s.yuruSon > 0) add(Asama(s.yuruSon))
}

private val YURU_DAR = 46.dp
private val YURU_GENIS = 104.dp
private val ARAC_DAR = 64.dp
private val ARAC_BOY = 27.dp

/**
 * Yolculuk şeridi. [oynat] ise parçalar sırayla açılır: yürüyen adım atar, araç yolunda ilerler,
 * sıra bitince kısa bir ara verip baştan başlar. Telefonda animasyonlar kapalıysa durağan kalır.
 */
@Composable
fun YolSeridi(l: List<Asama>, oynat: Boolean, modifier: Modifier = Modifier) {
    val c = LocalContext.current; val p = LocalPal.current; val kay = rememberScrollState()
    val acik = remember { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    var sira by remember(l) { mutableIntStateOf(-1) }
    val t = remember(l) { Animatable(0f) }
    LaunchedEffect(l, oynat && acik) {
        sira = -1; if (!oynat || !acik) return@LaunchedEffect
        delay(900)
        while (true) {
            for (i in l.indices) { t.snapTo(0f); sira = i; t.animateTo(1f, tween(if (l[i].hat == null) 1900 else 2600, easing = LinearEasing)); delay(60) }
            sira = -1; delay(2200)
        }
    }
    // Açılan parça hep görünsün; şerit karttan uzunsa kendiliğinden kayar
    LaunchedEffect(sira) {
        val oran = if (sira <= 0 || l.size < 2) 0f else sira / (l.size - 1f)
        if (sira >= 0 || kay.value > 0) snapshotFlow { kay.maxValue }.collectLatest { kay.animateScrollTo((it * oran).toInt(), tween(320)) }
    }
    Row(modifier.fillMaxWidth().horizontalScroll(kay), verticalAlignment = Alignment.Top) {
        l.forEachIndexed { i, a ->
            if (i > 0) Box(Modifier.width(17.dp).height(ARAC_BOY + 7.dp), contentAlignment = Alignment.Center) { LineIcon(Line.NEXT, p.muted.copy(alpha = .7f), 11.dp) }
            val ac by animateFloatAsState(if (sira == i) 1f else 0f, tween(360), label = "ac")
            if (a.hat == null) YuruParca(a.dk, ac) { if (sira == i) t.value else 0f } else AracParca(a, ac) { if (sira == i) t.value else if (i < sira) 1f else 0f }
        }
    }
}

@Composable
private fun YuruParca(dk: Int, ac: Float, t: () -> Float) {
    val p = LocalPal.current
    Column(Modifier.width(YURU_DAR + (YURU_GENIS - YURU_DAR) * ac).clip(RoundedCornerShape(12.dp)).background(p.press).padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(27.dp)) {
            val v = t(); val pay = 14.dp.toPx(); val orta = size.width / 2; val x = orta + (pay + (size.width - 2 * pay) * v - orta) * ac
            if (ac > 0f) drawLine(p.muted.copy(alpha = .45f * ac), Offset(pay * .6f, size.height - 1.dp.toPx()), Offset(size.width - pay * .6f, size.height - 1.dp.toPx()), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1f, 6.dp.toPx())))
            adam(x, size.height - 2.dp.toPx(), 23.dp.toPx(), p.ink, if (ac > 0f) v * 5f else .12f)
        }
        Text("$dk dk", color = p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** Yandan yürüyen insan; [adim] arttıkça kol ve bacaklar sallanır. */
private fun DrawScope.adam(x: Float, yer: Float, boy: Float, c: Color, adim: Float) {
    val a = (adim * 2 * PI).toFloat(); val k = boy / 24f; val s = sin(a); val yuk = abs(cos(a)) * .7f * k
    val kalca = Offset(x, yer - 10.5f * k - yuk); val omuz = Offset(x + 1.1f * k, yer - 17.2f * k - yuk)
    drawCircle(c, 2.5f * k, Offset(x + 1.9f * k, yer - 21.3f * k - yuk))
    drawLine(c, omuz, kalca, 3.4f * k, StrokeCap.Round)
    fun bacak(v: Float) {
        val diz = kalca + Offset(4.6f * k * v + .8f * k, 5f * k)
        val ayak = Offset(diz.x + (if (v > 0) 1.2f * v else 3.4f * v) * k, yer - if (v < 0) 1.2f * k * -v else 0f)
        drawLine(c, kalca, diz, 2.3f * k, StrokeCap.Round); drawLine(c, diz, ayak, 2.1f * k, StrokeCap.Round)
    }
    fun kol(v: Float) { val dir = omuz + Offset(-3.2f * k * v, 3.6f * k); drawLine(c, omuz, dir, 1.7f * k, StrokeCap.Round); drawLine(c, dir, dir + Offset(-1.4f * k * v + 1.6f * k, 2.4f * k), 1.6f * k, StrokeCap.Round) }
    bacak(s); bacak(-s); kol(s); kol(-s)
}

@Composable
private fun AracParca(a: Asama, ac: Float, t: () -> Float) {
    val p = LocalPal.current; val tur = turu(a.hat!!)
    val resim = painterResource(aracResmi(tur)); val oran = resim.intrinsicSize.width / resim.intrinsicSize.height
    val uzun = ARAC_BOY * oran; val genis = uzun + 52.dp; val d = LocalDensity.current
    val isik = remember(d) { with(d) { 20.dp.toPx() } }
    Column(Modifier.width(ARAC_DAR + (genis - ARAC_DAR) * ac), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(ARAC_BOY + 7.dp).clip(RoundedCornerShape(5.dp)).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
            drawContent()
            // Aracın arkası yumuşakça kaybolur
            drawRect(Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, endX = 20.dp.toPx()), blendMode = BlendMode.DstIn)
        }) {
            val v = FastOutSlowInEasing.transform(t()); val g = uzun.toPx(); val h = ARAC_BOY.toPx(); val zemin = h
            if (ac > 0f) yol(tur, ac, v, zemin, p)
            val dar = size.width - g - 1.dp.toPx(); val acikX = -g * .30f + (size.width - g - isik + g * .30f) * v
            val x = dar + (acikX - dar) * ac
            if (ac > 0f) {
                val y = h * if (tur == Tur.OTOBUS) .64f else .54f; val x0 = x + g * .975f
                drawPath(Path().apply { moveTo(x0, y - 1.5.dp.toPx()); lineTo(x0 + isik, y - 5.dp.toPx()); lineTo(x0 + isik, zemin); lineTo(x0, y + 2.dp.toPx()); close() },
                    Brush.horizontalGradient(listOf(Color(0xFFFFC845).copy(alpha = .85f * ac), Color(0x00FFC845)), x0, x0 + isik))
            }
            translate(x, 0f) { with(resim) { draw(Size(g, h)) } }
        }
        Spacer(Modifier.height(4.dp))
        Text(hatAdi(a.hat), Modifier.clip(RoundedCornerShape(7.dp)).background(hatRengi(a.hat)).padding(horizontal = 8.dp, vertical = 2.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Text(tur.ad, Modifier.padding(top = 2.dp), color = p.muted, fontSize = 11.sp, maxLines = 1, softWrap = false)
        Text("${a.dk} dk", color = p.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** Otobüse şeritli asfalt, raylı araçlara traversli ray; araç hızlandıkça altından akar. */
private fun DrawScope.yol(t: Tur, ac: Float, v: Float, y: Float, p: Pal) {
    val kalin = 5.dp.toPx(); val b = 9.dp.toPx(); val kayma = (v * 70.dp.toPx()) % b
    if (t == Tur.OTOBUS) {
        drawRoundRect(Color(if (p.dark) 0xFF4A4F5C else 0xFF7C8494).copy(alpha = ac), Offset(0f, y), Size(size.width, kalin), CornerRadius(kalin / 2))
        var x = -kayma; while (x < size.width) { drawLine(Color.White.copy(alpha = .9f * ac), Offset(x, y + kalin / 2), Offset(x + b * .5f, y + kalin / 2), 1.2.dp.toPx()); x += b }
    } else {
        val c = (if (p.dark) Color(0xFFC9CFDA) else Color(0xFF6A7282)).copy(alpha = ac)
        var x = -kayma; while (x < size.width) { drawLine(c.copy(alpha = .6f * ac), Offset(x, y + 1.dp.toPx()), Offset(x, y + kalin - 1.dp.toPx()), 2.4.dp.toPx()); x += b * .55f }
        drawLine(c, Offset(0f, y + .8.dp.toPx()), Offset(size.width, y + .8.dp.toPx()), 1.4.dp.toPx()); drawLine(c, Offset(0f, y + kalin - .8.dp.toPx()), Offset(size.width, y + kalin - .8.dp.toPx()), 1.4.dp.toPx())
    }
}
