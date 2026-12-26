package com.barslan.ada

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Kartın rengi: bulanıklaştırılmış görsel ve ondan seçilen vurgu rengi. */
class Tint(val color: Int, val backdrop: Bitmap)

object Glass {
    fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )

    fun alpha(color: Int, a: Int): Int = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    /** Uyarlanır simgeler yuvarlak kesilmeden, kareyi tam dolduracak şekilde çizilir (kapak görseli gibi). */
    fun bitmap(d: Drawable, size: Int): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (d is AdaptiveIconDrawable) {
            val cv = Canvas(b)
            val e = size / 5
            for (l in listOfNotNull(d.background, d.foreground)) {
                l.setBounds(-e, -e, size + e, size + e)
                l.draw(cv)
            }
            return b
        }
        d.setBounds(0, 0, size, size)
        d.draw(Canvas(b))
        return b
    }

    /** Görselin ortasından kare keser ve küçültür (kaynak bitmap sonradan silinse de sorun olmaz). */
    fun square(src: Bitmap, size: Int): Bitmap {
        val soft = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val k = size / min(soft.width, soft.height).toFloat()
        val m = Matrix()
        m.setScale(k, k)
        m.postTranslate((size - soft.width * k) / 2f, (size - soft.height * k) / 2f)
        Canvas(out).drawBitmap(soft, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /**
     * Cam için arka plan: görsel çok küçültülüp yumuşakça büyütülür (hafif bulanıklık).
     * Üstte tamamen saydam başlar, alta doğru renk belirir; böylece kart kameranın siyahından renge akar.
     */
    fun tint(src: Bitmap, cover: Boolean): Tint {
        val small = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(src, 48, 48, true), 12, 12, true)
        val hsv = FloatArray(3)
        var best = -1f
        var color = 0xFF8FA3BF.toInt()
        for (y in 0 until 12) for (x in 0 until 12) {
            val p = small.getPixel(x, y)
            if (Color.alpha(p) < 128) continue
            Color.colorToHSV(p, hsv)
            val score = hsv[1] * hsv[2]
            if (score > best) {
                best = score
                color = p
            }
        }
        // Renksiz görselde (siyah-beyaz) nötr camgöbeği yerine açık gri kalsın
        Color.colorToHSV(color, hsv)
        hsv[2] = max(hsv[2], 0.85f)
        hsv[1] = min(hsv[1], 0.75f)
        color = Color.HSVToColor(hsv)

        val base = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        val cv = Canvas(base)
        cv.drawColor(mix(color, Color.BLACK, 0.18f))
        // Uygulama simgesinde rengin kendisi, kapakta ise görselin tamamı öne çıkar
        cv.drawBitmap(small, 0f, 0f, Paint().apply { alpha = if (cover) 255 else 90 })
        var big = base
        for (s in intArrayOf(24, 48, 96)) big = Bitmap.createScaledBitmap(big, s, s, true)
        val px = IntArray(96 * 96)
        big.getPixels(px, 0, 96, 0, 0, 96, 96)
        for (i in px.indices) {
            val t = ((i / 96) / 95f - 0.08f).coerceIn(0f, 0.6f) / 0.6f
            val a = (238 * t * t * (3 - 2 * t)).toInt()
            Color.colorToHSV(px[i], hsv)
            hsv[1] = min(1f, hsv[1] * 1.2f)
            // Koyu kapaklarda da kartın altı canlı kalsın: aşağı indikçe vurgu rengi karışır
            val p = mix(Color.HSVToColor(hsv), color, 0.55f * t)
            // Yalnızca çok açık yerler koyultulur ki beyaz yazı okunsun
            val luma = (Color.red(p) * 0.3f + Color.green(p) * 0.59f + Color.blue(p) * 0.11f) / 255f
            px[i] = alpha(if (luma > 0.52f) mix(p, Color.BLACK, 1f - 0.52f / luma) else p, a)
        }
        return Tint(color, Bitmap.createBitmap(px, 96, 96, Bitmap.Config.ARGB_8888))
    }
}

