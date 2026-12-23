package com.barslan.belge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.TextUtils
import android.util.Xml
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipFile

// =====================================================================
// Uygulama içi görüntüleyici: metin/kod, CSV/TSV, Word (docx, odt), Excel (xlsx),
// PowerPoint (pptx) metni ve PDF sayfaları. Eski .doc/.xls/.ppt gibi biçimler
// dışarıdaki uygulamaya gider ("Dışarıda aç").
// =====================================================================

private val V_CARD = Color(0xFF303134)
private val V_MUTED = Color(0xFF9AA0A6)
private val V_ACCENT = Color(0xFF8AB4F8)

private const val MAX_TEXT_BYTES = 2_000_000L
private const val MAX_ROWS = 1000
private const val MIN_ZOOM = 0.75f
private const val MAX_ZOOM = 2f

private val VIEW_TEXT_EXTS = setOf(
    "txt", "md", "log", "json", "xml", "html", "htm", "kt", "java", "py", "js", "css", "yml", "yaml",
    "ini", "conf", "srt", "vcf", "ics", "sh", "gradle", "properties", "rtf"
)

/** Uzantısı tanınmayan ya da yanlış olan dosyada ilk baytlara bakar: PDF dosyaları "%PDF" ile başlar. */
fun sniffKind(f: File): String? = runCatching {
    f.inputStream().use { s ->
        val b = ByteArray(4)
        if (s.read(b) == 4 && String(b, Charsets.US_ASCII) == "%PDF") "pdf" else null
    }
}.getOrNull()

/** Uygulama içinde açılabilen dosya türü; açılamazsa null (o zaman dışarıdaki uygulama açar). */
fun viewerKind(f: File): String? = when (f.extension.lowercase()) {
    "csv", "tsv" -> "csv"
    "docx", "odt" -> "docx"
    "xlsx", "xlsm" -> "xlsx"
    "pptx" -> "pptx"
    "pdf" -> "pdf"
    in VIEW_TEXT_EXTS -> "text"
    else -> sniffKind(f)
}

private sealed class Loaded {
    class Lines(val lines: List<String>) : Loaded()
    class Paragraphs(val lines: List<String>) : Loaded()
    class Table(val rows: List<List<String>>) : Loaded()
    class Sheets(val sheets: List<Pair<String, List<List<String>>>>) : Loaded()
    class Pdf(val file: File, val pages: Int) : Loaded()
    class Failed(val reason: String) : Loaded()
}

/** Arama sonucu: sayfa ya da satır numarası; Excel'de hangi sayfa (sekme) olduğu. */
private data class Hit(val sheet: Int, val index: Int)

