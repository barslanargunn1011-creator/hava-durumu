package com.barslan.dosyalar

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.RectF
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val GREY = Color(0xFF9C9CA6)
private val RED = Color(0xFFFF6B6B)
private val PDF = setOf("pdf")
private val TEXTS = setOf("docx", "odt", "txt", "md", "csv", "log")
private val VIDEOS = setOf("mp4", "mov", "3gp", "mkv", "webm")
private val PICS = Kind.IMAGE.exts - "gif"

enum class Tool(val group: String, val title: String, val icon: Line, val exts: Set<String>, val min: Int = 1, val max: Int = 1) {
    MERGE("PDF", "PDF birleştir", Line.PLUS, PDF, 2, 30),
    SPLIT("PDF", "PDF böl", Line.COLUMNS, PDF),
    PAGES("PDF", "Sayfa sil, döndür", Line.REFRESH, PDF),
    COMPRESS("PDF", "PDF küçült", Line.ZIP, PDF),
    WATERMARK("PDF", "Filigran ekle", Line.COMPOSE, PDF),
    LOCK("PDF", "PDF kilitle", Line.LOCK, PDF),
    UNLOCK("PDF", "PDF kilidini aç", Line.UNDO, PDF),
    TO_IMAGES("PDF", "PDF'ten resme", Line.PHOTO, PDF),
    FROM_TEXT("PDF", "Word, metinden PDF'e", Line.FILE, TEXTS),
    FROM_IMAGES("PDF", "Resimden PDF'e", Line.FILE, PICS, 1, 50),
    CONVERT("Resim", "Biçim değiştir", Line.REFRESH, PICS, 1, 50),
    OCR("Resim", "Yazıyı kopyala", Line.COPY, PICS, 1, 20),
    JOIN("Resim", "Resimleri birleştir", Line.GRID, PICS, 2, 12),
    BACKGROUND("Resim", "Arka planı sil", Line.SPARKLE, PICS),
    HIDE("Resim", "Ayrıntı gizle", Line.BLOCK, PICS),
    CUT("Video", "Video kes", Line.VIDEO, VIDEOS),
    MUTE("Video", "Sesi kaldır", Line.MUTE, VIDEOS),
    SOUND("Video", "Sesi ayır", Line.SPEAKER, VIDEOS)
}

/** Seçilen dosyalarla kullanılabilecek araç var mı (menüde göstermek için)? */
fun hasTools(files: List<File>) = files.isNotEmpty() && Tool.entries.any { t -> fits(t, files) }
private fun fits(t: Tool, files: List<File>) = files.size <= t.max && files.all { it.extension.lowercase() in t.exts }

