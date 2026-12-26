package com.barslan.ada

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Karttaki düğme. [color] verilmezse saydam cam düğme olur. */
data class Act(val label: String, val color: Int? = null, val run: () -> Unit)

/**
 * Adada gösterilecek tek bir öğe. [id] aynı kaldıkça kart açık kalır, yalnızca içeriği yenilenir.
 * [progress]: 0..1 ilerleme, belirsizse -1, yoksa null. [more]: gruplanmış ek bildirim sayısı.
 * [image]: albüm kapağı ya da kişi fotoğrafı. [timer]: sayaç başlangıcı (countDown ise bitişi), saat olarak ms.
 * [brief]: kısa süre görünüp kaybolan bildirim. [duration]/[position]: müziğin süresi ve o anki yeri.
 */
class Show(
    val id: String,
    val pkg: String,
    val title: String,
    val text: String,
    val call: Boolean = false,
    val progress: Float? = null,
    val more: Int = 0,
    val media: Boolean = false,
    val playing: Boolean = false,
    val image: Bitmap? = null,
    val timer: Long? = null,
    val countDown: Boolean = false,
    val brief: Boolean = false,
    val duration: Long = 0,
    val position: () -> Long = { 0L },
    val acts: List<Act> = emptyList(),
    val tap: (() -> Unit)? = null,
)

/** Bildirimin kendi işlemini başlatır (Android 14+ arka plandan açma izni ister). */
fun PendingIntent.fire(c: Context) {
    val o = if (Build.VERSION.SDK_INT >= 34) {
        ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
    } else null
    runCatching { send(c, 0, null, null, null, null, o) }
}

/** Ada'nın ayarları: açık/kapalı, gösterilecek olaylar ve uygulama bazlı izinler. */
object AdaPrefs {
    private const val NAME = "ada"
    fun prefs(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    fun on(c: Context): Boolean = prefs(c).getBoolean("on", true)
    fun notifications(c: Context): Boolean = prefs(c).getBoolean("notif", true)
    fun music(c: Context): Boolean = prefs(c).getBoolean("music", true)
    fun calls(c: Context): Boolean = prefs(c).getBoolean("calls", true)

    /** Bildirim gönderen uygulamalar (ayarlarda listelenir). */
    fun seen(c: Context): Set<String> = prefs(c).getStringSet("seen", emptySet()) ?: emptySet()
    fun markSeen(c: Context, pkg: String) {
        if (pkg in seen(c)) return
        prefs(c).edit().putStringSet("seen", seen(c) + pkg).apply()
    }

    private fun off(c: Context): Set<String> = prefs(c).getStringSet("off", emptySet()) ?: emptySet()
    /** Kapalı uygulamalar hapta hiç gösterilmez. */
    fun allowed(c: Context, pkg: String): Boolean = pkg !in off(c)
    fun setAllowed(c: Context, pkg: String, ok: Boolean) {
        val s = off(c).toMutableSet()
        if (ok) s.remove(pkg) else s.add(pkg)
        prefs(c).edit().putStringSet("off", s).apply()
    }
}

/**
 * Sıvı cam ada: kapalıyken kamerayı saran küçük siyah hap, açılınca kameradan damla gibi süzülen cam kart.
 * Hapa dokununca ya da aşağı çekince kart açılır; yukarı kaydırınca, dışarı dokununca ya da bir süre sonra toplanır.
 * Yatay ekranda (video, oyun) gizlenir.
 */
class IslandOverlay(base: Context) {
    /** "prev", "toggle" ya da "next". */
    var onControl: ((String) -> Unit)? = null
    var onSeek: ((Long) -> Unit)? = null
    /** Kısa bildirim elle kapatıldı. */
    var onDismiss: (() -> Unit)? = null

    private enum class Mode { HIDDEN, COMPACT, CARD }

    private val c = base
    private val font = runCatching { base.resources.getFont(R.font.montserrat) }.getOrDefault(Typeface.DEFAULT)
    private val regular = weight(400)
    private val semi = weight(600)
    private val wm = c.getSystemService(WindowManager::class.java)!!
    private val handler = Handler(Looper.getMainLooper())
    private val dens = c.resources.displayMetrics.density
    private val root = LiquidView(c)
    private var mode = Mode.HIDDEN
    private var item: Show? = null
    private var tintKey = ""
    private var imageOf: Pair<String, Bitmap>? = null
    private var anim: ValueAnimator? = null

