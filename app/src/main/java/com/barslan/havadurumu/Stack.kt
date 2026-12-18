package com.barslan.havadurumu

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** Yığın widget'ı: tek alanda yukarı/aşağı kaydırılan cam kartlar (Şimdi · Saatlik · 5 günlük). */
class StackWidget : BaseWidget()

class StackService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = StackFactory(applicationContext)
}

private fun d(v: Double) = "${v.roundToInt()}°"

/** Kartların okuduğu son hava durumu özeti. */
fun saveStackSnapshot(context: Context, place: Place, w: Weather) {
    val today = w.days.first()
    val o = JSONObject()
        .put("place", place.name).put("temp", d(w.temp)).put("code", w.code).put("day", w.day)
        .put("cond", label(w.code)).put("range", "Y:${d(today.max)} D:${d(today.min)}")
        .put("hours", JSONArray(w.hours.take(5).mapIndexed { i, h ->
            JSONObject().put("t", if (i == 0) "Şimdi" else h.time).put("c", h.code).put("d", h.day).put("v", d(h.temp))
        }))
        .put("days", JSONArray(w.days.take(5).mapIndexed { i, x ->
            val name = if (i == 0) "Bugün" else LocalDate.parse(x.date).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("tr", "TR"))
            JSONObject().put("t", name).put("c", x.code).put("v", "${d(x.max)} / ${d(x.min)}")
        }))
    context.getSharedPreferences("yigin", Context.MODE_PRIVATE).edit().putString("son", o.toString()).apply()
}

fun updateStackWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, StackWidget::class.java))
    if (ids.isEmpty()) return
    val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    for (id in ids) {
        val views = RemoteViews(context.packageName, R.layout.widget_stack)
        @Suppress("DEPRECATION")
        views.setRemoteAdapter(R.id.stack, Intent(context, StackService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .also { it.data = android.net.Uri.parse(it.toUri(Intent.URI_INTENT_SCHEME)) })
        views.setEmptyView(R.id.stack, R.id.empty)
        views.setPendingIntentTemplate(R.id.stack, open)
        views.setOnClickPendingIntent(R.id.root, open)
        manager.updateAppWidget(id, views)
    }
    @Suppress("DEPRECATION")
    manager.notifyAppWidgetViewDataChanged(ids, R.id.stack)
}

private class StackFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var data: JSONObject? = null

    override fun onCreate() {}
    override fun onDestroy() {}
    override fun onDataSetChanged() {
        data = context.getSharedPreferences("yigin", Context.MODE_PRIVATE).getString("son", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
    }
    override fun getCount() = if (data == null) 0 else 3
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 3
    override fun getItemId(position: Int) = position.toLong()
    override fun hasStableIds() = true

    override fun getViewAt(position: Int): RemoteViews {
        val o = data ?: return RemoteViews(context.packageName, R.layout.stack_now)
        val fill = Intent()
        return when (position) {
            0 -> RemoteViews(context.packageName, R.layout.stack_now).apply {
                val code = o.optInt("code"); val day = o.optBoolean("day", true)
                setTextViewText(R.id.place, o.optString("place"))
                setTextViewText(R.id.temp, o.optString("temp"))
                setTextViewText(R.id.cond, o.optString("cond"))
                setTextViewText(R.id.range, o.optString("range"))
                setImageViewBitmap(R.id.icon, weatherBitmap(120, code, day))
                setInt(R.id.card, "setBackgroundResource", when {
                    !day -> R.drawable.sky_night
                    code in 51..99 -> R.drawable.sky_rain
                    code >= 3 -> R.drawable.sky_cloud
                    else -> R.drawable.sky_day
                })
                setOnClickFillInIntent(R.id.card, fill)
            }
            1 -> RemoteViews(context.packageName, R.layout.stack_hours).apply {
                setTextViewText(R.id.title, "Saatlik · " + o.optString("place"))
                val a = o.optJSONArray("hours") ?: JSONArray()
                val ids = listOf(intArrayOf(R.id.sht0, R.id.shi0, R.id.shv0), intArrayOf(R.id.sht1, R.id.shi1, R.id.shv1), intArrayOf(R.id.sht2, R.id.shi2, R.id.shv2),
                    intArrayOf(R.id.sht3, R.id.shi3, R.id.shv3), intArrayOf(R.id.sht4, R.id.shi4, R.id.shv4))
                for (i in 0 until minOf(5, a.length())) {
                    val h = a.getJSONObject(i)
                    setTextViewText(ids[i][0], h.optString("t"))
                    setImageViewBitmap(ids[i][1], weatherBitmap(84, h.optInt("c"), h.optBoolean("d", true)))
                    setTextViewText(ids[i][2], h.optString("v"))
                }
            }
            else -> RemoteViews(context.packageName, R.layout.stack_days).apply {
                setTextViewText(R.id.title, "5 günlük · " + o.optString("place"))
                val a = o.optJSONArray("days") ?: JSONArray()
                val ids = listOf(intArrayOf(R.id.sdt0, R.id.sdi0, R.id.sdv0), intArrayOf(R.id.sdt1, R.id.sdi1, R.id.sdv1), intArrayOf(R.id.sdt2, R.id.sdi2, R.id.sdv2),
                    intArrayOf(R.id.sdt3, R.id.sdi3, R.id.sdv3), intArrayOf(R.id.sdt4, R.id.sdi4, R.id.sdv4))
                for (i in 0 until minOf(5, a.length())) {
                    val x = a.getJSONObject(i)
                    setTextViewText(ids[i][0], x.optString("t"))
                    setImageViewBitmap(ids[i][1], weatherBitmap(72, x.optInt("c"), true))
                    setTextViewText(ids[i][2], x.optString("v"))
                }
            }
        }
    }
}
