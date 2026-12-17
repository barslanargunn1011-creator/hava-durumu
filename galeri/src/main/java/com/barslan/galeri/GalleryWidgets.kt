package com.barslan.galeri

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.view.View
import android.widget.RemoteViews
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Tüm galeri widget'ları: her biri bir görünüm biçimi ve varsayılan kaynakla gelir.
 * Kullanıcı widget'ı eklerken (ya da sonradan uzun basıp) kendi fotoğraflarını,
 * bir albümü, favorileri, rastgele ya da geçmişte bugünü seçebilir.
 */
abstract class GalleryWidget(val style: String, val defaultSource: String) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ids.forEach { id ->
                    runCatching { manager.updateAppWidget(id, render(context, id, style, defaultSource)) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        onUpdate(context, manager, intArrayOf(id))

    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = widgetPrefs(context).edit()
        ids.forEach { edit.remove("src_$it").remove("w$it") }
        edit.apply()
    }
}

// Tek fotoğraf
class SquarePhotoWidget : GalleryWidget("photo", "random")
class TallPhotoWidget : GalleryWidget("photo", "random")
class LandscapePhotoWidget : GalleryWidget("photo", "random")
class WidePhotoWidget : GalleryWidget("photo", "random")
class FavoriteWidget : GalleryWidget("photo", "fav")
class MemoryWidget : GalleryWidget("photo", "memory")
// Slayt gösterisi
class PickedSquareWidget : GalleryWidget("slideshow", "picked")
class PickedTallWidget : GalleryWidget("slideshow", "picked")
class PickedLandscapeWidget : GalleryWidget("slideshow", "picked")
class PickedWideWidget : GalleryWidget("slideshow", "picked")
// Anı kartı (beyaz çerçeve)
class PolaroidWidget : GalleryWidget("polaroid", "random")
class PolaroidTallWidget : GalleryWidget("polaroid", "random")
// Yuvarlak
class CircleWidget : GalleryWidget("circle", "random")
class CircleSmallWidget : GalleryWidget("circle", "random")
// Kolaj ve şerit
class CollageWidget : GalleryWidget("collage", "random")
class CollageLandscapeWidget : GalleryWidget("collage", "random")
class CollageWideWidget : GalleryWidget("collage", "random")
class StripWidget : GalleryWidget("strip", "random")
// Saatli fotoğraf
class ClockPhotoWidget : GalleryWidget("clock", "random")
class ClockPhotoWideWidget : GalleryWidget("clock", "random")

val ALL_WIDGETS: List<Class<out GalleryWidget>> = listOf(
    SquarePhotoWidget::class.java, TallPhotoWidget::class.java, LandscapePhotoWidget::class.java, WidePhotoWidget::class.java,
    FavoriteWidget::class.java, MemoryWidget::class.java,
    PickedSquareWidget::class.java, PickedTallWidget::class.java, PickedLandscapeWidget::class.java, PickedWideWidget::class.java,
    PolaroidWidget::class.java, PolaroidTallWidget::class.java, CircleWidget::class.java, CircleSmallWidget::class.java,
    CollageWidget::class.java, CollageLandscapeWidget::class.java, CollageWideWidget::class.java, StripWidget::class.java,
    ClockPhotoWidget::class.java, ClockPhotoWideWidget::class.java
)

fun widgetPrefs(context: Context) = context.getSharedPreferences("picked", Context.MODE_PRIVATE)

fun canReadPhotos(context: Context): Boolean {
    val list = if (Build.VERSION.SDK_INT >= 33) {
        listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    } else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    return list.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}

/** Uygulama açılınca widget'lar yeni fotoğraflarla yenilenir. */
fun refreshPhotoWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    ALL_WIDGETS.forEach { type ->
        val ids = manager.getAppWidgetIds(ComponentName(context, type))
        if (ids.isNotEmpty()) context.sendBroadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(ComponentName(context, type))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        )
    }
}

private val turkish = Locale("tr", "TR")

private data class Pick(val uri: Uri, val date: Long, val album: String, val library: Boolean)

