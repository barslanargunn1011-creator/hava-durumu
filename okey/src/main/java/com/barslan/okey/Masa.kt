package com.barslan.okey

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class Tema(val ad: String, val ic: Color, val dis: Color, val raf1: Color, val raf2: Color, val rafCizgi: Color, val vurgu: Color, val vurguYazi: Color, val yazi: Color, val dugme: Color, val dugmeCizgi: Color)

val TEMALAR = listOf(
    Tema("Gece", Color(0xFF2B3757), Color(0xFF141A2B), Color(0x26FFFFFF), Color(0x12FFFFFF), Color(0x30FFFFFF), Color(0xFF8FB4FF), Color(0xFF0D1426), Color.White, Color(0x1FFFFFFF), Color(0x2BFFFFFF)),
    Tema("Yeşil çuha", Color(0xFF1F7A58), Color(0xFF0C4632), Color(0xFF8A5A35), Color(0xFF5F3A1F), Color(0xFFB07A4C), Color(0xFFF3D9A4), Color(0xFF38240F), Color.White, Color(0x1FFFFFFF), Color(0x2BFFFFFF)),
    Tema("Aydınlık", Color(0xFFF6F8FB), Color(0xFFD5DCE8), Color(0xE0FFFFFF), Color(0x99FFFFFF), Color.White, Color(0xFF2560E0), Color.White, Color(0xFF1B2130), Color(0xB0FFFFFF), Color.White),
)
val RENKLER = intArrayOf(0xFFD3202C.toInt(), 0xFF17191F.toInt(), 0xFF1660CF.toInt(), 0xFFD98A00.toInt())
val RENKAD = listOf("Kırmızı", "Siyah", "Mavi", "Sarı")

/** Taş resimleri: her boy için bir kez çizilir. */
object TasResim {
    private val depo = HashMap<Int, Bitmap>()
    private var toplam = 0
    /** yuz: 0..103, 104 sahte okey (yıldız), -1 arka yüz, -2 ters duran okey (altın) */
    fun al(yuz: Int, en: Int): Bitmap = depo.getOrPut((yuz + 2) * 4096 + en) {
        if (++toplam > 700) { depo.clear(); toplam = 0 }
        val w = en.toFloat()
        val h = w * 1.38f
        val alt = w * .16f
        Bitmap.createBitmap(en + 2, (h + alt).toInt() + 2, Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val r = w * .15f
            p.color = 0x55000000; p.maskFilter = BlurMaskFilter(maxOf(1f, w * .05f), BlurMaskFilter.Blur.NORMAL)
            c.drawRoundRect(RectF(w * .05f, w * .1f, w * .95f, h + w * .09f), r, r, p)
            p.maskFilter = null; p.color = (if (yuz == -2) 0xFFB37400 else 0xFFC9BFA8).toInt()
            c.drawRoundRect(RectF(0f, w * .05f, w, h + w * .05f), r, r, p)
            p.shader = LinearGradient(0f, 0f, 0f, h, (if (yuz == -2) 0xFFFFE27A else 0xFFFFFDF6).toInt(), (if (yuz == -2) 0xFFF2A81D else 0xFFEFE8D8).toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(0f, 0f, w, h), r, r, p)
            p.shader = null
            if (yuz == -2) {
                p.style = Paint.Style.STROKE; p.strokeWidth = w * .055f; p.color = 0xE6FFFFFF.toInt()
                c.drawRoundRect(RectF(w * .14f, w * .14f, w * .86f, h - w * .14f), w * .1f, w * .1f, p)
                p.style = Paint.Style.FILL; p.color = 0xFFFFFFFF.toInt()
                val e = android.graphics.Path().apply { moveTo(w / 2, h * .5f - w * .2f); lineTo(w * .66f, h * .5f); lineTo(w / 2, h * .5f + w * .2f); lineTo(w * .34f, h * .5f); close() }
                c.drawPath(e, p)
            } else if (yuz >= SAHTE) {
                p.color = 0xFFD3202C.toInt()
                val yol = android.graphics.Path()
                for (i in 0 until 10) { val a = Math.PI * (i / 5.0 - .5); val q = w * (if (i % 2 == 0) .34f else .15f); val x = w / 2 + (q * Math.cos(a)).toFloat(); val y = h * .5f + (q * Math.sin(a)).toFloat(); if (i == 0) yol.moveTo(x, y) else yol.lineTo(x, y) }
                yol.close(); c.drawPath(yol, p)
            } else if (yuz >= 0) {
                p.color = RENKLER[yuz % 52 / 13]; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.create("sans-serif", Typeface.BOLD); p.textSize = w * .66f
                val s = "${yuz % 13 + 1}"
                if (s.length > 1) p.textScaleX = .86f
                c.drawText(s, w / 2, h * .56f, p)
                p.textScaleX = 1f; p.style = Paint.Style.STROKE; p.strokeWidth = w * .065f
                c.drawCircle(w / 2, h * .77f, w * .09f, p)
            }
        }
    }
}

