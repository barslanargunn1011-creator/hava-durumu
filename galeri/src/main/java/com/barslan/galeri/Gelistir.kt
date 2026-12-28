package com.barslan.galeri

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.media.FaceDetector
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ZEMIN = Brush.linearGradient(listOf(Color(0xFFFFDDE7), Color(0xFFF3F0F8), Color(0xFFDFDBFF)))
private val KART = Color(0xD9FFFFFF)
private val YAZI = Color(0xFF1D1828)
private val SOLUK = Color(0xFF56505F)
private val PEMBE = Color(0xFFB3265E)

private enum class Par(val ad: String, val tekYon: Boolean = false) {
    POZ("Parlaklık"), KON("Kontrast"), GOL("Gölgeler"), PAR("Parlak yerler"), AMB("Ambiyans"), DOK("Ayrıntı"), KES("Keskinlik", true),
    DOY("Doygunluk"), CAN("Canlılık"), SIC("Sıcaklık"), KEN("Köşe karartma", true)
}

private enum class Sekme(val ad: String) { AYAR("Ayarlar"), NOKTA("Nokta"), EGRI("Eğri"), PERSPEKTIF("Perspektif"), ONAR("Onar") }

private data class Nokta(val x: Float, val y: Float, val r: Float = 0.25f, val parlak: Float = 0f, val kontrast: Float = 0f, val doygun: Float = 0f)

/** Bütün ayarlar tek yerde: önizleme ve kayıt aynı değerlerle, farklı boyda çalışır. */
private data class Durum(
    val par: Map<Par, Float> = emptyMap(), val otoEgri: List<Float>? = null, val noktalar: List<Nokta> = emptyList(),
    val egri: List<Float> = DUZ, val dikey: Float = 0f, val yatay: Float = 0f, val egim: Float = 0f,
    val cizik: Float = 0f, val kum: Float = 0f, val renk: Float = 0f
) {
    val onarVar get() = cizik > 0 || kum > 0 || renk > 0
    val perspektifVar get() = dikey != 0f || yatay != 0f || egim != 0f

    fun ayar() = Isleme.Ayar().also { a ->
        fun v(p: Par) = par[p] ?: 0f
        a.pozlama = v(Par.POZ); a.kontrast = v(Par.KON); a.golge = v(Par.GOL); a.parlak = v(Par.PAR); a.ambiyans = v(Par.AMB); a.doku = v(Par.DOK)
        a.keskin = v(Par.KES); a.doygun = v(Par.DOY); a.canli = v(Par.CAN); a.sicak = v(Par.SIC); a.kenar = v(Par.KEN)
        val elle = if (egri != DUZ) Isleme.egri(YERLER.toFloatArray(), egri.toFloatArray()) else null
        a.egri = when {
            otoEgri == null -> elle
            elle == null -> otoEgri.toFloatArray()
            else -> FloatArray(256) { elle[(otoEgri[it] * 255).roundToInt().coerceIn(0, 255)] }
        }
        if (noktalar.isNotEmpty()) a.noktalar = noktalar.map { floatArrayOf(it.x, it.y, it.r, it.parlak, it.kontrast, it.doygun) }.toTypedArray()
    }
}
private val YERLER = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
private val DUZ = YERLER