@Composable
fun ToolsScreen(root: File, preset: List<File>, onOpen: (File) -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current
    var tool by remember { mutableStateOf<Tool?>(null) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    val t = tool
    if (t != null && files.isEmpty()) {
        ToolPicker(root, t, preset, onBack = { tool = null }) { files = it }
        return
    }
    if (t != null) { ToolRun(t, files, onOpen) { files = emptyList(); tool = null }; return }

    BackHandler(onBack = onBack)
    val recent by produceState<List<File>>(emptyList()) { value = withContext(Dispatchers.IO) { toolDir().listFiles().orEmpty().filter { it.isFile }.sortedByDescending { it.lastModified() }.take(15) } }
    Column(Modifier.fillMaxSize()) {
        Header("Araçlar", if (preset.isEmpty()) "Hepsi telefonda çalışır. Asıl dosyan değişmez, sonuç ayrı kaydedilir."
            else if (preset.size == 1) preset[0].name else "${preset.size} dosya seçildi", onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            Tool.entries.filter { preset.isEmpty() || fits(it, preset) }.groupBy { it.group }.forEach { (group, list) ->
                item { Text(group, Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp), color = GREY, fontSize = 15.sp) }
                items(list.chunked(2)) { pair ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { x ->
                            Row(Modifier.weight(1f).glass(RoundedCornerShape(22.dp), elevation = 6.dp).clickable {
                                tool = x
                                files = if (preset.size >= x.min) preset else emptyList()
                            }.padding(horizontal = 12.dp, vertical = 14.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                                LineIcon(x.icon, Color.White, 34.dp)
                                Text(x.title, Modifier.padding(start = 10.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (preset.isEmpty() && recent.isNotEmpty()) {
                item { Text("Son oluşturulanlar", Modifier.padding(start = 24.dp, top = 18.dp, bottom = 4.dp), color = GREY, fontSize = 15.sp) }
                items(recent, key = { it.path }) { f ->
                    SimpleFileRow(f, fileDetail(c, f.lastModified(), f.length()), trailing = { IconButton(onClick = { shareFile(c, f) }) { ShareIcon(GREY, 20.dp) } }) { onOpen(f) }
                }
            }
        }
    }
}

/** Araca uygun dosyaları yeniden eskiye listeler. Birden çok dosyada dokunma sırası korunur. */
@Composable
private fun ToolPicker(root: File, tool: Tool, start: List<File>, onBack: () -> Unit, onDone: (List<File>) -> Unit) {
    val c = LocalContext.current
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(start) }
    BackHandler(onBack = onBack)
    val all by produceState<List<Triple<File, Long, Long>>?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching { userFiles(root).filter { it.extension.lowercase() in tool.exts }.map { Triple(it, it.lastModified(), it.length()) }.sortedByDescending { it.second }.toList() }.getOrDefault(emptyList())
        }
    }
    val shown = remember(all, query) { val q = fold(query.trim()); all.orEmpty().filter { q.isEmpty() || fold(it.first.name).contains(q) } }
    Column(Modifier.fillMaxSize()) {
        Header(tool.title, if (tool.max == 1) "Bir dosya seç" else "En az ${tool.min} dosya seç; seçtiğin sıra kullanılır", onBack)
        OutlinedTextField(query, { query = it }, placeholder = { Text("Ada göre süz") }, singleLine = true, shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
        if (all == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f)) {
            if (all != null && shown.isEmpty()) item { Text("Uygun dosya bulunamadı.", Modifier.padding(24.dp), color = GREY) }
            items(shown, key = { it.first.path }) { (f, time, size) ->
                val at = picked.indexOf(f)
                SimpleFileRow(f, fileDetail(c, time, size), if (at >= 0) "${at + 1}" else null, selectable = tool.max > 1) {
                    when {
                        tool.max == 1 -> onDone(listOf(f))
                        at >= 0 -> picked = picked - f
                        picked.size < tool.max -> picked = picked + f
                        else -> Toast.makeText(c, "En çok ${tool.max} dosya seçilebilir", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        if (tool.max > 1) Button(enabled = picked.size >= tool.min, onClick = { onDone(picked) }, modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp)) {
            Text(if (picked.isEmpty()) "Dosya seç" else "Devam (${picked.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ToolRun(tool: Tool, files: List<File>, onOpen: (File) -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val f = files[0]
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<ToolResult?>(null) }
    var text by remember { mutableStateOf("") }
    var choice by remember { mutableIntStateOf(0) }
    val areas = remember { mutableStateListOf<RectF>() }
    var length by remember { mutableLongStateOf(0L) }
    var range by remember { mutableStateOf(0f..1f) }
    BackHandler { if (!busy) onBack() }
    LaunchedEffect(f) { if (tool.group == "Video") length = withContext(Dispatchers.IO) { videoLength(f) } }

    fun run() {
        busy = true; error = null
        val from = (range.start * length).toLong()
        val to = if (range.endInclusive >= 1f || length == 0L) Long.MAX_VALUE / 2000 else (range.endInclusive * length).toLong()
        val boxes = areas.toList()
        scope.launch {
            try {
                result = withContext(Dispatchers.IO) {
                    when (tool) {
                        Tool.MERGE -> pdfMerge(c, files)
                        Tool.SPLIT -> pdfSplit(c, f, text)
                        Tool.PAGES -> pdfPages(c, f, text, choice == 1)
                        Tool.COMPRESS -> pdfCompress(c, f, choice == 1)
                        Tool.WATERMARK -> pdfWatermark(c, f, text.trim())
                        Tool.LOCK -> pdfLock(c, f, text)
                        Tool.UNLOCK -> pdfUnlock(c, f, text)
                        Tool.TO_IMAGES -> pdfToImages(c, f)
                        Tool.FROM_TEXT -> textToPdf(c, f)
                        Tool.FROM_IMAGES -> imagesToPdf(c, files)
                        Tool.CONVERT -> convertImages(c, files, listOf("jpg", "png", "webp")[choice])
                        Tool.OCR -> imagesToText(files)
                        Tool.JOIN -> joinImages(c, files, choice)
                        Tool.BACKGROUND -> cutBackground(c, f)
                        Tool.HIDE -> hideAreas(c, f, boxes, choice == 0)
                        Tool.CUT -> cutVideo(c, f, from, to, video = true, audio = true)
                        Tool.MUTE -> cutVideo(c, f, 0, Long.MAX_VALUE / 2000, video = true, audio = false)
                        Tool.SOUND -> cutVideo(c, f, 0, Long.MAX_VALUE / 2000, video = false, audio = true)
                    }
                }
            } catch (e: ToolError) { error = e.message
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: OutOfMemoryError) { error = "Dosya telefonun belleği için çok büyük."
            } catch (e: Exception) { error = "İşlem yapılamadı; dosya bozuk ya da desteklenmiyor olabilir."
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Header(tool.title, if (files.size == 1) f.name else "${files.size} dosya", { if (!busy) onBack() })
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val done = result
        if (done != null) { ToolDone(done, onOpen, onBack); return@Column }
        Column(Modifier.weight(1f).then(if (tool == Tool.HIDE) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            @Composable
            fun options(vararg names: String) = Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                names.forEachIndexed { i, n -> Chip(n, choice == i) { choice = i } }
            }
            @Composable
            fun input(label: String, secret: Boolean = false) = OutlinedTextField(text, { text = it; error = null }, label = { Text(label) }, singleLine = true,
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None, modifier = Modifier.fillMaxWidth())
            when (tool) {
                Tool.SPLIT -> { input("Sayfalar (ör. 1-3, 5)"); Text("Yazdığın sayfalar tek PDF olur. Boş bırakırsan her sayfa ayrı PDF olur.", color = GREY, fontSize = 13.sp) }
                Tool.PAGES -> { options("Sayfaları sil", "Sağa döndür"); input("Sayfalar (ör. 1-3, 5)") }
                Tool.COMPRESS -> { options("Dengeli", "En küçük"); Text("PDF'in içindeki fotoğraflar küçültülür, yazılar net kalır.", color = GREY, fontSize = 13.sp) }
                Tool.WATERMARK -> input("Filigran yazısı")
                Tool.LOCK -> { input("Yeni şifre", true); Text("Şifreyi unutursan kilitli kopya açılamaz.", color = GREY, fontSize = 13.sp) }
                Tool.UNLOCK -> input("PDF'in şifresi", true)
                Tool.FROM_TEXT -> Text("Word dosyasında yalnız yazılar aktarılır; resim, tablo ve biçimler taşınmaz.", color = GREY, fontSize = 13.sp)
                Tool.CONVERT -> options("JPG", "PNG", "WEBP")
                Tool.JOIN -> options("Alt alta", "Yan yana", "Izgara")
                Tool.BACKGROUND -> Text("İlk kullanımda model bir kez iner, sonrası internetsiz çalışır.", color = GREY, fontSize = 13.sp)
                Tool.HIDE -> { options("Karart", "Mozaikle"); AreaPainter(f, areas, Modifier.weight(1f)) }
                Tool.CUT -> {
                    if (length > 0) {
                        val from = (range.start * length).toLong(); val to = (range.endInclusive * length).toLong()
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("Başlangıç" to from, "Bitiş" to to).forEach { (n, ms) ->
                                Column(Modifier.weight(1f)) {
                                    Frame(f, ms)
                                    Text("$n  ${DateUtils.formatElapsedTime(ms / 1000)}", Modifier.padding(top = 6.dp), color = Color.White, fontSize = 14.sp)
                                }
                            }
                        }
                        RangeSlider(value = range, onValueChange = { range = it })
                        Text("Kalite düşmesin diye video yeniden sıkıştırılmaz; başlangıç birkaç saniye öne kayabilir.", color = GREY, fontSize = 13.sp)
                    } else Text("Video süresi okunuyor…", color = GREY)
                }
                else -> {}
            }
            error?.let { Text(it, color = RED) }
        }
        Button(enabled = !busy && (tool != Tool.CUT || length > 0), onClick = { run() }, modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp)) {
            Text(if (busy) "Çalışıyor…" else "Başlat", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ColumnScope.ToolDone(r: ToolResult, onOpen: (File) -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current
    if (r.note.isNotBlank()) Text(r.note, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Color.White, fontSize = 15.sp)
    if (r.text != null) {
        SelectionContainer(Modifier.weight(1f).padding(16.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x1AFFFFFF))) {
            Text(r.text, Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), color = Color.White, fontSize = 15.sp)
        }
        Button(onClick = {
            c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Metin", r.text))
            Toast.makeText(c, "Kopyalandı", Toast.LENGTH_SHORT).show()
        }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp)) { Text("Yazıyı kopyala", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    } else {
        Text("Belgeler › Dosya Araçları klasörüne kaydedildi", Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = GREY, fontSize = 13.sp)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(r.files, key = { it.path }) { f -> SimpleFileRow(f, fileDetail(c, f.lastModified(), f.length())) { onOpen(f) } }
        }
        Button(onClick = { shareFiles(c, r.files) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp)) { Text("Paylaş", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
    TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(8.dp)) { Text("Araçlara dön") }
}

@Composable
private fun Frame(f: File, ms: Long) {
    var b by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(ms) { kotlinx.coroutines.delay(150); withContext(Dispatchers.IO) { videoFrame(f, ms) }?.let { b = it } }
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
        b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}

/** Parmakla kutu çizdirir; kutular resme oranla (0..1) tutulur. */
@Composable
private fun AreaPainter(f: File, areas: MutableList<RectF>, modifier: Modifier) {
    val bmp by produceState<Bitmap?>(null, f.path) { value = withContext(Dispatchers.IO) { runCatching { decodeImage(f, 1600) }.getOrNull() } }
    var from by remember { mutableStateOf<Offset?>(null) }
    var to by remember { mutableStateOf(Offset.Zero) }
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val b = bmp ?: return@Box
            Box(Modifier.aspectRatio(b.width.toFloat() / b.height)) {
                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                fun box(a: Offset, e: Offset, w: Float, h: Float) = RectF((minOf(a.x, e.x) / w).coerceIn(0f, 1f), (minOf(a.y, e.y) / h).coerceIn(0f, 1f),
                    (maxOf(a.x, e.x) / w).coerceIn(0f, 1f), (maxOf(a.y, e.y) / h).coerceIn(0f, 1f))
                Canvas(Modifier.fillMaxSize().pointerInput(b) {
                    detectDragGestures(onDragStart = { from = it; to = it }, onDragCancel = { from = null }, onDragEnd = {
                        from?.let { areas.add(box(it, to, size.width.toFloat(), size.height.toFloat())) }; from = null
                    }) { change, _ -> change.consume(); to = change.position }
                }) {
                    (areas + listOfNotNull(from?.let { box(it, to, size.width, size.height) })).forEach { r ->
                        drawRect(Color.Black.copy(alpha = 0.8f), Offset(r.left * size.width, r.top * size.height), Size(r.width() * size.width, r.height() * size.height))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Gizlemek istediğin yerin üstünü parmağınla çiz.", Modifier.weight(1f), color = GREY, fontSize = 13.sp)
            TextButton(enabled = areas.isNotEmpty(), onClick = { areas.removeAt(areas.lastIndex) }) { Text("Geri al") }
        }
    }
}