/**
 * Sıvı cam gövde: kamera damlası + boyun + kart tek bir şekil olarak çizilir.
 * [body] ekran koordinatlarındadır; [origin] pencerenin sol kenarıdır. [open] 0 = hap, 1 = kart.
 */
class LiquidView(c: Context) : FrameLayout(c) {
    val body = RectF()
    var open = 0f
    var origin = 0f
    var camX = 0f
    var camY = 0f
    var camR = 0f
    var tint: Tint? = null

    var onTap: (() -> Unit)? = null
    var onSwipe: ((up: Boolean) -> Unit)? = null
    var onOutside: (() -> Unit)? = null
    var onTouched: (() -> Unit)? = null

    private val dp = resources.displayMetrics.density
    private val shape = Path()
    private val part = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val art = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val m = Matrix()
    private val slop = ViewConfiguration.get(c).scaledTouchSlop
    private var downY = 0f
    private var swiped = false

    init {
        setWillNotDraw(false)
        clipChildren = false
    }

    private fun build() {
        shape.reset()
        val r = min(body.height() / 2f, body.height() / 2f + (36 * dp - body.height() / 2f) * open)
        shape.addRoundRect(body, r, r, Path.Direction.CW)
        val drop = camR + 5 * dp
        if (open <= 0f) return
        part.reset()
        part.addCircle(camX, camY, drop, Path.Direction.CW)
        shape.op(part, Path.Op.UNION)
        val y1 = camY + drop * 0.55f
        val y2 = body.top + dp
        if (y2 <= y1) return
        // Boyun: damladan ince çıkar, karta yayılarak iner
        val w1 = drop * 0.83f
        val w2 = min(drop * 2.6f, body.width() / 2f - r)
        if (w2 <= w1) return
        val h = y2 - y1
        part.reset()
        part.moveTo(camX - w1, y1 - dp)
        part.cubicTo(camX - w1 * 0.8f, y1 + h * 0.6f, camX - w1 * 0.95f, y2, camX - w2, y2)
        part.lineTo(camX + w2, y2)
        part.cubicTo(camX + w1 * 0.95f, y2, camX + w1 * 0.8f, y1 + h * 0.6f, camX + w1, y1 - dp)
        part.close()
        shape.op(part, Path.Op.UNION)
    }

