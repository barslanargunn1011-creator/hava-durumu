package com.barslan.kurgu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import kotlin.math.max

val FONTLAR = listOf("Düz" to Typeface.create("sans-serif-medium", Typeface.NORMAL), "Kalın" to Typeface.create("sans-serif-black", Typeface.NORMAL), "İnce" to Typeface.create("sans-serif-light", Typeface.NORMAL), "Dar" to Typeface.create("sans-serif-condensed", Typeface.BOLD),
    "Serifli" to Typeface.create("serif", Typeface.BOLD), "El yazısı" to Typeface.create("cursive", Typeface.BOLD), "Daktilo" to Typeface.create("monospace", Typeface.BOLD))
val ZEMINLER = listOf("Bulanık" to 0, "Siyah" to 0xFF000000.toInt(), "Beyaz" to -1, "Gri" to 0xFF2A2D35.toInt(), "Lacivert" to 0xFF14213D.toInt(), "Mor" to 0xFF4B2E83.toInt(), "Pembe" to 0xFFE9A6B8.toInt(), "Yeşil" to 0xFF1F5F4A.toInt(), "Krem" to 0xFFF1E7D3.toInt())

/** Video ve fotoğraflardan küçük kareler; zaman çizgisi ve geçişler için. */
object Kareler {
    private val bellek = object : LruCache<String, Bitmap>(24 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }
    private var acik: Pair<String, MediaMetadataRetriever>? = null
    fun hazir(k: Klip, ms: Long, boy: Int): Bitmap? = bellek[ad(k, ms, boy)]
    private fun ad(k: Klip, ms: Long, boy: Int) = "${k.uri}|${if (k.tur == Tur.FOTO) 0 else ms}|$boy"

    /** Kaynaktaki [ms] anının karesi, uzun kenarı en çok [boy]. [tam] ise tam o an, değilse en yakın anahtar kare (hızlı). */
    @Synchronized fun al(c: Context, k: Klip, ms: Long, boy: Int, tam: Boolean = false): Bitmap? {
        bellek[ad(k, ms, boy)]?.let { return it }
        val o = boy.toFloat() / max(k.en, k.boy)
        val b = runCatching {
            if (k.tur == Tur.FOTO) {
                val yol = Uri.parse(k.uri).path!!; var ornek = 1; while (o * ornek * 2 <= 1f) ornek *= 2
                BitmapFactory.decodeFile(yol, BitmapFactory.Options().apply { inSampleSize = ornek })?.let { x -> val s = boy.toFloat() / max(x.width, x.height); if (s < 1) Bitmap.createScaledBitmap(x, max(1, (x.width * s).toInt()), max(1, (x.height * s).toInt()), true) else x }
            } else {
                val r = acik?.takeIf { it.first == k.uri }?.second ?: MediaMetadataRetriever().also { y -> acik?.second?.let { runCatching { it.release() } }; acik = null; y.setDataSource(c, Uri.parse(k.uri)); acik = k.uri to y }
                val s = minOf(1f, o); val w = max(2, (k.en * s).toInt()); val h = max(2, (k.boy * s).toInt()); val us = ms.coerceIn(0, max(0, k.kaynak - 20)) * 1000
                (r.getScaledFrameAtTime(us, if (tam) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h) ?: r.getScaledFrameAtTime(max(0, us - 100_000), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h))
            }
        }.getOrNull() ?: return null
        val y = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        bellek.put(ad(k, ms, boy), y); return y
    }
}

/** Klibin son karesini tuvalde durduğu haliyle (zemin, yer, renk) çizer; geçişlerde üstte kayar. */
fun sonKare(c: Context, p: Proje, k: Klip, w: Int, h: Int): Bitmap? {
    val b = Kareler.al(c, k, k.son - 30, max(w, h), tam = true) ?: return null
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(out); val filtre = ColorMatrixColorFilter(Renk.matris(k)); val boya = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { colorFilter = filtre }
    if (p.zemin == 0) { bulanik(b)?.let { z -> cv.drawBitmap(z, matris(k.copy(doldur = true, olcek = 1.02f, kayX = 0f, kayY = 0f, hareket = false), z, w, h, 0f), boya); cv.drawColor(ZEMIN_KARART) } } else cv.drawColor(p.zemin)
    cv.drawBitmap(b, matris(k, b, w, h, 1f), boya); return out
}
const val ZEMIN_KARART = 0x47000000
/** Küçücük bir kopyaya indirip yumuşatarak büyütmek bulanıklık verir. */
fun bulanik(b: Bitmap): Bitmap? = runCatching {
    fun ol(x: Bitmap, u: Int): Bitmap { val s = u.toFloat() / max(x.width, x.height); return Bitmap.createScaledBitmap(x, max(1, (x.width * s).toInt()), max(1, (x.height * s).toInt()), true) }
    ol(ol(ol(ol(b, 160), 48), 14), 120) }.getOrNull()

private fun matris(k: Klip, b: Bitmap, w: Int, h: Int, ilerleme: Float): Matrix { val y = yer(k, w.toFloat(), h.toFloat(), ilerleme)
    return Matrix().apply { postTranslate(-b.width / 2f, -b.height / 2f); postScale(y.en / b.width, y.boy / b.height); postRotate(k.donus.toFloat()); if (k.ters) postScale(-1f, 1f); postTranslate(w / 2f + y.x, h / 2f + y.y) } }

/** Yazıyı saydam bir resme çizer; önizleme ve kayıt aynı resmi kullanır. */
fun yaziResmi(y: Yazi, tuvalEn: Int): Bitmap {
    val punto = (y.boyut * tuvalEn).coerceIn(8f, 900f)
    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = punto; if (!y.cikartma) typeface = FONTLAR.getOrElse(y.font) { FONTLAR[0] }.second; color = y.renk; if (!y.cikartma && y.zemin == 0) setShadowLayer(punto * .09f, 0f, punto * .035f, 0xA6000000.toInt()) }
    val m = y.metin.ifEmpty { " " }; val enCok = (tuvalEn * 1.6f).toInt()
    val en = minOf(enCok, m.lines().maxOf { Layout.getDesiredWidth(it, tp) }.toInt() + 2).coerceAtLeast(1)
    val l = StaticLayout.Builder.obtain(m, 0, m.length, tp, en).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
    val pay = punto * (if (y.zemin == 0) .22f else .34f); val b = Bitmap.createBitmap((en + pay * 2).toInt(), (l.height + pay * 2).toInt(), Bitmap.Config.ARGB_8888); val cv = Canvas(b)
    if (y.zemin != 0 && !y.cikartma) { val acik = Color.luminance(y.renk) > .5f
        cv.drawRoundRect(RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), punto * .3f, punto * .3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (acik) Color.BLACK else Color.WHITE; alpha = if (y.zemin == 1) 255 else 140 }) }
    cv.translate(pay, pay); l.draw(cv); return b
}
