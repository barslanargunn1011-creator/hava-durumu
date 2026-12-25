package com.barslan.hesap

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Ana ekran widget'ı: son işlemi ve sonucunu gösterir, dokununca uygulamayı açar. */
class CalcWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refreshCalcWidgets(c)
}

fun refreshCalcWidgets(context: Context) {
    refreshMini(context)
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, CalcWidget::class.java))
    if (ids.isEmpty()) return
    val last = Hist.load(context).firstOrNull()
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    val v = RemoteViews(context.packageName, R.layout.widget_calc)
    v.setTextViewText(R.id.wc_expr, last?.first ?: "")
    v.setTextViewText(R.id.wc_result, last?.second ?: "Hesap makinesi")
    v.setOnClickPendingIntent(R.id.wc_root, open)
    manager.updateAppWidget(ids, v)
}

// ---- 2×1 widget ----

/** 2×1 widget'ın kimlikleri; ekranda yoksa boş. */
private fun miniIds(c: Context, cls: Class<*>) =
    android.appwidget.AppWidgetManager.getInstance(c).getAppWidgetIds(android.content.ComponentName(c, cls))

/** Üstte küçük etiket, altta büyük değer. */
private fun mini(c: Context, ids: IntArray, layout: Int, label: CharSequence, main: CharSequence,
                 open: android.app.PendingIntent?) {
    val v = android.widget.RemoteViews(c.packageName, layout)
    v.setTextViewText(R.id.m_label, label); v.setTextViewText(R.id.m_main, main)
    open?.let { v.setOnClickPendingIntent(R.id.m_root, it) }
    android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids, v)
}
class CalcMiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshMini(c)
}

private fun refreshMini(c: Context) {
    val ids = miniIds(c, CalcMiniWidget::class.java)
    if (ids.isEmpty()) return
    val last = Hist.load(c).firstOrNull()
    mini(c, ids, R.layout.w_mini, last?.first ?: "Hesap makinesi", last?.second ?: "Hesapla", PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
}