private fun pikseller(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
private fun resim(p: IntArray, w: Int, h: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(p, 0, w, 0, 0, w, h) }

/** Fotoğraftaki yüzlerin yeri; onarma sırasında göz ve ağız çizik sanılmasın diye. */
private fun yuzler(b: Bitmap): Array<FloatArray> = runCatching {
    val k = minOf(1f, 800f / maxOf(b.width, b.height)); val w = ((b.width * k).toInt() / 2 * 2).coerceAtLeast(2); val h = (b.height * k).toInt().coerceAtLeast(2)
    val kucuk = Bitmap.createScaledBitmap(b, w, h, true).copy(Bitmap.Config.RGB_565, false)
    val bulunan = arrayOfNulls<FaceDetector.Face>(12); val n = FaceDetector(w, h, 12).findFaces(kucuk, bulunan)
    val orta = android.graphics.PointF()
    bulunan.take(n).filterNotNull().map { f -> f.getMidPoint(orta); val g = f.eyesDistance(); floatArrayOf(orta.x / k, (orta.y + g * 0.5f) / k, g * 1.7f / k) }.toTypedArray()
}.getOrDefault(emptyArray())

/** Dikey ve yatay perspektif ile eğim; boş köşe kalmayacak kadar büyütülür. */
private fun perspektif(b: Bitmap, d: Durum): Bitmap {
    val w = b.width.toFloat(); val h = b.height.toFloat(); val x = kotlin.math.abs(d.dikey) * 0.2f * w; val y = kotlin.math.abs(d.yatay) * 0.2f * h
    val ust = if (d.dikey > 0) x else 0f; val alt = if (d.dikey < 0) x else 0f; val sol = if (d.yatay > 0) y else 0f; val sag = if (d.yatay < 0) y else 0f
    val taban = Matrix().apply {
        setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, floatArrayOf(ust, sol, w - ust, sag, w - alt, h - sag, alt, h - sol), 0, 4)
        postRotate(d.egim, w / 2, h / 2)
    }
    var m = taban; var s = 1f
    while (s < 3f) {
        m = Matrix(taban).apply { postScale(s, s, w / 2, h / 2) }
        val ters = Matrix(); val k = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        if (m.invert(ters)) { ters.mapPoints(k); if ((0..3).all { k[it * 2] in -0.5f..w + 0.5f && k[it * 2 + 1] in -0.5f..h + 0.5f }) break }
        s += 0.01f
    }
    return Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
}

private fun isle(b: Bitmap, d: Durum, onarilmis: IntArray?, perspektifle: Boolean): Bitmap {
    var p = onarilmis ?: pikseller(b)
    if (onarilmis == null && d.onarVar) p = Isleme.onar(p, b.width, b.height, d.cizik, d.kum, d.renk, yuzler(b))
    val s = resim(Isleme.uygula(p, b.width, b.height, d.ayar()), b.width, b.height)
    return if (perspektifle && d.perspektifVar) perspektif(s, d) else s
}

