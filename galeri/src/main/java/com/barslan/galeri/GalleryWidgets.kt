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
        ids.forEach { edit.remove("src_$it").remove("w$it").remove("i$it") }
        edit.apply()
    }
}

// Tek, tam ekran fotoğraf; zamanla değişir (öne çıkanlar ya da kendi seçtiğin 10 fotoğraf)
class SquarePhotoWidget : GalleryWidget("photo", "featured")
// 2×1: yer dar olduğu için yazısız
class MiniPhotoWidget : GalleryWidget("mini", "featured")
class TallPhotoWidget : GalleryWidget("photo", "featured")
class LandscapePhotoWidget : GalleryWidget("photo", "featured")
class WidePhotoWidget : GalleryWidget("photo", "featured")
class LargePhotoWidget : GalleryWidget("photo", "featured")

val ALL_WIDGETS: List<Class<out GalleryWidget>> = listOf(
    MiniPhotoWidget::class.java, SquarePhotoWidget::class.java, TallPhotoWidget::class.java, LandscapePhotoWidget::class.java,
    WidePhotoWidget::class.java, LargePhotoWidget::class.java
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
        val prefs = widgetPrefs(context)
        val uris = prefs.getString("w$id", "").orEmpty().split("\n").filter { it.isNotBlank() }
        if (uris.isEmpty()) return emptyList<Pick>() to ""
        // Her yenilemede sıradaki fotoğrafa geçer
        val index = prefs.getInt("i$id", -1).plus(1).mod(uris.size)
        prefs.edit().putInt("i$id", index).apply()
        return listOf(Pick(Uri.parse(uris[index]), 0, "", false)) to "${index + 1}/${uris.size}"
    }
    if (!canReadPhotos(context)) return emptyList<Pick>() to ""
    val photos = loadMedia(context).filter { !it.video && !it.trashed }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    fun day(m: Media) = Instant.ofEpochMilli(m.date).atZone(zone).toLocalDate()
    val (pool, title) = when {
        source == "fav" -> photos.filter { it.favorite } to "Favoriler"
        source == "featured" -> (photos.filter { it.favorite }.ifEmpty { photos }) to "Öne çıkan fotoğraf"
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
    // Alttaki 18 dp widget adına ayrılır
    val hDp = (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0) - 18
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
    val layout = R.layout.widget_photo
    val views = RemoteViews(context.packageName, layout)
    val need = 1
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
        views.setViewVisibility(R.id.photo, View.GONE)
        views.setViewVisibility(R.id.shade, View.GONE)
        views.setOnClickPendingIntent(R.id.root, setup)
        return views
    }
    views.setViewVisibility(R.id.empty, View.GONE)
    views.setViewVisibility(R.id.photo, View.VISIBLE)
    val radius = 24f * density

    when (style) {
        else -> { // photo, clock
            val (w, h) = widgetPixels(options, if (style == "mini") 2f else 1f, 900)
            val bmp = decode(context, picks[0], 1000)
            if (bmp != null) {
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(out).cover(bmp, RectF(0f, 0f, w.toFloat(), h.toFloat()), if (style == "mini") h * 0.3f else radius * w / 400f)
                views.setImageViewBitmap(R.id.photo, out)
            }
            if (style == "mini") views.setViewVisibility(R.id.shade, View.GONE)
            if (style == "photo") {
                val p = picks[0]
                val years = p.date.takeIf { it > 0 }?.let {
                    LocalDate.now().year - Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).year
                } ?: 0
                val (t, s) = when {
                    !p.library -> "Seçtiklerim" to title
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
    val single = need == 1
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
