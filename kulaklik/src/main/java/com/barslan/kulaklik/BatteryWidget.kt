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
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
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
            val rings = m.getAppWidgetIds(ComponentName(c, BatteryWidget2x1::class.java)).toSet()
            val bars = m.getAppWidgetIds(ComponentName(c, BatteryWidget::class.java)).toSet()
            for (id in ids) {
                val o = m.getAppWidgetOptions(id)
                val wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160).coerceAtLeast(100)
                val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(100) - 35 // alttaki 35 dp widget adına ayrılır
                val v = RemoteViews(c.packageName, R.layout.w_battery)
                // Büyütülürse ikisi de tam karta döner
                v.setImageViewBitmap(R.id.img, when {
                    id in rings && hDp < 115 -> drawRings(c, wDp, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 90) - 35)
                    id in bars && hDp in 115..260 && wDp < 230 -> drawBars(c, wDp, hDp)
                    else -> draw(c, wDp, hDp)
                })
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

        private const val INK = 0xFF1C1C1E.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()
        private val BOLD get() = Typeface.create("sans-serif", Typeface.BOLD)
        private val MEDIUM get() = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        private fun levelColor(level: Int, charging: Boolean) = when {
            charging -> 0xFF34C759; level <= 15 -> 0xFFFF3B30; level <= 30 -> 0xFFFFCC00; else -> 0xFF34C759
        }.toInt()
        private fun percent(level: Int, charging: Boolean) = if (level < 0) "–" else (if (charging) "⚡" else "") + "%$level"

        /** Tek kulaklık resmi; [size] kenarlı kareye, [right] ise aynalı. */
        private fun bud(cv: Canvas, p: Paint, cx: Float, cy: Float, size: Float, color: Int, right: Boolean) {
            val k = size / 24f
            cv.save(); cv.translate(cx, cy); cv.scale(if (right) -k else k, k); cv.translate(-10.5f, -11.5f)
            p.style = Paint.Style.FILL
            p.color = 0xFF8E8E93.toInt(); cv.drawOval(RectF(2f, 5.2f, 7.2f, 12f), p)
            p.color = color
            cv.drawOval(RectF(5f, 2.2f, 17f, 13.8f), p)
            cv.drawRoundRect(RectF(12f, 5f, 17.2f, 21.5f), 2.6f, 2.6f, p)
            cv.restore()
        }

        /** Şarj kutusu resmi. */
        private fun case(cv: Canvas, p: Paint, cx: Float, cy: Float, size: Float, color: Int, line: Int) {
            val k = size / 24f
            cv.save(); cv.translate(cx, cy); cv.scale(k, k); cv.translate(-12f, -12f)
            p.style = Paint.Style.FILL
            p.color = color; cv.drawRoundRect(RectF(2f, 4.5f, 22f, 20f), 6.5f, 6.5f, p)
            p.color = line; cv.drawRect(2f, 10f, 22f, 11.3f, p); cv.drawCircle(12f, 14.2f, 1.2f, p)
            cv.restore()
        }

        private fun text(cv: Canvas, p: Paint, t: String, x: Float, y: Float, size: Float, color: Int, face: Typeface, align: Paint.Align, max: Float = 0f) {
            p.style = Paint.Style.FILL; p.typeface = face; p.textSize = size; p.textAlign = align; p.color = color
            val n = if (max > 0) p.breakText(t, true, max, null) else t.length
            cv.drawText(if (n < t.length) t.take((n - 1).coerceAtLeast(1)) + "…" else t, x, y, p)
        }

        /** Adı kısaltmadan yazar: sığmazsa önce harfleri küçültür, çok uzunsa biraz da daraltır. */
        private fun fullName(cv: Canvas, p: Paint, t: String, x: Float, y: Float, size: Float, color: Int, face: Typeface, align: Paint.Align, max: Float) {
            p.typeface = face; p.textSize = size
            val fit = max / p.measureText(t).coerceAtLeast(1f)
            val s = if (fit >= 1f) size else (size * fit).coerceAtLeast(size * 0.68f)
            p.textSize = s; p.textScaleX = (max / p.measureText(t).coerceAtLeast(1f)).coerceAtMost(1f)
            text(cv, p, t, x, y - (size - s) * 0.35f, s, color, face, align)
            p.textScaleX = 1f
        }

        /** Bağlı değilken son bilinen değerler soluk görünsün diye içerik ayrı katmana çizilir. */
        private inline fun faded(cv: Canvas, st: Last.State, w: Float, h: Float, body: () -> Unit) {
            val n = cv.saveLayerAlpha(0f, 0f, w, h, if (st.connected) 255 else 115)
            body(); cv.restoreToCount(n)
        }

        private fun onlySingle(st: Last.State) = st.left < 0 && st.right < 0 && st.case < 0 && st.single >= 0

        /** 2×1: koyu kartta üstte kulaklığın adı, altında kulaklık ve kutu resimli üç pil halkası; tek pilli kulaklıkta halka ve ad. */
        private fun drawRings(c: Context, wDp: Int, hRaw: Int): Bitmap {
            val d = c.resources.displayMetrics.density
            val hDp = hRaw.coerceAtLeast(50)
            val b = Bitmap.createBitmap((wDp * d).toInt(), (hDp * d).toInt(), Bitmap.Config.ARGB_8888)
            val cv = Canvas(b); cv.scale(d, d)
            val w = wDp.toFloat(); val h = hDp.toFloat()
            val st = Last.get(c)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = INK; cv.drawRoundRect(RectF(0f, 0f, w, h), 24f, 24f, p)
            val k = min(w / 138f, h / 57f).coerceIn(0.7f, 1.4f)
            val name = st.name.ifBlank { "Kulaklık" }
            fun ring(x: Float, y: Float, level: Int, charging: Boolean, rad: Float, line: Float) {
                p.style = Paint.Style.STROKE; p.strokeWidth = line; p.strokeCap = Paint.Cap.ROUND
                p.color = 0xFF48484A.toInt(); cv.drawCircle(x, y, rad, p)
                if (level > 0) {
                    p.color = levelColor(level, charging)
                    cv.drawArc(RectF(x - rad, y - rad, x + rad, y + rad), -90f, 3.6f * level.coerceAtMost(100), false, p)
                }
                p.style = Paint.Style.FILL
            }
            faded(cv, st, w, h) {
                if (onlySingle(st)) {
                    val rad = 14f * k; val x = 14f * k + rad; val tx = x + rad + 11f * k
                    ring(x, h / 2, st.single, false, rad, 3.4f * k)
                    bud(cv, p, x, h / 2, 15f * k, WHITE, false)
                    text(cv, p, "%${st.single}", tx, h / 2 + 1f * k, 18f * k, WHITE, BOLD, Paint.Align.LEFT)
                    fullName(cv, p, name, tx, h / 2 + 15f * k, 10.5f * k, 0xFFA0A0A8.toInt(), MEDIUM, Paint.Align.LEFT, w - tx - 10f)
                } else {
                    val top = (h - 57f * k) / 2
                    fullName(cv, p, name, w / 2, top + 13.2f * k, 10.5f * k, WHITE, BOLD, Paint.Align.CENTER, w - 24f)
                    listOf(st.left to st.chL, st.right to st.chR, st.case to st.chCase).forEachIndexed { i, (level, charging) ->
                        val x = w / 2 + (i - 1) * w * 0.29f; val y = top + 28.7f * k
                        ring(x, y, level, charging, 9.6f * k, 2.7f * k)
                        if (i == 2) case(cv, p, x, y, 10.5f * k, WHITE, INK) else bud(cv, p, x, y, 10.5f * k, WHITE, i == 1)
                        text(cv, p, percent(level, charging), x, top + 51.5f * k, 9.5f * k, WHITE, BOLD, Paint.Align.CENTER)
                    }
                }
            }
            return b
        }

        /** 2×2: açık kartta kulaklık resmi, altında Sol, Sağ ve Kutu için pil çubukları. */
        private fun drawBars(c: Context, wDp: Int, hDp: Int): Bitmap {
            val d = c.resources.displayMetrics.density
            val b = Bitmap.createBitmap((wDp * d).toInt(), (hDp * d).toInt(), Bitmap.Config.ARGB_8888)
            val cv = Canvas(b); cv.scale(d, d)
            val w = wDp.toFloat(); val h = hDp.toFloat()
            val st = Last.get(c)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = 0xFFF4F6FA.toInt(); cv.drawRoundRect(RectF(0f, 0f, w, h), 26f, 26f, p)
            val k = min(w / 138f, h / 170f).coerceIn(0.6f, 1.5f)
            val top = (h - 170f * k) / 2; val x0 = 14f * k; val x1 = w - 14f * k
            faded(cv, st, w, h) {
                bud(cv, p, w / 2 - 19f * k, top + 42f * k, 58f * k, INK, false)
                bud(cv, p, w / 2 + 19f * k, top + 42f * k, 58f * k, INK, true)
                val rows = if (onlySingle(st)) listOf(Triple("Pil", st.single, false))
                    else listOf(Triple("Sol", st.left, st.chL), Triple("Sağ", st.right, st.chR), Triple("Kutu", st.case, st.chCase))
                rows.forEachIndexed { i, (label, level, charging) ->
                    val y = top + (86f + (if (rows.size == 1) 1 else i) * 26f) * k
                    text(cv, p, label, x0, y + 9f * k, 11f * k, 0xFF000000.toInt(), MEDIUM, Paint.Align.LEFT)
                    text(cv, p, percent(level, charging), x1, y + 9f * k, 11f * k, 0xFF000000.toInt(), BOLD, Paint.Align.RIGHT)
                    val bar = RectF(x0, y + 13.5f * k, x1, y + 19.5f * k)
                    p.color = 0xFFD9DCE3.toInt(); cv.drawRoundRect(bar, 3f * k, 3f * k, p)
                    if (level > 0) {
                        p.color = levelColor(level, charging)
                        bar.right = x0 + ((x1 - x0) * level.coerceAtMost(100) / 100f).coerceAtLeast(6f * k)
                        cv.drawRoundRect(bar, 3f * k, 3f * k, p)
                    }
                }
            }
            return b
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
            v.mode = when { wDp < 130 && hDp < 95 -> 2; hDp < 115 -> 1; else -> 0 }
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