    // Ölçüler (ekran koordinatları)
    private var screenW = 0
    private val pillRect = RectF()
    private val cardRect = RectF()

    // Hap
    private val pill = FrameLayout(c)
    private val pillIcon = ImageView(c)
    private val pillBars = BarsView(c)
    private val pillText = label(13f, true)

    // Kart
    private val card = LinearLayout(c)
    private val head = label(13f, false)
    private val image = ImageView(c)
    private val title = label(19f, true)
    private val sub = label(15f, false)
    private val clock = label(22f, true)
    private val bars = BarsView(c)
    private val lineRow = LinearLayout(c)
    private val timeA = label(13f, false)
    private val timeB = label(13f, false)
    private val line = LineView(c)
    private val controls = LinearLayout(c)
    private val toggle = ImageView(c)
    private val acts = LinearLayout(c)

    private val collapse = Runnable { if (mode == Mode.CARD) go(Mode.COMPACT) }
    private val tick = object : Runnable {
        override fun run() {
            handler.removeCallbacks(this)
            val i = item ?: return
            if (mode == Mode.HIDDEN) return
            clockTexts(i)
            if (i.timer != null || (i.media && i.playing && mode == Mode.CARD)) handler.postDelayed(this, 500)
        }
    }

    private val params = WindowManager.LayoutParams(
        1, 1,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
    }

    init {
        buildPill()
        buildCard()
        root.addView(pill, FrameLayout.LayoutParams(1, 1))
        root.addView(card, FrameLayout.LayoutParams(1, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.onTouched = { if (mode == Mode.CARD) keepOpen() }
        root.onTap = {
            val i = item
            if (mode == Mode.COMPACT) {
                go(Mode.CARD)
            } else if (mode == Mode.CARD && i?.tap != null) {
                i.tap.invoke()
                close()
            }
        }
        root.onSwipe = { up ->
            if (up && mode == Mode.CARD) close() else if (!up && mode == Mode.COMPACT) go(Mode.CARD)
        }
        root.onOutside = { if (mode == Mode.CARD && item?.brief != true) go(Mode.COMPACT) }
    }

    private fun buildPill() {
        round(pillIcon, 9)
        pill.addView(pillIcon, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER_VERTICAL or Gravity.LEFT).apply { leftMargin = dp(9) })
        pill.addView(pillBars, FrameLayout.LayoutParams(dp(22), dp(18), Gravity.CENTER_VERTICAL or Gravity.RIGHT).apply { rightMargin = dp(13) })
        pill.addView(pillText, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL or Gravity.RIGHT).apply { rightMargin = dp(11) })
    }

    private fun buildCard() {
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(20), dp(13), dp(20), dp(22))
        head.setTextColor(SOFT)
        card.addView(head)

