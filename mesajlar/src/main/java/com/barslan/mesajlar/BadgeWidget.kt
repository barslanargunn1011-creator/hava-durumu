package com.barslan.mesajlar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.RemoteViews

/**
 * 1×1 widget: Mesajlar simgesinin aynısı, üstünde iOS gibi kırmızı okunmamış sayısı.
 * Sayı bildirimlerden değil okunmamış mesajlardan gelir; bildirim kaydırılsa da kalır, okununca düşer, 0 olunca kaybolur.
 */
class BadgeWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = Unread.refresh(c)

    companion object {
        fun show(c: Context, total: Int) {
            val m = AppWidgetManager.getInstance(c) ?: return
            val ids = m.getAppWidgetIds(ComponentName(c, BadgeWidget::class.java))
            if (ids.isEmpty()) return
            val v = RemoteViews(c.packageName, R.layout.w_simge)
            // Simge sistemden alınır: ana ekrandaki öteki simgelerle aynı biçimde (Xiaomi köşeleri, tema) çizilir
            runCatching {
                val size = (60 * c.resources.displayMetrics.density).toInt()
                val icon = c.packageManager.getApplicationIcon(c.packageName)
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                icon.setBounds(0, 0, size, size); icon.draw(Canvas(bmp))
                v.setImageViewBitmap(R.id.b_icon, bmp)
            }
            v.setTextViewText(R.id.b_count, if (total > 99) "99+" else total.toString())
            v.setViewVisibility(R.id.b_count, if (total > 0) View.VISIBLE else View.GONE)
            v.setContentDescription(R.id.b_icon, if (total > 0) "Mesajlar, $total okunmamış" else "Mesajlar")
            v.setOnClickPendingIntent(R.id.b_root, PendingIntent.getActivity(c, 8,
                Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            m.updateAppWidget(ids, v)
        }

        /** Ana ekrana ekleme penceresini açar; ana ekran desteklemiyorsa false. */
        fun pin(c: Context): Boolean = runCatching {
            val m = AppWidgetManager.getInstance(c)
            m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(c, BadgeWidget::class.java), null, null)
        }.getOrDefault(false)
    }
}
