package com.barslan.klavye

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Klavyeden servise giden olaylar */
interface BoardListener {
    fun onKey(k: Key)
    fun onText(s: String)
    fun onDeleteWords(n: Int)
    fun onCursor(dx: Int)
    fun onGesture(path: List<Pair<Float, Float>>)
    fun onGestureStart()
    fun onSuggestion(i: Int)
    fun onSuggestionLong(i: Int)
    fun onToolbar(id: String)
    fun onSpaceLong()
    fun feedback(kind: Int)
}

/** Öneri şeridi + tuşlar; Gboard görünümü. Tümü tek tuvalde çizilir. */
@SuppressLint("ViewConstructor")
class BoardView(context: Context, private val prefs: Prefs, private val l: BoardListener) : View(context) {
    private val dp = resources.displayMetrics.density
    private fun d(v: Float) = v * dp

    var colors = prefs.colors(); private set
    var rows: List<Row> = emptyList(); private set
    var shift = 0            // 0 kapalı, 1 tek sefer, 2 kilit
    var lettersMode = true
    var suggestions: List<String> = emptyList()
    var boldIndex = 1
    var clipChip: String? = null
    var enterIcon = "↵"

    private class Placed(val key: Key, val rect: RectF)
    private var placed = ArrayList<Placed>()
    private val barH get() = d(46f)
    private var keyH = d(prefs.keyHeight.toFloat())
    private var unitW = 0f

    // Boya
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    // Dokunma durumu
    private class Touch(val id: Int, var key: Placed?, val x0: Float, val y0: Float, val t0: Long) {
        var popup: List<String>? = null; var popupSel = 0; var popupRect: RectF? = null
        var cursorAcc = 0f; var moved = false; var gesture = false
        var delWords = 0; var repeating = false; var consumed = false
    }
    private val touches = HashMap<Int, Touch>()
    private val h = Handler(Looper.getMainLooper())
    private val trail = ArrayList<Pair<Float, Float>>()
    private var trailFade = 0L
    private var pressedBar = -1

