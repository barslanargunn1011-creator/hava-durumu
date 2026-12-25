package com.barslan.mesajlar

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Ana ekran listesi widget'ı için ortak doldurma: başlık, alt başlık, sağ üst düğme, en çok 4 satır. */
data class WRow(val title: String, val sub: String, val right: String = "", val dot: Boolean = false, val click: android.app.PendingIntent? = null)

private val wRows = listOf(
    intArrayOf(R.id.r0, R.id.t0, R.id.s0, R.id.v0, R.id.d0), intArrayOf(R.id.r1, R.id.t1, R.id.s1, R.id.v1, R.id.d1),
    intArrayOf(R.id.r2, R.id.t2, R.id.s2, R.id.v2, R.id.d2), intArrayOf(R.id.r3, R.id.t3, R.id.s3, R.id.v3, R.id.d3)
)

fun listViews(c: android.content.Context, title: String, sub: String, btn: String, btnClick: android.app.PendingIntent?,
              rootClick: android.app.PendingIntent?, rows: List<WRow>, empty: String): android.widget.RemoteViews {
    val v = android.widget.RemoteViews(c.packageName, R.layout.widget_list)
    v.setTextViewText(R.id.wtitle, title); v.setTextViewText(R.id.wsub, sub)
    v.setTextViewText(R.id.wbtn, btn)
    v.setViewVisibility(R.id.wbtn, if (btn.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE)
    btnClick?.let { v.setOnClickPendingIntent(R.id.wbtn, it) }
    rootClick?.let { v.setOnClickPendingIntent(R.id.root, it) }
    wRows.forEachIndexed { i, (row, t, s, r, d) ->
        val x = rows.getOrNull(i)
        v.setViewVisibility(row, if (x == null) android.view.View.GONE else android.view.View.VISIBLE)
        if (x != null) {
            v.setTextViewText(t, x.title); v.setTextViewText(s, x.sub); v.setTextViewText(r, x.right)
            v.setViewVisibility(s, if (x.sub.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE)
            v.setViewVisibility(d, if (x.dot) android.view.View.VISIBLE else android.view.View.GONE)
            x.click?.let { v.setOnClickPendingIntent(row, it) }
        }
    }
    v.setTextViewText(R.id.wempty, empty)
    v.setViewVisibility(R.id.wempty, if (rows.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE)
    return v
}

fun widgetIds(c: android.content.Context, vararg types: Class<*>) = types.flatMap {
    android.appwidget.AppWidgetManager.getInstance(c).getAppWidgetIds(android.content.ComponentName(c, it)).toList()
}.toIntArray()

class SmsWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSmsWidgets(c)
}
class SmsWidgetWide : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSmsWidgets(c)
}
class SmsWidgetTall : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSmsWidgets(c)
}
class SmsWidgetBig : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSmsWidgets(c)
}

/** Okunmamışlar önce, sonra son sohbetler; satıra dokununca sohbet açılır. */
fun refreshSmsWidgets(c: Context) {
    Unread.refresh(c)
    val small = miniIds(c, SmsMiniWidget::class.java)
    val ids = widgetIds(c, SmsWidget::class.java, SmsWidgetWide::class.java, SmsWidgetTall::class.java, SmsWidgetBig::class.java)
    if (ids.isEmpty() && small.isEmpty()) return
    val threads = runCatching { loadThreads(c).filter { !isSpamThread(c, it) } }.getOrDefault(emptyList())
        .sortedWith(compareByDescending<Thread> { it.unread }.thenByDescending { it.date })
    val unread = threads.count { it.unread }
    fun openThread(t: Thread) = PendingIntent.getActivity(c, t.id.toInt(),
        Intent(c, MainActivity::class.java).putExtra("thread", t.id).putExtra("address", t.address)
            .setData(Uri.parse("mesajlar://t/${t.id}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val rows = threads.take(4).map { t ->
        WRow(nameFor(c, t.address) ?: t.address, t.snippet.replace("\n", " "), shortTime(t.date), t.unread, openThread(t))
    }
    val open = PendingIntent.getActivity(c, 3, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val compose = PendingIntent.getActivity(c, 4, Intent(c, MainActivity::class.java).putExtra("compose", true)
        .setData(Uri.parse("mesajlar://new")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    if (small.isNotEmpty()) mini(c, small, R.layout.w_mini,
        threads.firstOrNull()?.takeIf { it.unread }?.let { nameFor(c, it.address) ?: it.address } ?: "Mesajlar",
        if (unread > 0) "$unread yeni" else "Yeni yok", open, compose)
    if (ids.isNotEmpty()) android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids,
        listViews(c, "Mesajlar", if (unread > 0) "$unread okunmamış" else "Hepsi okundu", "+", compose, open, rows, "Mesaj yok."))
}

// ---- 2×1 widget ----

/** 2×1 widget'ın kimlikleri; ekranda yoksa boş. */
private fun miniIds(c: Context, cls: Class<*>) =
    android.appwidget.AppWidgetManager.getInstance(c).getAppWidgetIds(android.content.ComponentName(c, cls))

/** Üstte küçük etiket, altta büyük değer; [btn] varsa sağdaki yuvarlak düğme. */
private fun mini(c: Context, ids: IntArray, layout: Int, label: CharSequence, main: CharSequence,
                 open: android.app.PendingIntent?, btn: android.app.PendingIntent? = null) {
    val v = android.widget.RemoteViews(c.packageName, layout)
    v.setTextViewText(R.id.m_label, label); v.setTextViewText(R.id.m_main, main)
    open?.let { v.setOnClickPendingIntent(R.id.m_root, it) }
    btn?.let { v.setOnClickPendingIntent(R.id.m_btn, it) }
    android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids, v)
}
class SmsMiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSmsWidgets(c)
}
