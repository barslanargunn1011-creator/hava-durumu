package com.barslan.dosyalar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import android.widget.RemoteViews

/** Depolama doluluğunu ve kısayolları gösteren widget. */
open class StorageWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val stat = StatFs(Environment.getExternalStorageDirectory().path)
        val total = stat.totalBytes
        val used = total - stat.availableBytes
        val percent = (used * 100 / total).toInt()
        fun open(what: String) = PendingIntent.getActivity(
            context, what.hashCode(),
            Intent(context, MainActivity::class.java).putExtra("open", what).setData(Uri.parse("dosyalar://$what"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val views = RemoteViews(context.packageName, R.layout.widget_storage)
        views.setTextViewText(R.id.percent, "%$percent")
        views.setTextViewText(R.id.detail, "${Formatter.formatShortFileSize(context, used)} / ${Formatter.formatShortFileSize(context, total)}")
        views.setTextViewText(R.id.free, "${Formatter.formatShortFileSize(context, stat.availableBytes)} boş")
        views.setProgressBar(R.id.bar, 100, percent, false)
        views.setOnClickPendingIntent(R.id.root, open("home"))
        views.setOnClickPendingIntent(R.id.clean, open("clean"))
        views.setOnClickPendingIntent(R.id.downloads, open("downloads"))
        views.setOnClickPendingIntent(R.id.cloud, open("cloud"))
        views.setOnClickPendingIntent(R.id.lan, open("lan"))
        manager.updateAppWidget(ids, views)
    }
}

class StorageSquareWidget : StorageWidget()
class StorageTallWidget : StorageWidget()
class StorageWideWidget : StorageWidget()

// ---- 2×1 widget ----

/** Üstte küçük etiket, altta büyük değer. */
private fun mini(c: Context, ids: IntArray, layout: Int, label: CharSequence, main: CharSequence,
                 open: android.app.PendingIntent?) {
    val v = android.widget.RemoteViews(c.packageName, layout)
    v.setTextViewText(R.id.m_label, label); v.setTextViewText(R.id.m_main, main)
    open?.let { v.setOnClickPendingIntent(R.id.m_root, it) }
    android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids, v)
}
class StorageMiniWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val stat = StatFs(Environment.getExternalStorageDirectory().path)
        val total = stat.totalBytes.coerceAtLeast(1)
        val open = PendingIntent.getActivity(
            context, "home".hashCode(),
            Intent(context, MainActivity::class.java).putExtra("open", "home").setData(Uri.parse("dosyalar://home"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        mini(context, ids, R.layout.w_mini, "Depolama · ${Formatter.formatShortFileSize(context, stat.availableBytes)} boş",
            "%${(total - stat.availableBytes) * 100 / total} dolu", open)
    }
}
