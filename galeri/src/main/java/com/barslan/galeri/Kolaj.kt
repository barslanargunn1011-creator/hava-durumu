package com.barslan.galeri

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val KOLAJ_EN_COK = 9
private val MAVI = Color(0xFF3D7BFF)

/** Her satırda kaç fotoğraf olduğu; her düzenin yan çevrilmiş hâli de kullanılır. */
private val SATIRLAR = mapOf(
    2 to listOf(listOf(2)), 3 to listOf(listOf(1, 2), listOf(2, 1), listOf(3)), 4 to listOf(listOf(2, 2), listOf(1, 3), listOf(3, 1), listOf(1, 2, 1)),
    5 to listOf(listOf(2, 3), listOf(3, 2), listOf(1, 2, 2), listOf(2, 1, 2)), 6 to listOf(listOf(3, 3), listOf(1, 2, 3), listOf(1, 3, 2), listOf(2, 1, 3)),
    7 to listOf(listOf(2, 3, 2), listOf(3, 1, 3), listOf(1, 3, 3)), 8 to listOf(listOf(3, 2, 3), listOf(2, 3, 3), listOf(2, 2, 2, 2)),
    9 to listOf(listOf(3, 3, 3), listOf(2, 3, 4), listOf(4, 1, 4)))

/** 0–1 arasında hücreler. Tek fotoğraflı satır daha yüksek olur, öne çıkar. */
private fun duzenler(n: Int): List<List<RectF>> = SATIRLAR[n].orEmpty().flatMap { s ->
    val pay = s.map { if (it == 1 && s.size > 1) 1.5f else 1f }; val top = pay.sum()
    var y = 0f
    val yatay = s.flatMapIndexed { i, k -> val b = pay[i] / top; val u = y; y += b; (0 until k).map { RectF(it / k.toFloat(), u, (it + 1) / k.toFloat(), u + b) } }
    listOf(yatay, yatay.map { RectF(it.top, it.left, it.bottom, it.right) })
}.distinctBy { d -> d.map { it.toShortString() }.toSet() }

/** Hücredeki fotoğrafın yakınlığı ve kayması (-1..1). */
private data class Kadraj(val yakin: Float = 1f, val x: Float = 0f, val y: Float = 0f)

private fun hucre(h: RectF, w: Float, y: Float, bosluk: Float): RectF {
    // Dış kenarda tam, hücre aralarında yarım boşluk: her yerde eşit görünür
    fun kenar(v: Float, dis: Boolean) = if (dis) v else v / 2
    return RectF(h.left * w + kenar(bosluk, h.left < 0.001f), h.top * y + kenar(bosluk, h.top < 0.001f),
        h.right * w - kenar(bosluk, h.right > 0.999f), h.bottom * y - kenar(bosluk, h.bottom > 0.999f))
}

/** Önizleme ve kayıt aynı işlevi kullanır; kaydedilen, ekranda görülenin aynısıdır. */
private fun hucreCiz(cv: android.graphics.Canvas, b: Bitmap, r: RectF, k: Kadraj, kose: Float) {
    if (r.width() <= 0 || r.height() <= 0) return
    val olcek = maxOf(r.width() / b.width, r.height() / b.height) * k.yakin
    val gw = r.width() / olcek; val gh = r.height() / olcek
    val sol = (b.width - gw) / 2 * (1 - k.x); val ust = (b.height - gh) / 2 * (1 - k.y)
    cv.save()
    cv.clipPath(Path().apply { addRoundRect(r, kose, kose, Path.Direction.CW) })
    cv.translate(r.left, r.top); cv.scale(olcek, olcek)
    cv.drawBitmap(b, -sol, -ust, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    cv.restore()
}

private fun yukle(c: Context, u: Uri, enUzun: Int): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, bilgi, _ ->
        val m = maxOf(bilgi.size.width, bilgi.size.height)
        if (m > enUzun) { val s = enUzun / m.toFloat(); d.setTargetSize((bilgi.size.width * s).toInt().coerceAtLeast(1), (bilgi.size.height * s).toInt().coerceAtLeast(1)) }
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}.getOrNull()

