package com.barslan.kulaklik

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import androidx.core.content.IntentCompat
import kotlin.math.min

/** Son bilinen kulaklık pili; widget bunu gösterir. -1 = bilinmiyor */
object Last {
    private fun p(c: Context) = c.getSharedPreferences("kulaklik_w", Context.MODE_PRIVATE)
    data class State(val name: String, val connected: Boolean, val left: Int, val right: Int, val case: Int, val single: Int,
                     val chL: Boolean, val chR: Boolean, val chCase: Boolean, val at: Long)

    fun get(c: Context) = p(c).let {
        State(it.getString("name", "") ?: "", it.getBoolean("conn", false), it.getInt("l", -1), it.getInt("r", -1), it.getInt("c", -1),
            it.getInt("s", -1), it.getBoolean("chl", false), it.getBoolean("chr", false), it.getBoolean("chc", false), it.getLong("at", 0))
    }

    fun pods(c: Context, name: String, x: ApplePods.Pods) {
        p(c).edit().putString("name", name).putBoolean("conn", true).putInt("l", x.left).putInt("r", x.right).putInt("c", x.case)
            .putBoolean("chl", x.chL).putBoolean("chr", x.chR).putBoolean("chc", x.chCase).putLong("at", System.currentTimeMillis()).apply()
        BatteryWidget.update(c)
    }

    fun single(c: Context, name: String, v: Int) {
        val e = p(c).edit().putString("name", name).putBoolean("conn", true).putInt("s", v).putLong("at", System.currentTimeMillis())
        if (get(c).name != name) e.putInt("l", -1).putInt("r", -1).putInt("c", -1)
        e.apply(); BatteryWidget.update(c)
    }

    fun connected(c: Context, name: String) {
        val e = p(c).edit().putBoolean("conn", true).putString("name", name)
        if (get(c).name != name) e.putInt("l", -1).putInt("r", -1).putInt("c", -1).putInt("s", -1)
        e.apply(); BatteryWidget.update(c)
    }

    fun disconnected(c: Context) { p(c).edit().putBoolean("conn", false).apply(); BatteryWidget.update(c) }
}

class BatteryWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = update(c)
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle?) = update(c)

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        if (i.action == REFRESH) refresh(c, goAsync())
    }

    companion object {
        const val REFRESH = "com.barslan.kulaklik.WIDGET_REFRESH"

        fun update(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, BatteryWidget::class.java))
            val dp = c.resources.displayMetrics.density
            for (id in ids) {
                val o = m.getAppWidgetOptions(id)
                val wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160).coerceAtLeast(100)
                val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(100)
                val scale = (dp * 1.5f).coerceAtMost(3f)
                val v = RemoteViews(c.packageName, R.layout.w_battery)
                v.setImageViewBitmap(R.id.img, draw(c, (wDp * scale).toInt(), (hDp * scale).toInt(), scale))
                val pi = PendingIntent.getBroadcast(c, 1, Intent(c, BatteryWidget::class.java).setAction(REFRESH),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                v.setOnClickPendingIntent(R.id.root, pi)
                runCatching { m.updateAppWidget(id, v) }
            }
        }

        /** Dokununca: bağlı kayıtlı kulaklığın pilini yeniden oku (en çok ~10 sn). */
        fun refresh(c: Context, pending: BroadcastReceiver.PendingResult) {
            val h = Handler(Looper.getMainLooper())
            var done = false
            val stops = ArrayList<() -> Unit>()
            val end = { if (!done) { done = true; stops.forEach { runCatching { it() } }; update(c); pending.finish() } }
            update(c)
            val dev = if (Bt.hasConnect(c)) Store.all(c).mapNotNull { s -> Bt.device(c, s.address)?.let { s to it } }.firstOrNull { Bt.connected(it.second) } else null
            if (dev == null) { Last.disconnected(c); end(); return }
            val (s, d) = dev
            Last.connected(c, s.name)
            Bt.battery(d).let { if (it >= 0) Last.single(c, s.name, it) }
            when (s.style) {
                2 -> if (Bt.hasScan(c)) { val a = ApplePods(c) { p -> h.post { Last.pods(c, s.name, p); end() } }; a.start(); stops.add { a.stop() } }
                3 -> { val hw = HuaweiBuds(d, onPods = { p -> h.post { Last.pods(c, s.name, p); end() } }); hw.start(); stops.add { hw.stop() } }
            }
            h.postDelayed({ end() }, if (s.style == 2 || s.style == 3) 9000 else 1500)
        }

        private fun phone(c: Context): Pair<Int, Boolean> {
            val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val l = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1; val s = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val st = i?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
            return (if (l >= 0) l * 100 / s else -1) to (st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL)
        }

        private data class Item(val label: String, val level: Int, val charging: Boolean, val icon: String)

        private fun draw(c: Context, w: Int, hgt: Int, s: Float): Bitmap {
            val dark = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val ink = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
            val muted = 0xFF8E8E93.toInt()
            val track = if (dark) 0x33FFFFFF else 0x1F000000
            val b = Bitmap.createBitmap(w.coerceAtLeast(10), hgt.coerceAtLeast(10), Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            val st = Last.get(c)
            val (pl, pch) = phone(c)
            val items = ArrayList<Item>()
            items.add(Item("Telefon", pl, pch, "📱"))
            if (st.connected) {
                if (st.left >= 0 || st.right >= 0) {
                    items.add(Item("Sol", st.left, st.chL, "L")); items.add(Item("Sağ", st.right, st.chR, "R"))
                    if (st.case >= 0) items.add(Item("Kutu", st.case, st.chCase, "▭"))
                } else items.add(Item(st.name.ifBlank { "Kulaklık" }, st.single, false, "🎧"))
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val wide = w > hgt * 1.5f
            val pad = 14 * s
            // Başlık
            p.color = muted; p.textSize = 11 * s; p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            val title = if (st.connected) st.name.ifBlank { "Kulaklık" } else "Kulaklık bağlı değil"
            p.textAlign = Paint.Align.LEFT
            cv.drawText(fit(p, title.uppercase(java.util.Locale("tr")), w - pad * 2), pad, pad + 10 * s, p)
            val top = pad + 20 * s
            val n = items.size
            val cols = if (wide) n else if (n <= 2) n else 2
            val rows = (n + cols - 1) / cols
            val cellW = (w - pad * 2) / cols; val cellH = (hgt - top - pad * 0.6f) / rows
            items.forEachIndexed { k, it ->
                val col = k % cols; val row = k / cols
                val cx = pad + cellW * col + cellW / 2
                val labelH = if (wide || rows == 1) 30 * s else 0f
                val r = (min(cellW, cellH - labelH) / 2 - 6 * s).coerceAtLeast(10 * s)
                val cy = top + cellH * row + (cellH - labelH) / 2
                val sw = r * 0.2f
                p.style = Paint.Style.STROKE; p.strokeWidth = sw; p.strokeCap = Paint.Cap.ROUND
                p.color = track; cv.drawCircle(cx, cy, r - sw / 2, p)
                val color = when { it.level < 0 -> muted; it.charging -> 0xFF30D158.toInt(); it.level <= 20 -> 0xFFFF453A.toInt(); else -> 0xFF30D158.toInt() }
                p.color = color
                if (it.level > 0) cv.drawArc(RectF(cx - r + sw / 2, cy - r + sw / 2, cx + r - sw / 2, cy + r - sw / 2), -90f, 3.6f * it.level, false, p)
                p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER
                p.color = ink; p.textSize = r * 0.62f; p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                cv.drawText(if (it.icon.length <= 1) it.icon else it.icon, cx, cy + p.textSize * 0.36f, p)
                if (it.charging) { p.color = 0xFF30D158.toInt(); p.textSize = r * 0.42f; cv.drawText("⚡", cx + r * 0.72f, cy - r * 0.55f, p) }
                if (labelH > 0) {
                    p.color = ink; p.textSize = 15 * s; p.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    cv.drawText(if (it.level >= 0) "%${it.level}" else "—", cx, cy + r + 18 * s, p)
                } else {
                    // küçük boyutta yüzde halkanın altına sığmaz; simgenin altına yaz
                    p.color = muted; p.textSize = r * 0.3f
                    cv.drawText(if (it.level >= 0) "%${it.level}" else "—", cx, cy + r * 0.62f, p)
                }
            }
            return b
        }

        private fun fit(p: Paint, s: String, w: Float): String {
            if (p.measureText(s) <= w) return s
            var t = s; while (t.length > 1 && p.measureText("$t…") > w) t = t.dropLast(1); return "$t…"
        }
    }
}

/** Kulaklık ayrılınca widget'ı güncelle. */
class DisconnectReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val d = IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        if (Store.get(c, d.address) != null) Last.disconnected(c)
    }
}
