package com.barslan.kulaklik

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** iOS tarzı kulaklık penceresi: kart alttan yaylanarak gelir, kutu açılır, kulaklıklar çıkıp sola-sağa ayrılır, pil halkaları dolar. */
@SuppressLint("ViewConstructor")
class PodsView(context: Context) : View(context) {
    companion object { const val UNKNOWN = -1; const val ABSENT = -2 }

    var name = "Kulaklık"
    /** 0 kulak içi, 1 kulak üstü, 2 AirPods/Beats, 3 Huawei */
    var kind = 0
    /** Android'in bildirdiği tek pil değeri */
    var single = UNKNOWN
    var onClose: (() -> Unit)? = null
    var touching = false
        private set
    /** Widget için: animasyonsuz, son kare (kapat düğmesi yok, yazı boyu sabit). */
    var widget = false
    var subtitle = "Bağlandı"
    /** Widget düzeni: 0 tam kart, 1 tek sıra (başlık + halkalar), 2 mini (tek büyük halka) */
    var mode = 0
    /** Widget kartının yüksekliği (dp); içerik dikeyde ortalanır */
    var cardHdp = 330f

    private var hasPods = false
    private var left = UNKNOWN
    private var right = UNKNOWN
    private var caseLvl = ABSENT
    private var chL = false
    private var chR = false
    private var chCase = false

    fun setPods(p: ApplePods.Pods) {
        hasPods = true
        left = if (p.left < 0) ABSENT else p.left
        right = if (p.right < 0) ABSENT else p.right
        caseLvl = if (p.case < 0) ABSENT else p.case
        chL = p.chL; chR = p.chR; chCase = p.chCase
        invalidate()
    }