/** Masa ve ıstaka zemini: keçe dokusu, kenar ve ahşap damarları. Boy ya da tema değişince bir kez çizilir. */
private fun zeminCiz(w: Int, h: Int, dp: Float, raf: Rect, satirAltlari: List<Float>, tema: Tema, ahsap: Boolean): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
    val c = android.graphics.Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val r = java.util.Random(7)
    p.shader = RadialGradient(w / 2f, h * .35f, w * .62f, tema.ic.toArgb(), tema.dis.toArgb(), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
    if (ahsap) {
        // keçe: kısa, soluk lifler
        p.strokeWidth = dp * .7f
        repeat(9000) { val x = r.nextFloat() * w; val y = r.nextFloat() * h; val a = r.nextFloat() * 6.28f; p.color = if (it % 2 == 0) 0x0DFFFFFF else 0x12000000; c.drawLine(x, y, x + Math.cos(a.toDouble()).toFloat() * 4 * dp, y + Math.sin(a.toDouble()).toFloat() * 4 * dp, p) }
        // ahşap masa kenarı
        p.style = Paint.Style.STROKE; p.strokeWidth = 14 * dp; p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF7A4B28.toInt(), 0xFF4A2B15.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        p.strokeWidth = 1.5f * dp; p.color = 0x66000000; c.drawRect(7.5f * dp, 7.5f * dp, w - 7.5f * dp, h - 7.5f * dp, p)
    }
    p.style = Paint.Style.FILL
    // ıstaka
    val rr = RectF(raf.left, raf.top, raf.right, raf.bottom)
    val k = 12 * dp
    p.color = 0x59000000; p.maskFilter = BlurMaskFilter(7 * dp, BlurMaskFilter.Blur.NORMAL)
    if (ahsap) c.drawRoundRect(RectF(rr.left, rr.top + 4 * dp, rr.right, rr.bottom + 5 * dp), k, k, p)
    p.maskFilter = null; p.color = 0xFF000000.toInt()
    p.shader = LinearGradient(0f, rr.top, 0f, rr.bottom, tema.raf1.toArgb(), tema.raf2.toArgb(), Shader.TileMode.CLAMP)
    c.drawRoundRect(rr, k, k, p); p.shader = null
    if (ahsap) {
        c.save(); c.clipPath(android.graphics.Path().apply { addRoundRect(rr, k, k, android.graphics.Path.Direction.CW) })
        p.style = Paint.Style.STROKE
        repeat(46) { i ->
            val y = rr.top + (i + r.nextFloat()) * rr.height() / 46
            val a = (1 + r.nextFloat() * 3) * dp
            p.strokeWidth = (.5f + r.nextFloat()) * dp; p.color = if (i % 3 == 0) 0x1AFFD9A8 else 0x24301505
            val yol = android.graphics.Path().apply { moveTo(rr.left, y); var x = rr.left; while (x < rr.right) { cubicTo(x + 40 * dp, y - a, x + 80 * dp, y + a, x + 120 * dp, y); x += 120 * dp } }
            c.drawPath(yol, p)
        }
        p.style = Paint.Style.FILL
        // taşların oturduğu iki basamak
        for (y in satirAltlari) { p.color = 0x59000000; c.drawRect(rr.left, y, rr.right, y + 3 * dp, p); p.color = 0x40FFE0B0; c.drawRect(rr.left, y + 3 * dp, rr.right, y + 4.2f * dp, p) }
        c.restore()
    }
    p.style = Paint.Style.STROKE; p.strokeWidth = (if (ahsap) 1.5f else 1f) * dp; p.color = tema.rafCizgi.toArgb(); c.drawRoundRect(rr, k, k, p)
}

/** Ekrandaki yerler (piksel). */
class Yerlesim(val w: Float, val h: Float, val dp: Float, val sutun: Int, val yuzbir: Boolean, solPay: Float, sagPay: Float) {
    val x0 = solPay + 12 * dp
    val x1 = w - sagPay - 12 * dp
    val yan = 104 * dp
    val ara = 2.5f * dp
    val tas = minOf((x1 - x0 - 2 * (yan + 10 * dp) - 20 * dp - ara * (sutun - 1)) / sutun, h * .41f / 2.95f)
    val tasH = tas * 1.38f
    val rafW = tas * sutun + ara * (sutun - 1) + 20 * dp
    val satirAra = tas * .2f
    val rafH = tasH * 2 + satirAra + 16 * dp + tas * .08f
    val raf = Rect(Offset(w / 2 + (solPay - sagPay) / 2 - rafW / 2, h - rafH - 10 * dp), androidx.compose.ui.geometry.Size(rafW, rafH))
    fun goz(i: Int) = Rect(Offset(raf.left + 10 * dp + i % sutun * (tas + ara), raf.top + 8 * dp + i / sutun * (tasH + satirAra)), androidx.compose.ui.geometry.Size(tas, tasH))
    fun gozBul(p: Offset): Int {
        if (p.y < raf.top - 6 * dp || p.x < raf.left - 6 * dp || p.x > raf.right + 6 * dp) return -1
        val s = if (p.y < raf.top + 8 * dp + tasH + satirAra / 2) 0 else 1
        return s * sutun + ((p.x - raf.left - 10 * dp) / (tas + ara)).toInt().coerceIn(0, sutun - 1)
    }
    val kucuk = 30 * dp
    private fun r(x: Float, y: Float, t: Float) = Rect(Offset(x, y), androidx.compose.ui.geometry.Size(t, t * 1.38f))
    val ustH = raf.top - 26 * dp
    /** Atılanlar: 0 benim (sağ alt), 1 sağdakinin (sağ üst), 2 karşının (sol üst), 3 soldakinin (sol alt) */
    val atik = arrayOf(
        r(x1 - 58 * dp, raf.top - 52 * dp, kucuk * 1.1f), r(x1 - 122 * dp, 12 * dp, kucuk), r(x0 + 92 * dp, 12 * dp, kucuk), r(x0 + 24 * dp, raf.top - 52 * dp, kucuk * 1.1f))
    val avatar = arrayOf(Offset(0f, 0f), Offset(x1 - 34 * dp, ustH * .36f), Offset((x0 + x1) / 2 - 30 * dp, 28 * dp), Offset(x0 + 34 * dp, ustH * .36f))
    private val om = if (yuzbir) x1 - 150 * dp else (x0 + x1) / 2
    private val ob = (if (yuzbir) 36 else 48) * dp
    private val oy = 62 * dp + (ustH - 62 * dp) * .42f - ob * .69f
    val deste = r(om - ob - 9 * dp, oy, ob)
    val gosterge = r(om + 9 * dp, oy, ob)
    val acik = Rect(x0 + 92 * dp, 62 * dp, om - ob - 26 * dp, ustH)

