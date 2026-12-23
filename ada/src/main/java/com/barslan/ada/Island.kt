package com.barslan.ada

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Adada gösterilecek tek bir öğe.
 * [call]: arama. [progress]: 0..1 ilerleme, belirsizse -1, ilerleme yoksa null. [more]: gruplanmış ek bildirim sayısı.
 */
data class Show(
    val pkg: String,
    val title: String,
    val text: String,
    val call: Boolean = false,
    val progress: Float? = null,
    val more: Int = 0,
)

/** Ada'nın ayarları: açık/kapalı ve hangi olayların gösterileceği. */
object AdaPrefs {
    private const val NAME = "ada"
    fun prefs(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    fun on(c: Context): Boolean = prefs(c).getBoolean("on", true)
    fun notifications(c: Context): Boolean = prefs(c).getBoolean("notif", true)
    fun music(c: Context): Boolean = prefs(c).getBoolean("music", true)
    fun calls(c: Context): Boolean = prefs(c).getBoolean("calls", true)
}

/**
 * Xiaomi Super Island tarzında hap: kamera çentiğinin ortasında, tam yuvarlak, yarı saydam cam görünümlü.
 * Yuvarlak uygulama ikonu, iki satır metin, ilerleme çubuğu ve "+N" grup rozeti.
 * Aramalar yeşil. Yalnızca gösterir; ekrandaki dokunuşları engellemez.
 * Çentik bilgisi yoksa üst ortada durur.
 */
class IslandOverlay(private val c: Context) {
    private val wm = c.getSystemService(WindowManager::class.java)!!
    private val glassBg = GradientDrawable().apply { setColor(GLASS); setStroke(dp(1), GLASS_EDGE) }
    private val callBg = GradientDrawable().apply { setColor(GREEN) }
    private val pill = LinearLayout(c)
    private val icon = ImageView(c)
    private val texts = LinearLayout(c)
    private val title = TextView(c)
    private val sub = TextView(c)
    private val bar = ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal)
    private val badge = TextView(c)
    private var lastKey = ""
    private var hiding = false
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }

    init {
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.setPadding(dp(7), 0, dp(20), 0)
        pill.background = glassBg
        // Açılış ve kapanış animasyonu ortadan büyüsün/küçülsün
        pill.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            v.pivotX = v.width / 2f
            v.pivotY = v.height / 2f
        }

        icon.layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(12) }
        icon.scaleType = ImageView.ScaleType.CENTER_CROP
        icon.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x26FFFFFF) }
        icon.outlineProvider = ViewOutlineProvider.BACKGROUND
        icon.clipToOutline = true
        pill.addView(icon)

        texts.orientation = LinearLayout.VERTICAL
        title.setTextColor(WHITE)
        title.textSize = 16f
        title.typeface = Typeface.DEFAULT_BOLD
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        title.maxWidth = dp(260)
        sub.setTextColor(0xB3FFFFFF.toInt())
        sub.textSize = 13f
        sub.maxLines = 1
        sub.ellipsize = TextUtils.TruncateAt.END
        sub.maxWidth = dp(260)
        bar.layoutParams = LinearLayout.LayoutParams(dp(170), dp(4)).apply { topMargin = dp(4) }
        bar.max = 1000
        bar.progressTintList = ColorStateList.valueOf(WHITE)
        bar.progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
        bar.visibility = View.GONE
        texts.addView(title)
        texts.addView(sub)
        texts.addView(bar)
        pill.addView(texts, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        badge.setTextColor(BLACK)
        badge.textSize = 10f
        badge.typeface = Typeface.DEFAULT_BOLD
        badge.setPadding(dp(6), dp(2), dp(6), dp(2))
        badge.background = GradientDrawable().apply { setColor(WHITE); cornerRadius = dp(10).toFloat() }
        badge.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { leftMargin = dp(8) }
        badge.visibility = View.GONE
        pill.addView(badge)
    }

    fun show(item: Show) {
        if (!Settings.canDrawOverlays(c)) return
        val key = item.pkg + "|" + item.title + "|" + item.text + "|" + item.call + "|" + item.more + "|" + item.progress
        val changed = key != lastKey
        lastKey = key

        icon.setImageDrawable(runCatching { c.packageManager.getApplicationIcon(item.pkg) }.getOrNull())
        title.text = item.title
        sub.text = item.text
        sub.visibility = if (item.text.isBlank()) View.GONE else View.VISIBLE
        val p = item.progress
        if (p == null) {
            bar.visibility = View.GONE
        } else {
            bar.visibility = View.VISIBLE
            bar.isIndeterminate = p < 0f
            if (p >= 0f) bar.progress = (p * 1000).toInt().coerceIn(0, 1000)
        }
        badge.text = "+${item.more}"
        badge.visibility = if (item.more > 0) View.VISIBLE else View.GONE
        pill.background = if (item.call) callBg else glassBg
        place()

        if (pill.parent != null) {
            if (hiding) {
                // Kapanırken yeniden geldi: kapanışı iptal edip aç
                hiding = false
                pill.animate().cancel()
                pill.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
            }
            runCatching { wm.updateViewLayout(pill, params) }
            if (changed) {
                texts.alpha = 0.35f
                texts.animate().alpha(1f).setDuration(200).start()
            }
        } else {
            pill.animate().cancel()
            pill.alpha = 0f
            pill.scaleX = 0.35f
            pill.scaleY = 0.6f
            if (runCatching { wm.addView(pill, params) }.isSuccess) {
                hiding = false
                pill.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(340).setInterpolator(OvershootInterpolator(0.8f)).start()
            }
        }
    }

    fun hide() {
        if (pill.parent == null || hiding) return
        hiding = true
        pill.animate().cancel()
        pill.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(200).withEndAction {
            if (hiding) {
                hiding = false
                runCatching { wm.removeView(pill) }
            }
        }.start()
    }

    /** Hapı çentiğin merkezine ve yüksekliğine hizalar. */
    private fun place() {
        var screenW = c.resources.displayMetrics.widthPixels
        var cut: Rect? = null
        if (Build.VERSION.SDK_INT >= 30) {
            val m = wm.currentWindowMetrics
            screenW = m.bounds.width()
            cut = m.windowInsets.displayCutout?.boundingRects?.firstOrNull()
        }
        val h = maxOf(cut?.height() ?: 0, dp(46))
        pill.minimumHeight = h
        glassBg.cornerRadius = h / 2f
        callBg.cornerRadius = h / 2f
        if (cut != null) {
            params.x = cut.centerX() - screenW / 2
            params.y = cut.centerY() - h / 2
        } else {
            params.x = 0
            params.y = dp(4)
        }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics).toInt()

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val GREEN = 0xFF34C759.toInt()
        const val GLASS = 0xE6121417.toInt()
        const val GLASS_EDGE = 0x33FFFFFF
    }
}
