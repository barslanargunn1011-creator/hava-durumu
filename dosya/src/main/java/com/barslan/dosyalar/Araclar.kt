package com.barslan.dosyalar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.text.StaticLayout
import android.text.TextPaint
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import java.nio.ByteBuffer
import java.util.IdentityHashMap
import java.util.zip.ZipFile

/** Kullanıcıya olduğu gibi gösterilecek hata. */
class ToolError(message: String) : Exception(message)

class ToolResult(val files: List<File>, val note: String = "", val text: String? = null)

/** Araçların çıktısı hep buraya yazılır; asıl dosya hiç değişmez. */
fun toolDir(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Dosya Araçları").apply { mkdirs() }

/** Yarım kalan çıktıyı siler, biteni galeriye bildirir. */
private inline fun make(c: Context, name: String, write: (File) -> Unit): File {
    val f = freeName(toolDir(), name)
    try { write(f) } catch (e: Throwable) { f.delete(); throw e }
    MediaScannerConnection.scanFile(c, arrayOf(f.path), null, null)
    return f
}

// ---------------- PDF ----------------

private fun <T> pdf(c: Context, f: File, password: String = "", allowLocked: Boolean = false, body: (PDDocument) -> T): T {
    pdfReady(c)
    val doc = try { PDDocument.load(f, password, MemoryUsageSetting.setupTempFileOnly()) } catch (e: InvalidPasswordException) {
        throw ToolError(if (allowLocked) "Şifre yanlış." else "${f.name} kilitli. Önce \"PDF kilidini aç\" aracını kullan.")
    }
    return doc.use {
        if (it.isEncrypted && !allowLocked) throw ToolError("${f.name} korumalı. Önce \"PDF kilidini aç\" aracını kullan.")
        body(it)
    }
}

/** "1-3, 5" → [1, 2, 3, 5] */
fun parsePages(text: String, count: Int): List<Int> {
    val out = sortedSetOf<Int>()
    text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
        val ends = part.split('-').map { it.trim().toIntOrNull() ?: throw ToolError("Sayfaları \"1-3, 5\" gibi yaz.") }
        val from = ends.first()
        val to = ends.last()
        if (ends.size > 2 || from < 1 || to < from || to > count) throw ToolError("Bu PDF $count sayfa; \"$part\" uymuyor.")
        out.addAll(from..to)
    }
    if (out.isEmpty()) throw ToolError("Sayfa yazmadın.")
    return out.toList()
}

fun pdfMerge(c: Context, files: List<File>): ToolResult {
    files.forEach { f -> pdf(c, f) { } } // kilitli olan varsa baştan söyle
    return ToolResult(listOf(make(c, files[0].nameWithoutExtension + " birleşik.pdf") { out ->
        PDFMergerUtility().apply { files.forEach { addSource(it) }; destinationFileName = out.path }.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
    }), "${files.size} PDF birleştirildi")
}

fun pdfSplit(c: Context, f: File, pages: String): ToolResult = pdf(c, f) { doc ->
    val n = doc.numberOfPages
    fun part(list: List<Int>, name: String) = make(c, name) { out -> PDDocument().use { d -> list.forEach { d.importPage(doc.getPage(it - 1)) }; d.save(out) } }
    if (pages.isNotBlank()) ToolResult(listOf(part(parsePages(pages, n), "${f.nameWithoutExtension} seçilen.pdf")))
    else {
        if (n < 2) throw ToolError("Bu PDF zaten tek sayfa.")
        if (n > 200) throw ToolError("$n sayfayı tek tek bölmek çok fazla dosya üretir; sayfa aralığı yaz.")
        ToolResult((1..n).map { part(listOf(it), "${f.nameWithoutExtension} s$it.pdf") }, "$n ayrı PDF oluşturuldu")
    }
}

fun pdfPages(c: Context, f: File, pages: String, rotate: Boolean): ToolResult = pdf(c, f) { doc ->
    val list = parsePages(pages, doc.numberOfPages)
    if (rotate) list.forEach { doc.getPage(it - 1).apply { rotation = (rotation + 90) % 360 } }
    else {
        if (list.size == doc.numberOfPages) throw ToolError("Bütün sayfaları silemezsin.")
        list.reversed().forEach { doc.removePage(it - 1) }
    }
    ToolResult(listOf(make(c, f.nameWithoutExtension + " düzenlendi.pdf") { doc.save(it) }), if (rotate) "${list.size} sayfa döndürüldü" else "${list.size} sayfa çıkarıldı")
}

