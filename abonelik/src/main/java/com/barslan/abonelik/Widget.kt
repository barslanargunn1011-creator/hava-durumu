package com.barslan.abonelik

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate

/** Ana ekran aracı: aylık toplam + yaklaşan 3 ödeme. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = draw(c, m, ids)

    companion object {
        fun refresh(c: Context) {
            refreshMini(c)
            val m = AppWidgetManager.getInstance(c) ?: return
            val ids = m.getAppWidgetIds(ComponentName(c, Widget::class.java))
            if (ids.isNotEmpty()) draw(c, m, ids)
        }

        private fun draw(c: Context, m: AppWidgetManager, ids: IntArray) {
            val st = Store.settings(c)
            val subs = Store.subs(c).filter { it.active }
            val today = LocalDate.now()
            val total = subs.sumOf { st.toTry(it.monthly, it.currency) }
            val next = subs.mapNotNull { s -> s.nextDue(today)?.let { s to it } }.sortedBy { it.second }.take(3)
            val late = subs.sumOf { it.overdue(today).size }
            val rows = listOf(R.id.w1, R.id.w2, R.id.w3)
            val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            for (id in ids) {
                val v = RemoteViews(c.packageName, R.layout.widget)
                v.setTextViewText(R.id.wTotal, money(total))
                v.setTextViewText(R.id.wSub, if (late > 0) "$late geciken ödeme" else "Aylık toplam")
                rows.forEachIndexed { i, r ->
                    val p = next.getOrNull(i)
                    v.setTextViewText(r, p?.let { "${it.second.format(trShort)} · ${widgetAdi(it.first, subs)} · ${widgetTutar(it.first)}" } ?: "")
                }
                v.setOnClickPendingIntent(R.id.wRoot, open)
                m.updateAppWidget(id, v)
            }
        }
    }
}

/** Widget'ta görünen ad: "Doğalgaz · Başkentgaz" -> "Doğalgaz". Aynı türden iki fatura varsa ayırt edilsin diye şirketi yazar. */
private fun widgetAdi(s: Sub, hepsi: List<Sub>): String {
    fun tur(x: Sub) = if (x.bill) BILL_TYPES.firstOrNull { x.name == it || x.name.startsWith("$it · ") } else null
    val t = tur(s) ?: return s.name
    return if (hepsi.count { tur(it) == t } > 1) s.name.removePrefix("$t · ") else t
}

/** Yer dar: kuruş yoksa ",00" yazılmaz. */
private fun widgetTutar(s: Sub) = money(s.amount, s.currency).replace(",00", "")

// ---- 2×1 widget ----

/** 2×1 widget'ın kimlikleri; ekranda yoksa boş. */
private fun miniIds(c: Context, cls: Class<*>) =
    android.appwidget.AppWidgetManager.getInstance(c).getAppWidgetIds(android.content.ComponentName(c, cls))

class MiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = refreshMini(c)
    override fun onAppWidgetOptionsChanged(c: Context, m: android.appwidget.AppWidgetManager, id: Int, o: android.os.Bundle?) = refreshMini(c)
}

/** Kaydırmalı ödemeler; hiç ödeme yoksa aylık toplam görünür. */
fun refreshMini(c: Context) {
    val ids = miniIds(c, MiniWidget::class.java)
    if (ids.isEmpty()) return
    val st = Store.settings(c)
    val total = Store.subs(c).filter { it.active }.sumOf { st.toTry(it.monthly, it.currency) }
    val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val m = AppWidgetManager.getInstance(c)
    for (id in ids) {
        val v = RemoteViews(c.packageName, R.layout.w_mini)
        v.setTextViewText(R.id.m_label, "Aylık toplam"); v.setTextViewText(R.id.m_main, money(total))
        v.setEmptyView(R.id.stack, R.id.m_bos)
        v.setOnClickPendingIntent(R.id.m_bos, open)
        Kaydir.bagla(c, v, id, OdemeKartlari::class.java, open)
        m.updateAppWidget(id, v)
    }
    Kaydir.yenile(c, ids)
}

/** Kaydırdıkça bir sonraki ödeme. */
class OdemeKartlari : android.widget.RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : KaydirFactory(applicationContext) {
        private var kartlar = emptyList<Triple<String, String, String>>()
        override fun yukle(): Int {
            val today = LocalDate.now()
            val subs = Store.subs(c).filter { it.active }
            val late = subs.sumOf { it.overdue(today).size }
            kartlar = subs.mapNotNull { s -> s.nextDue(today)?.let { s to it } }.sortedBy { it.second }.take(8).mapIndexed { i, (s, d) ->
                val label = when {
                    i == 0 && late > 0 -> "$late geciken ödeme"
                    d == today -> "Bugün ödenecek"
                    i == 0 -> "Sıradaki · ${d.format(trShort)}"
                    else -> d.format(trShort)
                }
                Triple(label, widgetAdi(s, subs), widgetTutar(s))
            }
            return kartlar.size
        }
        override fun kart(i: Int) = RemoteViews(c.packageName, R.layout.w_kart_odeme).apply {
            setTextViewText(R.id.k_label, kartlar[i].first); setTextViewText(R.id.k_main, kartlar[i].second)
            setTextViewText(R.id.k_tutar, kartlar[i].third)
            setImageViewBitmap(R.id.dots, Kaydir.noktalar(c, kartlar.size, i, 0xFF16192B.toInt()))
            setOnClickFillInIntent(R.id.k_root, Intent())
        }
    }
}
