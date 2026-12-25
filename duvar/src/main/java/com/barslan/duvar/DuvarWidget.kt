package com.barslan.duvar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ana ekran widget'ı: Değiştir düğmesiyle duvar kâğıdını hemen değiştirir (ayarlardaki kaynak ve yer kullanılır). */
class DuvarWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(c, mgr, it, null) }
    }

    companion object {
        fun update(c: Context, mgr: AppWidgetManager, id: Int, note: String?) {
            val t = Depo.prefs(c).getLong("sonZaman", 0L)
            val info = note ?: if (t == 0L) "Henüz değiştirilmedi"
                else "Son değişim: " + SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date(t))
            val v = RemoteViews(c.packageName, R.layout.widget_duvar)
            v.setTextViewText(R.id.dInfo, info)
            v.setOnClickPendingIntent(
                R.id.dBtn,
                PendingIntent.getBroadcast(
                    c, id, Intent(c, DuvarDegistirAlici::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            mgr.updateAppWidget(id, v)
        }

        /** Değişim bitince ya da hata olunca açık widget'ları yeniler. */
        fun refresh(c: Context, note: String?) {
            runCatching { refreshMini(c, note) }
            runCatching {
                val mgr = AppWidgetManager.getInstance(c)
                mgr.getAppWidgetIds(ComponentName(c, DuvarWidget::class.java)).forEach { update(c, mgr, it, note) }
            }
        }
    }
}

/** Widget'taki Değiştir düğmesi: duvar kâğıdını arka planda değiştirir. */
class DuvarDegistirAlici : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val bekle = goAsync()
        Thread {
            try {
                Depo.degistir(c)
                DuvarWidget.refresh(c, null)
            } catch (_: Exception) {
                DuvarWidget.refresh(c, "Değiştirilemedi, tekrar dene")
            } finally {
                bekle.finish()
            }
        }.start()
    }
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
class DuvarMiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshMini(c, null)
}

/** Dokununca duvar kâğıdı değişir. */
fun refreshMini(c: Context, note: String?) {
    val ids = miniIds(c, DuvarMiniWidget::class.java)
    if (ids.isEmpty()) return
    val t = Depo.prefs(c).getLong("sonZaman", 0L)
    val label = if (note != null) "Olmadı, tekrar dene" else if (t == 0L) "Duvar Kâğıdı"
        else "Son değişim " + SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date(t))
    mini(c, ids, R.layout.w_mini, label, "Değiştir", PendingIntent.getBroadcast(
        c, 900_001, Intent(c, DuvarDegistirAlici::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
}