fun pdfCompress(c: Context, f: File, strong: Boolean): ToolResult = pdf(c, f) { doc ->
    val max = if (strong) 1000 else 1600
    val quality = if (strong) 0.45f else 0.65f
    val done = IdentityHashMap<COSBase, PDImageXObject?>()
    fun shrink(res: PDResources?, depth: Int) {
        if (res == null || depth > 4) return
        res.getXObjectNames().toList().forEach { name ->
            runCatching {
                val x = res.getXObject(name)
                if (x is PDFormXObject) shrink(x.getResources(), depth + 1)
                else if (x is PDImageXObject) {
                    val key = x.getCOSObject()
                    if (done.containsKey(key)) { done[key]?.let { res.put(name, it) }; return@runCatching }
                    done[key] = null
                    // Saydam ya da küçük resimlere dokunma
                    if (x.isStencil() || x.getSoftMask() != null || x.getMask() != null || key.getLength() < 40_000) return@runCatching
                    val b = x.getImage()
                    val m = maxOf(b.width, b.height)
                    val small = if (m > max) Bitmap.createScaledBitmap(b, (b.width.toLong() * max / m).toInt().coerceAtLeast(1), (b.height.toLong() * max / m).toInt().coerceAtLeast(1), true) else b
                    val new = JPEGFactory.createFromImage(doc, small, quality)
                    if (new.getCOSObject().getLength() < key.getLength()) { res.put(name, new); done[key] = new; done[new.getCOSObject()] = null }
                }
            }
        }
    }
    for (i in 0 until doc.numberOfPages) shrink(doc.getPage(i).getResources(), 0)
    val out = make(c, f.nameWithoutExtension + " küçük.pdf") { doc.save(it) }
    if (out.length() >= f.length() * 95 / 100) { out.delete(); throw ToolError("Bu PDF zaten küçük; sıkıştırmak kayda değer yer kazandırmıyor.") }
    ToolResult(listOf(out), "%${100 - out.length() * 100 / f.length()} küçüldü")
}

fun pdfWatermark(c: Context, f: File, text: String): ToolResult = pdf(c, f) { doc ->
    if (text.isBlank()) throw ToolError("Filigran yazısını yaz.")
    val b = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55808080; textAlign = Paint.Align.CENTER; isFakeBoldText = true; textSize = 100f }
    paint.textSize = (100f * 1150f / paint.measureText(text)).coerceAtMost(190f)
    Canvas(b).apply { rotate(-45f, 500f, 500f); drawText(text, 500f, 500f + paint.textSize / 3, paint) }
    val img = LosslessFactory.createFromImage(doc, b)
    for (i in 0 until doc.numberOfPages) {
        val page = doc.getPage(i)
        val box = page.getCropBox()
        val side = minOf(box.width, box.height) * 0.95f
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use {
            it.drawImage(img, box.lowerLeftX + (box.width - side) / 2, box.lowerLeftY + (box.height - side) / 2, side, side)
        }
    }
    ToolResult(listOf(make(c, f.nameWithoutExtension + " filigranlı.pdf") { doc.save(it) }))
}

fun pdfLock(c: Context, f: File, password: String): ToolResult = pdf(c, f) { doc ->
    if (password.length < 4) throw ToolError("Şifre en az 4 karakter olsun.")
    doc.protect(StandardProtectionPolicy(password, password, AccessPermission()).apply { encryptionKeyLength = 128; setPreferAES(true) })
    ToolResult(listOf(make(c, f.nameWithoutExtension + " kilitli.pdf") { doc.save(it) }), "Kilitli kopya hazır. Şifresiz asıl dosya yerinde duruyor.")
}

fun pdfUnlock(c: Context, f: File, password: String): ToolResult = pdf(c, f, password, allowLocked = true) { doc ->
    if (!doc.isEncrypted) throw ToolError("Bu PDF zaten kilitli değil.")
    if (password.isEmpty() && !doc.currentAccessPermission.isOwnerPermission) throw ToolError("Bu PDF'in korumasını kaldırmak için şifresini yaz.")
    doc.isAllSecurityToBeRemoved = true
    ToolResult(listOf(make(c, f.nameWithoutExtension + " açık.pdf") { doc.save(it) }))
}

