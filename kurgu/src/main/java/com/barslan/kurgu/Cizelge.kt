package com.barslan.kurgu

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Üst üste gelen yazılar ayrı satırlara dizilir. */
fun satirla(l: List<Yazi>): Map<Long, Int> { val son = ArrayList<Long>(); val m = HashMap<Long, Int>(); l.sortedBy { it.bas }.forEach { y -> val s = son.indexOfFirst { it <= y.bas }.let { if (it < 0) { son.add(0); son.lastIndex } else it }; son[s] = y.son; m[y.id] = s }; return m }

/** Zaman çizgisi: ortadaki çizgi şu an. Sürükleyince gezer, iki parmakla yakınlaşır, seçili parçanın kenarı kırpar. */
@Composable
fun Cizelge(e: Editor, m: Modifier = Modifier) {
    val c = LocalContext.current; val p = e.p; val o = e.oynat; val olcer = rememberTextMeasurer(); var ppm by remember { mutableFloatStateOf(0f) } // 1 ms kaç piksel
    val satir = remember(p.yazilar) { satirla(p.yazilar) }; val satirSay = min(3, (satir.values.maxOrNull() ?: -1) + 1)
    var yenile by remember { mutableIntStateOf(0) }; val istek = remember { LinkedHashMap<String, Triple<Klip, Long, Int>>() }
    LaunchedEffect(Unit) { while (true) { val i = synchronized(istek) { istek.entries.lastOrNull()?.also { istek.remove(it.key) } }
        if (i == null) delay(80) else { withContext(Dispatchers.IO) { val (k, ms, b) = i.value; Kareler.al(c, k, ms, b) }; yenile++ } } }
    val yazBoy = 27.dp; val klipBoy = 58.dp; val muzBoy = 27.dp; val cetvel = 18.dp; val ara = 5.dp
    Canvas(m.fillMaxWidth().height(cetvel + klipBoy + ara + (yazBoy + 3.dp) * satirSay + muzBoy + 6.dp).pointerInput(Unit) {
        val tut = 22.dp.toPx(); val y0 = cetvel.toPx(); val kb = klipBoy.toPx(); val sat = (yazBoy + 3.dp).toPx()
        awaitEachGesture {
            val d = awaitFirstDown(); val x0 = d.position.x; val y = d.position.y; val pr = e.p; val sag = size.width / 2f; val t0 = o.t; fun yer(ms: Long) = sag + (ms - t0) * ppm
            // Ne tutuldu: 1 klip başı, 2 klip sonu, 3 yazı başı, 4 yazı sonu, 5 yazı
            var ne = 0; val si = pr.klipler.indexOfFirst { it.id == e.klipSec }; val sy = pr.yazilar.firstOrNull { it.id == e.yaziSec }; val yy = y0 + kb + ara.toPx()
            if (si >= 0 && y in y0..y0 + kb) { val a = yer(pr.baslangic(si)); val b = yer(pr.baslangic(si) + pr.klipler[si].sure); if (abs(x0 - a + tut * .3f) < tut) ne = 1 else if (abs(x0 - b - tut * .3f) < tut) ne = 2 }
            if (sy != null) { val s = satirla(pr.yazilar)[sy.id] ?: 0; if (y in yy + s * sat..yy + (s + 1) * sat) { val a = yer(sy.bas); val b = yer(sy.son); if (abs(x0 - a + tut * .3f) < tut) ne = 3 else if (abs(x0 - b - tut * .3f) < tut) ne = 4 else if (x0 in a..b) ne = 5 } }
            var suruk = false; var iki = false; var top = 0f; var kaydi = false
            while (true) {
                val ev = awaitPointerEvent(); val bas = ev.changes.filter { it.pressed }
                if (bas.isEmpty()) break
                if (bas.size > 1) { iki = true; ppm = (ppm * ev.calculateZoom()).coerceIn(.012f, .9f); ev.changes.forEach { it.consume() }; continue }
                if (iki) continue
                val dx = bas[0].positionChange().x; top += dx; if (!suruk && abs(top) > viewConfiguration.touchSlop) { suruk = true; if (o.oynuyor) o.dur() }
                if (suruk) {
                    bas[0].consume(); val ms = (top / ppm).toLong()
                    if (ne == 0) o.git(t0 - ms, false)
                    else { if (!kaydi) { e.anla(); kaydi = true }
                        when (ne) {
                            1, 2 -> { val k = pr.klipler[si]; val kd = if (k.tur == Tur.FOTO) ms else (ms * k.hiz).toLong(); val ek = if (k.tur == Tur.FOTO) EN_KISA else (EN_KISA * k.hiz).toLong()
                                val y1 = if (ne == 1) { if (k.tur == Tur.FOTO) k.copy(son = (k.son - kd).coerceIn(k.bas + ek, k.bas + k.kaynak)) else k.copy(bas = (k.bas + kd).coerceIn(0, max(0, k.son - ek))) } else k.copy(son = (k.son + kd).coerceIn(k.bas + ek, if (k.tur == Tur.FOTO) k.bas + k.kaynak else max(k.bas + ek, k.kaynak)))
                                e.kirpiliyor = true; e.sessiz(pr.copy(klipler = pr.klipler.toMutableList().apply { set(si, y1) })); e.kirpAn = if (ne == 1) y1.bas else y1.son }
                            3 -> e.sessiz(pr.yazi(sy!!.id) { it.copy(bas = (sy.bas + ms).coerceIn(0, sy.son - EN_KISA)) }); 4 -> e.sessiz(pr.yazi(sy!!.id) { it.copy(son = (sy.son + ms).coerceIn(sy.bas + EN_KISA, max(sy.bas + EN_KISA, pr.toplam))) })
                            5 -> { val u = sy!!.son - sy.bas; val b = (sy.bas + ms).coerceIn(0, max(0, pr.toplam - u)); e.sessiz(pr.yazi(sy.id) { it.copy(bas = b, son = b + u) }) }
                        } }
                }
            }
            if (suruk && ne == 0 && !iki) o.git(o.t, true)
            if (kaydi) { e.kirpiliyor = false; e.bitir(if (ne == 1) e.p.baslangic(si) else if (ne == 2) e.p.baslangic(si) + e.p.klipler[si].sure - 1 else o.t) }
            if (!suruk && !iki) {
                if (y in y0..y0 + kb) {
                    val ms = (t0 + (x0 - sag) / ppm).toLong(); val g = (0 until pr.klipler.lastIndex).firstOrNull { abs(x0 - yer(pr.baslangic(it + 1))) < 15.dp.toPx() }
                    if (g != null) { e.gecisSec(g) } else if (ms in 0 until pr.toplam) { val k = pr.klipler[pr.sira(ms)]; e.klipDokun(k.id) } else e.birak()
                } else if (y > yy) { val s = ((y - yy) / sat).toInt(); val ms = (t0 + (x0 - sag) / ppm).toLong(); val r = satirla(pr.yazilar); val v = pr.yazilar.firstOrNull { ms in it.bas until it.son && min(2, r[it.id] ?: 0) == s }
                    if (v != null) e.yaziDokun(v.id) else if (y > yy + min(3, (r.values.maxOrNull() ?: -1) + 1) * sat) e.ac("muzik") else e.birak() }
                else e.birak()
            }
        }
    }) {
        if (ppm == 0f) ppm = 52.dp.toPx() / 1000f
        yenile; val t = o.t; val orta = size.width / 2; val y0 = cetvel.toPx(); val kb = klipBoy.toPx(); fun yer(ms: Long) = orta + (ms - t) * ppm
        // Cetvel
        val adim = listOf(500L, 1000L, 2000L, 5000L, 10_000L, 30_000L, 60_000L).first { it * ppm > 52.dp.toPx() || it == 60_000L }; var s = max(0L, (t - (orta / ppm).toLong()) / adim * adim)
        while (yer(s) < size.width && s <= p.toplam + adim) { val x = yer(s); if (x > -40) { val l = olcer.measure(if (adim < 1000 && s % 1000 != 0L) "·" else sureYaz(s), TextStyle(color = Color(0xFF7D8494), fontSize = 10.sp)); drawText(l, topLeft = Offset(x - l.size.width / 2f, 0f)) }; s += adim }
        // Klipler
        var a = 0L
        p.klipler.forEachIndexed { i, k ->
            val x1 = yer(a) + 1.dp.toPx(); val x2 = yer(a + k.sure) - 1.dp.toPx(); a += k.sure
            if (x2 > 0 && x1 < size.width) {
                val yol = Path().apply { addRoundRect(RoundRect(x1, y0, max(x2, x1 + 2), y0 + kb, CornerRadius(9.dp.toPx()))) }
                clipPath(yol) {
                    drawRect(Color(0xFF2A2F3A), Offset(x1, y0), Size(x2 - x1, kb)); val en = kb * .8f; val b = 160; var x = x1 + max(0f, ((0 - x1) / en).toInt() * en)
                    while (x < min(x2, size.width)) { val ic = ((x - x1) / ppm).toLong(); val ms = k.kaynakta(ic) / 500 * 500; val r = Kareler.hazir(k, ms, b)
                        if (r != null) kaplaCiz(r, x, y0, en, kb) else synchronized(istek) { istek["${k.uri}|$ms"] = Triple(k, ms, b); while (istek.size > 60) istek.remove(istek.keys.first()) }; x += en }
                    if (k.hiz != 1f || k.tur == Tur.VIDEO && k.ses < .01f) { val l = olcer.measure(listOfNotNull(if (k.hiz != 1f) hizYaz(k.hiz) else null, if (k.tur == Tur.VIDEO && k.ses < .01f) "sessiz" else null).joinToString(" · "), TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold))
                        drawRoundRect(Color(0xAA000000), Offset(x1 + 5.dp.toPx(), y0 + 4.dp.toPx()), Size(l.size.width + 10.dp.toPx(), l.size.height + 2.dp.toPx()), CornerRadius(6.dp.toPx())); drawText(l, topLeft = Offset(x1 + 10.dp.toPx(), y0 + 5.dp.toPx())) }
                }
                if (k.id == e.klipSec) secim(x1, x2, y0, kb, Vurgu)
            }
        }
        // Geçiş düğmeleri
        if (e.klipSec == null) for (i in 0 until p.klipler.lastIndex) { val x = yer(p.baslangic(i + 1)); if (x > -30 && x < size.width + 30) { val r = 10.dp.toPx(); val var_ = p.klipler[i].gecis != Gecis.YOK
            drawRoundRect(if (var_) Vurgu else Color.White, Offset(x - r, y0 + kb / 2 - r), Size(r * 2, r * 2), CornerRadius(6.dp.toPx())); val q = if (var_) Color.White else Color(0xFF20242E); val w = 3.6f.dp.toPx()
            drawLine(q, Offset(x - w, y0 + kb / 2), Offset(x + w, y0 + kb / 2), 1.8f.dp.toPx()); if (!var_) drawLine(q, Offset(x, y0 + kb / 2 - w), Offset(x, y0 + kb / 2 + w), 1.8f.dp.toPx()) } }
        // Yazılar
        val yy = y0 + kb + ara.toPx(); val yb = yazBoy.toPx(); val sat = yb + 3.dp.toPx()
        fun serit(x1: Float, x2: Float, y: Float, r: Color, ad: String) { if (x2 < 0 || x1 > size.width || x2 - x1 < 2) return; drawRoundRect(r, Offset(x1, y), Size(x2 - x1, yb), CornerRadius(7.dp.toPx())); val b = max(x1, 0f) + 8.dp.toPx(); val g = (min(x2, size.width) - b - 6.dp.toPx()).toInt()
            if (g > 14) clipRect(x1, y, x2, y + yb) { val l = olcer.measure(ad, TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold), TextOverflow.Ellipsis, maxLines = 1, softWrap = false, constraints = Constraints(maxWidth = g)); drawText(l, topLeft = Offset(b, y + (yb - l.size.height) / 2)) } }
        p.yazilar.forEach { y -> val r = min(2, satir[y.id] ?: 0); val x1 = yer(y.bas); val x2 = yer(y.son) - 1.dp.toPx(); serit(x1, x2, yy + r * sat, if (y.cikartma) Color(0xFFB4712B) else Color(0xFF3D74D9), y.metin.replace('\n', ' ')); if (y.id == e.yaziSec) secim(x1, x2, yy + r * sat, yb, Color.White) }
        val my = yy + satirSay * sat; val mm = p.muzik
        if (p.toplam > 0) serit(yer(0), yer(p.toplam), my, if (mm != null) Color(0xFF1E8E6E) else Color(0xFF232833), if (mm != null) "♪  ${mm.ad}" else "+  Müzik ekle")
        drawLine(Color.White, Offset(orta, y0 - 4.dp.toPx()), Offset(orta, size.height), 2.dp.toPx())
    }
}
private fun DrawScope.secim(x1: Float, x2: Float, y: Float, h: Float, r: Color) {
    drawRoundRect(r, Offset(x1, y), Size(max(4f, x2 - x1), h), CornerRadius(9.dp.toPx()), style = Stroke(2.6f.dp.toPx())); val g = 13.dp.toPx(); val c = CornerRadius(5.dp.toPx())
    for (x in listOf(x1 - g + 1.dp.toPx(), x2 - 1.dp.toPx())) { drawRoundRect(r, Offset(x, y), Size(g, h), c); drawLine(if (r == Color.White) Color(0xFF3D74D9) else Color.White, Offset(x + g / 2, y + h * .34f), Offset(x + g / 2, y + h * .66f), 2.dp.toPx()) }
}
private fun DrawScope.kaplaCiz(b: Bitmap, x: Float, y: Float, w: Float, h: Float) {
    val s = max(w / b.width, h / b.height); val kw = min(b.width, (w / s).toInt()).coerceAtLeast(1); val kh = min(b.height, (h / s).toInt()).coerceAtLeast(1)
    drawImage(b.asImageBitmap(), IntOffset((b.width - kw) / 2, (b.height - kh) / 2), IntSize(kw, kh), IntOffset(x.toInt(), y.toInt()), IntSize(w.toInt() + 1, h.toInt()))
}
fun sureYaz(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
fun hizYaz(h: Float) = (if (h % 1f == 0f) "%.0f" else if (h * 10 % 1f == 0f) "%.1f" else "%.2f").format(java.util.Locale("tr"), h) + "×"
