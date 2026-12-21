package com.barslan.galeri

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AI_BG = Color(0xFF0B0B0F)
private val AI_CARD = Color(0xFF1C1C22)
private val AI_MUTED = Color(0xFF9C9CA6)
private val AI_GLOW = Brush.linearGradient(listOf(Color(0xFF7C8CFF), Color(0xFFB57CFF), Color(0xFFFF7CB5)))

/** Fotoğrafı göndermek için desteklenen yapay zekâ uygulamaları. */
private data class Assistant(val name: String, val pkg: String, val color: Color)
private val ASSISTANTS = listOf(
    Assistant("Gemini", "com.google.android.apps.bard", Color(0xFF4C8DF6)),
    Assistant("ChatGPT", "com.openai.chatgpt", Color(0xFF10A37F)),
    Assistant("Claude", "com.anthropic.claude", Color(0xFFD97757))
)

private val PROMPTS = listOf(
    "Bu fotoğraftaki istenmeyen kişileri ve nesneleri sil, arkasını doğal şekilde tamamla.",
    "Fotoğrafın arka planını kaldır.",
    "Fotoğrafın kalitesini artır, netleştir ve gürültüyü azalt.",
    "Işığı ve renkleri düzelt, doğal ve canlı görünsün.",
    "Gökyüzünü daha güzel yap.",
    "Eski ve yıpranmış fotoğrafı onar, renklendir."
)

private fun toast(c: Context, t: String) = Toast.makeText(c, t, Toast.LENGTH_SHORT).show()

private fun loadEditable(c: Context, uri: Uri): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
        val max = maxOf(info.size.width, info.size.height)
        if (max > 2400) { val s = 2400f / max; d.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt()) }
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        d.isMutableRequired = true
    }.copy(Bitmap.Config.ARGB_8888, true)
}.getOrNull()

/** Düzenlenen fotoğrafı asıl fotoğrafa dokunmadan yeni kopya olarak kaydeder. */
private fun saveCopy(c: Context, bmp: Bitmap, name: String): Uri? = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name.substringBeforeLast('.') + "_duzenlendi_${System.currentTimeMillis() / 1000}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Düzenlenenler")
    }
    val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
    c.contentResolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    uri
}.getOrNull()

// ---------- Silgi: işaretlenen yeri çevresindeki dokuyla doldurur ----------

/**
 * İşaretli alanı kenarlardan içe doğru, çevredeki pikselleri örnekleyerek doldurur,
 * sonra dikiş izini yumuşatır. Küçük-orta nesnelerde (kablo, leke, yazı, uzaktaki kişi) iyi çalışır.
 */
private fun inpaint(src: Bitmap, mask: BooleanArray): Bitmap {
    val w = src.width; val h = src.height
    val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
    val known = BooleanArray(w * h) { !mask[it] }
    var minX = w; var minY = h; var maxX = -1; var maxY = -1
    for (i in mask.indices) if (mask[i]) { val x = i % w; val y = i / w; if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y }
    if (maxX < 0) return src
    val rnd = java.util.Random(7)
    val r = 3
    var left = mask.count { it }
    var layer = 0
    while (left > 0 && layer < 4000) {
        layer++
        val fill = ArrayList<Int>()
        for (y in minY..maxY) for (x in minX..maxX) {
            val i = y * w + x
            if (known[i]) continue
            var n = 0
            for (dy in -1..1) for (dx in -1..1) { val xx = x + dx; val yy = y + dy
                if (xx in 0 until w && yy in 0 until h && known[yy * w + xx]) n++ }
            if (n > 0) fill.add(i)
        }
        if (fill.isEmpty()) break
        val out = IntArray(fill.size)
        fill.forEachIndexed { k, i ->
            val x = i % w; val y = i / w
            var rs = 0f; var gs = 0f; var bs = 0f; var ws = 0f
            for (dy in -r..r) for (dx in -r..r) {
                val xx = x + dx; val yy = y + dy
                if (xx !in 0 until w || yy !in 0 until h) continue
                val j = yy * w + xx
                if (!known[j]) continue
                val wt = 1f / (dx * dx + dy * dy + 0.5f) * (0.75f + rnd.nextFloat() * 0.5f)
                val c = px[j]
                rs += ((c shr 16) and 255) * wt; gs += ((c shr 8) and 255) * wt; bs += (c and 255) * wt; ws += wt
            }
            out[k] = if (ws > 0) (0xFF shl 24) or ((rs / ws).toInt().coerceIn(0, 255) shl 16) or ((gs / ws).toInt().coerceIn(0, 255) shl 8) or (bs / ws).toInt().coerceIn(0, 255) else px[i]
        }
        fill.forEachIndexed { k, i -> px[i] = out[k]; known[i] = true }
        left -= fill.size
    }
    // Dolan alanı ve kenarını hafifçe yumuşat
    repeat(2) {
        val copy = px.copyOf()
        for (y in maxOf(1, minY - 2)..minOf(h - 2, maxY + 2)) for (x in maxOf(1, minX - 2)..minOf(w - 2, maxX + 2)) {
            val i = y * w + x
            var near = mask[i]
            if (!near) for (dy in -2..2) for (dx in -2..2) { val xx = x + dx; val yy = y + dy
                if (xx in 0 until w && yy in 0 until h && mask[yy * w + xx]) near = true }
            if (!near) continue
            var rs = 0; var gs = 0; var bs = 0
            for (dy in -1..1) for (dx in -1..1) { val c = copy[(y + dy) * w + x + dx]; rs += (c shr 16) and 255; gs += (c shr 8) and 255; bs += c and 255 }
            px[i] = (0xFF shl 24) or ((rs / 9) shl 16) or ((gs / 9) shl 8) or (bs / 9)
        }
    }
    // Düz renk lekesi gibi durmasın diye çevredeki doğal kumlanmayı hafifçe geri ekle
    for (i in mask.indices) if (mask[i]) {
        val n = (rnd.nextGaussian() * 3).toInt()
        val c = px[i]
        px[i] = (0xFF shl 24) or ((((c shr 16) and 255) + n).coerceIn(0, 255) shl 16) or ((((c shr 8) and 255) + n).coerceIn(0, 255) shl 8) or ((c and 255) + n).coerceIn(0, 255)
    }
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
}