fun pdfToImages(c: Context, f: File): ToolResult = try {
    ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        val r = PdfRenderer(fd)
        try {
            if (r.pageCount > 100) throw ToolError("Bu PDF ${r.pageCount} sayfa; en çok 100 sayfa çevrilebilir. Önce böl.")
            ToolResult((0 until r.pageCount).map { i ->
                val b = renderPage(r, i, 1600)
                make(c, "${f.nameWithoutExtension} s${i + 1}.jpg") { o -> o.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }.also { b.recycle() }
            }, "${r.pageCount} sayfa resme çevrildi")
        } finally { r.close() }
    }
} catch (e: SecurityException) { throw ToolError("Bu PDF kilitli. Önce \"PDF kilidini aç\" aracını kullan.") }

fun imagesToPdf(c: Context, files: List<File>): ToolResult {
    pdfReady(c)
    return ToolResult(listOf(make(c, files[0].nameWithoutExtension + ".pdf") { out ->
        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            files.forEach { f ->
                val b = decodeImage(f, 2000).onWhite()
                val a4 = if (b.width > b.height) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) else PDRectangle.A4
                val page = PDPage(a4)
                doc.addPage(page)
                val k = minOf(a4.width / b.width, a4.height / b.height)
                PDPageContentStream(doc, page).use {
                    it.drawImage(JPEGFactory.createFromImage(doc, b, 0.85f), (a4.width - b.width * k) / 2, (a4.height - b.height * k) / 2, b.width * k, b.height * k)
                }
                b.recycle()
            }
            doc.save(out)
        }
    }), "${files.size} resim tek PDF oldu")
}

/** Word ve metin dosyasını düz yazı olarak PDF'e döker; Word'deki resim, tablo ve biçimler taşınmaz. */
fun textToPdf(c: Context, f: File): ToolResult {
    val word = f.extension.lowercase() in setOf("docx", "odt")
    if (!word && f.length() > 2_000_000) throw ToolError("Dosya 2 MB'tan büyük.")
    val text = when (f.extension.lowercase()) {
        "docx" -> ZipFile(f).use { xmlText(it, "word/document.xml", "p", "t").joinToString("\n") }
        "odt" -> ZipFile(f).use { xmlText(it, "content.xml", "p", null).joinToString("\n") }
        else -> f.readText()
    }
    if (text.isBlank()) throw ToolError("Dosyada yazı bulunamadı.")
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f; color = android.graphics.Color.BLACK }
    val margin = 48
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, 595 - 2 * margin).setLineSpacing(3f, 1f).build()
    val room = 842 - 2 * margin
    val doc = PdfDocument()
    try {
        var line = 0
        var no = 1
        while (line < layout.lineCount) {
            val top = layout.getLineTop(line)
            var end = line + 1
            while (end < layout.lineCount && layout.getLineBottom(end) - top <= room) end++
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, no++).create())
            page.canvas.apply {
                translate(margin.toFloat(), (margin - top).toFloat())
                clipRect(0, top, 595 - 2 * margin, layout.getLineBottom(end - 1))
                layout.draw(this)
            }
            doc.finishPage(page)
            line = end
        }
        return ToolResult(listOf(make(c, f.nameWithoutExtension + ".pdf") { o -> o.outputStream().use { doc.writeTo(it) } }),
            if (word) "Yalnız yazılar aktarıldı; Word'deki resim, tablo ve biçimler taşınmaz." else "")
    } finally { doc.close() }
}

// ---------------- Resim ----------------

private const val MAX_IMAGE = 4096

private fun Bitmap.onWhite(): Bitmap = if (!hasAlpha()) this else Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
    Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(this@onWhite, 0f, 0f, null) }
}

private fun saveImage(c: Context, b: Bitmap, name: String, format: String): File = make(c, "$name.$format") { o ->
    o.outputStream().use {
        val ok = when (format) {
            "png" -> b.compress(Bitmap.CompressFormat.PNG, 100, it)
            "webp" -> b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it)
            else -> b.onWhite().compress(Bitmap.CompressFormat.JPEG, 92, it)
        }
        if (!ok) throw ToolError("Resim kaydedilemedi.")
    }
}

