package com.barslan.belge

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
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
    class Pdf(val file: File) : Loaded()
    class Failed(val reason: String) : Loaded()
}

@Composable
fun FileViewer(file: File, onBack: () -> Unit) {
    val c = LocalContext.current
    BackHandler(onBack = onBack)
    val kind = remember(file.path) { viewerKind(file) ?: "text" }
    val loaded by produceState<Loaded?>(null, file.path) {
        value = withContext(Dispatchers.IO) { loadFile(file, kind) }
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
            TextButton(onClick = { shareFile(c, file) }) { Text("Paylaş", color = V_ACCENT, fontSize = 13.sp) }
            TextButton(onClick = { openFile(c, file) }) { Text("Dışarıda aç", color = V_ACCENT, fontSize = 13.sp) }
        }
        when (val l = loaded) {
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is Loaded.Failed -> Text(l.reason, Modifier.padding(24.dp), color = V_MUTED)
            is Loaded.Lines -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
                items(l.lines) { line -> Text(line, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 13.sp) }
            }
            is Loaded.Paragraphs -> LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(l.lines) { p -> Text(p, color = Color.White, fontSize = 16.sp, lineHeight = 24.sp) }
            }
            is Loaded.Table -> TableView(l.rows, Modifier.weight(1f))
            is Loaded.Sheets -> SheetsView(l.sheets, Modifier.weight(1f))
            is Loaded.Pdf -> PdfView(l.file, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TableView(rows: List<List<String>>, modifier: Modifier) {
    val cols = rows.maxOfOrNull { it.size } ?: 0
    val hs = rememberScrollState()
    val vs = rememberScrollState()
    Column(modifier.horizontalScroll(hs).verticalScroll(vs).padding(8.dp)) {
        rows.forEachIndexed { r, row ->
            Row(Modifier.background(if (r == 0) V_CARD else if (r % 2 == 0) Color(0x14FFFFFF) else Color.Transparent)) {
                for (ci in 0 until cols) {
                    Text(
                        row.getOrElse(ci) { "" },
                        Modifier.width(150.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                        color = Color.White, fontSize = 13.sp,
                        fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetsView(sheets: List<Pair<String, List<List<String>>>>, modifier: Modifier) {
    var sel by remember { mutableIntStateOf(0) }
    Column(modifier) {
        LazyRow(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sheets.size) { i ->
                Text(
                    sheets[i].first,
                    Modifier.clip(RoundedCornerShape(16.dp))
                        .background(if (sel == i) V_ACCENT.copy(alpha = 0.3f) else Color(0x22FFFFFF))
                        .clickable { sel = i }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Color.White, fontSize = 13.sp
                )
            }
        }
        TableView(sheets.getOrNull(sel)?.second.orEmpty(), Modifier.weight(1f))
    }
}

@Composable
private fun PdfView(file: File, modifier: Modifier) {
    val pfd = remember(file.path) { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }
    val renderer = remember(file.path) { PdfRenderer(pfd) }
    DisposableEffect(file.path) {
        onDispose {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }
    val px = (LocalConfiguration.current.screenWidthDp * LocalDensity.current.density).toInt()
    LazyColumn(
        modifier, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(renderer.pageCount) { i -> PdfPage(renderer, i, px) }
    }
}

@Composable
private fun PdfPage(renderer: PdfRenderer, index: Int, width: Int) {
    // PdfRenderer aynı anda tek sayfa açabilir; bu yüzden senkronize ve arka planda çiziyoruz.
    val bmp by produceState<Bitmap?>(null, index) {
        value = withContext(Dispatchers.IO) {
            synchronized(renderer) {
                val page = renderer.openPage(index)
                try {
                    val h = (width * page.height.toFloat() / page.width).toInt()
                    Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888).apply {
                        eraseColor(android.graphics.Color.WHITE)
                        page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                } finally {
                    page.close()
                }
            }
        }
    }
    val b = bmp
    if (b != null) {
        // Drive'daki gibi: koyu zeminde gölgeli, köşeleri hafif yuvarlak beyaz sayfa
        Image(
            b.asImageBitmap(), null,
            Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp)),
            contentScale = ContentScale.FillWidth
        )
    } else {
        Box(Modifier.fillMaxWidth().height(480.dp).shadow(6.dp, RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp)).background(V_CARD))
    }
}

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
            ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                val r = PdfRenderer(pfd)
                try { r.pageCount } finally { r.close() }
            }
            Loaded.Pdf(f)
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
