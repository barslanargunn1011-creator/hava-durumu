package com.barslan.kulaklik

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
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

open class BatteryWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = update(c)
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle?) = update(c)

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        if (i.action == REFRESH) refresh(c, goAsync())
    }

    companion object {
        const val REFRESH = "com.barslan.kulaklik.WIDGET_REFRESH"
        private val SIZES = listOf(BatteryWidget::class.java, BatteryWidget1x1::class.java, BatteryWidget2x1::class.java,
            BatteryWidget2x3::class.java, BatteryWidget3x2::class.java, BatteryWidget4x1::class.java,
            BatteryWidget4x2::class.java, BatteryWidget4x4::class.java)

        fun update(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = SIZES.flatMap { m.getAppWidgetIds(ComponentName(c, it)).toList() }
            for (id in ids) {
                val o = m.getAppWidgetOptions(id)
                val wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160).coerceAtLeast(100)
                val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(100) - 18 // alttaki 18 dp widget adına ayrılır
                val v = RemoteViews(c.packageName, R.layout.w_battery)
                v.setImageViewBitmap(R.id.img, draw(c, wDp, hDp))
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

        /** Açılır penceredeki kartın aynısını (son kare) widget boyutuna çizer. */
        private fun draw(c: Context, wDp: Int, hDp: Int): Bitmap {
            val d = c.resources.displayMetrics.density
            val st = Last.get(c)
            val v = PodsView(c)
            v.widget = true
            v.name = st.name.ifBlank { "Kulaklık" }
            v.subtitle = if (st.connected) "Bağlı" else "Bağlı değil"
            v.kind = Store.all(c).firstOrNull { it.name == st.name }?.style ?: Bt.guessStyle(st.name)
            if (st.left >= 0 || st.right >= 0) v.setPods(ApplePods.Pods(st.left, st.right, st.case, st.chL, st.chR, st.chCase))
            v.single = st.single
            // Boyuta göre düzen: 1×1 mini halka, 1 satır yükseklikte tek sıra, diğerleri tam kart
            val aspect = wDp.toFloat() / hDp
            v.mode = when { wDp < 130 && hDp < 112 -> 2; hDp < 132 -> 1; else -> 0 }
            val base = if (v.mode == 0) 330f else 150f
            val cardW = maxOf(if (v.mode == 2) 150f else 250f, base * aspect)
            val cardH = cardW / aspect
            v.cardHdp = cardH
            v.layout(0, 0, ((cardW + 20) * d).toInt(), ((cardH + 36) * d).toInt())
            val bw = (wDp * d).toInt().coerceAtLeast(10); val bh = (hDp * d).toInt().coerceAtLeast(10)
            val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            val k = min(bw / (cardW * d), bh / (cardH * d))
            cv.translate((bw - cardW * d * k) / 2, (bh - cardH * d * k) / 2)
            cv.scale(k, k)
            cv.translate(-10 * d, -22 * d)
            v.draw(cv)
            return b
        }
    }
}

// HyperOS widget seçicide her boyut ayrı görünsün diye (sütun × satır)
class BatteryWidget1x1 : BatteryWidget()
class BatteryWidget2x1 : BatteryWidget()
class BatteryWidget2x3 : BatteryWidget()
class BatteryWidget3x2 : BatteryWidget()
class BatteryWidget4x1 : BatteryWidget()
class BatteryWidget4x2 : BatteryWidget()
class BatteryWidget4x4 : BatteryWidget()

/** Kulaklık ayrılınca widget'ı güncelle. */
class DisconnectReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val d = IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        if (Store.get(c, d.address) != null) Last.disconnected(c)
    }
}