        val row = LinearLayout(c)
        row.gravity = Gravity.CENTER_VERTICAL
        round(image, 17)
        row.addView(image, LinearLayout.LayoutParams(dp(68), dp(68)).apply { rightMargin = dp(15) })
        val texts = LinearLayout(c)
        texts.orientation = LinearLayout.VERTICAL
        sub.setTextColor(SOFT)
        texts.addView(title)
        texts.addView(sub, wrap().apply { topMargin = dp(2) })
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(bars, LinearLayout.LayoutParams(dp(24), dp(24)).apply { leftMargin = dp(12) })
        row.addView(clock, wrap().apply { leftMargin = dp(12) })
        card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        lineRow.gravity = Gravity.CENTER_VERTICAL
        timeA.setTextColor(SOFT)
        timeB.setTextColor(SOFT)
        lineRow.addView(timeA, wrap().apply { rightMargin = dp(12) })
        lineRow.addView(line, LinearLayout.LayoutParams(0, dp(28), 1f))
        lineRow.addView(timeB, wrap().apply { leftMargin = dp(12) })
        card.addView(lineRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        controls.gravity = Gravity.CENTER
        val prev = ImageView(c).apply { setImageResource(R.drawable.ic_prev); contentDescription = "Önceki"; setOnClickListener { press("prev") } }
        val next = ImageView(c).apply { setImageResource(R.drawable.ic_next); contentDescription = "Sonraki"; setOnClickListener { press("next") } }
        toggle.contentDescription = "Oynat ya da duraklat"
        toggle.setOnClickListener { press("toggle") }
        toggle.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x26FFFFFF); setStroke(dp(1), 0x59FFFFFF) }
        for (b in listOf(prev, toggle, next)) {
            val size = if (b === toggle) 60 else 50
            val pad = if (b === toggle) 14 else 11
            b.setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
            controls.addView(b, LinearLayout.LayoutParams(dp(size), dp(size)).apply { leftMargin = dp(16); rightMargin = dp(16) })
        }
        card.addView(controls, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        card.addView(acts, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
    }

    private fun press(what: String) {
        keepOpen()
        onControl?.invoke(what)
    }

    /** [open]: kart kendiliğinden açılsın (yeni bildirim, gelen arama). */
    fun show(next: Show, open: Boolean = false) {
        if (!Settings.canDrawOverlays(c)) return
        if (c.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            hide()
            return
        }
        val same = item?.id == next.id && mode != Mode.HIDDEN
        item = next
        bind(next)
        go(if (open || (same && mode == Mode.CARD)) Mode.CARD else Mode.COMPACT, restart = open || !same)
    }

    fun hide() {
        if (mode == Mode.HIDDEN) return
        mode = Mode.HIDDEN
        item = null
        handler.removeCallbacks(collapse)
        handler.removeCallbacks(tick)
        animate(dropRect(), 0f, 240) {
            if (mode == Mode.HIDDEN) runCatching { wm.removeViewImmediate(root) }
        }
    }

    /** Elle kapatma: kısa bildirim tamamen gider, diğerleri hapa döner. */
    private fun close() {
        if (mode == Mode.HIDDEN) return
        if (item?.brief == true) onDismiss?.invoke() else go(Mode.COMPACT)
    }

    private fun keepOpen() {
        handler.removeCallbacks(collapse)
        if (item?.brief != true) handler.postDelayed(collapse, if (item?.call == true) 10000L else 6000L)
    }

    private fun go(to: Mode, restart: Boolean = true) {
        measure()
        val fresh = root.parent == null
        if (fresh) {
            root.body.set(dropRect())
            root.open = 0f
        }
        val from = mode
        mode = to
        if (to == Mode.CARD) {
            if (restart || from != Mode.CARD) keepOpen()
            window(true)
            // Boy değişmediyse her saniye gelen güncellemede yeniden canlandırma
            if (from != to || fresh || abs(root.body.bottom - cardRect.bottom) > 1f) {
                animate(cardRect, 1f, if (from == Mode.CARD) 260 else 520)
            }
        } else {
            handler.removeCallbacks(collapse)
            if (from != to || fresh) animate(pillRect, 0f, if (fresh) 380 else 300) { if (mode == Mode.COMPACT) window(false) }
            if (fresh) window(false)
        }
        if (fresh && runCatching { wm.addView(root, params) }.isFailure) {
            mode = Mode.HIDDEN
            anim?.cancel()
            return
        }
        root.invalidate()
        tick.run()
    }

    private fun animate(to: RectF, open: Float, ms: Long, end: (() -> Unit)? = null) {
        anim?.cancel()
        val a = RectF(root.body)
        val b = RectF(to)
        val o = root.open
        val grow = open > o
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            interpolator = if (grow) OvershootInterpolator(0.9f) else DecelerateInterpolator(1.6f)
            addUpdateListener {
                val t = it.animatedValue as Float
                // Yana taşma ekranın dışına çıkmasın; sıvı esneme yalnızca aşağı doğru
                val s = min(t, 1f)
                root.body.set(lerp(a.left, b.left, s), lerp(a.top, b.top, s), lerp(a.right, b.right, s), lerp(a.bottom, b.bottom, t))
                root.open = lerp(o, open, s).coerceIn(0f, 1f)
                fade()
                root.invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var stopped = false
                override fun onAnimationCancel(animation: Animator) { stopped = true }
                override fun onAnimationEnd(animation: Animator) { if (!stopped) end?.invoke() }
            })
            start()
        }
        fade()
    }

    private fun fade() {
        val o = root.open
        card.alpha = ((o - 0.5f) / 0.5f).coerceIn(0f, 1f)
        card.visibility = if (card.alpha > 0f) View.VISIBLE else View.INVISIBLE
        // Hap içeriği, hap tam boyuna yaklaşınca belirir
        val full = (root.body.width() / max(1f, pillRect.width())).coerceIn(0f, 1f)
        pill.alpha = (1f - o * 3f).coerceIn(0f, 1f) * ((full - 0.7f) / 0.3f).coerceIn(0f, 1f)
        pill.visibility = if (pill.alpha > 0f) View.VISIBLE else View.INVISIBLE
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun dropRect(): RectF {
        val r = root.camR + dp(3)
        return RectF(root.camX - r, root.camY - r, root.camX + r, root.camY + r)
    }

    /** Pencere hapta küçük, kartta geniştir; böylece hap ekranda gereksiz yer kapatmaz. */
    private fun window(big: Boolean) {
        val left = if (big) 0f else pillRect.left - dp(6)
        params.x = left.toInt()
        params.y = 0
        params.width = if (big) screenW else (pillRect.width() + dp(12)).toInt()
        params.height = ((if (big) cardRect.bottom + dp(26) else pillRect.bottom + dp(14))).toInt()
        root.origin = params.x.toFloat()
        (pill.layoutParams as FrameLayout.LayoutParams).apply {
            width = pillRect.width().toInt()
            height = pillRect.height().toInt()
            leftMargin = (pillRect.left - params.x).toInt()
            topMargin = pillRect.top.toInt()
        }
        (card.layoutParams as FrameLayout.LayoutParams).apply {
            width = cardRect.width().toInt()
            leftMargin = (cardRect.left - params.x).toInt()
            topMargin = cardRect.top.toInt()
        }
        root.requestLayout()
        if (root.parent != null) runCatching { wm.updateViewLayout(root, params) }
    }

    private fun measure() {
        screenW = c.resources.displayMetrics.widthPixels
        var status = dp(28)
        var cut: Rect? = null
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            val m = wm.currentWindowMetrics
            screenW = m.bounds.width()
            status = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            cut = m.windowInsets.displayCutout?.boundingRects?.firstOrNull { it.top < status }
        }
        // Kamera ortada değilse (köşede ya da yoksa) ada yine üst ortada durur
        val hole = cut?.takeIf { abs(it.centerX() - screenW / 2) < screenW / 6 }
        val x = hole?.exactCenterX() ?: (screenW / 2f)
        val y = hole?.exactCenterY() ?: max(status / 2f, dp(14).toFloat())
        root.camX = x
        root.camY = y
        root.camR = (min(hole?.width() ?: 0, hole?.height() ?: 0) / 2f).coerceIn(dp(9).toFloat(), dp(14).toFloat())

        // Durum çubuğuna yapılan dokunuşlar bize gelmez; hap bu yüzden çubuğun biraz altına sarkar
        val half = dp(if (item?.media == true) 62 else 72).toFloat()
        pillRect.set(x - half, max(dp(2).toFloat(), y - dp(21)), x + half, max(y + dp(21), status + dp(12).toFloat()))

        val w = min(screenW - dp(16), dp(440))
        val top = max(status - dp(8).toFloat(), y + root.camR + dp(5) + dp(3))
        card.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        cardRect.set((screenW - w) / 2f, top, (screenW + w) / 2f, top + card.measuredHeight)
    }

    private fun bind(i: Show) {
        val img = i.image ?: appIcon(i.pkg)
        val key = if (i.call) "call" else if (i.media) i.id + i.title + i.text + (i.image != null) else i.pkg
        if (key != tintKey) {
            tintKey = key
            root.tint = Glass.tint(img, i.image != null)
        }
        val color = root.tint?.color ?: Color.WHITE

        pillIcon.setImageBitmap(img)
        pillBars.visibility = if (i.media) View.VISIBLE else View.GONE
        pillBars.color = color
        pillBars.playing = i.playing
        pillText.visibility = if (i.media) View.GONE else View.VISIBLE
        pillText.setTextColor(if (i.call) GREEN else Color.WHITE)

        head.text = (if (i.media) "Müzik" else appName(i.pkg)) + if (i.more > 0) "  +${i.more}" else ""
        image.setImageBitmap(img)
        title.text = i.title
        title.maxLines = 1
        sub.text = i.text
        sub.maxLines = if (i.media) 1 else 3
        sub.visibility = if (i.text.isBlank()) View.GONE else View.VISIBLE
        bars.visibility = if (i.media) View.VISIBLE else View.GONE
        bars.color = Glass.mix(color, Color.WHITE, 0.2f)
        bars.playing = i.playing
        clock.visibility = if (i.timer != null) View.VISIBLE else View.GONE

        val seekable = i.media && i.duration > 0
        lineRow.visibility = if (seekable || i.progress != null) View.VISIBLE else View.GONE
        timeA.visibility = if (seekable) View.VISIBLE else View.GONE
        timeB.visibility = if (seekable || (i.progress ?: -1f) >= 0f) View.VISIBLE else View.GONE
        line.onSeek = if (seekable) { f -> keepOpen(); onSeek?.invoke((f * i.duration).toLong()) } else null
        if (i.progress != null) {
            line.value = i.progress
            timeB.text = "%${(i.progress * 100).toInt()}"
        }
        controls.visibility = if (i.media) View.VISIBLE else View.GONE
        toggle.setImageResource(if (i.playing) R.drawable.ic_pause else R.drawable.ic_play)

        acts.visibility = if (i.acts.isEmpty()) View.GONE else View.VISIBLE
        acts.removeAllViews()
        i.acts.forEachIndexed { n, a ->
            val b = label(15f, true)
            b.text = a.label
            b.gravity = Gravity.CENTER
            b.setPadding(dp(10), 0, dp(10), 0)
            b.background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(a.color ?: 0x2EFFFFFF)
                if (a.color == null) setStroke(dp(1), 0x40FFFFFF)
            }
            b.setOnClickListener { a.run(); close() }
            acts.addView(b, LinearLayout.LayoutParams(0, dp(44), 1f).apply { if (n > 0) leftMargin = dp(10) })
        }
        clockTexts(i)
    }

    /** Saniyeyle değişen yazılar: müzik süresi ve sayaç. */
    private fun clockTexts(i: Show) {
        if (i.media && i.duration > 0) {
            val p = i.position().coerceIn(0, i.duration)
            line.value = p / i.duration.toFloat()
            timeA.text = time(p)
            timeB.text = time(i.duration)
        }
        val t = i.timer?.let { val n = System.currentTimeMillis(); max(0L, if (i.countDown) it - n else n - it) }
        if (t != null) clock.text = time(t)
        pillText.text = when {
            t != null -> time(t)
            i.progress != null -> if (i.progress >= 0f) "%${(i.progress * 100).toInt()}" else "•••"
            i.call -> "Arama"
            i.more > 0 -> "+${i.more}"
            else -> "Yeni"
        }
    }

    private fun time(ms: Long): String {
        val s = ms / 1000
        val mm = s / 60 % 60
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, mm, s % 60) else "%d:%02d".format(mm, s % 60)
    }

    private fun appIcon(pkg: String): Bitmap {
        imageOf?.let { if (it.first == pkg) return it.second }
        val b = runCatching { Glass.bitmap(c.packageManager.getApplicationIcon(pkg), dp(64)) }
            .getOrElse { Bitmap.createBitmap(dp(64), dp(64), Bitmap.Config.ARGB_8888) }
        imageOf = pkg to b
        return b
    }

    private fun appName(pkg: String): String = runCatching {
        c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun label(size: Float, bold: Boolean) = TextView(c).apply {
        setTextColor(Color.WHITE)
        textSize = size
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        fontFeatureSettings = "tnum"
        typeface = if (bold) semi else regular
    }

    private fun weight(w: Int): Typeface = runCatching {
        Typeface.Builder(c.resources, R.font.montserrat).setFontVariationSettings("'wght' $w").build()
    }.getOrNull() ?: font

    private fun round(v: ImageView, r: Int) {
        v.scaleType = ImageView.ScaleType.CENTER_CROP
        v.background = GradientDrawable().apply { cornerRadius = dp(r).toFloat(); setColor(0x1AFFFFFF) }
        v.outlineProvider = ViewOutlineProvider.BACKGROUND
        v.clipToOutline = true
    }

    private fun wrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun dp(v: Int): Int = (v * dens + 0.5f).toInt()

    companion object {
        const val SOFT = 0xCCFFFFFF.toInt()
        const val GREEN = 0xFF34C759.toInt()
        const val RED = 0xFFFF3B30.toInt()
    }
}