private fun choose(context: Context, id: Int, source: String, need: Int): Pair<List<Pick>, String> {
    if (source == "picked") {
        val uris = widgetPrefs(context).getString("w$id", "").orEmpty().split("\n").filter { it.isNotBlank() }
        return uris.map { Pick(Uri.parse(it), 0, "", false) }.shuffled().take(need) to ""
    }
    if (!canReadPhotos(context)) return emptyList<Pick>() to ""
    val photos = loadMedia(context).filter { !it.video && !it.trashed }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    fun day(m: Media) = Instant.ofEpochMilli(m.date).atZone(zone).toLocalDate()
    val (pool, title) = when {
        source == "fav" -> photos.filter { it.favorite } to "Favoriler"
        source == "memory" -> {
            val past = photos.filter { day(it).let { d -> d.dayOfMonth == today.dayOfMonth && d.month == today.month && d.year < today.year } }
            if (past.isNotEmpty()) past to "memory" else photos.filter { day(it) < today.minusMonths(1) } to "Anılar"
        }
        source.startsWith("album:") -> {
            val album = source.removePrefix("album:").toLongOrNull()
            photos.filter { it.albumId == album }.let { it to (it.firstOrNull()?.album ?: "") }
        }
        else -> photos to ""
    }
    return pool.shuffled().take(need).map { Pick(it.uri, it.date, it.album, true) } to title
}

private fun decode(context: Context, p: Pick, longest: Int): Bitmap? = runCatching {
    if (p.library) context.contentResolver.loadThumbnail(p.uri, Size(longest, longest), null)
    else ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, p.uri)) { decoder, info, _ ->
        val side = maxOf(info.size.width, info.size.height)
        if (side > longest) decoder.setTargetSize(info.size.width * longest / side, info.size.height * longest / side)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}.getOrNull()

/** Widget'ın ekrandaki oranına göre piksel boyutu; en uzun kenar [longest] pikseli geçmez. */
fun widgetPixels(options: Bundle?, fallback: Float, longest: Int): Pair<Int, Int> {
    val wDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
    val hDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
    val ratio = if (wDp > 0 && hDp > 0) wDp.toFloat() / hDp else fallback
    return if (ratio >= 1f) longest to (longest / ratio).toInt().coerceAtLeast(1)
    else (longest * ratio).toInt().coerceAtLeast(1) to longest
}

/** [source] fotoğrafı [rect] alanına ortadan kırparak, köşeleri yuvarlatılmış çizer. */
private fun Canvas.cover(source: Bitmap, rect: RectF, radius: Float, circle: Boolean = false) {
    val scale = maxOf(rect.width() / source.width, rect.height() / source.height)
    val matrix = Matrix().apply {
        setScale(scale, scale)
        postTranslate(rect.left + (rect.width() - source.width * scale) / 2, rect.top + (rect.height() - source.height * scale) / 2)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
    }
    if (circle) drawOval(rect, paint) else drawRoundRect(rect, radius, radius, paint)
}

private fun dateText(millis: Long): String {
    if (millis <= 0) return ""
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val year = LocalDate.now().year
    return d.format(DateTimeFormatter.ofPattern(if (d.year == year) "d MMMM" else "d MMMM yyyy", turkish))
}