    /** Açılan perler, açan oyuncuya göre ayrı kutularda. Kutu dizilişlerinden taşı en büyük gösteren seçilir. */
    fun perler(masa: List<Per>, ben: Int): MasaDuzeni {
        val sahipler = SIRA.map { (ben + it) % 4 }.filter { p -> masa.any { it.sahip == p } }
        if (sahipler.isEmpty()) return MasaDuzeni(emptyList(), emptyList())
        val sol = sahipler.filter { (it - ben + 4) % 4 >= 2 }
        val sag = sahipler - sol.toSet()
        val dizilis = ArrayList<List<List<Int>>>().apply {
            add(listOf(sahipler))
            if (sahipler.size > 1) add(if (sol.isEmpty() || sag.isEmpty()) sahipler.map { listOf(it) } else listOf(sol, sag))
        }
        var t = 26 * dp
        while (true) {
            for (d in dizilis) dene(masa, d, t, t < 8 * dp)?.let { return it }
            t *= .95f
        }
    }

    private fun dene(masa: List<Per>, sutunlar: List<List<Int>>, t: Float, zorla: Boolean): MasaDuzeni? {
        val ara = 5 * dp
        val ic = 5 * dp
        val gen = (acik.width - ara * (sutunlar.size - 1)) / sutunlar.size
        val yandaAd = sutunlar.size == 1
        val yer = arrayOfNulls<Pair<Offset, Float>>(masa.size)
        val kutu = ArrayList<Pair<Int, Rect>>()
        sutunlar.forEachIndexed { s, l ->
            val x0 = acik.left + s * (gen + ara)
            var y = acik.top
            for (p in l) {
                val bas = x0 + ic + if (yandaAd) AD_GEN * dp else 0f
                val ust = y + ic + if (yandaAd) 0f else 13 * dp
                var x = bas
                var yy = ust
                masa.forEachIndexed { i, m ->
                    if (m.sahip != p) return@forEachIndexed
                    val g = m.taslar.size * (t + dp)
                    if (x + g > x0 + gen - ic && x > bas) { x = bas; yy += t * 1.38f + 4 * dp }
                    if (x + g > x0 + gen - ic && !zorla) return null
                    yer[i] = Offset(x, yy) to t; x += g + t * .4f
                }
                val alt = maxOf(yy + t * 1.38f + ic, y + 24 * dp)
                kutu.add(p to Rect(x0, y, x0 + gen, alt)); y = alt + 4 * dp
            }
            if (y - 4 * dp > acik.bottom && !zorla) return null
        }
        return MasaDuzeni(yer.map { it!! }, kutu)
    }
}

private const val AD_GEN = 50
/** Kutuların sırası, oturma düzenine göre: karşı, sol, sağ, ben */
private val SIRA = listOf(2, 3, 1, 0)
/** Oturma yerine göre oyuncu rengi: ben, sağ, karşı, sol */
private val OYUNCU_RENK = intArrayOf(0xFF4FC3F7.toInt(), 0xFFFF8A65.toInt(), 0xFFBA8CFF.toInt(), 0xFF9CCC65.toInt())

class MasaDuzeni(val yer: List<Pair<Offset, Float>>, val kutu: List<Pair<Int, Rect>>)

private class Hedef(val id: Int, val yuz: Int, val x: Float, val y: Float, val w: Float, val kaynak: Offset?)

