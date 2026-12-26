package com.barslan.galeri

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.util.concurrent.TimeUnit

// ---------- Arka planı ayırma (ML Kit, telefonun içinde) ----------

class ModelIniyor : Exception()

/**
 * Öndeki kişiyi, hayvanı ya da nesneyi saydam zeminli olarak döndürür; bir şey bulunamazsa null.
 * Model ilk kullanımda Google Play Hizmetleri ile bir kez iner; fotoğraf telefondan çıkmaz.
 */
fun onuAyir(c: Context, src: Bitmap): Bitmap? {
    val ayirici = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
    try {
        val kur = ModuleInstall.getClient(c)
        if (!Tasks.await(kur.areModulesAvailable(ayirici), 10, TimeUnit.SECONDS).areModulesAvailable()) {
            Tasks.await(kur.installModules(ModuleInstallRequest.newBuilder().addApi(ayirici).build()), 20, TimeUnit.SECONDS)
            // İnmesini kısa süre bekle
            var hazir = false
            for (i in 0 until 25) { Thread.sleep(1000); if (Tasks.await(kur.areModulesAvailable(ayirici), 10, TimeUnit.SECONDS).areModulesAvailable()) { hazir = true; break } }
            if (!hazir) throw ModelIniyor()
        }
        val on = Tasks.await(ayirici.process(InputImage.fromBitmap(src, 0)), 60, TimeUnit.SECONDS).foregroundBitmap?.copy(Bitmap.Config.ARGB_8888, true) ?: return null
        return if (doluAlan(on) == null) null else on
    } finally { ayirici.close() }
}

/** Saydam olmayan alanın sınırı; resim bomboşsa null. */
fun doluAlan(b: Bitmap): Rect? {
    val w = b.width; val h = b.height; val satir = IntArray(w)
    var l = w; var t = h; var r = -1; var a = -1
    for (y in 0 until h) { b.getPixels(satir, 0, w, 0, y, w, 1)
        for (x in 0 until w) if ((satir[x] ushr 24) > 40) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; a = y } }
    return if (r < 0) null else Rect(l, t, r + 1, a + 1)
}

fun saydamMi(b: Bitmap): Boolean {
    if (!b.hasAlpha()) return false
    val sx = maxOf(1, b.width / 60); val sy = maxOf(1, b.height / 60)
    for (y in 0 until b.height step sy) for (x in 0 until b.width step sx) if ((b.getPixel(x, y) ushr 24) < 250) return true
    return false
}

/** Ayrılan önü yeni zemine koyar. renk null ise ilk fotoğrafın bulanığı kullanılır. */
fun zeminKoy(on: Bitmap, ilk: Bitmap, renk: Int?): Bitmap {
    val out = Bitmap.createBitmap(on.width, on.height, Bitmap.Config.ARGB_8888); val cv = Canvas(out)
    if (renk != null) cv.drawColor(renk) else {
        // Art arda küçültüp büyütmek yumuşak bir bulanıklık verir
        var k = ilk; var n = 0
        while (minOf(k.width, k.height) > 48 && n < 6) { k = Bitmap.createScaledBitmap(k, k.width / 2, k.height / 2, true); n++ }
        while (k.width * 2 < on.width) k = Bitmap.createScaledBitmap(k, k.width * 2, k.height * 2, true)
        cv.drawBitmap(k, null, Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    cv.drawBitmap(on, 0f, 0f, null)
    return out
}

// ---------- Kırpma ve yazı ----------

fun kirp(b: Bitmap, r: RectF): Bitmap {
    val x = (r.left * b.width).toInt().coerceIn(0, b.width - 1); val y = (r.top * b.height).toInt().coerceIn(0, b.height - 1)
    val w = (r.width() * b.width).toInt().coerceIn(1, b.width - x); val h = (r.height() * b.height).toInt().coerceIn(1, b.height - y)
    return Bitmap.createBitmap(b, x, y, w, h).copy(Bitmap.Config.ARGB_8888, true)
}
fun cevir(b: Bitmap): Bitmap = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(90f) }, true).copy(Bitmap.Config.ARGB_8888, true)

/** Yazıyı (x, y) oranındaki noktaya ortalar; önizleme ve kayıt aynı işlevi kullanır. */
fun yaziCiz(cv: Canvas, w: Float, h: Float, metin: String, renk: Int, boy: Float, x: Float, y: Float) {
    if (metin.isBlank()) return
    val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = w * boy; typeface = Typeface.create("sans-serif", Typeface.BOLD); color = renk
        setShadowLayer(w * boy * 0.12f, 0f, w * boy * 0.03f, if (renk == android.graphics.Color.BLACK) 0xAAFFFFFF.toInt() else 0xAA000000.toInt()) }
    val l = StaticLayout.Builder.obtain(metin, 0, metin.length, p, (w * 0.94f).toInt().coerceAtLeast(1)).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
    cv.save(); cv.translate(x * w - l.width / 2f, y * h - l.height / 2f); l.draw(cv); cv.restore()
}
fun yaziEkle(b: Bitmap, metin: String, renk: Int, boy: Float, x: Float, y: Float): Bitmap =
    b.copy(Bitmap.Config.ARGB_8888, true).also { yaziCiz(Canvas(it), it.width.toFloat(), it.height.toFloat(), metin, renk, boy, x, y) }

