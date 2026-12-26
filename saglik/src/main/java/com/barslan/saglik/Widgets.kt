package com.barslan.saglik

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import java.time.LocalDate
import java.util.Locale

/** Sağlık widget'ları: adım (kare, geniş, ince), su ve adım + su birlikte. */
object Widgets {
    private val TR = Locale("tr")
    private const val PINK = 0xFFFF2D55.toInt()
    private const val BLUE = 0xFF0A84FF.toInt()

    private fun ids(c: Context, vararg k: Class<*>) = k.flatMap {
        AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, it)).toList()
    }.toIntArray()

    private fun open(c: Context) = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun addCup(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(c, WaterAddReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Tek halka (renk) ya da iç içe iki halka. */
    fun ring(frac: Float, color: Int, inner: Pair<Float, Int>? = null): Bitmap {
        val n = 300; val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val cv = Canvas(b)
        val sw = if (inner != null) 24f else 26f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND }
        fun arc(r: RectF, f: Float, col: Int) {
            p.color = (col and 0x00FFFFFF) or 0x33000000; cv.drawArc(r, 0f, 360f, false, p)
            p.color = col; cv.drawArc(r, -90f, 360f * f.coerceIn(0f, 1f), false, p)
            if (f > 1f) { p.color = 0xFFFF9F0A.toInt(); cv.drawArc(r, -90f, 360f * (f - 1f).coerceIn(0f, 1f), false, p) }
        }
        arc(RectF(sw, sw, n - sw, n - sw), frac, color)
        inner?.let { (f, col) -> val o = sw * 2.4f; arc(RectF(o, o, n - o, n - o), f, col) }
        return b
    }

    /** [frac] kadar dolu su bardağı (28×38 oranında). */
    private fun glass(frac: Float): Bitmap {
        val k = 6f; val b = Bitmap.createBitmap((28 * k).toInt(), (38 * k).toInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); cv.scale(k, k)
        val cup = android.graphics.Path().apply {
            moveTo(1f, 1f); lineTo(4.5f, 34f); quadTo(4.8f, 37f, 7.5f, 37f); lineTo(20.5f, 37f); quadTo(23.2f, 37f, 23.5f, 34f); lineTo(27f, 1f); close()
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0x339FB4CC; cv.drawPath(cup, p)
        if (frac > 0f) {
            val y = 37f - 32f * frac.coerceIn(0f, 1f)
            val water = android.graphics.Path().apply {
                moveTo(0f, y); quadTo(7f, y - 2f, 14f, y); quadTo(21f, y + 2f, 28f, y); lineTo(28f, 38f); lineTo(0f, 38f); close()
                op(cup, android.graphics.Path.Op.INTERSECT)
            }
            p.color = 0xFF0A84FF.toInt(); cv.drawPath(water, p)
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f; p.strokeJoin = Paint.Join.ROUND; p.color = 0xFF9FB4CC.toInt()
        cv.drawPath(cup, p)
        return b
    }

    private fun bar(frac: Float): Bitmap {
        val w = 600; val h = 20; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0x33FF2D55; cv.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 10f, 10f, p)
        p.color = PINK; cv.drawRoundRect(RectF(0f, 0f, w * frac.coerceIn(0.02f, 1f), h.toFloat()), 10f, 10f, p)
        return b
    }

    /** Son 7 günün adım çubukları; bugün koyu. */
    private fun week(c: Context): Bitmap {
        val days = Steps.days(c); val today = LocalDate.now(); val goal = Steps.goal(c)
        val vals = (6 downTo 0).map { days[today.minusDays(it.toLong())] ?: 0 }
        val max = maxOf(vals.maxOrNull() ?: 0, goal).toFloat()
        val w = 700; val h = 240; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val slot = w / 7f; val bw = slot * 0.55f
        vals.forEachIndexed { i, v ->
            val x = i * slot + (slot - bw) / 2; val bh = (v / max * (h - 10)).coerceAtLeast(8f)
            p.color = if (i == 6) PINK else if (v >= goal) 0xFFFF6B88.toInt() else 0x55FF2D55
            cv.drawRoundRect(RectF(x, h - bh, x + bw, h.toFloat()), 10f, 10f, p)
        }
        // Hedef çizgisi
        p.color = 0x55888888; p.strokeWidth = 3f
        val gy = h - goal / max * (h - 10); cv.drawLine(0f, gy, w.toFloat(), gy, p)
        return b
    }

    fun refresh(c: Context) {
        val m = AppWidgetManager.getInstance(c)
        val steps = Steps.today(c); val goal = Steps.goal(c)
        val frac = steps.toFloat() / goal
        val stepsTxt = String.format(TR, "%,d", steps)
        val sub = String.format(TR, "%.1f km · %d kcal", Steps.km(c, steps), Steps.kcal(c, steps).toInt())
        val cups = Water.today(c); val wgoal = Water.goal(c)
        val wfrac = cups.toFloat() / wgoal

        // Kare adım (eski widget)
        ids(c, StepsWidget::class.java).takeIf { it.isNotEmpty() }?.let { i ->
            val v = RemoteViews(c.packageName, R.layout.w_steps)
            v.setImageViewBitmap(R.id.ring, ring(frac, PINK)); v.setTextViewText(R.id.steps, stepsTxt); v.setTextViewText(R.id.sub, sub)
            v.setOnClickPendingIntent(R.id.root, open(c)); m.updateAppWidget(i, v)
        }
        // Küçük adım (2×1)
        ids(c, StepsMiniWidget::class.java).takeIf { it.isNotEmpty() }?.let { i ->
            val v = RemoteViews(c.packageName, R.layout.w_steps_mini)
            v.setTextViewText(R.id.steps, stepsTxt)
            v.setTextViewText(R.id.sub, String.format(TR, "adım · %.1f km", Steps.km(c, steps)))
            v.setOnClickPendingIntent(R.id.root, open(c)); m.updateAppWidget(i, v)
        }
        // Geniş adım: halka + bilgi + 7 gün
        ids(c, StepsWideWidget::class.java, StepsMidWidget::class.java).takeIf { it.isNotEmpty() }?.let { i ->
            val v = RemoteViews(c.packageName, R.layout.w_steps_wide)
            v.setImageViewBitmap(R.id.ring, ring(frac, PINK)); v.setTextViewText(R.id.steps, stepsTxt)
            v.setTextViewText(R.id.title, "Bugün · %${(frac * 100).toInt()}")
            v.setTextViewText(R.id.sub, "$sub\nHedef ${String.format(TR, "%,d", goal)}")
            v.setImageViewBitmap(R.id.bars, week(c)); v.setOnClickPendingIntent(R.id.root, open(c)); m.updateAppWidget(i, v)
        }
        // İnce adım çubuğu
        ids(c, StepsBarWidget::class.java).takeIf { it.isNotEmpty() }?.let { i ->
            val v = RemoteViews(c.packageName, R.layout.w_steps_bar)
            v.setTextViewText(R.id.steps, stepsTxt); v.setTextViewText(R.id.pct, "%${(frac * 100).toInt()}")
            v.setImageViewBitmap(R.id.bar, bar(frac)); v.setTextViewText(R.id.sub, sub)
            v.setOnClickPendingIntent(R.id.root, open(c)); m.updateAppWidget(i, v)
        }
        // Küçük su (2×1)
        ids(c, WaterMiniWidget::class.java).takeIf { it.isNotEmpty() }?.let { i ->
            val v = RemoteViews(c.packageName, R.layout.w_water_mini)
            v.setImageViewBitmap(R.id.m_bardak, glass(wfrac))
            v.setTextViewText(R.id.m_label, String.format(TR, "%.2f L", cups * 0.25)); v.setTextViewText(R.id.m_main, "$cups/$wgoal")
            v.setOnClickPendingIntent(R.id.m_root, open(c)); v.setOnClickPendingIntent(R.id.m_btn, addCup(c)); m.updateAppWidget(i, v)
        }
        // Su
        ids(c, WaterWidget::class.java).takeIf { it.isNotEmpty() }?.let { i ->
            val v = RemoteViews(c.packageName, R.layout.w_water)
            v.setImageViewBitmap(R.id.wring, ring(wfrac, BLUE)); v.setTextViewText(R.id.cups, "$cups/$wgoal")
            v.setTextViewText(R.id.cupsub, String.format(TR, "%.2f L", cups * 0.25))
            v.setOnClickPendingIntent(R.id.root, open(c)); v.setOnClickPendingIntent(R.id.add, addCup(c)); m.updateAppWidget(i, v)
        }
        // Adım + su yan yana
        ids(c, ComboWidget::class.java, ComboMidWidget::class.java).takeIf { it.isNotEmpty() }?.let { i ->
            val v = RemoteViews(c.packageName, R.layout.w_combo)
            v.setImageViewBitmap(R.id.ring, ring(frac, PINK)); v.setTextViewText(R.id.steps, stepsTxt); v.setTextViewText(R.id.sub, sub)
            v.setImageViewBitmap(R.id.wring, ring(wfrac, BLUE)); v.setTextViewText(R.id.cups, "$cups/$wgoal")
            v.setTextViewText(R.id.cupsub, "bardak su")
            v.setOnClickPendingIntent(R.id.root, open(c)); v.setOnClickPendingIntent(R.id.add, addCup(c)); m.updateAppWidget(i, v)
        }
        // Adım + su iç içe halka (2×2)
        ids(c, ComboSmallWidget::class.java).takeIf { it.isNotEmpty() }?.let { i ->
            val v = RemoteViews(c.packageName, R.layout.w_combo_small)
            v.setImageViewBitmap(R.id.ring, ring(frac, PINK, wfrac to BLUE))
            v.setTextViewText(R.id.steps, stepsTxt); v.setTextViewText(R.id.cups, "$cups/$wgoal su")
            v.setOnClickPendingIntent(R.id.root, open(c)); v.setOnClickPendingIntent(R.id.add, addCup(c)); m.updateAppWidget(i, v)
        }
    }
}

/** Widget'taki "+ bardak" düğmesi. */
class WaterAddReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Water.add(c, 1); Widgets.refresh(c) }
}

abstract class HealthWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Widgets.refresh(c); Steps.schedule(c) }
}
class StepsWideWidget : HealthWidget()
class StepsMidWidget : HealthWidget()
class StepsBarWidget : HealthWidget()
class WaterMiniWidget : HealthWidget()
class WaterWidget : HealthWidget()
class ComboWidget : HealthWidget()
class ComboMidWidget : HealthWidget()
class ComboSmallWidget : HealthWidget()
class StepsMiniWidget : HealthWidget()
