package com.barslan.telefon

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CallLog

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

class PhoneWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshPhoneWidgets(c)
}
class PhoneWidgetWide : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshPhoneWidgets(c)
}
class PhoneWidgetTall : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshPhoneWidgets(c)
}
class PhoneWidgetBig : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: android.content.Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshPhoneWidgets(c)
}

/** Favoriler önce, sonra son aranan / arayan farklı numaralar; satıra dokununca doğrudan arar. */
fun refreshPhoneWidgets(c: Context) {
    val ids = widgetIds(c, PhoneWidget::class.java, PhoneWidgetWide::class.java, PhoneWidgetTall::class.java, PhoneWidgetBig::class.java)
    val small = miniIds(c, PhoneMiniWidget::class.java)
    if (ids.isEmpty() && small.isEmpty()) return
    fun dial(n: String) = PendingIntent.getActivity(c, n.hashCode(), Intent(Intent.ACTION_CALL, Uri.fromParts("tel", n, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun key(n: String) = n.filter(Char::isDigit).takeLast(10)
    val favs = runCatching { loadContacts(c).filter { it.starred && it.number.isNotBlank() } }.getOrDefault(emptyList())
    val rows = mutableListOf<WRow>(); val used = HashSet<String>()
    favs.forEach { if (used.add(key(it.number))) rows += WRow(it.name, "★ Favori", "", false, dial(it.number)) }
    val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale("tr"))
    runCatching { loadCalls(c) }.getOrDefault(emptyList()).forEach { e ->
        if (e.number.isNotBlank() && used.add(key(e.number))) {
            val kind = when (e.type) { CallLog.Calls.OUTGOING_TYPE -> "Giden"; CallLog.Calls.INCOMING_TYPE -> "Gelen"; else -> "Cevapsız" }
            rows += WRow(e.name.ifBlank { e.number }, kind, time.format(java.util.Date(e.date)),
                e.type == CallLog.Calls.MISSED_TYPE, dial(e.number))
        }
    }
    val open = PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val pad = PendingIntent.getActivity(c, 8, Intent(Intent.ACTION_DIAL).setPackage(c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val missed = runCatching { loadCalls(c) }.getOrDefault(emptyList()).count { it.type == CallLog.Calls.MISSED_TYPE && android.text.format.DateUtils.isToday(it.date) }
    if (small.isNotEmpty()) mini(c, small, R.layout.w_mini, "Cevapsız · bugün", if (missed > 0) "$missed arama" else "Yok", open, pad)
    if (ids.isNotEmpty()) android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(ids,
        listViews(c, "Telefon", if (missed > 0) "Bugün $missed cevapsız" else "Dokun ve ara", "#", pad, open, rows.take(4), "Henüz arama yok."))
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
class PhoneMiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshPhoneWidgets(c)
}