@Composable
fun MasaEkrani() {
    val o = Kontrol.oyun ?: return
    val ben = Kontrol.ben
    val tema = TEMALAR[Kontrol.tema]
    val yog = LocalDensity.current
    var cikis by remember { mutableStateOf(false) }
    var onay by remember { mutableStateOf<Pair<String, String>?>(null) }
    var puanlar by remember { mutableStateOf(false) }
    BackHandler { cikis = true }
    val kesik = WindowInsets.displayCutout.asPaddingValues()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        if (w < h) return@BoxWithConstraints // yatay dönene kadar bekle
        val dp = yog.density
        val sol = with(yog) { kesik.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr).toPx() }
        val sag = with(yog) { kesik.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr).toPx() }
        val raf = Kontrol.raf
        val y = remember(w, h, raf.size, sol, sag) { Yerlesim(w, h, dp, raf.size / 2, o.yuzbir, sol, sag) }
        val duzen = remember(o, y, ben) { y.perler(o.masa, ben) }
        val masaYer = duzen.yer
        val zemin = remember(y, tema) { zeminCiz(w.toInt(), h.toInt(), dp, y.raf, listOf(y.goz(0).bottom, y.goz(raf.size / 2).bottom), tema, Kontrol.tema == 1) }
        val konum = remember(y) { HashMap<Int, FloatArray>() }
        var surukle by remember { mutableIntStateOf(-1) }   // taş, ya da -2 deste, -3 yandaki
        var parmak by remember { mutableStateOf(Offset.Zero) }
        var kare by remember { mutableIntStateOf(0) }
        // 101: yerdeki bir pere işlenebilen taşlar (okey zaten altın renginde)
        val islekler = remember(o, ben) { if (!o.yuzbir || o.durum != 0) emptySet() else o.eller[ben].filter { it >= 0 && !o.kural.okey(it) && o.islek(it) }.toSet() }
        val okeyAlan = remember(o, ben) { islekler.filter { o.okeyAlir(it) }.toSet() }
        val siraBende = o.durum == 0 && o.sira == ben

        /** Okey elde ve yerde ters durur; atılırsa yüzü görünür. */
        fun yuz(t: Int) = if (o.kural.okey(t)) -2 else t

        fun hedefler(): List<Hedef> {
            val l = ArrayList<Hedef>()
            for (q in 0..3) {
                val p = (ben + q) % 4
                val a = y.atik[q]
                o.atilan[p].takeLast(2).forEachIndexed { i, t -> l.add(Hedef(t, t, a.left - if (i == 0 && o.atilan[p].size > 1) 3 * dp else 0f, a.top - if (i == 0 && o.atilan[p].size > 1) 2 * dp else 0f, a.width, if (q == 0) null else y.avatar[q])) }
            }
            o.masa.forEachIndexed { i, p -> val (k, t) = masaYer[i]; p.taslar.forEachIndexed { j, x -> l.add(Hedef(x, yuz(x), k.x + j * (t + dp), k.y, t, if (p.sahip == ben) null else y.avatar[(p.sahip - ben + 4) % 4])) } }
            raf.forEachIndexed { i, t -> if (t >= 0 && t != surukle) { val g = y.goz(i); l.add(Hedef(t, yuz(t), g.left, g.top - if (t == Kontrol.secili) 7 * dp else 0f, g.width, y.deste.topLeft)) } }
            if (surukle >= 0) l.add(Hedef(surukle, yuz(surukle), parmak.x - y.tas * .6f, parmak.y - y.tasH * .95f, y.tas * 1.12f, null))
            return l
        }

        LaunchedEffect(o, raf, surukle, Kontrol.secili, y) {
            var son = 0L
            while (true) {
                var oynadi = false
                withFrameNanos { n ->
                    val dt = if (son == 0L) .016f else ((n - son) / 1e9f).coerceAtMost(.05f)
                    son = n
                    val k = 1 - Math.exp(-dt * 17.0).toFloat()
                    val hd = hedefler()
                    for (t in hd) {
                        val z = konum.getOrPut(t.id) { val b = t.kaynak; if (b != null && kare > 0) floatArrayOf(b.x, b.y, t.w * .8f) else floatArrayOf(t.x, t.y, t.w) }
                        val hiz = if (t.id == surukle) 1f else k
                        for ((i, v) in floatArrayOf(t.x, t.y, t.w).withIndex()) { val f = v - z[i]; if (Math.abs(f) < .4f) z[i] = v else { z[i] += f * hiz; oynadi = true } }
                    }
                    if (konum.size > hd.size) { val v = hd.map { it.id }.toSet(); konum.keys.retainAll(v) }
                    kare++
                }
                if (!oynadi && surukle < 0) break
            }
        }

        // 101: işlek taşlar tek tek kendiliğinden gider; taş sürüklenirken ya da seçiliyken bekler
        LaunchedEffect(o, raf, surukle, Kontrol.secili, Kontrol.oto) {
            if (!Kontrol.oto || surukle != -1 || Kontrol.secili >= 0) return@LaunchedEffect
            delay(750)
            val (per, cift) = Kontrol.perler()
            val koru = per.flatMap { it.taslar }.toSet() + if (o.acti[ben] == 2) cift.flatten() else emptyList()
            o.otoIsle(ben, koru)?.let { (t, m) -> Kontrol.hamle("isle $t $m", raf.indexOf(t)) }
        }

        fun birak(p: Offset, t: Int) {
            if (y.gozBul(p).let { it >= 0 && y.raf.inflate(6 * dp).contains(p) }) { Kontrol.koy(t, y.gozBul(p)); Kontrol.titre(8); return }
            val m = o.masa.indices.firstOrNull { i -> val (k, b) = masaYer[i]; Rect(k.x - b * .3f, k.y - b * .2f, k.x + o.masa[i].taslar.size * (b + dp) + b * .3f, k.y + b * 1.6f).contains(p) }
            when {
                m != null -> Kontrol.hamle("isle $t $m", raf.indexOf(t)) // alınan okey, konan taşın gözüne gelir
                !o.yuzbir && (y.gosterge.inflate(14 * dp).contains(p) || y.deste.inflate(14 * dp).contains(p)) -> Kontrol.hamle("bitir $t")
                p.y < y.raf.top && p.x > y.x1 - 130 * dp -> {
                    val son = o.eller[ben].size == 1
                    if (siraBende && o.asama == AT && !son && o.kural.okey(t)) onay = "at $t" to "Bu taş okey. ${if (o.yuzbir) "Atarsan 101 ceza yazılır." else "Atarsan elinden gider."} Yine de atılsın mı?"
                    else if (siraBende && o.asama == AT && !son && o.yuzbir && o.islek(t)) onay = "at $t" to "${if (o.okeyAlir(t)) "Bu taşla yerdeki okeyi alabilirsin." else "Bu taş yerdeki bir pere işleniyor."} Atarsan 101 ceza yazılır. Yine de atılsın mı?"
                    else Kontrol.hamle("at $t")
                }
            }
        }

        Canvas(Modifier.fillMaxSize().pointerInput(o, y, masaYer) {
            awaitEachGesture {
                val d = awaitFirstDown()
                val b = d.position
                val g = y.gozBul(b)
                val ne = when {
                    y.raf.contains(b) && g >= 0 && Kontrol.raf[g] >= 0 -> Kontrol.raf[g]
                    y.deste.inflate(12 * dp).contains(b) -> -2
                    y.atik[3].inflate(12 * dp).contains(b) -> -3
                    else -> -1
                }
                var gitti = false
                var son = b
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == d.id } ?: break
                    son = c.position
                    if (!gitti && (son - b).getDistance() > viewConfiguration.touchSlop && ne != -1) { gitti = true; Kontrol.secili = -1; if (ne >= 0) { parmak = son; surukle = ne; Kontrol.titre(8) } }
                    if (gitti) parmak = son
                    c.consume()
                    if (!c.pressed) break
                }
                surukle = -1
                val bekle = o.durum == 0 && o.sira == ben && o.asama == CEK
                if (gitti && ne >= 0) birak(son, ne)
                else if (ne == -2 && (bekle || Kontrol.secili < 0)) Kontrol.hamle("cek", if (gitti) y.gozBul(son) else -1)
                else if (ne == -3 && (bekle || Kontrol.secili < 0)) Kontrol.hamle("al", if (gitti) y.gozBul(son) else -1)
                else if (!gitti) {
                    val s = Kontrol.secili
                    if (ne >= 0) Kontrol.secili = if (s == ne) -1 else ne
                    else if (s >= 0) { Kontrol.secili = -1; birak(b, s) }
                }
            }
        }) {
            kare // yeniden çizimi tetikler
            val boya = Paint(Paint.ANTI_ALIAS_FLAG)
            drawIntoCanvas { cc ->
                val c = cc.nativeCanvas
                c.drawBitmap(zemin, 0f, 0f, null)
                boya.style = Paint.Style.STROKE; boya.strokeWidth = dp
                // atma yerleri
                boya.color = tema.yazi.copy(alpha = .22f).toArgb()
                for (a in y.atik) c.drawRoundRect(RectF(a.left, a.top, a.right, a.bottom), a.width * .15f, a.width * .15f, boya)
                boya.style = Paint.Style.FILL
                fun yaz(s: String, x: Float, yy: Float, b: Float, kalin: Boolean, al: Paint.Align = Paint.Align.CENTER, sf: Float = 1f) {
                    boya.typeface = Typeface.create(if (kalin) "sans-serif-medium" else "sans-serif", Typeface.NORMAL); boya.textSize = b * dp; boya.textAlign = al; boya.color = tema.yazi.copy(alpha = sf).toArgb(); c.drawText(s, x, yy, boya)
                }
                // oyuncular
                for (q in 1..3) {
                    val p = (ben + q) % 4
                    val a = y.avatar[q]
                    val r = 19 * dp
                    // oyuncu kartı
                    val kart = if (q == 2) RectF(a.x - 25 * dp, a.y - 24 * dp, a.x + 122 * dp, a.y + 24 * dp) else RectF(a.x - 33 * dp, a.y - 25 * dp, a.x + 33 * dp, a.y + 55 * dp)
                    boya.color = if (Kontrol.tema == 2) 0xB3FFFFFF.toInt() else 0x52000000; c.drawRoundRect(kart, 13 * dp, 13 * dp, boya)
                    if (o.durum == 0 && o.sira == p) { boya.style = Paint.Style.STROKE; boya.strokeWidth = 2 * dp; boya.color = tema.vurgu.toArgb(); c.drawRoundRect(kart, 13 * dp, 13 * dp, boya); boya.style = Paint.Style.FILL }
                    boya.color = tema.dugme.toArgb(); c.drawCircle(a.x, a.y, r, boya)
                    boya.style = Paint.Style.STROKE; val s = o.durum == 0 && o.sira == p; boya.strokeWidth = (if (s) 3.5f else 1.5f) * dp; boya.color = (if (s) tema.vurgu else if (o.yuzbir && o.acti[p] != 0) Color(OYUNCU_RENK[q]) else tema.yazi.copy(alpha = .3f)).toArgb(); c.drawCircle(a.x, a.y, r, boya); boya.style = Paint.Style.FILL
                    yaz(o.adlar[p].take(1).uppercase(), a.x, a.y + 5.5f * dp, 16f, true)
                    val ad = o.adlar[p].take(10) + if (o.es(p, ben)) " (eş)" else ""
                    val alt = if (o.yuzbir) "${o.eller[p].size} taş" + when (o.acti[p]) { 1 -> " · açtı"; 2 -> " · çift"; else -> "" } else "${o.puan[p]} puan"
                    if (q == 2) { yaz(ad, a.x + 27 * dp, a.y - 2 * dp, 13f, true, Paint.Align.LEFT); yaz(alt, a.x + 27 * dp, a.y + 13 * dp, 11.5f, false, Paint.Align.LEFT, .8f) }
                    else { yaz(ad, a.x, a.y + 34 * dp, 13f, true); yaz(alt, a.x, a.y + 48 * dp, 11.5f, false, Paint.Align.CENTER, .8f) }
                }
                // açılan taşların kutuları: her oyuncunun rengi ve adı ayrı
                for ((p, k) in duzen.kutu) {
                    val q = (p - ben + 4) % 4
                    val rf = RectF(k.left, k.top, k.right, k.bottom)
                    boya.color = Color(OYUNCU_RENK[q]).copy(alpha = .16f).toArgb(); c.drawRoundRect(rf, 8 * dp, 8 * dp, boya)
                    boya.style = Paint.Style.STROKE; boya.strokeWidth = 1.5f * dp; boya.color = Color(OYUNCU_RENK[q]).copy(alpha = .85f).toArgb(); c.drawRoundRect(rf, 8 * dp, 8 * dp, boya); boya.style = Paint.Style.FILL
                    val ad = if (p == ben) "Sen" else o.adlar[p]
                    if (duzen.kutu.none { it.second.left != k.left }) yaz(ad.take(7), k.left + 7 * dp, k.top + 16 * dp, 11.5f, true, Paint.Align.LEFT)
                    else yaz(ad.take(14), k.left + 7 * dp, k.top + 13 * dp, 10.5f, true, Paint.Align.LEFT)
                }
                // deste ve gösterge
                val n = o.deste.size
                val db = TasResim.al(-1, y.deste.width.toInt())
                for (i in 0 until minOf(3, (n + 9) / 10)) c.drawBitmap(db, y.deste.left, y.deste.top - i * 2.5f * dp, null)
                c.drawBitmap(TasResim.al(o.gosterge, y.gosterge.width.toInt()), y.gosterge.left, y.gosterge.top, null)
                yaz("$n taş", y.deste.center.x, y.deste.bottom + 19 * dp, 11.5f, true, Paint.Align.CENTER, .85f)
                yaz("Gösterge", y.gosterge.center.x, y.gosterge.bottom + 19 * dp, 11.5f, true, Paint.Align.CENTER, .85f)
                // çekilecek yerler parlasın
                if (siraBende && o.asama == CEK) { boya.style = Paint.Style.STROKE; boya.strokeWidth = 2.5f * dp; boya.color = tema.vurgu.toArgb()
                    for (a in if (o.alabilir(ben)) listOf(y.deste, y.atik[3]) else listOf(y.deste)) c.drawRoundRect(RectF(a.left - 3 * dp, a.top - 7 * dp, a.right + 3 * dp, a.bottom + 4 * dp), 8 * dp, 8 * dp, boya); boya.style = Paint.Style.FILL }
                val sf = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                for (t in hedefler()) {
                    val z = konum[t.id] ?: floatArrayOf(t.x, t.y, t.w)
                    val b = TasResim.al(minOf(t.yuz, SAHTE), t.w.toInt())
                    val o2 = z[2] / t.w
                    c.drawBitmap(b, null, RectF(z[0], z[1], z[0] + b.width * o2, z[1] + b.height * o2), sf)
                    if (t.id in islekler) {
                        val r = z[2] * .19f
                        val mx = z[0] + z[2] - r * .55f
                        val my = z[1] + r * .45f
                        boya.color = 0xFFFFFFFF.toInt(); c.drawCircle(mx, my, r * 1.2f, boya)
                        boya.color = if (t.id in okeyAlan) 0xFFD98A00.toInt() else 0xFF12A150.toInt(); c.drawCircle(mx, my, r, boya)
                        boya.color = 0xFFFFFFFF.toInt(); boya.style = Paint.Style.STROKE; boya.strokeWidth = r * .32f; boya.strokeCap = Paint.Cap.ROUND
                        c.drawLine(mx - r * .5f, my, mx + r * .5f, my, boya); c.drawLine(mx, my - r * .5f, mx, my + r * .5f, boya)
                        boya.style = Paint.Style.FILL
                    }
                    if (o.kural.okey(t.id)) { boya.style = Paint.Style.STROKE; boya.strokeWidth = maxOf(1.5f * dp, z[2] * .06f); boya.color = 0xFFFFF0B8.toInt(); c.drawRoundRect(RectF(z[0], z[1], z[0] + z[2], z[1] + z[2] * 1.38f), z[2] * .15f, z[2] * .15f, boya); boya.style = Paint.Style.FILL }
                }
            }
        }

        // Ekran okuyucu için adlar
        fun Modifier.yer(r: Rect) = this.offset { androidx.compose.ui.unit.IntOffset(r.left.toInt(), r.top.toInt()) }.size((r.width / dp).dp, (r.height / dp).dp)
        Box(Modifier.yer(y.deste).semantics { contentDescription = "Deste, ${o.deste.size} taş" })
        Box(Modifier.yer(y.atik[3]).semantics { contentDescription = "Soldakinin attığı" + (o.atilan[o.sol(ben)].lastOrNull()?.let { " " + tasAdi(o.kural, it) } ?: "") })
        Box(Modifier.yer(y.atik[0]).semantics { contentDescription = "Taş at" })
        raf.forEachIndexed { i, t -> if (t >= 0) Box(Modifier.yer(y.goz(i)).semantics { contentDescription = tasAdi(o.kural, t) + if (t in okeyAlan) ", yerdeki okeyi alır" else if (t in islekler) ", işlek" else "" }) }

        // üst yazı
        Row(Modifier.padding(start = (y.x0 / dp).dp, top = 14.dp).clip(RoundedCornerShape(12.dp)).clickable { puanlar = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text((if (o.yuzbir) "101 · ${o.elNo}/${o.elSayisi}" else "Okey · ${o.elNo}") + "\nPuan: ${o.puan[ben]}", color = tema.yazi, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
        }
        // durum
        val bilgi = Kontrol.mesaj ?: if (siraBende) (if (o.asama == CEK) "Sıra sende · taş çek" else if (o.yuzbir && o.alinan >= 0 && o.alinan in o.eller[ben]) "Aldığın taşı kullan ya da geri koy" else "Sıra sende · taş at") else if (o.durum == 0 && o.haber.startsWith(o.adlar[ben] + " ")) "${o.adlar[o.sira]} oynuyor" else o.haber
        LaunchedEffect(Kontrol.mesaj) { if (Kontrol.mesaj != null) { delay(2600); Kontrol.mesaj = null } }
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(0, (y.raf.top - 27 * dp).toInt()) }.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val v = siraBende || Kontrol.mesaj != null
            Text(bilgi, Modifier.offset(x = ((sol - sag) / 2 / dp).dp).clip(RoundedCornerShape(50)).background(if (Kontrol.mesaj != null) Color(0xFFC62F2F) else if (v) tema.vurgu else tema.dugme).padding(horizontal = 14.dp, vertical = 3.dp),
                color = if (Kontrol.mesaj != null) Color.White else if (v) tema.vurguYazi else tema.yazi, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }

        // düğmeler
        val dh = ((y.raf.height / dp - 6) / 2).dp
        val dw = ((y.raf.left - y.x0) / dp - 8).dp
        Column(Modifier.yer(Rect(y.x0, y.raf.top, y.raf.left, y.raf.bottom)), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Dugme("Seri diz", tema, dw, dh) { Kontrol.diz(false); Kontrol.titre() }
            Dugme("Çift diz", tema, dw, dh) { Kontrol.diz(true); Kontrol.titre() }
        }
        Column(Modifier.yer(Rect(y.raf.right + 8 * dp, y.raf.top, y.x1, y.raf.bottom)), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (o.yuzbir) {
                val (per, cift) = remember(o, raf) { Kontrol.perler() }
                val top = per.sumOf { it.toplam }
                val ciftle = o.acti[ben] == 2 || o.acti[ben] == 0 && cift.size >= o.ciftSinir && top < o.sinir || o.acti[ben] == 1 && per.isEmpty() && cift.isNotEmpty() && o.ciftci(ben) >= 0
                val oyna = siraBende && o.asama == AT
                if (oyna && o.alinan >= 0 && o.alinan in o.eller[ben]) Dugme("Geri koy", tema, dw, dh) { Kontrol.hamle("geri") }
                else Dugme(if (ciftle) "${cift.size} çift" else "$top", tema, dw, dh, alt = if (o.acti[ben] == 0) (if (ciftle) "açma sayın" else "açmak için ${o.sinir}") else "ıstakandaki per") {}
                val g = if (ciftle) cift else per.map { it.taslar }
                val ac = oyna && g.isNotEmpty() && (o.acti[ben] != 0 || ciftle || top >= o.sinir)
                Dugme(if (o.acti[ben] == 0) "Elini aç" else if (ciftle && o.acti[ben] == 1) "Çift işle" else "Per indir", tema, dw, dh, ana = true, acik = ac) {
                    // Atacak taş kalsın
                    val kalan = o.eller[ben].size - g.sumOf { it.size }
                    if (kalan < 1 && ciftle && g.size > 1 && o.acti[ben] != 0) Kontrol.hamle("ac " + g.dropLast(1).joinToString(";") { it.joinToString(",") })
                    else if (kalan < 1) {
                        val i = g.indexOfFirst { it.size > 3 }
                        if (i < 0) Kontrol.soyle("Atmak için bir taş kalmalı") else Kontrol.hamle("ac " + g.mapIndexed { j, x -> if (j != i) x else if (per[i].tur == 'S') x.drop(1) else x.dropLast(1) }.joinToString(";") { it.joinToString(",") })
                    } else Kontrol.hamle("ac " + g.joinToString(";") { it.joinToString(",") })
                }
            } else {
                val biten by produceState(emptyList<Int>(), o) { value = if (siraBende && o.asama == AT) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { o.bitirenler(ben) } else emptyList() }
                val gos = siraBende && o.gosterdi < 0 && o.tur < 4 && (o.tur == 0 || o.asama == CEK) && o.eller[ben].any { it in 0 until SAHTE && it % 52 == o.gosterge % 52 }
                Dugme("Gösterge", tema, dw, dh, acik = gos) { Kontrol.hamle("goster") }
                Dugme("Eli bitir", tema, dw, dh, ana = true, acik = biten.isNotEmpty()) { biten.firstOrNull()?.let { Kontrol.hamle("bitir $it") } }
            }
        }

        onay?.let { (k, s) -> Pencere(tema, { onay = null }) { Text(s, color = tema.yazi, fontSize = 15.sp, lineHeight = 21.sp); Spacer(Modifier.height(16.dp)); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Dugme("Vazgeç", tema, 130.dp, 46.dp) { onay = null }; Dugme("At", tema, 130.dp, 46.dp, ana = true) { onay = null; Kontrol.hamle(k) } } } }
        if (cikis) Pencere(tema, { cikis = false }) {
            Text(when (Kontrol.mod) { Mod.YEREL -> "Oyun kaydedildi, sonra kaldığın yerden sürer."; Mod.EV -> "Masayı sen kurdun. Çıkarsan oyun herkes için biter."; Mod.KONUK -> "Çıkarsan yerine bilgisayar oynar." }, color = tema.yazi, fontSize = 15.sp, lineHeight = 21.sp)
            Spacer(Modifier.height(16.dp)); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Dugme("Oyuna dön", tema, 130.dp, 46.dp) { cikis = false }; Dugme("Çık", tema, 130.dp, 46.dp, ana = true) { cikis = false; Kontrol.cik() } }
        }
        if (o.durum != 0 || puanlar) {
            var goster by remember(o.elNo, o.durum, puanlar) { mutableStateOf(puanlar) }
            LaunchedEffect(o.elNo, o.durum) { delay(900); goster = true }
            if (goster) Pencere(tema, { if (o.durum == 0) puanlar = false }) { Puanlar(o, tema) { puanlar = false } }
        }
        // Oyunu kazanınca (eşliyse eşin kazanınca da) büyük, eli bitirince küçük kutlama
        val kutla = if (o.durum == 2 && ben in o.kazananlar()) 2 else if (o.durum == 1 && o.bitiren == ben) 1 else 0
        if (kutla > 0) key(o.elNo, kutla) {
            var basla by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { delay(if (kutla == 2) 900 else 250); basla = true; Kontrol.kutla(kutla == 2) }
            if (basla) Konfeti(kutla == 2)
        }
    }
}