// ---------- Düzelt: otomatik ışık/renk ve elle ayar ----------

/** Histogramın uçlarını açarak ışığı ve kontrastı otomatik düzeltir. */
private fun autoFix(src: Bitmap): Bitmap {
    val w = src.width; val h = src.height
    val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
    val hist = Array(3) { IntArray(256) }
    for (i in px.indices step 4) { val c = px[i]; hist[0][(c shr 16) and 255]++; hist[1][(c shr 8) and 255]++; hist[2][c and 255]++ }
    val total = hist[0].sum()
    val lo = IntArray(3); val hi = IntArray(3)
    for (ch in 0..2) {
        var acc = 0; lo[ch] = 0; while (lo[ch] < 255 && acc + hist[ch][lo[ch]] < total * 0.005) { acc += hist[ch][lo[ch]]; lo[ch]++ }
        acc = 0; hi[ch] = 255; while (hi[ch] > 0 && acc + hist[ch][hi[ch]] < total * 0.005) { acc += hist[ch][hi[ch]]; hi[ch]-- }
    }
    // Kanalları ortak aralıkla aç: renk dengesi korunur, hafif beyaz dengesi düzeltmesi yapılır
    val lut = Array(3) { ch -> IntArray(256) { v ->
        val l = (lo[ch] * 0.6 + lo.average() * 0.4); val hgh = (hi[ch] * 0.6 + hi.average() * 0.4)
        (((v - l) / (hgh - l).coerceAtLeast(1.0)) * 255).toInt().coerceIn(0, 255) } }
    for (i in px.indices) { val c = px[i]
        px[i] = (c and (0xFF shl 24)) or (lut[0][(c shr 16) and 255] shl 16) or (lut[1][(c shr 8) and 255] shl 8) or lut[2][c and 255] }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
    return adjust(out, 0f, 1.05f, 1.12f, 0f)
}

/** Parlaklık (-100..100), kontrast (0.5..1.5), doygunluk (0..2), sıcaklık (-1..1). */
private fun adjust(src: Bitmap, bright: Float, contrast: Float, sat: Float, warm: Float): Bitmap {
    val cm = ColorMatrix().apply { setSaturation(sat) }
    val t = (1 - contrast) * 128 + bright
    cm.postConcat(ColorMatrix(floatArrayOf(contrast, 0f, 0f, 0f, t, 0f, contrast, 0f, 0f, t, 0f, 0f, contrast, 0f, t, 0f, 0f, 0f, 1f, 0f)))
    cm.postConcat(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, warm * 20, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, -warm * 20, 0f, 0f, 0f, 1f, 0f)))
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
    return out
}

private enum class Tool { MENU, ERASE, FIX, SEND }