@Composable
fun FileViewer(file: File, onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    val kind = remember(file.path) { viewerKind(file) ?: "text" }
    val loaded by produceState<Loaded?>(null, file.path) {
        value = withContext(Dispatchers.IO) { loadFile(file, kind) }
    }
    val l = loaded
    val list = rememberLazyListState()
    val hs = rememberScrollState()
    var zoom by remember { mutableFloatStateOf(1f) }
    var sheet by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var pos by remember { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var summaryOpen by remember { mutableStateOf(false) }
    var jumpOpen by remember { mutableStateOf(false) }
    var commentsOpen by remember { mutableStateOf(false) }
    var needText by remember { mutableStateOf(false) }
    val comments = remember(file.path) { mutableStateListOf<BelgeYorum>().apply { addAll(Yorumlar.oku(c, file)) } }
    // PDF metni yalnızca arama ya da özet istenince okunur (PDFBox yavaş olabilir).
    val pdfText by produceState<List<String>?>(null, file.path, needText) {
        value = if (needText && kind == "pdf") withContext(Dispatchers.IO) { pdfPageTexts(file) } else null
    }
    val duzenlenebilir = file.extension.lowercase() in setOf("docx", "odt", "txt", "rtf", "md", "xlsx", "xlsm", "csv", "tsv", "pptx")
    val kaydet = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeOf(file))) { hedef ->
        if (hedef != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val out = c.contentResolver.openOutputStream(hedef) ?: return@runCatching false
                    out.use { o -> file.inputStream().use { it.copyTo(o) } }
                    true
                }.getOrDefault(false)
            }
            Toast.makeText(c, if (ok) "Kaydedildi." else "Kaydedilemedi.", Toast.LENGTH_SHORT).show()
        }
    }

    val hits = remember(q, l, pdfText) { findHits(l, pdfText, q) }
    val aktif = hits.getOrNull(pos)?.takeIf { it.sheet == sheet }?.index ?: -1
    // Arama sonucuna git: önce doğru sayfa (sekme) seçilir, sonra satıra kaydırılır.
    LaunchedEffect(pos, hits, sheet) {
        val h = hits.getOrNull(pos) ?: return@LaunchedEffect
        if (h.sheet != sheet) {
            sheet = h.sheet
            return@LaunchedEffect
        }
        list.animateScrollToItem(h.index)
    }

    val overlay = searching || menuOpen || summaryOpen || jumpOpen || commentsOpen
    BackHandler(enabled = overlay) {
        when {
            menuOpen -> menuOpen = false
            searching -> { searching = false; q = "" }
            else -> Unit
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(V_CARD).padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹", fontSize = 28.sp, color = Color.White) }
            Text(
                file.name, Modifier.weight(1f), color = Color.White, fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = { searching = !searching; if (!searching) q = ""; needText = true }) {
                Text("Ara", color = V_ACCENT, fontSize = 13.sp)
            }
            Box {
                TextButton(onClick = { menuOpen = true }) { Text("Diğer", color = Color.White, fontSize = 13.sp) }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Yorumlar (${comments.size})") },
                        onClick = { menuOpen = false; commentsOpen = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Özet çıkar") },
                        onClick = { menuOpen = false; needText = true; summaryOpen = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Yazdır") },
                        onClick = { menuOpen = false; printDocument(c, file, l) }
                    )
                    DropdownMenuItem(
                        text = { Text("Kaydet…") },
                        onClick = { menuOpen = false; kaydet.launch(file.name) }
                    )
                    if (duzenlenebilir) {
                        DropdownMenuItem(
                            text = { Text("Google'da düzenle") },
                            onClick = { menuOpen = false; editInDocs(c, file) }
                        )
                    }
                    DropdownMenuItem(text = { Text("Paylaş") }, onClick = { menuOpen = false; shareFile(c, file) })
                    DropdownMenuItem(text = { Text("Dışarıda aç") }, onClick = { menuOpen = false; openFile(c, file) })
                }
            }
        }

        if (searching) {
            Column(Modifier.fillMaxWidth().background(V_CARD).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = q,
                        onValueChange = { q = it; pos = 0 },
                        singleLine = true,
                        placeholder = { Text("Metinde ara", color = V_MUTED, fontSize = 14.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (hits.isEmpty()) "0" else "${pos + 1}/${hits.size}",
                        color = V_MUTED, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    TextButton(onClick = { if (hits.isNotEmpty()) pos = (pos - 1 + hits.size) % hits.size }) {
                        Text("‹", color = Color.White, fontSize = 22.sp)
                    }
                    TextButton(onClick = { if (hits.isNotEmpty()) pos = (pos + 1) % hits.size }) {
                        Text("›", color = Color.White, fontSize = 22.sp)
                    }
                    TextButton(onClick = { searching = false; q = "" }) {
                        Text("Kapat", color = V_ACCENT, fontSize = 13.sp)
                    }
                }
                val durum = when {
                    l is Loaded.Pdf && pdfText == null -> "PDF metni okunuyor…"
                    l is Loaded.Pdf && pdfText.orEmpty().all { it.isBlank() } ->
                        "Bu PDF'in metni okunamadı; taranmış bir görüntü olabilir."
                    else -> null
                }
                if (durum != null) Text(durum, color = V_MUTED, fontSize = 12.sp)
            }
        }

        when (l) {
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is Loaded.Failed -> Text(l.reason, Modifier.padding(24.dp), color = V_MUTED)
            is Loaded.Lines -> LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(16.dp)) {
                items(l.lines.size) { i ->
                    Text(
                        vurgula(l.lines[i], q),
                        Modifier.fillMaxWidth().background(if (i == aktif) V_ACCENT.copy(alpha = 0.25f) else Color.Transparent),
                        color = Color.White, fontFamily = FontFamily.Monospace, fontSize = (13 * zoom).sp
                    )
                }
            }
            is Loaded.Paragraphs -> LazyColumn(
                Modifier.weight(1f), state = list, contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(l.lines.size) { i ->
                    Text(
                        vurgula(l.lines[i], q),
                        Modifier.fillMaxWidth().background(if (i == aktif) V_ACCENT.copy(alpha = 0.25f) else Color.Transparent),
                        color = Color.White, fontSize = (16 * zoom).sp, lineHeight = (24 * zoom).sp
                    )
                }
            }
            is Loaded.Table -> TableView(l.rows, q, aktif, zoom, list, hs, Modifier.weight(1f))
            is Loaded.Sheets -> Column(Modifier.weight(1f)) {
                LazyRow(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(l.sheets.size) { i ->
                        Text(
                            l.sheets[i].first,
                            Modifier.clip(RoundedCornerShape(16.dp))
                                .background(if (sheet == i) V_ACCENT.copy(alpha = 0.3f) else Color(0x22FFFFFF))
                                .clickable { sheet = i }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            color = Color.White, fontSize = 13.sp
                        )
                    }
                }
                TableView(l.sheets.getOrNull(sheet)?.second.orEmpty(), q, aktif, zoom, list, hs, Modifier.weight(1f))
            }
            is Loaded.Pdf -> PdfView(l.file, zoom, hs, list, Modifier.weight(1f))
        }

        if (l is Loaded.Lines || l is Loaded.Paragraphs || l is Loaded.Table || l is Loaded.Sheets || l is Loaded.Pdf) {
            Row(
                Modifier.fillMaxWidth().background(V_CARD).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { zoom = (zoom - 0.25f).coerceAtLeast(MIN_ZOOM) }) {
                    Text("−", color = Color.White, fontSize = 18.sp)
                }
                Text("%${(zoom * 100).toInt()}", color = Color.White, fontSize = 13.sp)
                TextButton(onClick = { zoom = (zoom + 0.25f).coerceAtMost(MAX_ZOOM) }) {
                    Text("+", color = Color.White, fontSize = 18.sp)
                }
                Spacer(Modifier.weight(1f))
                if (l is Loaded.Pdf) {
                    Text("Sayfa ${list.firstVisibleItemIndex + 1} / ${l.pages}", color = V_MUTED, fontSize = 13.sp)
                    TextButton(onClick = { jumpOpen = true }) { Text("Git", color = V_ACCENT, fontSize = 13.sp) }
                }
            }
        }
    }

    if (jumpOpen && l is Loaded.Pdf) {
        var no by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { jumpOpen = false },
            title = { Text("Sayfaya git") },
            text = {
                OutlinedTextField(
                    value = no,
                    onValueChange = { no = it.filter { ch -> ch.isDigit() }.take(5) },
                    singleLine = true,
                    placeholder = { Text("1 - ${l.pages}") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = no.toIntOrNull()?.takeIf { l.pages > 0 }?.coerceIn(1, l.pages)
                    jumpOpen = false
                    if (n != null) scope.launch { list.animateScrollToItem(n - 1) }
                }) { Text("Git") }
            },
            dismissButton = { TextButton(onClick = { jumpOpen = false }) { Text("Vazgeç") } }
        )
    }

    if (commentsOpen) {
        var yeni by remember { mutableStateOf("") }
        val sayfaNo = if (l is Loaded.Pdf) list.firstVisibleItemIndex + 1 else 0
        AlertDialog(
            onDismissRequest = { commentsOpen = false },
            title = { Text("Yorumlar") },
            text = {
                Column {
                    if (comments.isEmpty()) Text("Henüz yorum yok.", color = V_MUTED, fontSize = 14.sp)
                    comments.forEachIndexed { i, y ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (y.sayfa > 0) "Sayfa ${y.sayfa}" else "Belge geneli", color = V_ACCENT, fontSize = 12.sp)
                                Text(y.metin, fontSize = 14.sp)
                            }
                            TextButton(onClick = {
                                comments.removeAt(i)
                                Yorumlar.yaz(c, file, comments.toList())
                            }) { Text("Sil", color = V_MUTED, fontSize = 12.sp) }
                        }
                    }
                    OutlinedTextField(
                        value = yeni,
                        onValueChange = { yeni = it },
                        placeholder = { Text(if (sayfaNo > 0) "Sayfa $sayfaNo için yorum" else "Yorum yaz") },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = yeni.isNotBlank(), onClick = {
                    comments.add(BelgeYorum(sayfaNo, yeni.trim(), System.currentTimeMillis()))
                    Yorumlar.yaz(c, file, comments.toList())
                    yeni = ""
                }) { Text("Ekle") }
            },
            dismissButton = { TextButton(onClick = { commentsOpen = false }) { Text("Kapat") } }
        )
    }

    if (summaryOpen) {
        val metin = belgeMetni(l, pdfText)
        val ozet = remember(metin) {
            if (metin == null) "PDF metni okunuyor…"
            else extractiveSummary(metin).ifBlank { "Bu belgede özetlenecek metin bulunamadı." }
        }
        AlertDialog(
            onDismissRequest = { summaryOpen = false },
            title = { Text("Özet") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Cihazda, sık geçen kelimelere göre seçilen cümleler. Yapay zekâ özeti değildir.",
                        color = V_MUTED, fontSize = 12.sp
                    )
                    Text(ozet, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 10.dp))
                }
            },
            confirmButton = { TextButton(onClick = { summaryOpen = false }) { Text("Kapat") } }
        )
    }
}