fun tasAdi(k: Kural, t: Int) = if (t >= SAHTE) "Sahte okey" else (if (k.okey(t)) "Okey, " else "") + "${RENKAD[t % 52 / 13]} ${t % 13 + 1}"

@Composable
private fun ColumnScope.Puanlar(o: Oyun, tema: Tema, kapat: () -> Unit) {
    val ben = Kontrol.ben
    val kaz = if (o.durum == 2) o.kazananlar() else emptyList()
    Text(if (o.durum == 2) (if (ben in kaz) "Oyunu kazandın" else kaz.joinToString(" ve ") { o.adlar[it] } + " kazandı") else if (o.durum == 1) (if (o.bitiren == ben) "Eli bitirdin" else o.bitisSekli) else "Puanlar", color = tema.yazi, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    if (o.durum == 2) Text(if (o.bitiren == ben) "Son eli sen bitirdin" else o.bitisSekli, color = tema.yazi.copy(alpha = .75f), fontSize = 13.sp)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.width(380.dp)) { listOf("" to 1.6f, "Bu el" to 1f, "Toplam" to 1f).forEach { (s, a) -> Text(s, Modifier.weight(a), color = tema.yazi.copy(alpha = .7f), fontSize = 12.sp, textAlign = if (a > 1) TextAlign.Start else TextAlign.End) } }
    for (q in 0..3) {
        val p = (ben + q) % 4
        Row(Modifier.width(380.dp).padding(vertical = 4.dp)) {
            val f = if (p == o.bitiren || p in kaz) FontWeight.Bold else FontWeight.Normal
            Text(o.adlar[p] + if (o.es(p, ben)) " (eş)" else "", Modifier.weight(1.6f), color = if (p in kaz) tema.vurgu else tema.yazi, fontSize = 15.sp, fontWeight = f, maxLines = 1)
            val e = if (o.durum != 0) o.elPuan[p] else 0
            Text(if (o.durum == 0) "–" else if (e > 0) "+$e" else "$e", Modifier.weight(1f), color = tema.yazi, fontSize = 15.sp, textAlign = TextAlign.End)
            Text("${o.puan[p]}", Modifier.weight(1f), color = tema.yazi, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
        }
    }
    if (o.yuzbir) Text("En az puanı olan kazanır", color = tema.yazi.copy(alpha = .7f), fontSize = 12.sp)
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (o.durum) {
            0 -> Dugme("Kapat", tema, 150.dp, 46.dp, ana = true) { kapat() }
            1 -> if (Kontrol.mod == Mod.KONUK) Text("Masayı kuranın yeni eli başlatması bekleniyor", color = tema.yazi, fontSize = 14.sp) else Dugme("Sonraki el", tema, 180.dp, 46.dp, ana = true) { kapat(); Kontrol.hamle("yeni") }
            else -> {
                Dugme("Ana ekran", tema, 150.dp, 46.dp) { Kontrol.cik() }
                if (Kontrol.mod != Mod.KONUK) Dugme("Yeni oyun", tema, 150.dp, 46.dp, ana = true) { kapat(); val y = Oyun(o.yuzbir, o.esli, o.elSayisi, o.katlamali, o.zorluk, o.adlar.clone(), o.bot.clone()); y.no = o.no; Kontrol.baslat(y) }
            }
        }
    }
}

@Composable
fun Pencere(tema: Tema, kapat: () -> Unit, ic: @Composable ColumnScope.() -> Unit) {
    val es = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(es, null) { kapat() }, contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).padding(16.dp).clip(RoundedCornerShape(26.dp)).background(tema.dis).border(1.dp, tema.dugmeCizgi, RoundedCornerShape(26.dp)).clickable(es, null) {}.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, content = ic)
    }
}

@Composable
fun Dugme(s: String, tema: Tema, w: Dp, h: Dp, ana: Boolean = false, acik: Boolean = true, alt: String? = null, bas: () -> Unit) {
    Column(Modifier.size(w, h).alpha(if (acik) 1f else .4f).clip(RoundedCornerShape(15.dp)).background(if (ana) tema.vurgu else tema.dugme).then(if (ana) Modifier else Modifier.border(1.dp, tema.dugmeCizgi, RoundedCornerShape(15.dp))).clickable(enabled = acik && alt == null) { bas() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(s, color = if (ana) tema.vurguYazi else tema.yazi, fontSize = if (alt != null) 19.sp else 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (alt != null) Text(alt, color = tema.yazi.copy(alpha = .8f), fontSize = 10.5.sp, lineHeight = 13.sp, maxLines = 1)
    }
}