fun render(context: Context, id: Int, style: String, defaultSource: String): RemoteViews {
    val source = widgetPrefs(context).getString("src_$id", null) ?: defaultSource
    val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(id)
    val density = context.resources.displayMetrics.density
    val setup = PendingIntent.getActivity(
        context, id,
        Intent(context, WidgetSetup::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .setData(Uri.parse("galeri://setup/$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    val layout = when (style) {
        "slideshow" -> R.layout.widget_flipper
        "polaroid" -> R.layout.widget_polaroid
        "circle" -> R.layout.widget_circle
        "clock" -> R.layout.widget_clock
        else -> R.layout.widget_photo
    }
    val views = RemoteViews(context.packageName, layout)
    val need = when (style) { "collage" -> 4; "strip" -> 3; "slideshow" -> 10; else -> 1 }
    val (picks, title) = choose(context, id, source, need)

    if (picks.isEmpty()) {
        views.setViewVisibility(R.id.empty, View.VISIBLE)
        views.setTextViewText(
            R.id.empty,
            when {
                source == "picked" -> "Fotoğraf seçmek için dokun"
                !canReadPhotos(context) -> "Galeri'yi açıp izin ver"
                source == "fav" -> "Henüz favori yok\nDeğiştirmek için dokun"
                else -> "Fotoğraf bulunamadı\nDeğiştirmek için dokun"
            }
        )
        if (style == "slideshow") views.removeAllViews(R.id.flipper) else views.setViewVisibility(R.id.photo, View.GONE)
        if (layout == R.layout.widget_photo) views.setViewVisibility(R.id.shade, View.GONE)
        views.setOnClickPendingIntent(R.id.root, setup)
        return views
    }
    views.setViewVisibility(R.id.empty, View.GONE)
    val radius = 24f * density

    when (style) {
        "slideshow" -> {
            views.removeAllViews(R.id.flipper)
            val (w, h) = widgetPixels(options, 1f, 560)
            picks.forEach { p ->
                val bmp = decode(context, p, 700) ?: return@forEach
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(out).cover(bmp, RectF(0f, 0f, w.toFloat(), h.toFloat()), radius * w / 400f)
                val item = RemoteViews(context.packageName, R.layout.flip_item)
                item.setImageViewBitmap(R.id.img, out)
                views.addView(R.id.flipper, item)
            }
        }
        "circle" -> {
            val size = 520
            val bmp = decode(context, picks[0], 800)
            if (bmp != null) {
                val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                val ring = size * 0.035f
                c.drawOval(RectF(0f, 0f, size.toFloat(), size.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                c.cover(bmp, RectF(ring, ring, size - ring, size - ring), 0f, circle = true)
                views.setImageViewBitmap(R.id.photo, out)
            }
        }
        "polaroid" -> {
            val (w, h) = widgetPixels(options, 0.8f, 800)
            val bmp = decode(context, picks[0], 1000)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val pad = minOf(w, h) * 0.06f
            c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius * w / 400f, radius * w / 400f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFDF8") })
            if (bmp != null) c.cover(bmp, RectF(pad, pad, w - pad, h - h * 0.2f), radius * 0.4f * w / 400f)
            views.setImageViewBitmap(R.id.photo, out)
            views.setTextViewText(R.id.caption, dateText(picks[0].date).ifEmpty { "♡" })
        }
        "collage", "strip" -> {
            val (w, h) = widgetPixels(options, if (style == "strip") 2f else 1f, 900)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val gap = minOf(w, h) * 0.025f
            val r = radius * 0.6f * w / 400f
            val cells: List<RectF> = if (style == "strip") {
                val cw = (w - gap * 2) / 3f
                (0 until 3).map { RectF(it * (cw + gap), 0f, it * (cw + gap) + cw, h.toFloat()) }
            } else {
                val cw = (w - gap) / 2f
                val ch = (h - gap) / 2f
                (0 until 4).map { RectF((it % 2) * (cw + gap), (it / 2) * (ch + gap), (it % 2) * (cw + gap) + cw, (it / 2) * (ch + gap) + ch) }
            }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#33FFFFFF") }
            cells.forEachIndexed { i, rect ->
                val bmp = picks.getOrNull(i % picks.size)?.let { decode(context, it, 500) }
                if (bmp != null) c.cover(bmp, rect, r) else c.drawRoundRect(rect, r, r, fill)
            }
            views.setImageViewBitmap(R.id.photo, out)
            views.setViewVisibility(R.id.shade, View.GONE)
        }
        else -> { // photo, clock
            val (w, h) = widgetPixels(options, 1f, 900)
            val bmp = decode(context, picks[0], 1000)
            if (bmp != null) {
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(out).cover(bmp, RectF(0f, 0f, w.toFloat(), h.toFloat()), radius * w / 400f)
                views.setImageViewBitmap(R.id.photo, out)
            }
            if (style == "photo") {
                val p = picks[0]
                val years = p.date.takeIf { it > 0 }?.let {
                    LocalDate.now().year - Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).year
                } ?: 0
                val (t, s) = when {
                    !p.library -> "" to ""
                    title == "memory" -> "$years yıl önce bugün" to dateText(p.date)
                    title.isNotEmpty() -> title to dateText(p.date)
                    else -> dateText(p.date) to p.album
                }
                views.setTextViewText(R.id.title, t)
                views.setTextViewText(R.id.subtitle, s)
                views.setViewVisibility(R.id.shade, if (t.isEmpty()) View.GONE else View.VISIBLE)
            }
        }
    }

    // Tek fotoğraflı widget'ta dokununca o fotoğraf açılır, diğerlerinde Galeri
    val single = need == 1 && picks[0].library
    val open = if (single) PendingIntent.getActivity(
        context, id + 100000,
        Intent(Intent.ACTION_VIEW).setClass(context, MainActivity::class.java).setDataAndType(picks[0].uri, "image/*")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    ) else PendingIntent.getActivity(
        context, id + 200000, Intent(context, MainActivity::class.java).setData(Uri.parse("galeri://open/$id")),
        PendingIntent.FLAG_IMMUTABLE
    )
    views.setOnClickPendingIntent(R.id.root, open)
    return views
}