/** Aramayı metin, tablo, Excel sayfaları ve PDF sayfaları üzerinde yapar. */
private fun findHits(l: Loaded?, pdf: List<String>?, q: String): List<Hit> {
    if (q.isBlank()) return emptyList()
    return when (l) {
        is Loaded.Lines -> l.lines.mapIndexedNotNull { i, s -> if (s.contains(q, true)) Hit(0, i) else null }
        is Loaded.Paragraphs -> l.lines.mapIndexedNotNull { i, s -> if (s.contains(q, true)) Hit(0, i) else null }
        is Loaded.Table -> l.rows.mapIndexedNotNull { i, r -> if (r.any { it.contains(q, true) }) Hit(0, i) else null }
        is Loaded.Sheets -> l.sheets.withIndex().flatMap { (si, s) ->
            s.second.mapIndexedNotNull { i, r -> if (r.any { it.contains(q, true) }) Hit(si, i) else null }
        }
        is Loaded.Pdf -> pdf.orEmpty().mapIndexedNotNull { i, s -> if (s.contains(q, true)) Hit(0, i) else null }
        else -> emptyList()
    }
}

/** Özet için belgenin düz metni. PDF metni henüz okunmadıysa null. */
private fun belgeMetni(l: Loaded?, pdf: List<String>?): String? = when (l) {
    is Loaded.Lines -> l.lines.joinToString("\n")
    is Loaded.Paragraphs -> l.lines.joinToString("\n")
    is Loaded.Table -> l.rows.joinToString("\n") { it.joinToString(" ") }
    is Loaded.Sheets -> l.sheets.joinToString("\n") { s -> s.second.joinToString("\n") { it.joinToString(" ") } }
    is Loaded.Pdf -> pdf?.joinToString("\n")
    else -> ""
}

