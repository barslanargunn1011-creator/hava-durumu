package com.barslan.sistem

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs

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

class SysWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSysWidgets(c)
}
class SysWidgetWide : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSysWidgets(c)
}
class SysWidgetTall : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSysWidgets(c)
}
class SysWidgetBig : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSysWidgets(c)
}

/** Pil, RAM, depolama ve çalışma süresi (en geç 30 dakikada bir ve uygulama açılınca yenilenir). */
fun refreshSysWidgets(c: Context) {
    val ids = widgetIds(c, SysWidget::class.java, SysWidgetWide::class.java, SysWidgetTall::class.java, SysWidgetBig::class.java)
    val small = miniIds(c, SysMiniWidget::class.java)
    if (ids.isEmpty() && small.isEmpty()) return
    val b = readBattery(c)
    val mi = ActivityManager.MemoryInfo(); c.getSystemService(ActivityManager::class.java)?.getMemoryInfo(mi)
    val st = StatFs(Environment.getDataDirectory().path)
    val used = st.totalBytes - st.availableBytes
    val open = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val rows = listOf(
        WRow("Pil", "", "%${b.level}", b.level <= 20),
        WRow("RAM", "${gb(mi.totalMem - mi.availMem)} / ${gb(mi.totalMem)}", if (mi.totalMem > 0) "%${(mi.totalMem - mi.availMem) * 100 / mi.totalMem}" else ""),
        WRow("Depolama", "${gb(used)} / ${gb(st.totalBytes)}", "%${used * 100 / st.totalBytes}"),
        WRow("Açık kalma", uptime(), "")
    )
    val now = java.text.SimpleDateFormat("HH:mm", java.util.Locale("tr")).format(java.util.Date())
    if (small.isNotEmpty()) mini(c, small, R.layout.w_mini, "RAM ${rows[1].right} · Disk ${rows[2].right}", "Pil ${rows[0].right}", open)
    if (ids.isNotEmpty()) android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids,
        listViews(c, "Sistem", "Güncellendi $now", "↻", open, open, rows, ""))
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
class SysMiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshSysWidgets(c)
}