    private val d = resources.displayMetrics.density
    private val sp get() = if (widget) d else d * resources.configuration.fontScale
    private var start = 0L
    private var closing = 0L
    private var closedSent = false
    private var dragY = 0f
    private var downY = 0f
    private var downX = 0f
    private var moved = false
    private val disp = FloatArray(4)
    private var caseVis = 1f
    private val closeBtn = RectF()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = Color.WHITE }
    private val bold = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)

    private val white = Color.WHITE
    private val shade = 0xFFD3D7DD.toInt()
    private val light = 0xFFF4F5F7.toInt()

    fun close() {
        if (closing == 0L) { closing = SystemClock.uptimeMillis(); invalidate() }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (366 * d).toInt())
    }

    private fun prog(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
    private fun backOut(x: Float, s: Float = 1.6f): Float { val y = x - 1f; return 1f + (s + 1f) * y * y * y + s * y * y }
    private fun easeOut(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)
    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

    override fun onDraw(cv: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (start == 0L) start = now
        val t = if (widget) 3f else (now - start) / 1000f
        val w = width.toFloat()
        val h = height.toFloat()
        val cardH = (if (widget) cardHdp else 330f) * d
        val m = 10 * d
        val top0 = h - 14 * d - cardH
        val c0 = top0 + (cardH - (if (mode == 0) 330f else 150f) * d) / 2

        var off = (1f - backOut(prog(t, 0f, 0.5f), 1.1f)) * (cardH + 40 * d)
        if (!touching && closing == 0L && dragY != 0f) { dragY *= 0.7f; if (abs(dragY) < 0.5f) dragY = 0f }
        off += dragY
        if (closing != 0L) {
            val ct = prog((now - closing) / 1000f, 0f, 0.3f)
            off += ct * ct * (cardH + 60 * d)
            if (ct >= 1f) {
                if (!closedSent) { closedSent = true; post { onClose?.invoke() } }
                return
            }
        }

        cv.save()
        cv.translate(0f, off)

        // Kart (HyperOS yumuşak cam)
        val card = RectF(m, top0, w - m, top0 + cardH)
        val r = 34 * d
        fill.shader = null
        fill.color = 0xFA161618.toInt()
        if (!widget) fill.setShadowLayer(18 * d, 0f, 6 * d, 0x66000000)
        cv.drawRoundRect(card, r, r, fill)
        fill.clearShadowLayer()
        fill.shader = LinearGradient(0f, card.top, 0f, card.bottom, 0x10FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        cv.drawRoundRect(card, r, r, fill)
        fill.shader = null
        stroke.color = white
        stroke.strokeWidth = 1 * d
        stroke.shader = LinearGradient(0f, card.top, 0f, card.bottom, 0x2EFFFFFF, 0x0AFFFFFF, Shader.TileMode.CLAMP)
        cv.drawRoundRect(card, r, r, stroke)
        stroke.shader = null

        // Başlık
        val cx = w / 2
        text.typeface = bold; text.textSize = 20 * sp; text.color = white
        val tw = card.width() - (if (widget) 36 else 110) * d
        if (widget) while (text.textSize > 14 * d && text.measureText(name) > tw) text.textSize -= 0.5f * d
        if (mode != 2) cv.drawText(fit(name, tw), cx, c0 + (if (mode == 1) 36 else 46) * d, text)

        // Kapat düğmesi
        if (!widget) {
        val bx = card.right - 32 * d
        val by = top0 + 32 * d
        closeBtn.set(bx - 24 * d, by - 24 * d + off, bx + 24 * d, by + 24 * d + off)
        fill.color = 0x1FFFFFFF
        cv.drawCircle(bx, by, 15 * d, fill)
        stroke.color = 0xCCFFFFFF.toInt(); stroke.strokeWidth = 2 * d
        val k = 4.5f * d
        cv.drawLine(bx - k, by - k, bx + k, by + k, stroke)
        cv.drawLine(bx - k, by + k, bx + k, by - k, stroke)
        }

        // Sahne
        val s = 66 * d
        val sy = c0 + 142 * d
        if (mode == 0) if (kind == 1) headStage(cv, cx, sy, s, t) else budsStage(cv, cx, sy, s, t)

        // Pil satırı (Huawei AI Life gibi): "Bağlı" solda, sağda L / R / kutu yüzdeleri
        val appear = easeOut(prog(t, 1.0f, 1.4f))
        if (appear > 0f) {
            val pods = hasPods && kind != 1
            val targets = intArrayOf(left, right, caseLvl, single)
            for (i in 0..3) {
                val tg = targets[i].coerceAtLeast(0).toFloat()
                disp[i] = if (widget) tg else disp[i] + (tg - disp[i]) * 0.1f
            }
            val cols = ArrayList<Col>()
            if (pods) {
                if (left != ABSENT) cols.add(Col(left, disp[0], chL, "L"))
                if (right != ABSENT) cols.add(Col(right, disp[1], chR, "R"))
                if (caseLvl != ABSENT) cols.add(Col(caseLvl, disp[2], chCase, "C"))
            }
            if (cols.isEmpty()) cols.add(Col(single, disp[3], false, ""))
            val lift = (1f - appear) * 12 * d
            if (mode == 2) mini(cv, card, c0 + lift, cols, appear)
            else batteryRow(cv, card, c0 + (if (mode == 1) 62 else 238) * d + lift, cols, appear)
        }

        cv.restore()
        if (isAttachedToWindow && !widget) postInvalidateOnAnimation()
    }

    private fun fit(s: String, max: Float): String {
        if (text.measureText(s) <= max) return s
        var e = s.length
        while (e > 1 && text.measureText(s.substring(0, e) + "…") > max) e--
        return s.substring(0, e) + "…"
    }

    // ---------- Kulak içi: kutu + iki kulaklık ----------

    private fun budsStage(cv: Canvas, cx: Float, sy: Float, s: Float, t: Float) {
        // Son poz (FreeBuds tanıtım görseli gibi): sağ kulaklık açık kutuda dik, sol kulaklık kutunun solunda
        val open = easeOut(prog(t, 0.35f, 0.75f))
        val rise = easeOut(prog(t, 0.55f, 1.0f))
        val out = backOut(prog(t, 0.65f, 1.3f), 1.3f)
        val bob = sin(t * 2.2f) * 2.5f * d * prog(t, 1.3f, 1.8f)
        val aL = if (hasPods && left == ABSENT) 70 else 255
        val aR = if (hasPods && right == ABSENT) 70 else 255
        val cs = 1.05f * s
        val caseX = cx + 0.4f * s
        val ccy = sy + 0.42f * s
        val caseTop = ccy - 0.45f * cs
        val bs = 0.9f * s
        val rx = caseX - 0.14f * s
        val ry = lerp(caseTop + 0.35f * s, caseTop - 0.22f * s, rise) + bob * 0.5f
        val lx = lerp(caseX + 0.14f * s, caseX - 1.15f * s, out)
        val ly = lerp(caseTop + 0.35f * s, ccy - 0.15f * s, out) + bob
        val lr = lerp(0f, -8f, out)
        caseBack(cv, caseX, ccy, cs, open, 255)
        drawBud(cv, rx, ry, bs, false, -5f, aR)
        if (out < 0.5f) drawBud(cv, lx, ly, bs, true, lr, aL)
        caseFront(cv, caseX, ccy, cs, open, 255)
        if (out >= 0.5f) drawBud(cv, lx, ly, bs, true, lr, aL)
    }

    private fun drawBud(cv: Canvas, x: Float, y: Float, s: Float, mirror: Boolean, rot: Float, a: Int) {
        cv.save()
        cv.translate(x, y)
        cv.rotate(rot)
        if (mirror) cv.scale(-1f, 1f)
        // sap
        fill.shader = LinearGradient(0.06f * s, 0f, 0.26f * s, 0f, 0xFFF2F3F5.toInt(), 0xFF8C929A.toInt(), Shader.TileMode.CLAMP)
        fill.alpha = a
        cv.drawRoundRect(RectF(0.06f * s, -0.02f * s, 0.26f * s, 0.92f * s), 0.1f * s, 0.1f * s, fill)
        fill.shader = null
        fill.color = 0xFF6E737B.toInt(); fill.alpha = a
        cv.drawRoundRect(RectF(0.075f * s, 0.8f * s, 0.245f * s, 0.9f * s), 0.08f * s, 0.08f * s, fill)
        // kafa
        fill.shader = RadialGradient(-0.08f * s, -0.14f * s, 0.45f * s, 0xFF5A5D63.toInt(), 0xFF17181B.toInt(), Shader.TileMode.CLAMP)
        fill.alpha = a
        cv.drawOval(RectF(-0.3f * s, -0.26f * s, 0.3f * s, 0.2f * s), fill)
        fill.shader = null
        // hoparlör ızgarası
        fill.color = 0xFF050506.toInt(); fill.alpha = a
        cv.drawOval(RectF(-0.27f * s, -0.12f * s, -0.12f * s, 0.04f * s), fill)
        cv.restore()
    }

    private fun caseBack(cv: Canvas, cx: Float, cy: Float, s: Float, open: Float, a: Int) {
        if (a <= 2) return
        val w = 1.2f * s; val h = 0.9f * s; val lidH = 0.3f * h
        val l = cx - w / 2; val r = cx + w / 2
        val bodyTop = cy - h / 2 + lidH
        val ang = open * 115f
        if (open > 0.02f) {
            fill.shader = null
            fill.color = 0xFF08080A.toInt()
            fill.alpha = (a * min(1f, open * 3f)).toInt()
            cv.drawRoundRect(RectF(l + 0.07f * w, bodyTop - 0.06f * h, r - 0.07f * w, bodyTop + 0.08f * h), 0.06f * h, 0.06f * h, fill)
        }
        if (ang > 90f) lid(cv, l, r, bodyTop, lidH * abs(cos(Math.toRadians(ang.toDouble())).toFloat()), true, h, a)
    }

    private fun caseFront(cv: Canvas, cx: Float, cy: Float, s: Float, open: Float, a: Int) {
        if (a <= 2) return
        val w = 1.2f * s; val h = 0.9f * s; val lidH = 0.3f * h
        val l = cx - w / 2; val r = cx + w / 2; val top = cy - h / 2
        val bodyTop = top + lidH
        val ang = open * 115f
        val rr = 0.34f * h
        val body = Path().apply {
            addRoundRect(RectF(l, bodyTop, r, top + h), floatArrayOf(6 * d, 6 * d, 6 * d, 6 * d, rr, rr, rr, rr), Path.Direction.CW)
        }
        fill.shader = LinearGradient(l, 0f, r, 0f, intArrayOf(0xFF34363B.toInt(), 0xFF222327.toInt(), 0xFF111214.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        fill.alpha = a
        cv.drawPath(body, fill)
        stroke.shader = null; stroke.strokeWidth = 1 * d; stroke.color = 0x30FFFFFF; stroke.alpha = (0x30 * a / 255)
        cv.drawPath(body, stroke)
        fill.shader = null
        fill.color = if (open > 0.3f) 0xFF34C759.toInt() else 0xFFB0B4BB.toInt()
        fill.alpha = a
        cv.drawCircle(cx, bodyTop + 0.3f * h, 0.022f * s, fill)
        if (ang <= 90f) lid(cv, l, r, bodyTop, lidH * cos(Math.toRadians(ang.toDouble())).toFloat(), false, h, a)
        stroke.shader = null
        stroke.color = 0x55FFFFFF; stroke.alpha = (0x55 * a / 255); stroke.strokeWidth = 1 * d
        cv.drawLine(l + 0.04f * w, bodyTop, r - 0.04f * w, bodyTop, stroke)
    }

    private fun lid(cv: Canvas, l: Float, r: Float, bodyTop: Float, lh: Float, inner: Boolean, h: Float, a: Int) {
        if (lh < 0.5f) return
        val rad = min(0.34f * h, lh)
        val p = Path().apply {
            addRoundRect(RectF(l, bodyTop - lh, r, bodyTop), floatArrayOf(rad, rad, rad, rad, 0f, 0f, 0f, 0f), Path.Direction.CW)
        }
        fill.shader = if (inner) LinearGradient(0f, bodyTop - lh, 0f, bodyTop, 0xFF8F949B.toInt(), 0xFFD8DBDF.toInt(), Shader.TileMode.CLAMP)
        else LinearGradient(l, 0f, r, 0f, intArrayOf(0xFFAEB3B9.toInt(), 0xFFEEF0F2.toInt(), 0xFF7E848C.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        fill.alpha = a
        cv.drawPath(p, fill)
        fill.shader = null
    }

    // ---------- Kulak üstü ----------

    private fun headStage(cv: Canvas, cx: Float, sy: Float, s: Float, t: Float) {
        val band = easeOut(prog(t, 0.35f, 0.9f))
        val cl = backOut(prog(t, 0.7f, 1.15f), 1.8f)
        val cr = backOut(prog(t, 0.8f, 1.25f), 1.8f)
        val bob = sin(t * 2.2f) * 2f * d * prog(t, 1.3f, 1.8f)
        val r = 0.95f * s
        val cy = sy + 0.25f * s + bob
        if (band > 0f) {
            stroke.shader = null
            stroke.color = 0xFFE6E8EC.toInt()
            stroke.strokeWidth = 0.15f * s
            cv.drawArc(RectF(cx - r, cy - 1.15f * r, cx + r, cy + 0.85f * r), 270f - 90f * band, 180f * band, false, stroke)
        }
        cup(cv, cx - r, cy, s, cl, true)
        cup(cv, cx + r, cy, s, cr, false)
    }

    private fun cup(cv: Canvas, x: Float, y: Float, s: Float, k: Float, isLeft: Boolean) {
        if (k <= 0.001f) return
        cv.save()
        cv.translate(x, y)
        cv.scale(k, k)
        val w = 0.44f * s; val h = 0.74f * s
        fill.shader = null
        fill.color = 0xFF2E3036.toInt()
        val cushion = if (isLeft) RectF(w * 0.2f, -h * 0.42f, w * 0.62f, h * 0.42f) else RectF(-w * 0.62f, -h * 0.42f, -w * 0.2f, h * 0.42f)
        cv.drawRoundRect(cushion, 0.14f * s, 0.14f * s, fill)
        fill.shader = LinearGradient(-w / 2, 0f, w / 2, 0f, white, shade, Shader.TileMode.CLAMP)
        cv.drawRoundRect(RectF(-w / 2, -h / 2, w / 2, h / 2), 0.22f * s, 0.22f * s, fill)
        fill.shader = null
        text.typeface = bold; text.textSize = 15 * sp; text.color = 0xFF8E939B.toInt()
        cv.drawText(if (isLeft) "L" else "R", 0f, 5 * d, text)
        cv.restore()
    }

    // ---------- Pil halkası ----------

    private class Col(val level: Int, val v: Float, val charging: Boolean, val badge: String)

    private fun alphaOf(c: Int, a: Float) = (c and 0xFFFFFF) or (((c ushr 24) * a).toInt() shl 24)

    private fun batteryRow(cv: Canvas, card: RectF, top: Float, cols: List<Col>, a: Float) {
        val p = RectF(card.left + 12 * d, top, card.right - 12 * d, top + 76 * d)
        fill.shader = null; fill.color = alphaOf(0xFF26272B.toInt(), a)
        cv.drawRoundRect(p, 22 * d, 22 * d, fill)
        val n = cols.size
        val colW = min(80 * d, (p.width() - 96 * d) / n)
        val x0 = p.right - 10 * d - colW * n
        // Sol: Bağlı / Bağlı değil
        text.textAlign = Paint.Align.LEFT; text.typeface = bold; text.textSize = 20 * sp
        text.color = alphaOf(white, a)
        val sw = x0 - p.left - 26 * d
        while (text.textSize > 12 * d && text.measureText(subtitle) > sw) text.textSize -= 0.5f * d
        cv.drawText(fit(subtitle, sw), p.left + 20 * d, p.centerY() + text.textSize * 0.36f, text)
        cols.forEachIndexed { i, c ->
            val x = x0 + colW * i + colW / 2
            if (i > 0) {
                stroke.shader = null; stroke.strokeWidth = 1 * d; stroke.color = alphaOf(0x40FFFFFF, a)
                cv.drawLine(x0 + colW * i, p.top + 24 * d, x0 + colW * i, p.top + 50 * d, stroke)
            }
            val num = if (c.level >= 0) c.v.roundToInt().toString() else "—"
            val pc = if (c.level >= 0) "%" else ""
            text.typeface = bold; text.textSize = 21 * sp
            val small = 0.62f
            fun widthNow() = text.measureText(num) + if (pc.isEmpty()) 0f else 3 * d + text.measureText(pc) * small
            while (text.textSize > 11 * d && widthNow() > colW - 8 * d) text.textSize -= 0.5f * d
            val big = text.textSize
            val total = widthNow()
            val bl = p.top + 36 * d
            val col = if (c.charging) 0xFF34C759.toInt() else if (c.level in 0..15) 0xFFFF453A.toInt() else white
            text.color = alphaOf(col, a)
            var sx = x - total / 2
            cv.drawText(num, sx, bl, text)
            if (pc.isNotEmpty()) {
                sx += text.measureText(num) + 3 * d
                text.textSize = big * small; cv.drawText(pc, sx, bl - big * 0.3f, text)
            }
            // Rozet: L / R / kutu
            val by = p.top + 56 * d
            fill.color = alphaOf(0xFFBFC2C7.toInt(), a)
            cv.drawCircle(x, by, 9 * d, fill)
            fill.color = alphaOf(0xFF26272B.toInt(), a)
            when (c.badge) {
                "C" -> cv.drawRect(x - 7 * d, by - 1.2f * d, x + 7 * d, by + 1.2f * d, fill)
                "" -> cv.drawCircle(x, by, 2.5f * d, fill)
                else -> {
                    text.textAlign = Paint.Align.CENTER; text.typeface = bold; text.textSize = 11 * d
                    text.color = alphaOf(0xFF26272B.toInt(), a)
                    cv.drawText(c.badge, x, by + 4 * d, text)
                    text.textAlign = Paint.Align.LEFT
                }
            }
            if (c.charging) {
                text.textAlign = Paint.Align.CENTER; text.typeface = bold; text.textSize = 11 * d
                text.color = alphaOf(0xFF34C759.toInt(), a)
                cv.drawText("⚡", x + 16 * d, by + 4 * d, text)
                text.textAlign = Paint.Align.LEFT
            }
        }
        text.textAlign = Paint.Align.CENTER
    }

    /** 1×1: isim, en düşük kulaklık yüzdesi büyük, altında Bağlı / Bağlı değil */
    private fun mini(cv: Canvas, card: RectF, c0: Float, cols: List<Col>, a: Float) {
        val buds = cols.filter { it.badge != "C" && it.level >= 0 }
        val c = buds.minByOrNull { it.level } ?: cols.firstOrNull { it.level >= 0 } ?: cols[0]
        val cx = card.centerX()
        text.textAlign = Paint.Align.CENTER
        text.typeface = bold; text.textSize = 14 * d; text.color = alphaOf(0xB3FFFFFF.toInt(), a)
        cv.drawText(fit(name, card.width() - 24 * d), cx, c0 + 34 * d, text)
        val num = if (c.level >= 0) c.v.roundToInt().toString() else "—"
        text.textSize = 46 * d
        text.color = alphaOf(if (c.charging) 0xFF34C759.toInt() else if (c.level in 0..15) 0xFFFF453A.toInt() else white, a)
        val nw = text.measureText(num)
        val pw = if (c.level >= 0) text.measureText("%") * 0.5f + 3 * d else 0f
        text.textAlign = Paint.Align.LEFT
        val sx = cx - (nw + pw) / 2
        cv.drawText(num, sx, c0 + 96 * d, text)
        if (c.level >= 0) { text.textSize = 23 * d; cv.drawText("%", sx + nw + 3 * d, c0 + 82 * d, text) }
        text.textAlign = Paint.Align.CENTER
        text.typeface = regular; text.textSize = 13 * d; text.color = alphaOf(0x99FFFFFF.toInt(), a)
        cv.drawText(fit(subtitle, card.width() - 24 * d), cx, c0 + 124 * d, text)
    }

    private fun ring(cv: Canvas, x: Float, y: Float, level: Int, v: Float, charging: Boolean, label: String, a: Float, t: Float) {
        val rr = 21 * d
        val box = RectF(x - rr, y - rr, x + rr, y + rr)
        stroke.shader = null
        stroke.strokeWidth = 4.5f * d
        stroke.color = white; stroke.alpha = (36 * a).toInt()
        cv.drawCircle(x, y, rr, stroke)
        text.typeface = bold; text.textSize = 13 * sp
        if (level >= 0) {
            val col = when {
                charging -> 0xFF34C759
                level <= 15 -> 0xFFFF3B30
                level <= 30 -> 0xFFFFCC00
                else -> 0xFF34C759
            }.toInt()
            stroke.color = col; stroke.alpha = (255 * a).toInt()
            cv.drawArc(box, -90f, 360f * v / 100f, false, stroke)
            text.color = white; text.alpha = (255 * a).toInt()
            cv.drawText("%" + v.roundToInt(), x, y + 4.5f * d, text)
        } else {
            stroke.color = white; stroke.alpha = (130 * a).toInt()
            cv.drawArc(box, (t * 300f) % 360f, 70f, false, stroke)
            text.color = white; text.alpha = (150 * a).toInt()
            cv.drawText(if (widget) "—" else "…", x, y + 4.5f * d, text)
        }
        text.typeface = regular; text.textSize = 12 * sp
        text.color = white; text.alpha = (150 * a).toInt()
        cv.drawText(if (charging) "⚡$label" else label, x, y + rr + 18 * d, text)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (closing != 0L) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { touching = true; downY = e.rawY; downX = e.rawX; moved = false }
            MotionEvent.ACTION_MOVE -> {
                val dy = e.rawY - downY
                if (abs(dy) > 8 * d || abs(e.rawX - downX) > 8 * d) moved = true
                dragY = if (dy > 0) dy else dy * 0.25f
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touching = false
                if (dragY > 70 * d) close()
                else if (!moved && e.actionMasked == MotionEvent.ACTION_UP && closeBtn.contains(e.x, e.y)) close()
                invalidate()
            }
        }
        return true
    }
}