@Composable
fun KolajEkrani(secilen: List<Media>, kapat: (kaydedildi: Boolean) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var foto by remember { mutableStateOf<List<Pair<Uri, Bitmap>>?>(null) }
    val kadraj = remember { mutableStateMapOf<Uri, Kadraj>() }
    var duzen by remember { mutableIntStateOf(0) }
    var oran by remember { mutableFloatStateOf(1f) }
    var bosluk by remember { mutableFloatStateOf(0.012f) }
    var kose by remember { mutableFloatStateOf(0.02f) }
    var zemin by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    var secili by remember { mutableIntStateOf(-1) }
    var mesgul by remember { mutableStateOf(false) }
    BackHandler { if (!mesgul) kapat(false) }
    LaunchedEffect(Unit) {
        val l = withContext(Dispatchers.IO) { secilen.take(KOLAJ_EN_COK).mapNotNull { m -> yukle(c, m.uri, 900)?.let { m.uri to it } }.distinctBy { it.first } }
        if (l.size < 2) { Toast.makeText(c, "Fotoğraflar açılamadı", Toast.LENGTH_SHORT).show(); kapat(false) } else foto = l
    }
    val fs = foto
    val hepsi = remember(fs?.size) { duzenler(fs?.size ?: 0) }
    val d = hepsi.getOrNull(duzen)
    val ink = Color.White

    Column(Modifier.fillMaxSize().background(Color(0xFF0B0B0F)).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(CircleShape).clickable(enabled = !mesgul) { kapat(false) }.padding(10.dp)) { LineIcon(Line.BACK, ink, 24.dp) }
            Text("Kolaj", Modifier.weight(1f).padding(start = 4.dp), color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (mesgul) CircularProgressIndicator(Modifier.padding(end = 12.dp).size(24.dp), strokeWidth = 2.dp)
            else if (fs != null && d != null) Text("Kaydet", Modifier.clip(RoundedCornerShape(22.dp)).background(MAVI).clickable {
                mesgul = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { kaydet(c, fs.map { it.first }, d, kadraj.toMap(), oran, bosluk, kose, zemin) }
                    mesgul = false
                    Toast.makeText(c, if (ok) "Kolaj kaydedildi (Resimler › Kolaj)" else "Kaydedilemedi", Toast.LENGTH_SHORT).show()
                    if (ok) kapat(true)
                }
            }.padding(horizontal = 20.dp, vertical = 10.dp), color = Color.White, fontWeight = FontWeight.Bold)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            if (fs == null || d == null) CircularProgressIndicator() else {
                val w = minOf(maxWidth, maxHeight * oran)
                var boy by remember { mutableStateOf(IntSize.Zero) }
                val guncel by rememberUpdatedState(fs)
                val guncelDuzen by rememberUpdatedState(d)
                val guncelBosluk by rememberUpdatedState(bosluk)
                Canvas(Modifier.size(w, w / oran).onSizeChanged { boy = it }.pointerInput(Unit) {
                    awaitEachGesture {
                        val bas = awaitFirstDown()
                        val W = boy.width.toFloat(); val H = boy.height.toFloat()
                        val i = guncelDuzen.indexOfFirst { it.contains(bas.position.x / W, bas.position.y / H) }
                        var oynadi = false
                        var toplam = Offset.Zero
                        while (true) {
                            val e = awaitPointerEvent()
                            val pan = e.calculatePan(); val z = e.calculateZoom()
                            toplam += pan
                            if (!oynadi && (toplam.getDistance() > viewConfiguration.touchSlop || z != 1f)) oynadi = true
                            if (oynadi && i >= 0) {
                                val (u, b) = guncel[i]
                                val r = hucre(guncelDuzen[i], W, H, guncelBosluk * minOf(W, H))
                                val k = kadraj[u] ?: Kadraj()
                                val yakin = (k.yakin * z).coerceIn(1f, 5f)
                                val o = maxOf(r.width() / b.width, r.height() / b.height) * yakin
                                // Fotoğrafın hücreden taşan yarısı kadar kaydırınca kenara gelinir
                                val tx = (b.width * o - r.width()) / 2; val ty = (b.height * o - r.height()) / 2
                                kadraj[u] = Kadraj(yakin, if (tx > 1) (k.x + pan.x / tx).coerceIn(-1f, 1f) else 0f, if (ty > 1) (k.y + pan.y / ty).coerceIn(-1f, 1f) else 0f)
                                e.changes.forEach { it.consume() }
                            }
                            if (e.changes.none { it.pressed }) break
                        }
                        if (!oynadi && i >= 0) {
                            if (secili in guncel.indices && secili != i) {
                                foto = guncel.toMutableList().apply { val t = this[i]; this[i] = this[secili]; this[secili] = t }; secili = -1
                            } else secili = if (secili == i) -1 else i
                        }
                    }
                }) {
                    val kisa = minOf(size.width, size.height)
                    drawRect(Color(zemin))
                    d.forEachIndexed { i, h ->
                        val r = hucre(h, size.width, size.height, bosluk * kisa)
                        hucreCiz(drawContext.canvas.nativeCanvas, fs[i].second, r, kadraj[fs[i].first] ?: Kadraj(), kose * kisa)
                        if (i == secili) drawRect(MAVI, Offset(r.left, r.top), Size(r.width(), r.height()), style = Stroke(4.dp.toPx()))
                    }
                }
            }
        }
        if (fs != null) Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp).glass(strong = true).padding(14.dp)) {
            Text(if (secili >= 0) "Yerini değiştirmek istediğin fotoğrafa dokun" else "İki fotoğrafa sırayla dokun: yer değişir. Sürükle ya da iki parmakla büyüt.", color = ink.copy(alpha = 0.7f), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                hepsi.forEachIndexed { i, h ->
                    Canvas(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(if (i == duzen) MAVI else ink.copy(alpha = 0.12f)).clickable { duzen = i; secili = -1 }.padding(8.dp)) {
                        h.forEach { x -> val r = hucre(x, size.width, size.height, 2.dp.toPx()); drawRoundRect(if (i == duzen) Color.White else ink.copy(alpha = 0.65f), Offset(r.left, r.top), Size(r.width(), r.height()), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1:1" to 1f, "4:5" to 0.8f, "3:4" to 0.75f, "9:16" to 9f / 16, "16:9" to 16f / 9).forEach { (ad, o) ->
                    Text(ad, Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (oran == o) MAVI else ink.copy(alpha = 0.1f)).clickable { oran = o }.padding(vertical = 9.dp),
                        color = if (oran == o) Color.White else ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            Ayar("Boşluk", bosluk, 0.05f, ink) { bosluk = it }
            Ayar("Köşe", kose, 0.1f, ink) { kose = it }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0xFFFFFFFF, 0xFF000000, 0xFFF3E9DC, 0xFFD9E4F5, 0xFFF6D5DC, 0xFFD5E8DA, 0xFF27344A).map { it.toInt() }.forEach { r ->
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(r)).border(if (r == zemin) 3.dp else 1.dp, if (r == zemin) MAVI else ink.copy(alpha = 0.3f), CircleShape).clickable { zemin = r })
                }
            }
        }
    }
}

