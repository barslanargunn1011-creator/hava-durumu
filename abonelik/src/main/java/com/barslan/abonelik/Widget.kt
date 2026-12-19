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
                    v.setTextViewText(r, p?.let { "${it.second.format(trShort)} · ${it.first.name} · ${money(it.first.amount, it.first.currency)}" } ?: "")
                }
                v.setOnClickPendingIntent(R.id.wRoot, open)
                m.updateAppWidget(id, v)
            }
        }
    }
}
