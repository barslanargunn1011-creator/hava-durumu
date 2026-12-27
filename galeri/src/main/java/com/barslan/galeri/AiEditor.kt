package com.barslan.galeri

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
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
import androidx.compose.ui.graphics.nativeCanvas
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

private val AI_BG = Brush.linearGradient(listOf(Color(0xFFFFDDE7), Color(0xFFF3F0F8), Color(0xFFDFDBFF)))
private val AI_CARD = Color(0xD9FFFFFF)
private val AI_MUTED = Color(0xFF56505F)
private val ED_INK = Color(0xFF1D1828)
private val PEMBE = Color(0xFFB3265E)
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
        if (max > 4000) { val s = 4000f / max; d.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt()) }
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        d.isMutableRequired = true
    }.copy(Bitmap.Config.ARGB_8888, true)
}.getOrNull()

/** Düzenlenen fotoğrafı asıl fotoğrafa dokunmadan yeni kopya olarak kaydeder. */
private fun saveCopy(c: Context, bmp: Bitmap, name: String): Uri? = runCatching {
    val saydam = saydamMi(bmp)
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name.substringBeforeLast('.') + "_duzenlendi_${System.currentTimeMillis() / 1000}." + if (saydam) "png" else "jpg")
        put(MediaStore.Images.Media.MIME_TYPE, if (saydam) "image/png" else "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Düzenlenenler")
    }
    val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
    c.contentResolver.openOutputStream(uri)!!.use { bmp.compress(if (saydam) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it) }
    uri
}.getOrNull()

