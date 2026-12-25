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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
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
                Kaydir.yenile(context, ids)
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
        val uris = widgetPrefs(context).getString("w$id", "").orEmpty().split("\n").filter { it.isNotBlank() }
        if (uris.isEmpty()) return emptyList<Pick>() to ""
        return uris.map { Pick(Uri.parse(it), 0, "", false) } to ""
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
    // Alttaki 35 dp widget adına ve boşluğuna ayrılır
    val hDp = (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0) - 35
    val ratio = if (wDp > 0 && hDp > 0) wDp.toFloat() / hDp else fallback
    return if (ratio >= 1f) longest to (longest / ratio).toInt().coerceAtLeast(1)
    else (longest * ratio).toInt().coerceAtLeast(1) to longest
}

/** Fotoğrafı widget oranına göre ortadan kırpar. */
private fun crop(source: Bitmap, w: Int, h: Int): Bitmap {
    val scale = maxOf(w.toFloat() / source.width, h.toFloat() / source.height)
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(source, Matrix().apply {
        setScale(scale, scale)
        postTranslate((w - source.width * scale) / 2, (h - source.height * scale) / 2)
    }, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    return out
}

private fun dateText(millis: Long): String {
    if (millis <= 0) return ""
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val year = LocalDate.now().year
    return d.format(DateTimeFormatter.ofPattern(if (d.year == year) "d MMMM" else "d MMMM yyyy", turkish))
}

/** Widget'ın çerçevesi; fotoğraflar kaydırılan kartlarda ([FotoKartlari]). */
fun render(context: Context, id: Int, style: String, defaultSource: String): RemoteViews {
    val source = widgetPrefs(context).getString("src_$id", null) ?: defaultSource
    val setup = PendingIntent.getActivity(
        context, id,
        Intent(context, WidgetSetup::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .setData(Uri.parse("galeri://setup/$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    val views = RemoteViews(context.packageName, R.layout.widget_photo)
    views.setTextViewText(
        R.id.empty,
        when {
            source == "picked" -> "Fotoğraf seçmek için dokun"
            !canReadPhotos(context) -> "Galeri'yi açıp izin ver"
            source == "fav" -> "Henüz favori yok\nDeğiştirmek için dokun"
            else -> "Henüz fotoğraf yok\nDeğiştirmek için dokun"
        }
    )
    views.setEmptyView(R.id.stack, R.id.empty)
    views.setOnClickPendingIntent(R.id.empty, setup)
    // Dokunulan kartın fotoğrafı eklenebilsin diye değiştirilebilir; hedef yalnızca kendi uygulamamız
    val open = PendingIntent.getActivity(
        context, id + 100000,
        Intent(Intent.ACTION_VIEW).setClass(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
    )
    Kaydir.bagla(context, views, id, FotoKartlari::class.java, open)
    return views
}

/** Kaydırdıkça sıradaki fotoğraf. */
class FotoKartlari : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        return object : KaydirFactory(applicationContext) {
            private var picks = emptyList<Pick>()
            private var title = ""
            private val mini = AppWidgetManager.getInstance(c).getAppWidgetInfo(id)?.provider?.className == MiniPhotoWidget::class.java.name

            override fun yukle(): Int {
                // Bütün galeri widget'larının varsayılan kaynağı öne çıkanlar
                val (list, name) = choose(c, id, widgetPrefs(c).getString("src_$id", null) ?: "featured", 8)
                picks = list; title = name
                return list.size
            }

            override fun bos() = RemoteViews(c.packageName, R.layout.w_kart_foto).apply { setViewVisibility(R.id.shade, View.GONE) }

            override fun kart(i: Int): RemoteViews {
                val p = picks[i]
                val v = RemoteViews(c.packageName, R.layout.w_kart_foto)
                val (w, h) = widgetPixels(AppWidgetManager.getInstance(c).getAppWidgetOptions(id), if (mini) 2f else 1f, 800)
                decode(c, p, 1000)?.let { v.setImageViewBitmap(R.id.photo, crop(it, w, h)) }
                val years = p.date.takeIf { it > 0 }?.let {
                    LocalDate.now().year - Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).year
                } ?: 0
                val (t, s) = when {
                    !p.library -> "Seçtiklerim" to "${i + 1}/${picks.size}"
                    title == "memory" -> "$years yıl önce bugün" to dateText(p.date)
                    title.isNotEmpty() -> title to dateText(p.date)
                    else -> dateText(p.date) to p.album
                }
                v.setTextViewText(R.id.title, t)
                v.setTextViewText(R.id.subtitle, s)
                // 2×1'de yer dar olduğu için yazı yok
                v.setViewVisibility(R.id.shade, if (mini || t.isEmpty()) View.GONE else View.VISIBLE)
                v.setImageViewBitmap(R.id.dots, Kaydir.noktalar(c, picks.size, i, Color.WHITE))
                v.setOnClickFillInIntent(R.id.k_root, Intent().setDataAndType(p.uri, "image/*"))
                return v
            }
        }
    }
}
