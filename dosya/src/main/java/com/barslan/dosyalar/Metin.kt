package com.barslan.dosyalar

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val trLocale = Locale("tr", "TR")

/** Küçük harfe çevirir, Türkçe harfleri sadeleştirir. Aynı uzunlukta kalır; "FATURASI" ile "faturası" eşleşir. */
fun fold(s: String): String = s.lowercase(trLocale).map {
    when (it) { 'ı' -> 'i'; 'ş' -> 's'; 'ğ' -> 'g'; 'ü' -> 'u'; 'ö' -> 'o'; 'ç' -> 'c'; 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; else -> it }
}.joinToString("")

/** WhatsApp ve Telegram'ın medya klasörleri (normal taramada "Android" klasörü atlandığı için ayrı). */
fun chatRoots(root: File): List<Pair<String, File>> = listOf(
    "WhatsApp" to "Android/media/com.whatsapp/WhatsApp/Media",
    "WhatsApp" to "WhatsApp/Media",
    "WhatsApp Business" to "Android/media/com.whatsapp.w4b/WhatsApp Business/Media",
    "Telegram" to "Android/media/org.telegram.messenger/Telegram",
    "Telegram" to "Android/media/org.telegram.messenger.web/Telegram",
    "Telegram" to "Telegram"
).map { it.first to File(root, it.second) }.filter { it.second.isDirectory }

/** Kullanıcının bütün dosyaları: normal klasörler + sohbet uygulamalarının medyası. */
fun userFiles(root: File): Sequence<File> {
    val normal = root.walkTopDown().onEnter { it == root || (it.name != "Android" && !it.name.startsWith(".") && it.name != TRASH_NAME) }
    val chats = chatRoots(root).filter { it.second.path.contains("/Android/") }.asSequence()
        .flatMap { (_, d) -> d.walkTopDown().onEnter { !it.name.startsWith(".") } }
    return (normal + chats).filter { it.isFile && !it.name.startsWith(".") }
}

/** Resmi, en uzun kenarı [max] olacak şekilde açar; fotoğrafın dönüklüğünü de düzeltir. */
fun decodeImage(f: File, max: Int): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    d.isMutableRequired = true
    val w = info.size.width
    val h = info.size.height
    val m = maxOf(w, h)
    if (m > max) d.setTargetSize((w.toLong() * max / m).toInt().coerceAtLeast(1), (h.toLong() * max / m).toInt().coerceAtLeast(1))
}

private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

/** Resimdeki yazıyı telefonda okur; internet kullanmaz. */
fun readText(b: Bitmap): String = Tasks.await(recognizer.process(InputImage.fromBitmap(b, 0))).text

fun pdfReady(c: Context) = PDFBoxResourceLoader.init(c.applicationContext)

private const val MAX_CHARS = 20_000

private fun pdfText(c: Context, f: File): String {
    if (f.length() > 30L * 1024 * 1024) return ""
    pdfReady(c)
    val text = PDDocument.load(f, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
        PDFTextStripper().apply { startPage = 1; endPage = 30 }.getText(doc).orEmpty()
    }
    if (text.isNotBlank()) return text
    // Taranmış PDF: ilk üç sayfanın görüntüsünden oku
    return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        val r = PdfRenderer(fd)
        try { (0 until minOf(3, r.pageCount)).joinToString("\n") { readText(renderPage(r, it, 1400)) } } finally { r.close() }
    }
}

/** PDF sayfasını beyaz zemine çizer. */
fun renderPage(r: PdfRenderer, index: Int, width: Int): Bitmap {
    val page = r.openPage(index)
    try {
        val h = (width * page.height.toFloat() / page.width).toInt().coerceIn(1, width * 4)
        return Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.WHITE)
            page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    } finally { page.close() }
}

private val OFFICE = setOf("docx", "xlsx", "pptx", "odt")
private val INDEXED = OFFICE + "pdf" + Kind.IMAGE.exts - "gif"

private fun extractText(c: Context, f: File): String = when (f.extension.lowercase()) {
    "pdf" -> pdfText(c, f)
    "docx" -> ZipFile(f).use { xmlText(it, "word/document.xml", "p", "t").joinToString("\n") }
    "odt" -> ZipFile(f).use { xmlText(it, "content.xml", "p", null).joinToString("\n") }
    "xlsx" -> ZipFile(f).use { xmlText(it, "xl/sharedStrings.xml", "si", "t").joinToString("\n") }
    "pptx" -> ZipFile(f).use { z ->
        generateSequence(1) { it + 1 }.takeWhile { z.getEntry("ppt/slides/slide$it.xml") != null }
            .flatMap { xmlText(z, "ppt/slides/slide$it.xml", "p", "t").asSequence() }.joinToString("\n")
    }
    else -> { val b = decodeImage(f, 1600); try { readText(b) } finally { b.recycle() } }
}

