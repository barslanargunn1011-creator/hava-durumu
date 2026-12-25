package com.barslan.takvim

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/** Yukarı aşağı kaydırılan widget'ların ortak parçaları (iOS'taki yığın gibi). */
object Kaydir {
    /**
     * [views] içindeki R.id.stack'i [service] ile doldurur.
     * StackView üstteki kartı alanının %90'ına çizip arkadakileri sağdan ve üstten gösterir; Android 12+ sürümlerde
     * yığın büyütülür, taşan kısım kart köşesiyle kırpılır. Böylece dururken yalnızca tek kart görünür.
     */
    fun bagla(c: Context, views: RemoteViews, id: Int, service: Class<out RemoteViewsService>, open: PendingIntent, altBosluk: Int = 35) {
        val i = Intent(c, service).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        i.data = Uri.parse(i.toUri(Intent.URI_INTENT_SCHEME))
        @Suppress("DEPRECATION")
        views.setRemoteAdapter(R.id.stack, i)
        views.setPendingIntentTemplate(R.id.stack, open)
        if (Build.VERSION.SDK_INT >= 31) {
            val o = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) - altBosluk // alttaki ad ve boşluğu
            if (w > 0 && h > 0) {
                // 8 dp: StackView'in her kartın çevresine koyduğu boşluk; %4: ölçü yuvarlamasına pay
                views.setViewLayoutWidth(R.id.stack, (w + 8) / 0.9f * 1.04f, TypedValue.COMPLEX_UNIT_DIP)
                views.setViewLayoutHeight(R.id.stack, (h + 8) / 0.9f * 1.04f, TypedValue.COMPLEX_UNIT_DIP)
            }
        }
    }

    @Suppress("DEPRECATION")
    fun yenile(c: Context, ids: IntArray) = AppWidgetManager.getInstance(c).notifyAppWidgetViewDataChanged(ids, R.id.stack)

    /** Kaçıncı kartta olunduğunu gösteren dikey noktalar. */
    fun noktalar(c: Context, n: Int, k: Int, color: Int): Bitmap {
        val d = c.resources.displayMetrics.density
        val gap = 6.5f * d
        val b = Bitmap.createBitmap((6 * d).toInt(), (gap * n).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        b.density = c.resources.displayMetrics.densityDpi
        val cv = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (n > 1) for (i in 0 until n) {
            p.color = color; p.alpha = if (i == k) 255 else 105
            cv.drawCircle(3 * d, gap * (i + 0.5f), (if (i == k) 2.4f else 1.8f) * d, p)
        }
        return b
    }
}

/** Kart listesini veren ortak fabrika. */
abstract class KaydirFactory(protected val c: Context) : RemoteViewsService.RemoteViewsFactory {
    @Volatile protected var size = 0
    abstract fun yukle(): Int
    abstract fun kart(i: Int): RemoteViews
    protected open fun bos(): RemoteViews? = null
    override fun onCreate() {}
    override fun onDestroy() {}
    override fun onDataSetChanged() {
        val token = android.os.Binder.clearCallingIdentity()
        try { size = runCatching { yukle() }.getOrDefault(0) } finally { android.os.Binder.restoreCallingIdentity(token) }
    }
    override fun getCount() = size
    override fun getViewAt(position: Int): RemoteViews? = runCatching { kart(position) }.getOrNull() ?: bos()
    override fun getLoadingView() = bos()
    override fun getViewTypeCount() = 1
    override fun getItemId(position: Int) = position.toLong()
    override fun hasStableIds() = true
}