private enum class Tool { MENU, ERASE, GELISTIR, ONAR, SEND, ZEMIN, CIKARTMA, KIRP, YAZI }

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
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var prompt by remember { mutableStateOf(PROMPTS[0]) }

    fun push(next: Bitmap) { image?.let { history.add(it); if (history.size > 4) history.removeAt(0) }; image = next; changed = true }
    // Arka plan ve çıkartma: ayrılan ön, seçilen zemin, yapılan çıkartma
    var on by remember { mutableStateOf<Bitmap?>(null) }
    var cikartma by remember { mutableStateOf<Bitmap?>(null) }
    var cikSay by remember { mutableIntStateOf(Cikartmalar.liste(c).size) }
    // Kırpma ve yazı
    var kare by remember { mutableStateOf(android.graphics.RectF(0f, 0f, 1f, 1f)) }
    var oran by remember { mutableFloatStateOf(0f) }
    var metin by remember { mutableStateOf("") }
    var yaziRenk by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    var yaziBoy by remember { mutableFloatStateOf(0.1f) }
    var yaziYer by remember { mutableStateOf(Offset(0.5f, 0.8f)) }
    fun geri() { if (tool != Tool.MENU) { tool = Tool.MENU; mask = null; preview = null; on = null; cikartma = null } else onClose(false) }
    fun ayir(hedef: Tool) {
        val img = image ?: return
        busy = true
        scope.launch {
            val s = withContext(Dispatchers.IO) { runCatching { onuAyir(c, img) } }
            busy = false
            if (tool != hedef) return@launch
            val o = s.getOrNull()
            if (o == null) {
                toast(c, when { s.exceptionOrNull() is ModelIniyor -> "Ayırma modeli iniyor, bir dakika sonra yeniden dene"
                    s.isFailure -> "Ayrılamadı. İlk kullanımda internet gerekir"; else -> "Belirgin bir kişi ya da nesne bulunamadı" })
                geri()
            } else { on = o; if (hedef == Tool.ZEMIN) preview = o else cikartma = withContext(Dispatchers.Default) { cikartmaYap(o) } }
        }
    }
    BackHandler { geri() }

    if (tool == Tool.GELISTIR || tool == Tool.ONAR) image?.let { b -> GelistirEkrani(b, tool == Tool.ONAR, { push(it); tool = Tool.MENU }) { tool = Tool.MENU }; return }

    Column(Modifier.fillMaxSize().background(AI_BG)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { geri() }) { Text("‹", color = ED_INK, fontSize = 34.sp) }
            Text("Fotoğraf Stüdyosu", Modifier.weight(1f), color = ED_INK, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            if (history.isNotEmpty() && tool == Tool.MENU) TextButton(onClick = { image = history.removeAt(history.lastIndex); changed = history.isNotEmpty() }) { Text("Geri al", color = ED_INK, fontSize = 17.sp) }
            if (changed && tool == Tool.MENU) TextButton(enabled = !busy, onClick = {
                val img = image ?: return@TextButton
                busy = true
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { saveCopy(c, img, item.name) }
                    busy = false
                    toast(c, if (uri != null) "Kopya olarak kaydedildi (Resimler › Düzenlenenler)" else "Kaydedilemedi")
                    if (uri != null) onClose(true)
                }
            }) { Text("Kaydet", Modifier.clip(RoundedCornerShape(20.dp)).background(PEMBE).padding(horizontal = 16.dp, vertical = 9.dp), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = PEMBE)

        // Fotoğraf alanı
        var box by remember { mutableStateOf(IntSize.Zero) }
        Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { box = it }, contentAlignment = Alignment.Center) {
            val img = cikartma ?: preview ?: image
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
                    }.pointerInput(img, scale) { detectTapGestures { paint(it) } }
                    else if (tool == Tool.YAZI) Modifier.pointerInput(img, scale) {
                        detectDragGestures { ch, d -> ch.consume(); yaziYer = Offset((yaziYer.x + d.x / dw).coerceIn(0f, 1f), (yaziYer.y + d.y / dh).coerceIn(0f, 1f)) }
                    }
                    else if (tool == Tool.KIRP) Modifier.pointerInput(img, scale) {
                        var kose = -1
                        detectDragGestures(onDragStart = { p ->
                            val x = (p.x - ox) / dw; val y = (p.y - oy) / dh; val k = kare
                            val l = listOf(Offset(k.left, k.top), Offset(k.right, k.top), Offset(k.left, k.bottom), Offset(k.right, k.bottom))
                            val i = l.indices.minBy { Offset((l[it].x - x) * dw, (l[it].y - y) * dh).getDistance() }
                            kose = if (Offset((l[i].x - x) * dw, (l[i].y - y) * dh).getDistance() < 40.dp.toPx()) i else -1
                        }) { ch, d -> ch.consume(); kare = kareCek(kare, kose, d.x / dw, d.y / dh, if (oran > 0f) oran * img.height / img.width else 0f) }
                    } else Modifier
                )) {
                    if (tool == Tool.ZEMIN || tool == Tool.CIKARTMA || img.hasAlpha()) dama(ox, oy, dw, dh)
                    drawImage(img.asImageBitmap(), dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
                    if (tool == Tool.YAZI) drawContext.canvas.nativeCanvas.let { cv -> cv.save(); cv.translate(ox, oy); yaziCiz(cv, dw, dh, metin.ifBlank { "Yazı" }, yaziRenk, yaziBoy, yaziYer.x, yaziYer.y); cv.restore() }
                    if (tool == Tool.KIRP) kirpCercevesi(kare, ox, oy, dw, dh)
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
                    listOf(listOf(Triple(R.drawable.ic_st_gelistir, "Geliştir", Tool.GELISTIR), Triple(R.drawable.ic_st_nesne_sil, "Nesne sil", Tool.ERASE), Triple(R.drawable.ic_st_eski_foto, "Eski foto", Tool.ONAR), Triple(R.drawable.ic_st_kirp, "Kırp", Tool.KIRP)),
                        listOf(Triple(R.drawable.ic_st_arka_plan, "Arka plan", Tool.ZEMIN), Triple(R.drawable.ic_st_cikartma, "Çıkartma", Tool.CIKARTMA), Triple(R.drawable.ic_st_yazi, "Yazı", Tool.YAZI))).forEach { satir ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            satir.forEach { (simge, ad, t) -> Arac(simge, ad, Modifier.weight(1f)) {
                                if (busy || image == null) return@Arac
                                kare = android.graphics.RectF(0f, 0f, 1f, 1f); oran = 0f; tool = t
                                if (t == Tool.ZEMIN || t == Tool.CIKARTMA) ayir(t)
                            } }
                        }
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AI_GLOW).clickable { tool = Tool.SEND }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(Line.SPARKLE, Color.White, 26.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("Gemini · ChatGPT · Claude", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("Fotoğrafı istediğin komutla yapay zekâya gönder", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                        }
                        Text("›", color = Color.White, fontSize = 27.sp)
                    }
                }
                Tool.ZEMIN -> {
                    Text(if (on == null) "Arka plan ayrılıyor…" else "Yeni zemini seç", color = ED_INK, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    if (on != null) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("Saydam" to 0, "Bulanık" to 1, "Beyaz" to 0xFFFFFFFF.toInt(), "Siyah" to 0xFF000000.toInt(), "Mavi" to 0xFF2F6FD6.toInt(), "Yeşil" to 0xFF1F9D57.toInt(), "Kırmızı" to 0xFFD23B3B.toInt(), "Sarı" to 0xFFF2B632.toInt()).forEach { (ad, r) ->
                                Text(ad, Modifier.clip(RoundedCornerShape(22.dp)).background(AI_CARD).clickable {
                                    val o = on; val img = image
                                    if (o != null && img != null) scope.launch { preview = if (r == 0) o else withContext(Dispatchers.Default) { zeminKoy(o, img, if (r == 1) null else r) } }
                                }.padding(horizontal = 18.dp, vertical = 13.dp), color = ED_INK, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Uygula("Uygula") { preview?.let { push(it) }; geri() }
                    }
                }
                Tool.CIKARTMA -> {
                    val hazir = cikartma
                    if (hazir == null) Text("Çıkartma hazırlanıyor…", color = ED_INK, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    else {
                        Text(if (cikSay < 3) "$cikSay çıkartman var. WhatsApp paketi en az 3 çıkartma ister." else "$cikSay çıkartman var.", color = ED_INK, fontSize = 17.sp)
                        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Uygula("Pakete kaydet", Modifier.weight(1f)) {
                                scope.launch {
                                    val f = withContext(Dispatchers.IO) { Cikartmalar.kaydet(c, hazir) }
                                    if (f == null) toast(c, "Kaydedilemedi") else { cikSay = Cikartmalar.liste(c).size; toast(c, "Çıkartma kaydedildi"); if (cikSay < 3) geri() }
                                }
                            }
                            if (cikSay >= 3) Uygula("WhatsApp'a ekle", Modifier.weight(1f), Color(0xFF137A45)) {
                                if ((c as? android.app.Activity)?.let { Cikartmalar.ekle(it) } != true) toast(c, "WhatsApp açılamadı")
                            }
                        }
                    }
                }
                Tool.KIRP -> {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("Serbest" to 0f, "Kare" to 1f, "4:5" to 0.8f, "16:9" to 16f / 9, "9:16" to 9f / 16).forEach { (ad, o) ->
                            Text(ad, Modifier.clip(RoundedCornerShape(22.dp)).background(if (oran == o) PEMBE else AI_CARD).clickable {
                                oran = o; image?.let { b -> kare = oranKare(o, b.width, b.height) }
                            }.padding(horizontal = 18.dp, vertical = 13.dp), color = if (oran == o) Color.White else ED_INK, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("Döndür", Modifier.clip(RoundedCornerShape(22.dp)).background(AI_CARD).clickable { image?.let { push(cevir(it)); kare = oranKare(oran, it.height, it.width) } }
                            .padding(horizontal = 18.dp, vertical = 13.dp), color = ED_INK, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Uygula("Kırp") { image?.let { push(kirp(it, kare)) }; geri() }
                }
                Tool.YAZI -> {
                    BasicTextField(metin, { metin = it }, textStyle = TextStyle(color = ED_INK, fontSize = 19.sp), cursorBrush = SolidColor(PEMBE),
                        modifier = Modifier.fillMaxWidth().imePadding().clip(RoundedCornerShape(18.dp)).background(AI_CARD).padding(15.dp),
                        decorationBox = { ic -> if (metin.isEmpty()) Text("Yazını buraya yaz", color = AI_MUTED, fontSize = 19.sp); ic() })
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf(0xFFFFFFFF, 0xFF000000, 0xFFFFD23F, 0xFFFF4F6D, 0xFF3D8BFF, 0xFF22C073, 0xFFFF8A2B).map { it.toInt() }.forEach { r ->
                            Box(Modifier.size(40.dp).clip(CircleShape).background(if (r == yaziRenk) PEMBE else Color(0x33000000)).clickable { yaziRenk = r }.padding(if (r == yaziRenk) 4.dp else 1.dp).clip(CircleShape).background(Color(r)))
                        }
                    }
                    SliderRow("Boyut", yaziBoy, 0.04f..0.28f) { yaziBoy = it }
                    Text("Yazıyı parmağınla sürükleyip yerini değiştir.", color = AI_MUTED, fontSize = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    Uygula("Yazıyı ekle") { if (metin.isBlank()) toast(c, "Önce yazını yaz") else { image?.let { push(yaziEkle(it, metin, yaziRenk, yaziBoy, yaziYer.x, yaziYer.y)) }; metin = ""; geri() } }
                }
                Tool.ERASE -> {
                    Text("Silmek istediğin yerin üzerini parmağınla boya, sonra Sil'e bas.", color = AI_MUTED, fontSize = 15.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Fırça", color = ED_INK, fontSize = 15.sp)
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
                                    val grown = base.copyOf(); val e = maxOf(2, maxOf(m.width, m.height) / 1000)
                                    for (i in base.indices) if (base[i]) { val x = i % m.width; val y = i / m.width
                                        // Yalnızca kenar pikselleri genişletilir, içi zaten dolu
                                        if (x > 0 && y > 0 && x < m.width - 1 && y < m.height - 1 && base[i - 1] && base[i + 1] && base[i - m.width] && base[i + m.width]) continue
                                        for (dy in -e..e) for (dx in -e..e) { val xx = x + dx; val yy = y + dy
                                            if (xx in 0 until m.width && yy in 0 until m.height) grown[yy * m.width + xx] = true } }
                                    img.getPixels(a, 0, img.width, 0, 0, img.width, img.height)
                                    val yeni = Isleme.doldur(a, img.width, img.height, grown)
                                    Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888).apply { setPixels(yeni, 0, width, 0, 0, width, height) }
                                }
                                push(out); mask = null; busy = false
                            }
                        }, modifier = Modifier.weight(1f)) { Text("Sil") }
                    }
                }
                Tool.GELISTIR, Tool.ONAR -> {}
                Tool.SEND -> {
                    Text("Ne yapılsın?", color = ED_INK, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Nesne sil", "Arka planı kaldır", "Kaliteyi artır", "Işık ve renk", "Gökyüzü", "Eski fotoğraf onar").forEachIndexed { i, label ->
                            Text(label, Modifier.clip(RoundedCornerShape(16.dp)).background(if (prompt == PROMPTS[i]) PEMBE else AI_CARD)
                                .clickable { prompt = PROMPTS[i] }.padding(horizontal = 12.dp, vertical = 7.dp),
                                color = if (prompt == PROMPTS[i]) Color.White else ED_INK, fontSize = 15.sp)
                        }
                    }
                    BasicTextField(prompt, { prompt = it }, textStyle = TextStyle(color = ED_INK, fontSize = 16.sp), cursorBrush = SolidColor(ED_INK),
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
                                Text(a.name, color = ED_INK, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                    Text("Komut panoya da kopyalanır; uygulama açılınca yazı alanına yapıştırabilirsin. Düzenlenen görseli o uygulamadan kaydedebilirsin.",
                        color = AI_MUTED, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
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
private fun Arac(icon: Int, ad: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.height(80.dp).clip(RoundedCornerShape(22.dp)).background(AI_CARD).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon), null, Modifier.size(30.dp))
        Text(ad, Modifier.padding(top = 6.dp), color = ED_INK, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun Uygula(t: String, modifier: Modifier = Modifier.fillMaxWidth(), zemin: Color = PEMBE, onClick: () -> Unit) =
    Box(modifier.height(54.dp).clip(RoundedCornerShape(27.dp)).background(zemin).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }

/** Saydam yerler belli olsun diye dama deseni. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.dama(x: Float, y: Float, w: Float, h: Float) {
    val k = 14f * density
    drawRect(Color.White, Offset(x, y), androidx.compose.ui.geometry.Size(w, h))
    var j = 0
    while (j * k < h) { var i = j % 2
        while (i * k < w) { drawRect(Color(0xFFE0E3EB), Offset(x + i * k, y + j * k), androidx.compose.ui.geometry.Size(minOf(k, w - i * k), minOf(k, h - j * k))); i += 2 }
        j++ }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.kirpCercevesi(k: android.graphics.RectF, ox: Float, oy: Float, w: Float, h: Float) {
    val l = ox + k.left * w; val t = oy + k.top * h; val r = ox + k.right * w; val b = oy + k.bottom * h
    val g = Color(0x99000000); fun s(a: Float, c: Float) = androidx.compose.ui.geometry.Size(a.coerceAtLeast(0f), c.coerceAtLeast(0f))
    drawRect(g, Offset(ox, oy), s(w, t - oy)); drawRect(g, Offset(ox, b), s(w, oy + h - b))
    drawRect(g, Offset(ox, t), s(l - ox, b - t)); drawRect(g, Offset(r, t), s(ox + w - r, b - t))
    drawRect(Color.White, Offset(l, t), s(r - l, b - t), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
    listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { drawCircle(Color.White, 9.dp.toPx(), it) }
}

/** Oranı bozmadan fotoğrafa sığan en büyük çerçeve. */
private fun oranKare(oran: Float, w: Int, h: Int): android.graphics.RectF {
    if (oran <= 0f) return android.graphics.RectF(0f, 0f, 1f, 1f)
    val o = oran * h / w
    return if (o <= 1f) android.graphics.RectF((1 - o) / 2, 0f, (1 + o) / 2, 1f) else android.graphics.RectF(0f, (1 - 1 / o) / 2, 1f, (1 + 1 / o) / 2)
}

/** Köşeden boyutlandırır, ortadan taşır. o: genişlik/yükseklik (birim karede); 0 = serbest. */
private fun kareCek(k: android.graphics.RectF, kose: Int, dx: Float, dy: Float, o: Float): android.graphics.RectF {
    val r = android.graphics.RectF(k); val en = 0.08f
    if (kose < 0) { r.offset(dx.coerceIn(-k.left, 1 - k.right), dy.coerceIn(-k.top, 1 - k.bottom)); return r }
    val sol = kose % 2 == 0; val ust = kose < 2
    if (o <= 0f) {
        if (sol) r.left = (k.left + dx).coerceIn(0f, k.right - en) else r.right = (k.right + dx).coerceIn(k.left + en, 1f)
        if (ust) r.top = (k.top + dy).coerceIn(0f, k.bottom - en) else r.bottom = (k.bottom + dy).coerceIn(k.top + en, 1f)
    } else {
        val ust1 = minOf(if (sol) k.right else 1 - k.left, (if (ust) k.bottom else 1 - k.top) * o)
        val g = (k.width() + if (sol) -dx else dx).coerceIn(minOf(en, ust1), ust1)
        if (sol) r.left = k.right - g else r.right = k.left + g
        if (ust) r.top = k.bottom - g / o else r.bottom = k.top + g / o
    }
    return r
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(84.dp), color = ED_INK, fontSize = 15.sp)
        Slider(value, onChange, valueRange = range, modifier = Modifier.weight(1f))
    }
}