    fun reload(r: List<Row>, letters: Boolean) {
        rows = r; lettersMode = letters
        colors = prefs.colors(); keyH = d(prefs.keyHeight.toFloat())
        requestLayout(); layoutKeys(); invalidate()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val rowsH = rows.sumOf { r -> (if (r === Layouts.NUMBER_ROW) keyH * 0.8f else keyH).toDouble() }.toFloat()
        setMeasuredDimension(w, (barH + rowsH + d(6f)).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { layoutKeys() }

    private fun layoutKeys() {
        if (width == 0) return
        val maxUnits = rows.maxOfOrNull { r -> r.keys.sumOf { it.w.toDouble() }.toFloat() + r.pad * 2 } ?: 10f
        val side = d(3f)
        unitW = (width - side * 2) / maxUnits
        placed = ArrayList()
        var y = barH
        for (r in rows) {
            val rh = if (r === Layouts.NUMBER_ROW) keyH * 0.8f else keyH
            val units = r.keys.sumOf { it.w.toDouble() }.toFloat()
            var x = side + (maxUnits - units) / 2 * unitW
            for (k in r.keys) {
                placed.add(Placed(k, RectF(x, y, x + k.w * unitW, y + rh)))
                x += k.w * unitW
            }
            y += rh
        }
    }

    /** Kaydırarak yazma için: noktadaki harf ve harf merkezleri. */
    fun charAt(x: Float, y: Float): Char? = placed.firstOrNull { it.key.type == K.CHAR && it.rect.contains(x, y) && it.key.label.length == 1 && it.key.label[0].isLetter() }?.key?.label?.get(0)
    fun centerOf(ch: Char): Pair<Float, Float>? = placed.firstOrNull { it.key.type == K.CHAR && it.key.label == ch.toString() }?.let { it.rect.centerX() to it.rect.centerY() }
    val keyWidth get() = unitW

    /** Komşu tuşlar (yazım düzeltmesi için) */
    fun neighbors(): Map<Char, Set<Char>> {
        val m = HashMap<Char, MutableSet<Char>>()
        val letters = placed.filter { it.key.type == K.CHAR && it.key.label.length == 1 && it.key.label[0].isLetter() }
        for (a in letters) for (b in letters) {
            if (a === b) continue
            if (abs(a.rect.centerX() - b.rect.centerX()) < unitW * 1.3f && abs(a.rect.centerY() - b.rect.centerY()) < keyH * 1.1f)
                m.getOrPut(a.key.label[0]) { HashSet() }.add(b.key.label[0])
        }
        return m
    }

    // ---------- Çizim ----------

    override fun onDraw(c: Canvas) {
        val col = colors
        c.drawColor(col.bg)
        drawBar(c)
        val gap = d(3f); val vgap = d(4.5f); val rad = d(7f)
        for (p in placed) {
            val k = p.key
            val r = RectF(p.rect.left + gap, p.rect.top + vgap, p.rect.right - gap, p.rect.bottom - vgap)
            val pressed = touches.values.any { it.key === p && !it.gesture }
            val bg = when (k.type) {
                K.ENTER -> col.enter
                K.CHAR, K.SPACE -> col.key
                K.SHIFT -> if (shift > 0) col.enter else col.func
                else -> col.func
            }
            fill.color = if (pressed) blend(bg, if (col.dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt(), 0.12f) else bg
            if (k.type == K.ENTER) c.drawRoundRect(r, r.height() / 2, r.height() / 2, fill) else c.drawRoundRect(r, rad, rad, fill)
            val fg = when { k.type == K.ENTER -> col.enterText; k.type == K.SHIFT && shift > 0 -> col.enterText; else -> col.text }
            when (k.type) {
                K.SHIFT -> drawShift(c, r, fg, shift == 2)
                K.DEL -> drawDel(c, r, fg)
                K.ENTER -> drawEnter(c, r, fg)
                K.EMOJI -> drawEmoji(c, r.centerX(), r.centerY(), d(9f), fg)
                K.SPACE -> {
                    txt.color = col.sub; txt.textSize = d(13f)
                    if (k.label != "␣") c.drawText(k.label, r.centerX(), r.centerY() + d(4.5f), txt)
                    else { stroke.color = fg; stroke.strokeWidth = d(1.6f); val y = r.centerY() + d(3f)
                        c.drawLine(r.centerX() - d(9f), y, r.centerX() + d(9f), y, stroke) }
                }
                else -> {
                    val label = if (k.type == K.CHAR && lettersMode && shift > 0 && k.label.length == 1 && k.label[0].isLetter()) k.label.uppercase(TR) else k.label
                    txt.color = fg
                    txt.textSize = when { k.type != K.CHAR -> d(14f); rows.size > 4 && p.rect.top < barH + 1 && !lettersMode -> d(20f); label.length > 1 -> d(17f); else -> d(22f) }
                    txt.typeface = Typeface.create("sans-serif", if (k.type == K.CHAR) Typeface.NORMAL else Typeface.BOLD)
                    c.drawText(label, r.centerX(), r.centerY() + txt.textSize * 0.36f, txt)
                    if (prefs.hints && k.hint != null && lettersMode) {
                        txt.textSize = d(10f); txt.color = col.sub
                        c.drawText(k.hint, r.right - d(7f), r.top + d(12f), txt)
                    }
                }
            }
        }
        drawTrail(c)
        for (t in touches.values) {
            val p = t.key ?: continue
            if (t.popup != null) drawPopup(c, t) else if (prefs.preview && p.key.type == K.CHAR && !t.gesture && p.key.label != " ") drawPreview(c, p)
        }
    }

    private fun blend(a: Int, b: Int, f: Float): Int {
        fun ch(x: Int, s: Int) = (x shr s) and 0xFF
        val r = (ch(a, 16) * (1 - f) + ch(b, 16) * f).toInt(); val g = (ch(a, 8) * (1 - f) + ch(b, 8) * f).toInt(); val bl = (ch(a, 0) * (1 - f) + ch(b, 0) * f).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private val barIcons = listOf("emoji", "clip", "theme", "settings", "hide")

    private fun drawBar(c: Canvas) {
        val col = colors
        val showSug = suggestions.isNotEmpty() || clipChip != null
        if (showSug && suggestions.isNotEmpty()) {
            val w = width / 3f
            for (i in 0 until 3) {
                val s = suggestions.getOrNull(slot(i)) ?: continue
                if (pressedBar == i) { fill.color = blend(col.bg, col.text, 0.08f); c.drawRoundRect(RectF(i * w + d(4f), d(5f), (i + 1) * w - d(4f), barH - d(5f)), d(8f), d(8f), fill) }
                txt.color = col.text; txt.textSize = d(16f)
                txt.typeface = Typeface.create("sans-serif", if (slot(i) == 0 && boldIndex == 0) Typeface.BOLD else Typeface.NORMAL)
                val shown = ellipsize(s, w - d(16f))
                c.drawText(shown, i * w + w / 2, barH / 2 + d(5.5f), txt)
                if (i < 2) { fill.color = col.sub and 0x55FFFFFF; c.drawRect((i + 1) * w - d(0.5f), d(14f), (i + 1) * w + d(0.5f), barH - d(14f), fill) }
            }
            return
        }
        if (clipChip != null) {
            val r = RectF(d(8f), d(7f), min(width * 0.62f, d(260f)), barH - d(7f))
            fill.color = col.func; c.drawRoundRect(r, r.height() / 2, r.height() / 2, fill)
            drawClip(c, r.left + d(16f), r.centerY(), col.text)
            txt.color = col.text; txt.textSize = d(14f); txt.typeface = Typeface.DEFAULT
            txt.textAlign = Paint.Align.LEFT
            c.drawText(ellipsize(clipChip!!.replace('\n', ' '), r.width() - d(40f)), r.left + d(30f), r.centerY() + d(5f), txt)
            txt.textAlign = Paint.Align.CENTER
            return
        }
        // Araç çubuğu
        val n = barIcons.size; val w = width / n.toFloat()
        barIcons.forEachIndexed { i, id ->
            val cx = i * w + w / 2; val cy = barH / 2
            if (pressedBar == i) { fill.color = blend(col.bg, col.text, 0.1f); c.drawCircle(cx, cy, d(17f), fill) }
            when (id) {
                "emoji" -> drawEmoji(c, cx, cy, d(9f), col.sub)
                "clip" -> drawClip(c, cx, cy, col.sub)
                "theme" -> { stroke.color = col.sub; stroke.strokeWidth = d(1.7f); c.drawCircle(cx, cy, d(8.5f), stroke)
                    fill.color = col.sub; c.drawArc(RectF(cx - d(8.5f), cy - d(8.5f), cx + d(8.5f), cy + d(8.5f)), 90f, 180f, true, fill) }
                "settings" -> { txt.color = col.sub; txt.textSize = d(21f); txt.typeface = Typeface.DEFAULT; c.drawText("⚙\uFE0E", cx, cy + d(7f), txt) }
                "hide" -> { stroke.color = col.sub; stroke.strokeWidth = d(1.8f)
                    val p = Path().apply { moveTo(cx - d(7f), cy - d(3f)); lineTo(cx, cy + d(4f)); lineTo(cx + d(7f), cy - d(3f)) }; c.drawPath(p, stroke) }
            }
        }
    }

    /** Ortadaki kutu en iyi öneri; soldaki 1., sağdaki 2. alternatif. */
    private fun slot(i: Int) = when (i) { 1 -> 0; 0 -> 1; else -> 2 }

    private fun ellipsize(s: String, w: Float): String {
        if (txt.measureText(s) <= w) return s
        var e = s
        while (e.length > 1 && txt.measureText("$e…") > w) e = e.dropLast(1)
        return "$e…"
    }

    private fun drawShift(c: Canvas, r: RectF, color: Int, lock: Boolean) {
        val cx = r.centerX(); val cy = r.centerY(); val s = d(8f)
        val p = Path().apply {
            moveTo(cx, cy - s); lineTo(cx + s, cy); lineTo(cx + s * 0.45f, cy); lineTo(cx + s * 0.45f, cy + s * 0.7f)
            lineTo(cx - s * 0.45f, cy + s * 0.7f); lineTo(cx - s * 0.45f, cy); lineTo(cx - s, cy); close()
        }
        if (shift > 0) { fill.color = color; c.drawPath(p, fill) } else { stroke.color = color; stroke.strokeWidth = d(1.6f); c.drawPath(p, stroke) }
        if (lock) { fill.color = color; c.drawRect(cx - s * 0.45f, cy + s * 0.95f, cx + s * 0.45f, cy + s * 1.2f, fill) }
    }

    private fun drawDel(c: Canvas, r: RectF, color: Int) {
        val cx = r.centerX(); val cy = r.centerY(); val w = d(11f); val hh = d(7.5f)
        stroke.color = color; stroke.strokeWidth = d(1.6f)
        val p = Path().apply {
            moveTo(cx - w, cy); lineTo(cx - w * 0.45f, cy - hh); lineTo(cx + w, cy - hh); lineTo(cx + w, cy + hh); lineTo(cx - w * 0.45f, cy + hh); close()
        }
        c.drawPath(p, stroke)
        val x0 = cx + d(0.5f); val s = d(3f)
        c.drawLine(x0 - s, cy - s, x0 + s, cy + s, stroke); c.drawLine(x0 - s, cy + s, x0 + s, cy - s, stroke)
    }

    private fun drawEnter(c: Canvas, r: RectF, color: Int) {
        val cx = r.centerX(); val cy = r.centerY()
        stroke.color = color; stroke.strokeWidth = d(1.9f)
        when (enterIcon) {
            "search" -> { c.drawCircle(cx - d(2f), cy - d(2f), d(6f), stroke); c.drawLine(cx + d(2.5f), cy + d(2.5f), cx + d(7f), cy + d(7f), stroke) }
            "send" -> { val p = Path().apply { moveTo(cx - d(8f), cy - d(7f)); lineTo(cx + d(9f), cy); lineTo(cx - d(8f), cy + d(7f)); lineTo(cx - d(5f), cy); close() }
                fill.color = color; c.drawPath(p, fill) }
            "go", "next" -> { c.drawLine(cx - d(8f), cy, cx + d(8f), cy, stroke); c.drawLine(cx + d(3f), cy - d(5f), cx + d(8f), cy, stroke); c.drawLine(cx + d(3f), cy + d(5f), cx + d(8f), cy, stroke) }
            "done" -> { val p = Path().apply { moveTo(cx - d(7f), cy); lineTo(cx - d(2f), cy + d(5f)); lineTo(cx + d(8f), cy - d(6f)) }; c.drawPath(p, stroke) }
            else -> { val p = Path().apply { moveTo(cx + d(8f), cy - d(7f)); lineTo(cx + d(8f), cy + d(1f)); lineTo(cx - d(8f), cy + d(1f)) }
                c.drawPath(p, stroke); c.drawLine(cx - d(8f), cy + d(1f), cx - d(4f), cy - d(3f), stroke); c.drawLine(cx - d(8f), cy + d(1f), cx - d(4f), cy + d(5f), stroke) }
        }
    }

    private fun drawEmoji(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        stroke.color = color; stroke.strokeWidth = d(1.6f)
        c.drawCircle(cx, cy, r, stroke)
        fill.color = color
        c.drawCircle(cx - r * 0.35f, cy - r * 0.25f, d(1.3f), fill); c.drawCircle(cx + r * 0.35f, cy - r * 0.25f, d(1.3f), fill)
        c.drawArc(RectF(cx - r * 0.5f, cy - r * 0.2f, cx + r * 0.5f, cy + r * 0.55f), 20f, 140f, false, stroke)
    }

    private fun drawClip(c: Canvas, cx: Float, cy: Float, color: Int) {
        stroke.color = color; stroke.strokeWidth = d(1.6f)
        c.drawRoundRect(RectF(cx - d(7f), cy - d(8f), cx + d(7f), cy + d(9f)), d(2f), d(2f), stroke)
        fill.color = color; c.drawRoundRect(RectF(cx - d(3.5f), cy - d(10f), cx + d(3.5f), cy - d(6f)), d(1.5f), d(1.5f), fill)
    }

    private fun drawPreview(c: Canvas, p: Placed) {
        val r = p.rect; val w = max(r.width() * 1.15f, d(44f)); val hgt = keyH * 1.05f
        val box = RectF(r.centerX() - w / 2, r.top - hgt + d(2f), r.centerX() + w / 2, r.top + d(2f))
        if (box.left < 0) box.offset(-box.left, 0f); if (box.right > width) box.offset(width - box.right, 0f)
        fill.color = if (colors.dark) 0xFF4A4A4A.toInt() else 0xFFFFFFFF.toInt()
        fill.setShadowLayer(d(6f), 0f, d(1.5f), 0x40000000)
        c.drawRoundRect(box, d(10f), d(10f), fill); fill.clearShadowLayer()
        val label = if (lettersMode && shift > 0 && p.key.label.length == 1 && p.key.label[0].isLetter()) p.key.label.uppercase(TR) else p.key.label
        txt.color = colors.text; txt.textSize = d(30f); txt.typeface = Typeface.DEFAULT
        c.drawText(label, box.centerX(), box.centerY() + d(10f), txt)
    }

    private fun drawPopup(c: Canvas, t: Touch) {
        val opts = t.popup ?: return; val p = t.key ?: return
        val cell = max(unitW, d(36f)); val hgt = keyH * 0.95f
        val w = cell * opts.size
        var left = p.rect.centerX() - cell / 2
        if (left + w > width - d(2f)) left = width - d(2f) - w
        if (left < d(2f)) left = d(2f)
        val box = RectF(left, p.rect.top - hgt, left + w, p.rect.top)
        t.popupRect = box
        fill.color = if (colors.dark) 0xFF4A4A4A.toInt() else 0xFFFFFFFF.toInt()
        fill.setShadowLayer(d(8f), 0f, d(2f), 0x50000000)
        c.drawRoundRect(box, d(10f), d(10f), fill); fill.clearShadowLayer()
        opts.forEachIndexed { i, s ->
            val cr = RectF(box.left + i * cell + d(3f), box.top + d(4f), box.left + (i + 1) * cell - d(3f), box.bottom - d(4f))
            if (i == t.popupSel) { fill.color = colors.accent; c.drawRoundRect(cr, d(8f), d(8f), fill) }
            txt.color = if (i == t.popupSel) colors.enterText else colors.text; txt.textSize = d(21f); txt.typeface = Typeface.DEFAULT
            val sLabel = if (lettersMode && shift > 0 && s.length == 1 && s[0].isLetter()) s.uppercase(TR) else s
            c.drawText(sLabel, cr.centerX(), cr.centerY() + d(7.5f), txt)
        }
    }

    private fun drawTrail(c: Canvas) {
        if (!prefs.trail || trail.size < 2) return
        val age = if (trailFade > 0) (SystemClock.uptimeMillis() - trailFade) / 250f else 0f
        if (age >= 1f) { trail.clear(); trailFade = 0; return }
        val n = trail.size
        for (i in 1 until n) {
            val f = i.toFloat() / n
            stroke.color = colors.accent
            stroke.alpha = ((60 + 195 * f) * (1 - age)).toInt().coerceIn(0, 255)
            stroke.strokeWidth = d(2f + 5f * f)
            c.drawLine(trail[i - 1].first, trail[i - 1].second, trail[i].first, trail[i].second, stroke)
        }
        stroke.alpha = 255
        if (trailFade > 0) postInvalidateOnAnimation()
    }

    // ---------- Dokunma ----------

    private fun keyAt(x: Float, y: Float): Placed? {
        placed.firstOrNull { it.rect.contains(x, y) }?.let { return it }
        // boşluklara en yakın tuş
        if (y < barH) return null
        return placed.minByOrNull { val dx = it.rect.centerX() - x; val dy = it.rect.centerY() - y; dx * dx + dy * dy }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex; val id = e.getPointerId(i); val x = e.getX(i); val y = e.getY(i)
                // İkinci parmak basınca birincinin harfini hemen yaz (hızlı yazım)
                touches.values.filter { !it.gesture && it.popup == null && it.key?.key?.type == K.CHAR && !it.consumed }.forEach { t ->
                    t.consumed = true; h.removeCallbacksAndMessages(t); t.key?.let { l.onKey(it.key) }
                }
                touches.entries.removeAll { it.value.consumed }
                if (y < barH) { pressedBar = barIndex(x); touches[id] = Touch(id, null, x, y, SystemClock.uptimeMillis()); invalidate(); return true }
                val p = keyAt(x, y) ?: return true
                val t = Touch(id, p, x, y, SystemClock.uptimeMillis())
                touches[id] = t
                l.feedback(if (p.key.type == K.DEL) 1 else if (p.key.type == K.SPACE) 2 else if (p.key.type == K.ENTER) 3 else 0)
                when (p.key.type) {
                    K.DEL -> h.postAtTime({ repeatDel(t) }, t, SystemClock.uptimeMillis() + 400)
                    K.SPACE -> h.postAtTime({ if (!t.moved) { t.consumed = true; l.onSpaceLong() } }, t, SystemClock.uptimeMillis() + 600)
                    K.CHAR -> {
                        val opts = popupFor(p.key)
                        if (opts.isNotEmpty()) h.postAtTime({ if (!t.gesture) { t.popup = opts; t.popupSel = 0; l.feedback(4); invalidate() } }, t,
                            SystemClock.uptimeMillis() + prefs.longPressMs)
                    }
                    else -> {}
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                for (pi in 0 until e.pointerCount) {
                    val t = touches[e.getPointerId(pi)] ?: continue
                    val x = e.getX(pi); val y = e.getY(pi)
                    if (t.key == null) continue
                    val k = t.key!!.key
                    val dx = x - t.x0
                    if (t.popup != null) {
                        val box = t.popupRect ?: continue
                        val cell = box.width() / t.popup!!.size
                        val s = ((x - box.left) / cell).toInt().coerceIn(0, t.popup!!.size - 1)
                        if (s != t.popupSel) { t.popupSel = s; invalidate() }
                        continue
                    }
                    when (k.type) {
                        K.SPACE -> if (abs(dx) > d(14f) || t.moved) {
                            if (!t.moved) { t.moved = true; h.removeCallbacksAndMessages(t) }
                            val step = d(11f)
                            val total = (dx / step).toInt()
                            val diff = total - t.cursorAcc.toInt()
                            if (diff != 0) { l.onCursor(diff); t.cursorAcc = total.toFloat() }
                        }
                        K.DEL -> if (dx < -d(20f)) {
                            h.removeCallbacksAndMessages(t); t.moved = true
                            t.delWords = (-(dx + d(20f)) / d(28f)).toInt() + 1
                            invalidate()
                        } else if (t.moved) t.delWords = 0
                        K.CHAR -> {
                            if (!t.gesture && prefs.gesture && lettersMode && touches.size == 1 && t.key!!.key.label.let { it.length == 1 && it[0].isLetter() } &&
                                (abs(dx) > unitW * 0.65f || abs(y - t.y0) > keyH * 0.6f)) {
                                t.gesture = true; h.removeCallbacksAndMessages(t)
                                trail.clear(); trailFade = 0; trail.add(t.x0 to t.y0)
                                l.onGestureStart()
                            }
                            if (t.gesture) {
                                for (hi in 0 until e.historySize) trail.add(e.getHistoricalX(pi, hi) to e.getHistoricalY(pi, hi))
                                trail.add(x to y); invalidate()
                            } else {
                                // parmak başka tuşa kaydıysa o tuşu seç (popup açılmamışsa)
                                val np = keyAt(x, y)
                                if (np != null && np !== t.key && np.key.type == K.CHAR && !prefs.gesture) { t.key = np; h.removeCallbacksAndMessages(t); invalidate() }
                            }
                        }
                        else -> {}
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex; val id = e.getPointerId(i)
                val t = touches.remove(id)
                if (t != null) { h.removeCallbacksAndMessages(t); release(t, e.getX(i), e.getY(i)) }
                if (e.actionMasked == MotionEvent.ACTION_UP) { touches.values.forEach { h.removeCallbacksAndMessages(it) }; touches.clear() }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { touches.values.forEach { h.removeCallbacksAndMessages(it) }; touches.clear(); pressedBar = -1; invalidate() }
        }
        return true
    }

    private fun barIndex(x: Float): Int {
        if (suggestions.isNotEmpty()) return (x / (width / 3f)).toInt().coerceIn(0, 2)
        if (clipChip != null) return if (x < min(width * 0.62f, d(260f))) 10 else -1
        return (x / (width / barIcons.size.toFloat())).toInt().coerceIn(0, barIcons.size - 1)
    }

    private fun release(t: Touch, x: Float, y: Float) {
        if (t.key == null) {
            val bi = pressedBar; pressedBar = -1
            if (bi < 0 || y > barH) return
            when {
                suggestions.isNotEmpty() -> { val s = slot(bi); if (SystemClock.uptimeMillis() - t.t0 > 500) l.onSuggestionLong(s) else l.onSuggestion(s) }
                bi == 10 -> clipChip?.let { l.onText(it); clipChip = null }
                else -> l.onToolbar(barIcons[bi])
            }
            return
        }
        if (t.consumed) return
        val k = t.key!!.key
        if (t.gesture) {
            val pts = ArrayList(trail)
            trailFade = SystemClock.uptimeMillis(); postInvalidateOnAnimation()
            l.onGesture(pts); return
        }
        t.popup?.let { opts -> l.onText(opts[t.popupSel]); return }
        when (k.type) {
            K.SPACE -> if (!t.moved) l.onKey(k)
            K.DEL -> when {
                t.delWords > 0 -> l.onDeleteWords(t.delWords)
                !t.repeating && !t.moved -> l.onKey(k)
            }
            else -> l.onKey(k)
        }
    }

    private fun repeatDel(t: Touch) {
        if (!touches.containsValue(t) || t.moved) return
        t.repeating = true
        val held = SystemClock.uptimeMillis() - t.t0
        if (held > 2400) l.onDeleteWords(1) else l.onKey(t.key!!.key)
        h.postAtTime({ repeatDel(t) }, t, SystemClock.uptimeMillis() + if (held > 2400) 160 else 55)
    }

    private fun popupFor(k: Key): List<String> {
        if (k.popup.isEmpty()) return emptyList()
        return if (k.hint != null && prefs.hints) k.popup else k.popup
    }
}
