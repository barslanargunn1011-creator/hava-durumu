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