/** Tam ekran geliştirme: ayarlar, seçmeli nokta, eğri, perspektif ve eski fotoğraf onarma. */
@Composable
fun GelistirEkrani(kaynak: Bitmap, onarla: Boolean, uygula: (Bitmap) -> Unit, kapat: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var kucuk by remember { mutableStateOf<Bitmap?>(null) }
    var onizleme by remember { mutableStateOf<Bitmap?>(null) }
    var d by remember { mutableStateOf(if (onarla) Durum(cizik = 0.6f, kum = 0.4f, renk = 0.7f) else Durum()) }
    var sekme by remember { mutableStateOf(if (onarla) Sekme.ONAR else Sekme.AYAR) }
    var par by remember { mutableStateOf(Par.POZ) }
    var secili by remember { mutableIntStateOf(-1) }
    var noktaPar by remember { mutableIntStateOf(0) }
    var asil by remember { mutableStateOf(false) }
    var hesap by remember { mutableStateOf(false) }
    var mesgul by remember { mutableStateOf(false) }
    // Onarma ağır olduğundan yalnızca kendi değerleri değişince yeniden yapılır
    var onarAnahtar by remember { mutableStateOf<Triple<Float, Float, Float>?>(null) }
    var onarilmis by remember { mutableStateOf<IntArray?>(null) }
    BackHandler { if (!mesgul) kapat() }

    LaunchedEffect(kaynak) {
        kucuk = withContext(Dispatchers.Default) {
            val k = minOf(1f, 1150f / maxOf(kaynak.width, kaynak.height))
            Bitmap.createScaledBitmap(kaynak, (kaynak.width * k).roundToInt().coerceAtLeast(1), (kaynak.height * k).roundToInt().coerceAtLeast(1), true).copy(Bitmap.Config.ARGB_8888, false)
        }
    }
    LaunchedEffect(kucuk, d, sekme == Sekme.NOKTA) {
        val k = kucuk ?: return@LaunchedEffect
        if (d == Durum()) { onizleme = null; return@LaunchedEffect }
        delay(12)
        hesap = true
        val anahtar = Triple(d.cizik, d.kum, d.renk)
        if (d.onarVar && onarAnahtar != anahtar) {
            delay(150)
            onarilmis = withContext(Dispatchers.Default) { Isleme.onar(pikseller(k), k.width, k.height, d.cizik, d.kum, d.renk, yuzler(k)) }; onarAnahtar = anahtar
        }
        // Nokta seçerken yerler kaymasın diye perspektif gösterilmez
        onizleme = withContext(Dispatchers.Default) { isle(k, d, if (d.onarVar) onarilmis else null, sekme != Sekme.NOKTA) }
        hesap = false
    }

    Column(Modifier.fillMaxSize().background(ZEMIN).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(20.dp)).clickable(enabled = !mesgul) { kapat() }.padding(10.dp)) { LineIcon(Line.BACK, YAZI, 24.dp) }
            Text("Geliştir", Modifier.weight(1f).padding(start = 4.dp), color = YAZI, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (d != Durum()) {
                Text("Sıfırla", Modifier.clip(RoundedCornerShape(18.dp)).clickable(enabled = !mesgul) { d = Durum(); secili = -1 }.padding(horizontal = 12.dp, vertical = 9.dp), color = YAZI, fontSize = 15.sp)
                Text("Uygula", Modifier.clip(RoundedCornerShape(20.dp)).background(if (mesgul) SOLUK else PEMBE).clickable(enabled = !mesgul) {
                    mesgul = true
                    scope.launch {
                        val son = withContext(Dispatchers.Default) { try { isle(kaynak, d, null, true) } catch (e: Throwable) { null } }
                        mesgul = false
                        if (son != null) uygula(son) else Toast.makeText(c, "Bellek yetmedi. Öteki uygulamaları kapatıp yeniden dene.", Toast.LENGTH_LONG).show()
                    }
                }.padding(horizontal = 18.dp, vertical = 9.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (mesgul || hesap) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = PEMBE, trackColor = Color.Transparent) else Spacer(Modifier.height(2.dp))

        var kutu by remember { mutableStateOf(IntSize.Zero) }
        Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { kutu = it }, contentAlignment = Alignment.Center) {
            val g = if (asil) kucuk else onizleme ?: kucuk
            if (g == null || kutu.width == 0) CircularProgressIndicator(color = PEMBE) else {
                val s = minOf(kutu.width / g.width.toFloat(), kutu.height / g.height.toFloat()); val dw = g.width * s; val dh = g.height * s
                val ox = (kutu.width - dw) / 2; val oy = (kutu.height - dh) / 2
                Canvas(Modifier.fillMaxSize().then(if (sekme == Sekme.NOKTA) Modifier.pointerInput(kutu, dw, dh) {
                    fun yakin(p: Offset) = d.noktalar.indices.minByOrNull { Offset(d.noktalar[it].x * dw + ox - p.x, d.noktalar[it].y * dh + oy - p.y).getDistance() }
                        ?.takeIf { Offset(d.noktalar[it].x * dw + ox - p.x, d.noktalar[it].y * dh + oy - p.y).getDistance() < 30.dp.toPx() }
                    detectTapGestures { p ->
                        val i = yakin(p)
                        if (i != null) secili = i
                        else if (p.x in ox..ox + dw && p.y in oy..oy + dh) {
                            if (d.noktalar.size >= 8) Toast.makeText(c, "En çok 8 nokta eklenebilir", Toast.LENGTH_SHORT).show()
                            else { d = d.copy(noktalar = d.noktalar + Nokta((p.x - ox) / dw, (p.y - oy) / dh)); secili = d.noktalar.lastIndex }
                        }
                    }
                }.pointerInput(kutu, dw, dh) {
                    detectDragGestures { ch, f -> ch.consume(); d.noktalar.getOrNull(secili)?.let { n ->
                        d = d.copy(noktalar = d.noktalar.toMutableList().also { it[secili] = n.copy(x = (n.x + f.x / dw).coerceIn(0f, 1f), y = (n.y + f.y / dh).coerceIn(0f, 1f)) }) } }
                } else Modifier.pointerInput(Unit) { detectTapGestures(onPress = { asil = true; tryAwaitRelease(); asil = false }) })) {
                    drawImage(g.asImageBitmap(), dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
                    if (sekme == Sekme.NOKTA) d.noktalar.forEachIndexed { i, n ->
                        val o = Offset(n.x * dw + ox, n.y * dh + oy)
                        if (i == secili) drawCircle(Color.White.copy(alpha = 0.8f), n.r * maxOf(dw, dh), o, style = Stroke(1.5.dp.toPx()))
                        drawCircle(Color.White, 12.dp.toPx(), o); drawCircle(if (i == secili) PEMBE else SOLUK, 9.dp.toPx(), o)
                    }
                }
                if (asil) Text("Asıl fotoğraf", Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xAA000000)).padding(horizontal = 14.dp, vertical = 6.dp), color = Color.White, fontSize = 13.sp)
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            when (sekme) {
                Sekme.AYAR -> {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Hap("Otomatik", false, true) { val k = kucuk ?: return@Hap; scope.launch {
                            val a = withContext(Dispatchers.Default) { Isleme.oto(pikseller(k), k.width, k.height) }
                            d = d.copy(par = mapOf(Par.POZ to a.pozlama, Par.KON to a.kontrast, Par.GOL to a.golge, Par.PAR to a.parlak, Par.AMB to a.ambiyans, Par.DOK to a.doku, Par.CAN to a.canli), otoEgri = a.egri?.toList())
                        } }
                        Par.entries.forEach { p -> val v = ((d.par[p] ?: 0f) * 100).roundToInt(); Hap(if (v == 0) p.ad else "${p.ad} ${if (v > 0) "+" else ""}$v", par == p) { par = p } }
                    }
                    Kaydir(par.ad, d.par[par] ?: 0f, par.tekYon) { d = d.copy(par = d.par + (par to it)) }
                    Not("Aslını görmek için fotoğrafa basılı tut.")
                }
                Sekme.NOKTA -> {
                    val n = d.noktalar.getOrNull(secili)
                    if (n == null) Not("Düzeltmek istediğin yere dokun. Yalnızca o yerdeki benzer renkler değişir.") else {
                        fun koy(y: Nokta) { d = d.copy(noktalar = d.noktalar.toMutableList().also { it[secili] = y }) }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Parlaklık", "Kontrast", "Doygunluk", "Alan").forEachIndexed { i, ad -> Hap(ad, noktaPar == i) { noktaPar = i } }
                            Hap("Noktayı sil", false) { d = d.copy(noktalar = d.noktalar.filterIndexed { i, _ -> i != secili }); secili = -1 }
                        }
                        when (noktaPar) {
                            0 -> Kaydir("Parlaklık", n.parlak) { koy(n.copy(parlak = it)) }
                            1 -> Kaydir("Kontrast", n.kontrast) { koy(n.copy(kontrast = it)) }
                            2 -> Kaydir("Doygunluk", n.doygun) { koy(n.copy(doygun = it)) }
                            else -> Kaydir("Alan", (n.r - 0.05f) / 0.55f, true) { koy(n.copy(r = 0.05f + it * 0.55f)) }
                        }
                    }
                }
                Sekme.EGRI -> {
                    Canvas(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp)).background(KART).pointerInput(Unit) {
                        var tut = -1
                        detectDragGestures(onDragStart = { p -> tut = (p.x / size.width * 4).roundToInt().coerceIn(0, 4) }) { ch, f -> ch.consume()
                            d = d.copy(egri = d.egri.toMutableList().also { it[tut] = (it[tut] - f.y / size.height).coerceIn(0f, 1f) }) }
                    }) {
                        for (i in 1..3) { val x = size.width * i / 4; val y = size.height * i / 4; drawLine(Color(0x22000000), Offset(x, 0f), Offset(x, size.height)); drawLine(Color(0x22000000), Offset(0f, y), Offset(size.width, y)) }
                        val e = Isleme.egri(YERLER.toFloatArray(), d.egri.toFloatArray())
                        drawPath(Path().apply { e.forEachIndexed { i, v -> val x = size.width * i / 255; val y = size.height * (1 - v); if (i == 0) moveTo(x, y) else lineTo(x, y) } }, PEMBE, style = Stroke(3.dp.toPx()))
                        d.egri.forEachIndexed { i, v -> drawCircle(PEMBE, 8.dp.toPx(), Offset((size.width * i / 4).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx()), (size.height * (1 - v)).coerceIn(8.dp.toPx(), size.height - 8.dp.toPx()))) }
                    }
                    Not("Soldaki noktalar koyu, sağdakiler açık yerleri değiştirir. Yukarı sürükleyince aydınlanır.")
                }
                Sekme.PERSPEKTIF -> {
                    Kaydir("Dikey", d.dikey) { d = d.copy(dikey = it) }
                    Kaydir("Yatay", d.yatay) { d = d.copy(yatay = it) }
                    Kaydir("Eğim", d.egim / 20f) { d = d.copy(egim = it * 20f) }
                }
                Sekme.ONAR -> {
                    Kaydir("Çizik ve toz", d.cizik, true) { d = d.copy(cizik = it) }
                    Kaydir("Kumlanma", d.kum, true) { d = d.copy(kum = it) }
                    Kaydir("Solmuş renk", d.renk, true) { d = d.copy(renk = it) }
                    Not("Kalan büyük lekeleri Nesne sil ile boyayarak silebilirsin.")
                }
            }
            val cam = rememberSiviCam()
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(24.dp)).background(KART).padding(4.dp).siviCam(cam, sekme.ordinal, PEMBE, true)) {
                Sekme.entries.forEach { s -> Text(s.ad, Modifier.weight(if (s == Sekme.PERSPEKTIF) 1.35f else 1f).camYer(cam, s.ordinal).clip(RoundedCornerShape(20.dp)).clickable { sekme = s }.padding(vertical = 10.dp),
                    color = if (sekme == s) PEMBE else YAZI, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun Hap(ad: String, on: Boolean, vurgu: Boolean = false, f: () -> Unit) = Text(ad, Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) PEMBE else if (vurgu) Color(0xFF7C6CF2) else KART).clickable(onClick = f)
    .padding(horizontal = 15.dp, vertical = 10.dp), color = if (on || vurgu) Color.White else YAZI, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)

@Composable
private fun Kaydir(ad: String, v: Float, tekYon: Boolean = false, f: (Float) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(ad, Modifier.width(96.dp), color = YAZI, fontSize = 13.sp, maxLines = 1)
    // Ortaya yakın bırakınca tam sıfıra oturur
    Slider(v.coerceIn(if (tekYon) 0f else -1f, 1f), { f(if (kotlin.math.abs(it) < 0.03f) 0f else it) }, Modifier.weight(1f).height(42.dp), valueRange = (if (tekYon) 0f else -1f)..1f, colors = SliderDefaults.colors(thumbColor = PEMBE, activeTrackColor = PEMBE))
    Text((if (v > 0 && !tekYon) "+" else "") + (v * 100).roundToInt(), Modifier.width(44.dp), color = YAZI, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
}

@Composable
private fun Not(s: String) = Text(s, Modifier.padding(vertical = 6.dp), color = SOLUK, fontSize = 13.sp)
