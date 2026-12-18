package com.barslan.baslatici

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.min

/** iOS/HyperOS tarzı şarj animasyonu: ortada büyüyen yüzde halkası. */
@SuppressLint("ViewConstructor")
class ChargeView(ctx: Context, private val level: Int, private val onDone: (View) -> Unit) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private var t = 0f
    private val dim = Paint().apply { color = 0xFF000000.toInt() }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 14 * d; color = 0x26FFFFFF }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 14 * d; strokeCap = Paint.Cap.ROUND }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 34 * d; strokeCap = Paint.Cap.ROUND }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; textSize = 56 * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textAlign = Paint.Align.CENTER; textSize = 15 * d }
    private val bolt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF34C759.toInt() }
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3400
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) { onDone(this@ChargeView) }
        })
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN && t < 0.85f) anim.setCurrentFraction(0.86f)
        return true
    }

    override fun onDraw(c: Canvas) {
        val alpha = when {
            t < 0.12f -> t / 0.12f
            t > 0.86f -> (1f - t) / 0.14f
            else -> 1f
        }.coerceIn(0f, 1f)
        dim.alpha = (alpha * 170).toInt()
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dim)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) * 0.24f
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        val grow = ((t - 0.08f) / 0.4f).coerceIn(0f, 1f)
        val eased = 1f - (1f - grow) * (1f - grow) * (1f - grow)
        val sweep = 360f * level / 100f * eased
        val green = if (level <= 20) 0xFFFF9F0A.toInt() else 0xFF34C759.toInt()
        arc.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, green, 0xFFB8FFC9.toInt(), Shader.TileMode.CLAMP)
        glow.color = green
        glow.alpha = (alpha * 50).toInt()
        track.alpha = (alpha * 38).toInt()
        arc.alpha = (alpha * 255).toInt()
        c.drawArc(rect, 0f, 360f, false, track)
        c.drawArc(rect, -90f, sweep, false, glow)
        c.drawArc(rect, -90f, sweep, false, arc)
        big.alpha = (alpha * 255).toInt()
        small.alpha = (alpha * 200).toInt()
        bolt.alpha = (alpha * 255).toInt()
        val shown = (level * eased).toInt().coerceAtLeast(if (t > 0.1f) 1 else 0)
        c.drawText("%$shown", cx, cy + 20 * d, big)
        c.drawText("Şarj oluyor", cx, cy + r + 44 * d, small)
        val bw = 18 * d
        val bh = 28 * d
        val bx = cx - bw / 2
        val by = cy - 52 * d
        val p = Path().apply {
            moveTo(bx + bw * 0.58f, by); lineTo(bx + bw * 0.12f, by + bh * 0.56f); lineTo(bx + bw * 0.46f, by + bh * 0.56f)
            lineTo(bx + bw * 0.38f, by + bh); lineTo(bx + bw * 0.88f, by + bh * 0.42f); lineTo(bx + bw * 0.54f, by + bh * 0.42f); close()
        }
        c.drawPath(p, bolt)
    }
}