    override fun onDraw(canvas: Canvas) {
        if (body.isEmpty) return
        build()
        canvas.save()
        canvas.translate(-origin, 0f)
        val top = body.top
        val bottom = body.bottom
        // Damlanın çevresindeki yumuşak siyah gölge: kamera karta erir
        if (open > 0f) {
            val hr = (camR + 5 * dp) * 1.7f
            fill.shader = RadialGradient(
                camX, camY, hr,
                intArrayOf(Color.argb((200 * open).toInt(), 0, 0, 0), Color.argb((150 * open).toInt(), 0, 0, 0), 0),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(camX, camY, hr, fill)
        }
        val low = (242 - 92 * open).toInt()
        fill.shader = LinearGradient(
            0f, top, 0f, bottom,
            intArrayOf(Color.BLACK, Color.argb((low + 255 * 2) / 3, 0, 0, 0), Color.argb(low, 0, 0, 0)),
            floatArrayOf(0.2f, 0.6f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawPath(shape, fill)

        val t = tint
        if (t != null) {
            val s = BitmapShader(t.backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            m.setScale(body.width() / 96f, body.height() / 96f)
            m.postTranslate(body.left, top)
            s.setLocalMatrix(m)
            art.shader = s
            art.alpha = (255 * open).toInt()
            canvas.drawPath(shape, art)
        }

        // Kenar ışığı: altta parlak, yukarı doğru söner
        val glow = Glass.mix(t?.color ?: Color.WHITE, Color.WHITE, 0.25f)
        val mid = top + body.height() * 0.25f
        canvas.save()
        canvas.clipPath(shape)
        for (i in 1..GLOW) {
            // Çok sayıda ince katman: ışık içe doğru basamaksız söner
            line.strokeWidth = 30f * dp * i * i / (GLOW * GLOW)
            line.shader = LinearGradient(
                0f, mid, 0f, bottom, Glass.alpha(glow, 0), Glass.alpha(glow, (15 * open).toInt()), Shader.TileMode.CLAMP
            )
            canvas.drawPath(shape, line)
        }
        canvas.restore()
        line.strokeWidth = 1.7f * dp
        line.shader = LinearGradient(
            0f, top, 0f, bottom,
            Color.argb((26 * (1 - open)).toInt() + 8, 255, 255, 255),
            Glass.alpha(Glass.mix(glow, Color.WHITE, 0.45f), (60 + 190 * open).toInt()),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(shape, line)
        canvas.restore()
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        android.util.Log.d("AdaDokunus", "i ${e.actionMasked} ${e.x} ${e.y} raw ${e.rawY} w$width h$height")
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = e.rawY
                swiped = false
                onTouched?.invoke()
            }
            MotionEvent.ACTION_MOVE -> if (abs(e.rawY - downY) > slop * 2) return true
        }
        return false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> onOutside?.invoke()
            MotionEvent.ACTION_MOVE -> if (!swiped && abs(e.rawY - downY) > slop * 2) {
                swiped = true
                onSwipe?.invoke(e.rawY < downY)
            }
            MotionEvent.ACTION_UP -> if (!swiped) performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        onTap?.invoke()
        return true
    }

    private companion object {
        const val GLOW = 14
    }
}

/** Müzik çalarken oynayan küçük çubuklar. Ekran kapalıyken ve duraklatılınca durur. */
class BarsView(c: Context) : View(c) {
    var color = Color.WHITE
        set(v) { field = v; invalidate() }
    var playing = false
        set(v) { field = v; schedule() }
    private var screenOn = true
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tick = Runnable { invalidate(); schedule() }

    private fun schedule() {
        removeCallbacks(tick)
        if (playing && screenOn && isAttachedToWindow && isShown) postDelayed(tick, 60) else invalidate()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); schedule() }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); schedule() }
    override fun onScreenStateChanged(state: Int) { screenOn = state == SCREEN_STATE_ON; schedule() }

    override fun onDraw(canvas: Canvas) {
        val n = 5
        val w = width / (n * 2f - 1)
        val time = SystemClock.uptimeMillis() / 1000f
        p.color = color
        for (i in 0 until n) {
            val k = if (playing) 0.3f + 0.7f * abs(sin(time * (3.1f + i * 0.7f) + i * 1.7f)) else 0.22f
            val h = max(height * k, w)
            canvas.drawRoundRect(i * 2 * w, (height - h) / 2, i * 2 * w + w, (height + h) / 2, w / 2, w / 2, p)
        }
    }
}

/** İnce ilerleme çizgisi; [onSeek] verilirse dokunulan yere sarar. [value] < 0 ise belirsiz (akan) çizgi. */
class LineView(c: Context) : View(c) {
    var value = 0f
        set(v) { field = v; invalidate() }
    var onSeek: ((Float) -> Unit)? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dp = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        val h = 5 * dp
        val y = (height - h) / 2
        p.color = 0x40FFFFFF
        canvas.drawRoundRect(0f, y, width.toFloat(), y + h, h / 2, h / 2, p)
        p.color = Color.WHITE
        if (value >= 0f) {
            if (value > 0f) canvas.drawRoundRect(0f, y, max(width * value.coerceAtMost(1f), h), y + h, h / 2, h / 2, p)
        } else {
            val t = (SystemClock.uptimeMillis() % 1400) / 1400f
            val x = width * (t * 1.3f - 0.3f)
            canvas.drawRoundRect(max(0f, x), y, min(width.toFloat(), x + width * 0.3f), y + h, h / 2, h / 2, p)
            if (isShown) postInvalidateDelayed(33)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val seek = onSeek ?: return false
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            value = (e.x / width).coerceIn(0f, 1f)
            seek(value)
        }
        return true
    }
}
