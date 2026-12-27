package com.barslan.tarayici

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Ana ekrandaki arama çubuğu (4×1); [AramaMini] 2×1 olanı. */
open class AramaWidget : AppWidgetProvider() {
    protected open val mini get() = false
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        fun ac(eylem: String) = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction("com.barslan.tarayici.$eylem").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val v = RemoteViews(c.packageName, if (mini) R.layout.w_arama_mini else R.layout.w_arama)
        v.setOnClickPendingIntent(R.id.w_kok, ac("ARA")); v.setOnClickPendingIntent(R.id.w_yildiz, ac("ZEKA"))
        if (!mini) v.setOnClickPendingIntent(R.id.w_mik, ac("SES"))
        ids.forEach { m.updateAppWidget(it, v) }
    }
    companion object {
        /** Telefonun kendi "ana ekrana ekle" penceresini açar. */
        fun ekle(c: Context): Boolean = AppWidgetManager.getInstance(c).run { isRequestPinAppWidgetSupported && requestPinAppWidget(ComponentName(c, AramaWidget::class.java), null, null) }
    }
}
class AramaMini : AramaWidget() { override val mini get() = true }