/** iOS AirPods tarzı "Kulaklık bağlandı" kartı. */
@SuppressLint("ViewConstructor")
class HeadsetView(ctx: Context, private var h: Headset, private val onDone: (View) -> Unit) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val night = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    private val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (night) 0xF22C2C2E.toInt() else 0xF7FFFFFF.toInt() }
    private val shadowP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (night) 0xFFFFFFFF.toInt() else 0xFF1C1C1E.toInt(); textAlign = Paint.Align.CENTER; textSize = 19 * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8A8A8E.toInt(); textAlign = Paint.Align.CENTER; textSize = 14 * d }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (night) 0xFFEDEDED.toInt() else 0xFF3A3A3C.toInt() }
    private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = icon.color; style = Paint.Style.STROKE; strokeWidth = 9 * d; strokeCap = Paint.Cap.ROUND
    }
    private val batTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5 * d; color = 0x22000000 }
    private val batArc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5 * d; strokeCap = Paint.Cap.ROUND; color = 0xFF34C759.toInt() }
    private val batText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = title.color; textAlign = Paint.Align.CENTER; textSize = 13 * d }
    private var t = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 4200
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) { onDone(this@HeadsetView) }
        })
    }

    fun update(nh: Headset) { h = nh; invalidate() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN && t < 0.88f) anim.setCurrentFraction(0.89f)
        return true
    }

    override fun onDraw(c: Canvas) {
        val ease = DecelerateInterpolator(2f)
        val slide = when {
            t < 0.12f -> 1f - ease.getInterpolation(t / 0.12f)
            t > 0.88f -> ((t - 0.88f) / 0.12f)
            else -> 0f
        }
        val m = 10 * d
        val top = m + slide * height
        val rect = RectF(m, top, width - m, top + height - 2 * m)
        val rad = 36 * d
        c.drawRoundRect(RectF(rect.left, rect.top + 3 * d, rect.right, rect.bottom + 3 * d), rad, rad, shadowP)
        c.drawRoundRect(rect, rad, rad, card)
        val cx = rect.centerX()
        // Kulaklık simgesi
        val iy = rect.top + 70 * d
        val ir = 34 * d
        c.drawArc(RectF(cx - ir, iy - ir, cx + ir, iy + ir), 180f, 180f, false, iconStroke)
        c.drawRoundRect(RectF(cx - ir - 9 * d, iy - 4 * d, cx - ir + 13 * d, iy + 34 * d), 9 * d, 9 * d, icon)
        c.drawRoundRect(RectF(cx + ir - 13 * d, iy - 4 * d, cx + ir + 9 * d, iy + 34 * d), 9 * d, 9 * d, icon)
        c.drawText(h.name, cx, rect.top + 140 * d, title)
        c.drawText(if (h.wired) "Kablolu kulaklık takıldı" else "Bağlandı", cx, rect.top + 162 * d, sub)
        if (h.battery >= 0) {
            val by = rect.top + 196 * d
            val br = 14 * d
            val box = RectF(cx - br, by - br, cx + br, by + br)
            batArc.color = if (h.battery <= 20) 0xFFFF453A.toInt() else 0xFF34C759.toInt()
            c.drawArc(box, 0f, 360f, false, batTrack)
            c.drawArc(box, -90f, 360f * h.battery / 100f, false, batArc)
            c.drawText("%${h.battery}", cx, by + br + 18 * d, batText)
        }
    }
}

/** Servisten, başka uygulamaların üstünde gösterilen pencereler. */
class Overlays(private val ctx: Context) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var headsetView: HeadsetView? = null

    fun can(): Boolean = Settings.canDrawOverlays(ctx)

    private fun params(full: Boolean, heightPx: Int = 0): WindowManager.LayoutParams {
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            if (full) WindowManager.LayoutParams.MATCH_PARENT else heightPx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = if (full) Gravity.CENTER else Gravity.BOTTOM
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    fun charge(level: Int) {
        if (!can()) return
        runCatching {
            val v = ChargeView(ctx, level) { view -> runCatching { wm.removeView(view) } }
            wm.addView(v, params(true))
        }
    }

    fun headset(h: Headset) {
        if (!can()) return
        headsetView?.let { it.update(h); return }
        runCatching {
            val px = (250 * ctx.resources.displayMetrics.density).toInt()
            val v = HeadsetView(ctx, h) { view -> runCatching { wm.removeView(view) }; headsetView = null }
            headsetView = v
            wm.addView(v, params(false, px).apply { y = (16 * ctx.resources.displayMetrics.density).toInt() })
        }
    }

    fun updateBattery(name: String, level: Int) {
        headsetView?.let { v -> v.update(Headset(name, level, false)) }
    }
}

/** Kilit ekranının kendi penceresine aynı animasyonları ekler. */
fun showChargeIn(root: ViewGroup, level: Int) {
    val v = ChargeView(root.context, level) { view -> (view.parent as? ViewGroup)?.removeView(view) }
    root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
}

fun showHeadsetIn(root: ViewGroup, h: Headset) {
    val px = (250 * root.context.resources.displayMetrics.density).toInt()
    val v = HeadsetView(root.context, h) { view -> (view.parent as? ViewGroup)?.removeView(view) }
    root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px, Gravity.BOTTOM).apply {
        bottomMargin = (16 * root.context.resources.displayMetrics.density).toInt()
    })
}