/**
 * Metin dizini: PDF, Office ve resimlerin içindeki yazılar bir kez okunup önbellekte tutulur.
 * Arama ve akıllı koleksiyonlar buradan yararlanır. Hiçbir şey telefondan dışarı çıkmaz.
 * Önbellekte durduğu için yedeğe girmez; silinirse kendini yeniden kurar.
 */
object TextIndex {
    private class Db(c: Context) : SQLiteOpenHelper(c, File(c.cacheDir, "metin.db").path, null, 1) {
        override fun onCreate(db: SQLiteDatabase) = db.execSQL("CREATE TABLE t(path TEXT PRIMARY KEY, m INTEGER, s INTEGER, txt TEXT, f TEXT)")
        override fun onUpgrade(db: SQLiteDatabase, a: Int, b: Int) {}
    }
    @Volatile private var db: Db? = null
    private fun db(c: Context) = db ?: synchronized(this) { db ?: Db(c.applicationContext).also { db = it } }
    private val lock = Mutex()

    /** Kaç dosya kaldı (0: iş bitti). */
    var remaining by mutableIntStateOf(0)
        private set
    /** Yeni yazı eklenince artar; ekranlar sonuçları tazeler. */
    var version by mutableIntStateOf(0)
        private set

    suspend fun update(c: Context, root: File) = lock.withLock {
        try {
            withContext(Dispatchers.IO) {
                val known = HashMap<String, Pair<Long, Long>>()
                db(c).readableDatabase.rawQuery("SELECT path, m, s FROM t", null).use { while (it.moveToNext()) known[it.getString(0)] = it.getLong(1) to it.getLong(2) }
                val all = userFiles(root).filter { it.extension.lowercase() in INDEXED }.map { Triple(it, it.lastModified(), it.length()) }.toList()
                val live = all.mapTo(HashSet()) { it.first.path }
                known.keys.filter { it !in live }.forEach { db(c).writableDatabase.delete("t", "path=?", arrayOf(it)) }
                val images = all.filter { it.first.extension.lowercase() in Kind.IMAGE.exts && it.third in 20_000L..20_000_000L }
                    .sortedByDescending { it.second }.take(3000)
                // Belgeler önce: hem az hem de en çok aranan
                val todo = (all.filter { it.first.extension.lowercase() !in Kind.IMAGE.exts }.sortedByDescending { it.second } + images)
                    .filter { known[it.first.path] != it.second to it.third }
                withContext(Dispatchers.Main) { remaining = todo.size }
                todo.forEachIndexed { i, (f, m, s) ->
                    ensureActive()
                    val text = try { extractText(c, f).take(MAX_CHARS) } catch (e: Exception) { "" } catch (e: OutOfMemoryError) { "" }
                    db(c).writableDatabase.execSQL("INSERT OR REPLACE INTO t VALUES(?,?,?,?,?)", arrayOf<Any>(f.path, m, s, text, fold(text)))
                    withContext(Dispatchers.Main) {
                        remaining = todo.size - i - 1
                        if (remaining == 0 || (i + 1) % 100 == 0) version++
                    }
                }
            }
        } finally { remaining = 0 }
    }

    /** İçinde bütün kelimeler geçen dosyalar: yol → eşleşen kısım. */
    fun find(c: Context, words: List<String>): Map<String, String> {
        if (words.isEmpty()) return emptyMap()
        val keys = words.map(::fold)
        val args = keys.map { "%" + it.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%" }.toTypedArray()
        val out = LinkedHashMap<String, String>()
        runCatching {
            db(c).readableDatabase.rawQuery("SELECT path, txt, f FROM t WHERE " + keys.joinToString(" AND ") { "f LIKE ? ESCAPE '\\'" } + " LIMIT 300", args).use {
                while (it.moveToNext()) {
                    val text = it.getString(1)
                    val at = it.getString(2).indexOf(keys[0]).coerceIn(0, text.length)
                    out[it.getString(0)] = "…" + text.substring((at - 40).coerceAtLeast(0), (at + 80).coerceAtMost(text.length)).replace('\n', ' ').trim() + "…"
                }
            }
        }
        return out
    }

    /** Dosyaların ilk kısımları (sadeleştirilmiş): koleksiyon ayırmak için. */
    fun heads(c: Context): Map<String, String> {
        val out = HashMap<String, String>()
        runCatching {
            db(c).readableDatabase.rawQuery("SELECT path, substr(f, 1, 3000) FROM t WHERE f <> ''", null).use { while (it.moveToNext()) out[it.getString(0)] = it.getString(1) }
        }
        return out
    }
}