@Composable
private fun Ayar(ad: String, v: Float, enCok: Float, ink: Color, f: (Float) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(ad, Modifier.width(64.dp), color = ink, fontSize = 14.sp)
    Slider(v, f, Modifier.weight(1f).height(38.dp), valueRange = 0f..enCok)
}

/** Kısa kenarı 2160 piksel olan kolajı kaydeder. Fotoğraflar sırayla açılır, bellek dolmaz. */
private fun kaydet(c: Context, us: List<Uri>, d: List<RectF>, k: Map<Uri, Kadraj>, oran: Float, bosluk: Float, kose: Float, zemin: Int): Boolean {
    var kayit: Uri? = null
    return try {
        val kisa = 2160
        val w = if (oran >= 1f) (kisa * oran).toInt() else kisa; val h = if (oran >= 1f) kisa else (kisa / oran).toInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(out).apply { drawColor(zemin) }
        us.forEachIndexed { i, u ->
            val r = hucre(d[i], w.toFloat(), h.toFloat(), bosluk * kisa)
            val b = yukle(c, u, 3000) ?: throw java.io.IOException("fotoğraf açılamadı")
            hucreCiz(cv, b, r, k[u] ?: Kadraj(), kose * kisa); b.recycle()
        }
        kayit = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "kolaj_${System.currentTimeMillis() / 1000}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Kolaj")
        })!!
        c.contentResolver.openOutputStream(kayit)!!.use { if (!out.compress(Bitmap.CompressFormat.JPEG, 95, it)) throw java.io.IOException("yazılamadı") }
        out.recycle(); true
    } catch (e: Throwable) { kayit?.let { runCatching { c.contentResolver.delete(it, null, null) } }; false }
}
