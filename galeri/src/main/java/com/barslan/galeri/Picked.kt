package com.barslan.galeri

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Kullanıcının seçtiği en fazla 10 fotoğrafı sırayla gösteren slayt widget'ı. */
open class PickedWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ids.forEach { runCatching { manager.updateAppWidget(it, slideshow(context, it)) } }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        onUpdate(context, manager, intArrayOf(id))

    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        ids.forEach { edit.remove("w$it") }
        edit.apply()
    }
}

class PickedSquareWidget : PickedWidget()
class PickedTallWidget : PickedWidget()
class PickedLandscapeWidget : PickedWidget()

private fun prefs(context: Context) = context.getSharedPreferences("picked", Context.MODE_PRIVATE)

fun pickedUris(context: Context, id: Int): List<Uri> =
    prefs(context).getString("w$id", "").orEmpty().split("\n").filter { it.isNotBlank() }.map(Uri::parse)

private fun decode(context: Context, uri: Uri, longest: Int): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val side = maxOf(info.size.width, info.size.height)
        if (side > longest) decoder.setTargetSize(info.size.width * longest / side, info.size.height * longest / side)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}.getOrNull()

private fun slideshow(context: Context, id: Int): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_flipper)
    val pick = PendingIntent.getActivity(
        context, id,
        Intent(context, PickActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .setData(Uri.parse("galeri://pick/$id")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    val uris = pickedUris(context, id)
    views.removeAllViews(R.id.flipper)
    if (uris.isEmpty()) {
        views.setViewVisibility(R.id.empty, View.VISIBLE)
        views.setOnClickPendingIntent(R.id.root, pick)
        return views
    }
    views.setViewVisibility(R.id.empty, View.GONE)
    // 10 fotoğraf widget sınırına sığsın diye her biri küçültülür
    val (w, h) = widgetPixels(AppWidgetManager.getInstance(context).getAppWidgetOptions(id), "square", 560)
    val radius = 26f * context.resources.displayMetrics.density * (w.toFloat() / 400f).coerceIn(0.8f, 1.6f)
    uris.forEach { uri ->
        val bitmap = decode(context, uri, 700) ?: return@forEach
        val item = RemoteViews(context.packageName, R.layout.flip_item)
        item.setImageViewBitmap(R.id.img, roundedCrop(bitmap, w, h, radius))
        views.addView(R.id.flipper, item)
    }
    views.setOnClickPendingIntent(R.id.root, pick)
    return views
}

class PickActivity : ComponentActivity() {
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID

    private val picker = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isEmpty()) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return@registerForActivityResult
        }
        uris.forEach { runCatching { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        prefs(this).edit().putString("w$id", uris.take(10).joinToString("\n")).apply()
        Toast.makeText(this, "${uris.size} fotoğraf widget'a eklendi.", Toast.LENGTH_SHORT).show()
        val manager = AppWidgetManager.getInstance(this)
        val type = manager.getAppWidgetInfo(id)?.provider
        sendBroadcast(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(type ?: ComponentName(this, PickedSquareWidget::class.java))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id))
        )
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        if (savedInstanceState == null) {
            Toast.makeText(this, "Widget için en fazla 10 fotoğraf seç", Toast.LENGTH_SHORT).show()
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}