@Composable
private fun TableView(
    rows: List<List<String>>, q: String, aktif: Int, zoom: Float,
    list: LazyListState, hs: ScrollState, modifier: Modifier
) {
    val cols = rows.maxOfOrNull { it.size } ?: 0
    LazyColumn(modifier, state = list, contentPadding = PaddingValues(8.dp)) {
        items(rows.size) { r ->
            val row = rows[r]
            Row(
                Modifier.horizontalScroll(hs).background(
                    when {
                        r == aktif -> V_ACCENT.copy(alpha = 0.25f)
                        r == 0 -> V_CARD
                        r % 2 == 0 -> Color(0x14FFFFFF)
                        else -> Color.Transparent
                    }
                )
            ) {
                for (ci in 0 until cols) {
                    Text(
                        vurgula(row.getOrElse(ci) { "" }, q),
                        Modifier.width((150 * zoom).dp).padding(horizontal = 8.dp, vertical = 6.dp),
                        color = Color.White, fontSize = (13 * zoom).sp,
                        fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfView(file: File, zoom: Float, hs: ScrollState, list: LazyListState, modifier: Modifier) {
    val pfd = remember(file.path) { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }
    val renderer = remember(file.path) { PdfRenderer(pfd) }
    DisposableEffect(file.path) {
        onDispose {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }
    val ekran = LocalConfiguration.current.screenWidthDp
    val yogunluk = LocalDensity.current.density
    LazyColumn(
        modifier, state = list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(renderer.pageCount) { i -> PdfPage(renderer, i, ekran, yogunluk, zoom, hs) }
    }
}

@Composable
private fun PdfPage(renderer: PdfRenderer, index: Int, ekran: Int, yogunluk: Float, zoom: Float, hs: ScrollState) {
    // PdfRenderer aynı anda tek sayfa açabilir; bu yüzden senkronize ve arka planda çiziyoruz.
    val px = (ekran * yogunluk * zoom).toInt()
    val bmp by produceState<Bitmap?>(null, index, px) {
        value = withContext(Dispatchers.IO) {
            synchronized(renderer) {
                val page = renderer.openPage(index)
                try {
                    val h = (px * page.height.toFloat() / page.width).toInt()
                    Bitmap.createBitmap(px, h, Bitmap.Config.ARGB_8888).apply {
                        eraseColor(android.graphics.Color.WHITE)
                        page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                } finally {
                    page.close()
                }
            }
        }
    }
    val genislik = (ekran * zoom).dp
    val b = bmp
    // Yakınlaştırılmış sayfa ekrandan geniş olabilir; yatay kaydırma ile görülür.
    Box(Modifier.horizontalScroll(hs)) {
        if (b != null) {
            // Drive'daki gibi: koyu zeminde gölgeli, köşeleri hafif yuvarlak beyaz sayfa
            Image(
                b.asImageBitmap(), null,
                Modifier.width(genislik).shadow(6.dp, RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp)),
                contentScale = ContentScale.FillWidth
            )
        } else {
            Box(
                Modifier.width(genislik).height(480.dp).shadow(6.dp, RoundedCornerShape(4.dp))
                    .clip(RoundedCornerShape(4.dp)).background(V_CARD)
            )
        }
    }
}

// ---------------- Yazdırma ----------------

private var printWeb: WebView? = null

/** PDF doğrudan yazdırılır; diğer biçimlerin metni HTML'e çevrilip yazdırılır. */
private fun printDocument(c: Context, file: File, loaded: Loaded?) {
    if (loaded is Loaded.Pdf) {
        printPdf(c, file)
        return
    }
    val html = htmlOf(loaded, file.name)
    if (html == null) {
        Toast.makeText(c, "Bu belge henüz yazdırılamıyor.", Toast.LENGTH_SHORT).show()
        return
    }
    val wv = WebView(c)
    printWeb = wv
    wv.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView?, url: String?) {
            val pm = c.getSystemService(Context.PRINT_SERVICE) as PrintManager
            view?.let { pm.print(file.name, it.createPrintDocumentAdapter(file.name), PrintAttributes.Builder().build()) }
        }
    }
    wv.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
}

private fun printPdf(c: Context, file: File) {
    val pm = c.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val adaptor = object : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?, newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?, callback: LayoutResultCallback?, extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(file.name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?, destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?, callback: WriteResultCallback?
        ) {
            val hedef = destination
            if (hedef == null) {
                callback?.onWriteFailed("Hedef yok")
                return
            }
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(hedef).use { out ->
                    FileInputStream(file).use { it.copyTo(out) }
                }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback?.onWriteFailed(e.message)
            }
        }
    }
    pm.print(file.name, adaptor, PrintAttributes.Builder().build())
}

private fun htmlOf(l: Loaded?, name: String): String? {
    val govde = when (l) {
        is Loaded.Lines -> "<pre>" + l.lines.joinToString("\n") { TextUtils.htmlEncode(it) } + "</pre>"
        is Loaded.Paragraphs -> l.lines.joinToString("") { "<p>${TextUtils.htmlEncode(it)}</p>" }
        is Loaded.Table -> tableHtml(l.rows)
        is Loaded.Sheets -> l.sheets.joinToString("") { "<h2>${TextUtils.htmlEncode(it.first)}</h2>" + tableHtml(it.second) }
        else -> return null
    }
    return "<html><head><meta charset=\"utf-8\"><style>body{font-family:sans-serif;font-size:11pt}" +
        "table{border-collapse:collapse}td{border:1px solid #888;padding:3px;font-size:9pt}</style></head>" +
        "<body><h1>${TextUtils.htmlEncode(name)}</h1>$govde</body></html>"
}

private fun tableHtml(rows: List<List<String>>): String =
    "<table>" + rows.joinToString("") { r ->
        "<tr>" + r.joinToString("") { "<td>${TextUtils.htmlEncode(it)}</td>" } + "</tr>"
    } + "</table>"

// ---------------- Okuma ----------------

private fun loadFile(f: File, kind: String): Loaded = try {
    // PdfRenderer şifreli PDF'lerde SecurityException fırlatır; aşağıda ayrıca yakalanır.
    when (kind) {
        "text" -> {
            if (f.length() > MAX_TEXT_BYTES) throw IllegalStateException("dosya 2 MB'tan büyük")
            Loaded.Lines(f.readLines())
        }
        "csv" -> {
            if (f.length() > MAX_TEXT_BYTES) throw IllegalStateException("dosya 2 MB'tan büyük")
            val forced = if (f.extension.equals("tsv", true)) '\t' else null
            Loaded.Table(parseCsv(f.readText(), forced).take(MAX_ROWS))
        }
        "docx" -> ZipFile(f).use { z ->
            val paras = if (f.extension.lowercase() == "odt") xmlText(z, "content.xml", "p", null) else xmlText(z, "word/document.xml", "p", "t")
            Loaded.Paragraphs(paras)
        }
        "xlsx" -> ZipFile(f).use { z ->
            val shared = xmlText(z, "xl/sharedStrings.xml", "si", "t")
            val files = generateSequence(1) { it + 1 }.takeWhile { z.getEntry("xl/worksheets/sheet$it.xml") != null }.toList()
            val names = xmlAttr(z, "xl/workbook.xml", "sheet", "name")
            Loaded.Sheets(files.mapIndexed { i, n ->
                (names.getOrNull(i) ?: "Sayfa $n") to sheetRows(z, "xl/worksheets/sheet$n.xml", shared).take(MAX_ROWS)
            })
        }
        "pptx" -> ZipFile(f).use { z ->
            val slides = generateSequence(1) { it + 1 }.takeWhile { z.getEntry("ppt/slides/slide$it.xml") != null }.toList()
            Loaded.Paragraphs(slides.flatMap { n ->
                listOf("— Slayt $n —") + xmlText(z, "ppt/slides/slide$n.xml", "p", "t").filter { it.isNotBlank() }
            })
        }
        "pdf" -> {
            // Şifreli ya da bozuk PDF burada hata verir; sayfa sayısı okunabiliyorsa gösterilir.
            val pages = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                val r = PdfRenderer(pfd)
                try { r.pageCount } finally { r.close() }
            }
            Loaded.Pdf(f, pages)
        }
        else -> Loaded.Failed("Bu tür dosya uygulama içinde gösterilemiyor.")
    }
} catch (e: SecurityException) {
    Loaded.Failed("Bu PDF şifreli; uygulama içinde açılamıyor. \"Dışarıda aç\" ile dene.")
} catch (e: Exception) {
    Loaded.Failed("Dosya açılamadı (${e.message ?: "bozuk ya da şifreli olabilir"}). \"Dışarıda aç\" ile dene.")
}

/** Ayrıştırıcı ad alanlarıyla da çalışsın diye yerel adı (w:p → p) kullanır. */
private fun localName(p: XmlPullParser): String = p.name.orEmpty().substringAfter(':')

/** XML'deki paragraf etiketlerinin metnini çıkarır. textTag null ise paragraftaki tüm metin alınır. */
private fun xmlText(zip: ZipFile, entry: String, para: String, textTag: String?): List<String> {
    val e = zip.getEntry(entry) ?: return emptyList()
    val p = Xml.newPullParser()
    p.setInput(zip.getInputStream(e), "UTF-8")
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    var inPara = false
    var inText = false
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT) {
        when (ev) {
            XmlPullParser.START_TAG -> {
                val n = localName(p)
                if (n == para) { inPara = true; cur.setLength(0) }
                if (textTag != null && n == textTag) inText = true
            }
            XmlPullParser.END_TAG -> {
                val n = localName(p)
                if (n == para) { inPara = false; out.add(cur.toString()) }
                if (textTag != null && n == textTag) inText = false
            }
            XmlPullParser.TEXT -> {
                if (inPara && (textTag == null || inText)) cur.append(p.text)
            }
        }
        ev = p.next()
    }
    return out
}

private fun xmlAttr(zip: ZipFile, entry: String, tag: String, attr: String): List<String> {
    val e = zip.getEntry(entry) ?: return emptyList()
    val p = Xml.newPullParser()
    p.setInput(zip.getInputStream(e), "UTF-8")
    val out = mutableListOf<String>()
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT) {
        if (ev == XmlPullParser.START_TAG && localName(p) == tag) {
            p.getAttributeValue(null, attr)?.let { out.add(it) }
        }
        ev = p.next()
    }
    return out
}