fun convertImages(c: Context, files: List<File>, format: String): ToolResult {
    var shrunk = false
    val out = files.map { f ->
        val b = decodeImage(f, MAX_IMAGE)
        if (maxOf(b.width, b.height) == MAX_IMAGE) shrunk = true
        saveImage(c, b, f.nameWithoutExtension, format).also { b.recycle() }
    }
    return ToolResult(out, if (shrunk) "Çok büyük resimler uzun kenarı $MAX_IMAGE piksel olacak şekilde küçültüldü" else "")
}

fun imagesToText(files: List<File>): ToolResult {
    val text = files.map { f -> val b = decodeImage(f, 2400); try { readText(b) } finally { b.recycle() } }.filter { it.isNotBlank() }.joinToString("\n\n")
    if (text.isBlank()) throw ToolError("Resimde okunabilir yazı bulunamadı.")
    return ToolResult(emptyList(), text = text)
}

/** [mode] 0: alt alta, 1: yan yana, 2: ikişerli ızgara */
fun joinImages(c: Context, files: List<File>, mode: Int): ToolResult {
    val list = files.map { decodeImage(it, 1200) }
    val cell = 1080f
    val out: Bitmap
    if (mode == 2) {
        val rows = (list.size + 1) / 2
        val s = cell.toInt()
        out = Bitmap.createBitmap(s * 2, s * rows, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out).apply { drawColor(android.graphics.Color.WHITE) }
        list.forEachIndexed { i, b ->
            val k = minOf(cell / b.width, cell / b.height)
            val x = (i % 2) * cell + (cell - b.width * k) / 2
            val y = (i / 2) * cell + (cell - b.height * k) / 2
            cv.drawBitmap(b, null, RectF(x, y, x + b.width * k, y + b.height * k), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    } else {
        val down = mode == 0
        // Ortak kenarı eşitle; toplam uzunluk belleği ve JPEG sınırını aşmasın
        val lengths = list.map { if (down) it.height * cell / it.width else it.width * cell / it.height }
        val k = minOf(1f, 16_000f / lengths.sum())
        val side = (cell * k).toInt().coerceAtLeast(1)
        val total = (lengths.sum() * k).toInt().coerceAtLeast(1)
        out = if (down) Bitmap.createBitmap(side, total, Bitmap.Config.ARGB_8888) else Bitmap.createBitmap(total, side, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out).apply { drawColor(android.graphics.Color.WHITE) }
        var at = 0f
        list.forEachIndexed { i, b ->
            val len = lengths[i] * k
            cv.drawBitmap(b, null, if (down) RectF(0f, at, side.toFloat(), at + len) else RectF(at, 0f, at + len, side.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            at += len
        }
    }
    return ToolResult(listOf(saveImage(c, out, files[0].nameWithoutExtension + " birleşik", "jpg")), "${files.size} resim birleştirildi")
}

/** Kutular 0..1 arası oranlardır. Piksellerin kendisi değişir; altındaki geri getirilemez. */
fun hideAreas(c: Context, f: File, areas: List<RectF>, black: Boolean): ToolResult {
    if (areas.isEmpty()) throw ToolError("Gizlenecek yeri parmağınla çiz.")
    val b = decodeImage(f, MAX_IMAGE)
    val cv = Canvas(b)
    areas.forEach { a ->
        val r = Rect((a.left * b.width).toInt(), (a.top * b.height).toInt(), (a.right * b.width).toInt().coerceAtMost(b.width), (a.bottom * b.height).toInt().coerceAtMost(b.height))
        if (r.width() < 2 || r.height() < 2) return@forEach
        if (black) cv.drawRect(r, Paint().apply { color = android.graphics.Color.BLACK })
        else {
            val block = maxOf(b.width, b.height) / 40
            val part = Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height())
            val tiny = Bitmap.createScaledBitmap(part, (r.width() / block).coerceAtLeast(1), (r.height() / block).coerceAtLeast(1), true)
            cv.drawBitmap(tiny, null, r, Paint().apply { isFilterBitmap = false })
        }
    }
    return ToolResult(listOf(saveImage(c, b, f.nameWithoutExtension + " gizli", if (f.extension.equals("png", true)) "png" else "jpg")))
}

/** Arka planı telefonda siler. Model ilk kullanımda Google Play Hizmetleri üzerinden bir kez iner. */
fun cutBackground(c: Context, f: File): ToolResult {
    val b = decodeImage(f, 2400)
    val client = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
    val cut = try { Tasks.await(client.process(InputImage.fromBitmap(b, 0))).foregroundBitmap } catch (e: Exception) {
        val why = generateSequence(e as Throwable?) { it.cause }.joinToString(" ") { it.message.orEmpty() }
        throw ToolError(if (why.contains("download", true)) "Arka plan silme modeli iniyor. İnternete bağlı kal, birkaç dakika sonra yeniden dene."
            else "Arka plan silinemedi. Bu araç Google Play Hizmetleri ister.")
    } finally { client.close() }
    if (cut == null) throw ToolError("Resimde öne çıkan bir kişi ya da nesne bulunamadı.")
    return ToolResult(listOf(saveImage(c, cut, f.nameWithoutExtension + " arka plansız", "png")))
}

// ---------------- Video ----------------

fun videoLength(f: File): Long = runCatching {
    MediaMetadataRetriever().run { try { setDataSource(f.path); extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L } finally { release() } }
}.getOrDefault(0L)

fun videoFrame(f: File, ms: Long): Bitmap? = runCatching {
    MediaMetadataRetriever().run { try { setDataSource(f.path); getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 480) } finally { release() } }
}.getOrNull()

/** Görüntüyü yeniden sıkıştırmadan keser: hızlıdır, kalite düşmez; başlangıç en yakın ana kareye kayar. */
fun cutVideo(c: Context, f: File, fromMs: Long, toMs: Long, video: Boolean, audio: Boolean): ToolResult {
    val ex = MediaExtractor()
    try {
        ex.setDataSource(f.path)
        val formats = (0 until ex.trackCount).map { ex.getTrackFormat(it) }
        fun first(prefix: String) = formats.indexOfFirst { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith(prefix) }.takeIf { it >= 0 }
        val v = if (video) first("video/") ?: throw ToolError("Görüntü bulunamadı.") else null
        val a = if (audio) first("audio/") else null
        if (!video && a == null) throw ToolError("Bu videoda ses yok.")
        if (!video && formats[a!!].getString(MediaFormat.KEY_MIME) != MediaFormat.MIMETYPE_AUDIO_AAC) throw ToolError("Bu videonun ses biçimi (AAC değil) ayrılamıyor.")
        // Önce ana izin başlangıcını bul; iki iz de aynı ana göre kaydırılır
        val main = v ?: a!!
        ex.selectTrack(main)
        ex.seekTo(fromMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val base = ex.sampleTime.coerceAtLeast(0)
        listOfNotNull(v, a).forEach { ex.selectTrack(it) }
        ex.seekTo(base, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val name = f.nameWithoutExtension + when { !video -> ".m4a"; !audio -> " sessiz.mp4"; else -> " kesit.mp4" }
        val out = make(c, name) { o ->
            val mux = MediaMuxer(o.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var started = false
            try {
                val map = listOfNotNull(v, a).associateWith {
                    try { mux.addTrack(formats[it]) } catch (e: Exception) { throw ToolError("Bu video biçimi desteklenmiyor.") }
                }
                if (v != null && formats[v].containsKey(MediaFormat.KEY_ROTATION)) mux.setOrientationHint(formats[v].getInteger(MediaFormat.KEY_ROTATION))
                mux.start(); started = true
                val size = map.keys.maxOf { if (formats[it].containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) formats[it].getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0 }.coerceAtLeast(4 * 1024 * 1024)
                val buf = ByteBuffer.allocateDirect(size)
                val info = MediaCodec.BufferInfo()
                val over = HashSet<Int>()
                while (over.size < map.size) {
                    val t = ex.sampleTrackIndex
                    if (t < 0) break
                    val time = ex.sampleTime
                    if (time > toMs * 1000) over.add(t)
                    else if (time >= base && t !in over) {
                        buf.clear()
                        val n = ex.readSampleData(buf, 0)
                        val key = ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                        info.set(0, n, time - base, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                        mux.writeSampleData(map.getValue(t), buf, info)
                    }
                    if (!ex.advance()) break
                }
            } finally { try { if (started) mux.stop() } finally { mux.release() } }
        }
        return ToolResult(listOf(out))
    } finally { ex.release() }
}
