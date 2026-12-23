package com.barslan.galeri

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** Paylaşım için önbellekte dosya yolu (FileProvider ile güvenli biçimde paylaşılır). */
private fun paylasDosya(c: Context, ad: String): File =
    File(File(c.cacheDir, "paylas").apply { mkdirs() }, ad)

/** Fotoğrafı çözer; kamera döndürmesi (EXIF yönü) uygulanmış halde gelir. */
private fun coz(c: Context, uri: Uri): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, _, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

/** Seçilen fotoğrafları tek PDF'e çevirir; her fotoğraf bir A4 sayfaya ortalanır. */
fun pdfYap(c: Context, uris: List<Uri>): File? = runCatching {
    val pw = 595
    val ph = 842
    val doc = PdfDocument()
    uris.forEachIndexed { i, uri ->
        val bmp = coz(c, uri)
        val s = minOf(pw / bmp.width.toFloat(), ph / bmp.height.toFloat())
        val w = bmp.width * s
        val h = bmp.height * s
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
        page.canvas.drawBitmap(bmp, null, RectF((pw - w) / 2, (ph - h) / 2, (pw + w) / 2, (ph + h) / 2), null)
        doc.finishPage(page)
        bmp.recycle()
    }
    val f = paylasDosya(c, "galeri_${System.currentTimeMillis() / 1000}.pdf")
    f.outputStream().use { doc.writeTo(it) }
    doc.close()
    f
}.getOrNull()

/** Konum ve kamera bilgisi (EXIF) atılmış kopya. Asıl fotoğrafa dokunmaz. */
fun konumsuzKopya(c: Context, uri: Uri): File? = runCatching {
    val bmp = coz(c, uri)
    val f = paylasDosya(c, "konumsuz_${System.currentTimeMillis()}.jpg")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    bmp.recycle()
    f
}.getOrNull()

/** Önbellek dosyalarını başka uygulamaya paylaşır (bir ya da birden çok). */
fun dosyalarPaylas(c: Context, dosyalar: List<File>, mime: String) {
    val uriler = ArrayList(dosyalar.map { FileProvider.getUriForFile(c, "${c.packageName}.fileprovider", it) })
    val send = if (uriler.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uriler[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uriler)
    send.setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    c.startActivity(Intent.createChooser(send, "Gönder"))
}

/** Videodaki o anki kareyi fotoğraf olarak Pictures/Galeri klasörüne kaydeder. */
fun kareKaydet(c: Context, video: Uri, ms: Int): Uri? = runCatching<Uri?> {
    val r = MediaMetadataRetriever()
    val bmp: Bitmap? = try {
        r.setDataSource(c, video)
        r.getFrameAtTime(ms * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
    } finally {
        r.release()
    }
    if (bmp == null) return@runCatching null
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "kare_${System.currentTimeMillis() / 1000}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Galeri")
    }
    val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
    c.contentResolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    bmp.recycle()
    uri
}.getOrNull()

/** Seçilen fotoğrafları PDF yapıp paylaşır. Ağır iş arka planda yapılır. */
fun pdfPaylas(c: Context, uris: List<Uri>) {
    if (uris.isEmpty()) {
        Toast.makeText(c, "PDF için fotoğraf seçin", Toast.LENGTH_SHORT).show()
        return
    }
    Thread {
        val f = pdfYap(c, uris)
        c.mainExecutor.execute {
            if (f == null) Toast.makeText(c, "PDF oluşturulamadı", Toast.LENGTH_SHORT).show()
            else dosyalarPaylas(c, listOf(f), "application/pdf")
        }
    }.start()
}

/** Konumsuz kopyayı paylaşır: EXIF (GPS dahil) içermeyen yeni bir JPEG gönderilir. */
fun konumsuzPaylas(c: Context, uri: Uri) {
    Thread {
        val f = konumsuzKopya(c, uri)
        c.mainExecutor.execute {
            if (f == null) Toast.makeText(c, "Fotoğraf hazırlanamadı", Toast.LENGTH_SHORT).show()
            else dosyalarPaylas(c, listOf(f), "image/jpeg")
        }
    }.start()
}

/** Videodaki o anki kareyi kaydeder ve sonucu bildirir. */
fun kareYakalaVeBildir(c: Context, uri: Uri, ms: Int) {
    Thread {
        val sonuc = kareKaydet(c, uri, ms)
        c.mainExecutor.execute {
            Toast.makeText(
                c,
                if (sonuc != null) "Kare Pictures/Galeri klasörüne kaydedildi" else "Kare yakalanamadı",
                Toast.LENGTH_SHORT
            ).show()
        }
    }.start()
}