/** Excel sayfası: hücreleri sütun konumuna göre yerleştirir; paylaşılan metinleri sharedStrings'ten alır. */
private fun sheetRows(zip: ZipFile, entry: String, shared: List<String>): List<List<String>> {
    val e = zip.getEntry(entry) ?: return emptyList()
    val p = Xml.newPullParser()
    p.setInput(zip.getInputStream(e), "UTF-8")
    val rows = mutableListOf<MutableList<String>>()
    var row = mutableListOf<String>()
    var col = 0
    var type = ""
    var inV = false
    val value = StringBuilder()
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT) {
        when (ev) {
            XmlPullParser.START_TAG -> when (localName(p)) {
                "row" -> { row = mutableListOf(); rows.add(row) }
                "c" -> {
                    type = p.getAttributeValue(null, "t").orEmpty()
                    col = colIndex(p.getAttributeValue(null, "r").orEmpty())
                    value.setLength(0)
                }
                "v", "t" -> inV = true
            }
            XmlPullParser.END_TAG -> when (localName(p)) {
                "v", "t" -> inV = false
                "c" -> {
                    val raw = value.toString()
                    val text = if (type == "s") shared.getOrElse(raw.toIntOrNull() ?: -1) { "" } else raw
                    while (row.size <= col) row.add("")
                    row[col] = text
                }
            }
            XmlPullParser.TEXT -> {
                if (inV) value.append(p.text)
            }
        }
        ev = p.next()
    }
    return rows.map { it.toList() }
}