@Composable
fun AiEditor(item: Media, onClose: (saved: Boolean) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var image by remember { mutableStateOf<Bitmap?>(null) }
    val history = remember { mutableStateListOf<Bitmap>() }
    var tool by remember { mutableStateOf(Tool.MENU) }
    var busy by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf(false) }
    LaunchedEffect(item.uri) { image = withContext(Dispatchers.IO) { loadEditable(c, item.uri) }; if (image == null) { toast(c, "Fotoğraf açılamadı"); onClose(false) } }

    // Silgi durumu
    var mask by remember { mutableStateOf<Bitmap?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var brush by remember { mutableFloatStateOf(36f) }
    // Ayar durumu
    var bright by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var sat by remember { mutableFloatStateOf(1f) }
    var warm by remember { mutableFloatStateOf(0f) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var prompt by remember { mutableStateOf(PROMPTS[0]) }

    fun push(next: Bitmap) { image?.let { history.add(it); if (history.size > 8) history.removeAt(0) }; image = next; changed = true }
    BackHandler { if (tool != Tool.MENU) { tool = Tool.MENU; mask = null; preview = null } else onClose(false) }

    LaunchedEffect(bright, contrast, sat, warm, tool) {
        val img = image ?: return@LaunchedEffect
        preview = if (tool == Tool.FIX && (bright != 0f || contrast != 1f || sat != 1f || warm != 0f))
            withContext(Dispatchers.Default) { adjust(img, bright, contrast, sat, warm) } else null
    }

    Column(Modifier.fillMaxSize().background(AI_BG)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (tool != Tool.MENU) { tool = Tool.MENU; mask = null; preview = null } else onClose(false) }) { Text("‹", color = Color.White, fontSize = 28.sp) }
            Text("AI düzenleme", Modifier.weight(1f), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (history.isNotEmpty()) TextButton(onClick = { image = history.removeAt(history.lastIndex); changed = history.isNotEmpty() }) { Text("↶ Geri al", color = AI_MUTED) }
            if (changed) TextButton(enabled = !busy, onClick = {
                val img = image ?: return@TextButton
                busy = true
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { saveCopy(c, img, item.name) }
                    busy = false
                    toast(c, if (uri != null) "Kopya olarak kaydedildi (Resimler › Düzenlenenler)" else "Kaydedilemedi")
                    if (uri != null) onClose(true)
                }
            }) { Text("Kaydet", color = Color(0xFF8FA8FF), fontWeight = FontWeight.Bold) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        // Fotoğraf alanı
        var box by remember { mutableStateOf(IntSize.Zero) }
        Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { box = it }, contentAlignment = Alignment.Center) {
            val img = preview ?: image
            if (img != null && box.width > 0) {
                val scale = minOf(box.width / img.width.toFloat(), box.height / img.height.toFloat())
                val dw = img.width * scale; val dh = img.height * scale
                val ox = (box.width - dw) / 2; val oy = (box.height - dh) / 2
                fun paint(p: Offset) {
                    val m = mask ?: Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ALPHA_8).also { mask = it }
                    android.graphics.Canvas(m).drawCircle((p.x - ox) / scale, (p.y - oy) / scale, brush / scale,
                        Paint().apply { color = android.graphics.Color.BLACK; isAntiAlias = true })
                    tick++
                }
                Canvas(Modifier.fillMaxSize().then(
                    if (tool == Tool.ERASE) Modifier.pointerInput(img, scale) {
                        detectDragGestures(onDragStart = { paint(it) }) { change, _ -> paint(change.position) }
                    }.pointerInput(img, scale) { detectTapGestures { paint(it) } } else Modifier
                )) {
                    drawImage(img.asImageBitmap(), dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
                    tick.let { }
                    mask?.let { m ->
                        drawImage(m.asImageBitmap(), dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()),
                            alpha = 0.55f, colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFFFF4D6D)))
                    }
                }
            } else if (img == null) CircularProgressIndicator()
        }

        // Alt panel
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
            when (tool) {
                Tool.MENU -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ToolCard(Line.BANDAGE, "Sil", "İstemediğin yeri boya, silinsin", Modifier.weight(1f)) { tool = Tool.ERASE }
                        ToolCard(Line.SPARKLE, "Düzelt", "Işık ve renk otomatik", Modifier.weight(1f)) { tool = Tool.FIX }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AI_GLOW).clickable { tool = Tool.SEND }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(Line.SPARKLE, Color.White, 26.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("Gemini · ChatGPT · Claude", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Fotoğrafı istediğin komutla yapay zekâya gönder", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                        }
                        Text("›", color = Color.White, fontSize = 24.sp)
                    }
                }
                Tool.ERASE -> {
                    Text("Silmek istediğin yerin üzerini parmağınla boya, sonra Sil'e bas.", color = AI_MUTED, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Fırça", color = Color.White, fontSize = 13.sp)
                        Slider(brush, { brush = it }, valueRange = 12f..90f, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { mask = null; tick++ }, Modifier.weight(1f)) { Text("Temizle") }
                        Button(enabled = mask != null && !busy, onClick = {
                            val img = image ?: return@Button; val m = mask ?: return@Button
                            busy = true
                            scope.launch {
                                val out = withContext(Dispatchers.Default) {
                                    val a = IntArray(m.width * m.height)
                                    // ALPHA_8 piksellerini okuyup maskeyi çıkar; kenarı 2 piksel genişlet ki iz kalmasın
                                    val tmp = m.copy(Bitmap.Config.ARGB_8888, false); tmp.getPixels(a, 0, m.width, 0, 0, m.width, m.height)
                                    val base = BooleanArray(a.size) { (a[it] ushr 24) > 40 }
                                    val grown = base.copyOf()
                                    for (i in base.indices) if (base[i]) { val x = i % m.width; val y = i / m.width
                                        for (dy in -2..2) for (dx in -2..2) { val xx = x + dx; val yy = y + dy
                                            if (xx in 0 until m.width && yy in 0 until m.height) grown[yy * m.width + xx] = true } }
                                    inpaint(img, grown)
                                }
                                push(out); mask = null; busy = false
                            }
                        }, modifier = Modifier.weight(1f)) { Text("Sil") }
                    }
                }
                Tool.FIX -> {
                    Button(enabled = !busy, onClick = {
                        val img = image ?: return@Button
                        busy = true
                        scope.launch { val out = withContext(Dispatchers.Default) { autoFix(img) }; push(out); busy = false }
                    }, modifier = Modifier.fillMaxWidth()) { Text("✨ Otomatik düzelt") }
                    SliderRow("Parlaklık", bright, -80f..80f) { bright = it }
                    SliderRow("Kontrast", contrast, 0.6f..1.6f) { contrast = it }
                    SliderRow("Doygunluk", sat, 0f..2f) { sat = it }
                    SliderRow("Sıcaklık", warm, -1f..1f) { warm = it }
                    if (preview != null) Button(onClick = {
                        preview?.let { push(it) }; bright = 0f; contrast = 1f; sat = 1f; warm = 0f
                    }, Modifier.fillMaxWidth()) { Text("Ayarları uygula") }
                }
                Tool.SEND -> {
                    Text("Ne yapılsın?", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Nesne sil", "Arka planı kaldır", "Kaliteyi artır", "Işık ve renk", "Gökyüzü", "Eski fotoğraf onar").forEachIndexed { i, label ->
                            Text(label, Modifier.clip(RoundedCornerShape(16.dp)).background(if (prompt == PROMPTS[i]) Color(0xFF8FA8FF) else AI_CARD)
                                .clickable { prompt = PROMPTS[i] }.padding(horizontal = 12.dp, vertical = 7.dp),
                                color = if (prompt == PROMPTS[i]) Color.Black else Color.White, fontSize = 13.sp)
                        }
                    }
                    BasicTextField(prompt, { prompt = it }, textStyle = TextStyle(color = Color.White, fontSize = 14.sp), cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AI_CARD).padding(12.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ASSISTANTS.forEach { a ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(AI_CARD).clickable {
                                val img = image ?: return@clickable
                                scope.launch {
                                    // Düzenlenmiş hâli varsa önce kopya kaydedilip o gönderilir
                                    val uri = if (changed) withContext(Dispatchers.IO) { saveCopy(c, img, item.name) } ?: item.uri else item.uri
                                    sendTo(c, a, uri, prompt)
                                }
                            }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(34.dp).clip(CircleShape).background(a.color), contentAlignment = Alignment.Center) {
                                    Text(a.name.first().toString(), color = Color.White, fontWeight = FontWeight.Bold)
                                }
                                Text(a.name, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                    Text("Komut panoya da kopyalanır; uygulama açılınca yazı alanına yapıştırabilirsin. Düzenlenen görseli o uygulamadan kaydedebilirsin.",
                        color = AI_MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

private fun sendTo(c: Context, a: Assistant, uri: Uri, prompt: String) {
    c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("komut", prompt))
    if (c.packageManager.getLaunchIntentForPackage(a.pkg) == null) {
        toast(c, "${a.name} yüklü değil, mağaza açılıyor")
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${a.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return
    }
    runCatching {
        c.startActivity(Intent(Intent.ACTION_SEND).setType("image/*").setPackage(a.pkg)
            .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, prompt)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        c.packageManager.getLaunchIntentForPackage(a.pkg)?.let { c.startActivity(it) }
        toast(c, "${a.name} açıldı; fotoğrafı oradan ekle, komut panoda")
    }
}

@Composable
private fun ToolCard(icon: Line, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(AI_CARD).clickable(onClick = onClick).padding(14.dp)) {
        LineIcon(icon, Color.White, 26.dp)
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Text(sub, color = AI_MUTED, fontSize = 12.sp)
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(84.dp), color = Color.White, fontSize = 13.sp)
        Slider(value, onChange, valueRange = range, modifier = Modifier.weight(1f))
    }
}
