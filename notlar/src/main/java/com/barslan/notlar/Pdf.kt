package com.barslan.notlar

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.provider.MediaStore
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val W = 595
private const val H = 842
private const val M = 48f

/** Notu A4 PDF'e çevirir (başlık, tarih, fotoğraflar ve metin; gerekirse çok sayfa). */
fun notePdf(c: Context, note: Note): File {
    val doc = PdfDocument()
    val title = TextPaint().apply { isAntiAlias = true; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF1C1B1A.toInt() }
    val body = TextPaint().apply { isAntiAlias = true; textSize = 12.5f; color = 0xFF2A2926.toInt() }
    val meta = TextPaint().apply { isAntiAlias = true; textSize = 10f; color = 0xFF8C8A85.toInt() }
    var number = 0
    var page: PdfDocument.Page? = null
    var y = M
    fun newPage() {
        page?.let { doc.finishPage(it) }
        number++
        page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, number).create())
        y = M
    }
    fun block(text: String, paint: TextPaint, gap: Float) {
        if (text.isEmpty()) return
        val width = (W - 2 * M).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setLineSpacing(0f, 1.25f).build()
        var line = 0
        while (line < layout.lineCount) {
            var last = line
            while (last < layout.lineCount && layout.getLineBottom(last) - layout.getLineTop(line) <= H - M - y) last++
            if (last == line) { if (y > M) { newPage(); continue } else last = line + 1 }
            val top = layout.getLineTop(line).toFloat()
            val bottom = layout.getLineBottom(last - 1).toFloat()
            val canvas = page!!.canvas
            canvas.save()
            canvas.translate(M, y - top)
            canvas.clipRect(0f, top, width.toFloat(), bottom)
            layout.draw(canvas)
            canvas.restore()
            y += bottom - top
            line = last
            if (line < layout.lineCount) newPage()
        }
        y += gap
    }
    newPage()
    block(note.title, title, 6f)
    block(SimpleDateFormat("d MMMM yyyy HH:mm", Locale("tr", "TR")).format(Date(note.modified)), meta, 14f)
    note.images.forEach { name ->
        val f = File(imageDir(c), name)
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        val bmp = runCatching { BitmapFactory.decodeFile(f.path, opts) }.getOrNull() ?: return@forEach
        val ratio = minOf((W - 2 * M) / bmp.width, (H - 2 * M) / bmp.height)
        val w = bmp.width * ratio
        val h = bmp.height * ratio
        if (y + h > H - M) newPage()
        page!!.canvas.drawBitmap(bmp, null, RectF(M, y, M + w, y + h), null)
        y += h + 12f
    }
    block(note.body, body, 0f)
    page?.let { doc.finishPage(it) }
    val dir = File(c.cacheDir, "pdf").apply { mkdirs() }
    val safe = note.title.ifBlank { "Not" }.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifBlank { "Not" }.take(60)
    val out = File(dir, "$safe.pdf")
    out.outputStream().use { doc.writeTo(it) }
    doc.close()
    return out
}

/** PDF'i İndirilenler'e kaydeder (Android 10+) ve paylaşım menüsünü açar. */
fun exportPdf(c: Context, note: Note): Boolean = runCatching {
    val f = notePdf(c, note)
    if (Build.VERSION.SDK_INT >= 29) runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, f.name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        }
        c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)?.let { uri ->
            c.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } }
        }
    }
    val uri = FileProvider.getUriForFile(c, "com.barslan.notlar.files", f)
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "PDF olarak paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)

/** Notu düz metin (.txt) dosyası olarak paylaşır. Fotoğraflar dahil edilmez. */
fun exportText(c: Context, note: Note): Boolean = runCatching {
    val base = note.title.trim().ifBlank { "not" }.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)
    // Dosya, FileProvider'ın izin verdiği cache/pdf klasöründe üretilir
    val f = File(File(c.cacheDir, "pdf").apply { mkdirs() }, "$base.txt")
    f.writeText(buildString {
        if (note.title.isNotBlank()) appendLine(note.title.trim()).appendLine()
        append(note.body.trimEnd())
    })
    val uri = FileProvider.getUriForFile(c, "com.barslan.notlar.files", f)
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Metin olarak paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)

fun imageDir(c: Context) = File(c.filesDir, "resimler").apply { mkdirs() }