/** "C7" → 2 (sıfırdan başlayan sütun numarası). */
private fun colIndex(ref: String): Int {
    var n = 0
    for (ch in ref) {
        if (!ch.isLetter()) break
        n = n * 26 + (ch.uppercaseChar() - 'A' + 1)
    }
    return (n - 1).coerceAtLeast(0)
}

/** CSV ayırıcısı: verilmezse virgül ve noktalı virgülden çoğunu seçer (Türkçe Excel noktalı virgül kullanır). */
fun parseCsv(text: String, forced: Char? = null): List<List<String>> {
    val sep = forced ?: text.lineSequence().firstOrNull()?.let { first ->
        if (first.count { it == ';' } > first.count { it == ',' }) ';' else ','
    } ?: ','
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (quoted) {
            if (c == '"') {
                if (text.getOrNull(i + 1) == '"') {
                    cell.append('"')
                    i++
                } else {
                    quoted = false
                }
            } else {
                cell.append(c)
            }
        } else if (c == '"') {
            quoted = true
        } else if (c == sep) {
            row.add(cell.toString())
            cell.clear()
        } else if (c == '\n' || c == '\r') {
            if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
            row.add(cell.toString())
            cell.clear()
            rows.add(row)
            row = mutableListOf()
        } else {
            cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) {
        row.add(cell.toString())
        rows.add(row)
    }
    return rows
}
