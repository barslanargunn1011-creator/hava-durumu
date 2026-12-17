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
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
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

abstract class PhotoWidget(private val kind: String) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ids.forEach { runCatching { manager.updateAppWidget(it, build(context, kind)) } }
            } finally {
                pending.finish()
            }
        }
    }
}

class SquarePhotoWidget : PhotoWidget("square")
class WidePhotoWidget : PhotoWidget("wide")
class FavoriteWidget : PhotoWidget("favorite")
class MemoryWidget : PhotoWidget("memory")

private val turkish = Locale("tr", "TR")

private fun canRead(context: Context): Boolean {
    val list = if (Build.VERSION.SDK_INT >= 33) {
        listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    } else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    return list.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}

/** Fotoğrafı widget oranında ortadan kırpar ve köşelerini yuvarlar. */
private fun rounded(source: Bitmap, width: Int, height: Int, radius: Float): Bitmap {
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val scale = maxOf(width.toFloat() / source.width, height.toFloat() / source.height)
    val matrix = Matrix().apply {
        setScale(scale, scale)
        postTranslate((width - source.width * scale) / 2, (height - source.height * scale) / 2)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
    }
    Canvas(out).drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, paint)
    return out
}

private fun build(context: Context, kind: String): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_photo)
    val launch = PendingIntent.getActivity(context, kind.hashCode(), Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    views.setOnClickPendingIntent(R.id.root, launch)
    if (!canRead(context)) {
        views.setViewVisibility(R.id.photo, View.GONE)
        views.setTextViewText(R.id.title, "Galeri")
        views.setTextViewText(R.id.subtitle, "İzin vermek için dokun")
        return views
    }
    val photos = loadMedia(context).filter { !it.video && !it.trashed }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    fun day(m: Media) = Instant.ofEpochMilli(m.date).atZone(zone).toLocalDate()
    val (pool, title) = when (kind) {
        "favorite" -> photos.filter { it.favorite } to "Favoriler"
        "memory" -> {
            val past = photos.filter { day(it).let { d -> d.dayOfMonth == today.dayOfMonth && d.month == today.month && d.year < today.year } }
            if (past.isNotEmpty()) past to "Geçmişte bugün" else photos.filter { day(it).year < today.year || day(it) < today.minusMonths(1) } to "Anılar"
        }
        else -> photos to ""
    }
    val pick = pool.randomOrNull() ?: photos.randomOrNull()
    if (pick == null) {
        views.setViewVisibility(R.id.photo, View.GONE)
        views.setTextViewText(R.id.title, if (kind == "favorite") "Henüz favori yok" else "Fotoğraf yok")
        views.setTextViewText(R.id.subtitle, "")
        return views
    }
    val wide = kind == "wide" || kind == "memory"
    val w = if (wide) 900 else 520
    val h = if (wide) 440 else 520
    context.contentResolver.loadThumbnail(pick.uri, Size(w, w), null).let {
        views.setImageViewBitmap(R.id.photo, rounded(it, w, h, 26f * context.resources.displayMetrics.density))
    }
    val d = day(pick)
    val years = today.year - d.year
    val date = d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "d MMMM" else "d MMMM yyyy", turkish))
    views.setTextViewText(R.id.title, when {
        kind == "memory" && title == "Geçmişte bugün" -> "$years yıl önce bugün"
        title.isNotEmpty() -> title
        else -> date
    })
    views.setTextViewText(R.id.subtitle, if (title.isNotEmpty() || kind == "memory") date else pick.album)
    val open = PendingIntent.getActivity(
        context, kind.hashCode() + 1,
        Intent(Intent.ACTION_VIEW).setClass(context, MainActivity::class.java).setDataAndType(pick.uri, "image/*")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    views.setOnClickPendingIntent(R.id.root, open)
    return views
}

/** Uygulama açılınca widget'lar yeni fotoğrafla yenilenir. */
fun refreshPhotoWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    listOf(
        SquarePhotoWidget::class.java to "square", WidePhotoWidget::class.java to "wide",
        FavoriteWidget::class.java to "favorite", MemoryWidget::class.java to "memory"
    ).forEach { (type, kind) ->
        manager.getAppWidgetIds(ComponentName(context, type)).forEach {
            runCatching { manager.updateAppWidget(it, build(context, kind)) }
        }
    }
}