// ---------- Çıkartmalar ----------

/** Beyaz kenarlı 512×512 çıkartma. */
fun cikartmaYap(on: Bitmap): Bitmap? {
    val alan = doluAlan(on) ?: return null
    val out = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888); val cv = Canvas(out)
    val k = minOf(468f / alan.width(), 468f / alan.height())
    val w = (alan.width() * k).toInt().coerceAtLeast(1); val h = (alan.height() * k).toInt().coerceAtLeast(1)
    val kucuk = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(on, alan, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG)) }
    val x = (512 - w) / 2f; val y = (512 - h) / 2f
    val maske = kucuk.extractAlpha(); val beyaz = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    for (i in 0 until 32) { val a = i * Math.PI / 16; cv.drawBitmap(maske, x + (Math.cos(a) * 11).toFloat(), y + (Math.sin(a) * 11).toFloat(), beyaz) }
    cv.drawBitmap(kucuk, x, y, null)
    return out
}

object Cikartmalar {
    private const val PAKET = 30   // WhatsApp bir pakette en çok 30, en az 3 çıkartma ister
    private fun klasor(c: Context) = File(c.filesDir, "cikartma").apply { mkdirs() }
    fun liste(c: Context): List<File> = klasor(c).listFiles { f -> f.name.endsWith(".webp") }.orEmpty().sortedBy { it.name }

    fun kaydet(c: Context, b: Bitmap): File? = runCatching {
        val f = File(klasor(c), "${System.currentTimeMillis()}.webp")
        var q = 90
        while (true) {   // WhatsApp sınırı: 100 KB
            f.outputStream().use { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, q, it) }
            if (f.length() < 98_000 || q <= 10) break
            q -= 10
        }
        f
    }.getOrNull()
    fun paketler(c: Context) = liste(c).chunked(PAKET).filter { it.size >= 3 }
    fun paketAdi(i: Int) = if (i == 0) "Çıkartmalarım" else "Çıkartmalarım ${i + 1}"

    /** WhatsApp'ın kendi "paketi ekle" penceresini açar. */
    fun ekle(a: Activity): Boolean {
        val n = paketler(a).size
        if (n == 0) return false
        val i = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").putExtra("sticker_pack_id", "paket${n - 1}")
            .putExtra("sticker_pack_authority", a.packageName + ".cikartma").putExtra("sticker_pack_name", paketAdi(n - 1))
        @Suppress("DEPRECATION")
        return listOf("com.whatsapp", "com.whatsapp.w4b").any { p -> runCatching { a.startActivityForResult(Intent(i).setPackage(p), 200) }.isSuccess }
    }
}

/** WhatsApp'ın çıkartma paketlerini okuduğu kapı; yalnızca WhatsApp'ın izniyle açılır. */
class CikartmaProvider : ContentProvider() {
    override fun onCreate() = true
    private val yetki get() = context!!.packageName + ".cikartma"

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? {
        val c = context ?: return null
        val yol = uri.pathSegments; val paketler = Cikartmalar.paketler(c)
        fun no() = yol.getOrNull(1)?.removePrefix("paket")?.toIntOrNull()
        return when (yol.firstOrNull()) {
            "metadata" -> MatrixCursor(arrayOf("sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon", "android_play_store_link", "ios_app_download_link",
                "sticker_pack_publisher_email", "sticker_pack_publisher_website", "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website", "image_data_version",
                "whatsapp_will_not_cache_stickers", "animated_sticker_pack")).apply {
                paketler.forEachIndexed { i, l -> if (yol.size < 2 || no() == i)
                    addRow(arrayOf<Any>("paket$i", Cikartmalar.paketAdi(i), "Galeri", "simge.png", "", "", "", "", "", "", l.last().name.removeSuffix(".webp") + "_" + l.size, 0, 0)) }
                setNotificationUri(c.contentResolver, uri)
            }
            "stickers" -> MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text")).apply {
                no()?.let { paketler.getOrNull(it) }?.forEach { addRow(arrayOf<Any>(it.name, "🙂", "")) }
                setNotificationUri(c.contentResolver, uri)
            }
            else -> null
        }
    }
    override fun getType(uri: Uri): String? = when (uri.pathSegments.firstOrNull()) {
        "metadata" -> (if (uri.pathSegments.size > 1) "vnd.android.cursor.item/vnd." else "vnd.android.cursor.dir/vnd.") + yetki + ".metadata"
        "stickers" -> "vnd.android.cursor.dir/vnd.$yetki.stickers"
        "stickers_asset" -> if (uri.lastPathSegment == "simge.png") "image/png" else "image/webp"
        else -> null
    }
    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val c = context ?: return null; val y = uri.pathSegments
        if (y.size != 3 || y[0] != "stickers_asset" || mode != "r") return null
        val paket = Cikartmalar.paketler(c).getOrNull(y[1].removePrefix("paket").toIntOrNull() ?: return null) ?: return null
        val f = if (y[2] == "simge.png") File(c.cacheDir, "${y[1]}.png").also { f ->
            val b = BitmapFactory.decodeFile(paket.first().path) ?: return null
            f.outputStream().use { Bitmap.createScaledBitmap(b, 96, 96, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
        } else paket.firstOrNull { it.name == y[2] } ?: return null   // yalnızca listedeki dosyalar
        return AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
