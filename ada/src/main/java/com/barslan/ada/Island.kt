package com.barslan.ada

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Adada gösterilecek tek bir öğe. [call] arama mı, [pkg] kaynak uygulamanın paketi. */
data class Show(val pkg: String, val title: String, val text: String, val call: Boolean = false)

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
 * Kamera çentiğinin ortasında duran siyah hap. Yalnızca gösterir; ekrandaki dokunuşları engellemez.
 * Çentik bilgisi yoksa (eski cihazlar, çentiksiz ekranlar) üst ortada durur.
 */
class IslandOverlay(private val c: Context) {
    private val wm = c.getSystemService(WindowManager::class.java)!!
    private val pill = LinearLayout(c)
    private val icon = ImageView(c)
    private val label = TextView(c)
    private var attached = false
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
        pill.setPadding(dp(10), 0, dp(16), 0)
        pill.background = GradientDrawable().apply {
            setColor(0xFF000000.toInt())
            cornerRadius = dp(64).toFloat()
        }
        icon.layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
        pill.addView(icon)
        label.setTextColor(0xFFFFFFFF.toInt())
        label.textSize = 13f
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        label.maxWidth = dp(280)
        label.setPadding(dp(8), 0, 0, 0)
        pill.addView(
            label,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
    }

    fun show(item: Show) {
        if (!Settings.canDrawOverlays(c)) return
        icon.setImageDrawable(runCatching { c.packageManager.getApplicationIcon(item.pkg) }.getOrNull())
        label.text = listOf(item.title, item.text).filter { it.isNotBlank() }.joinToString("  ·  ")
        place()
        if (attached) {
            runCatching { wm.updateViewLayout(pill, params) }
        } else if (runCatching { wm.addView(pill, params) }.isSuccess) {
            attached = true
            pill.alpha = 0f
            pill.animate().alpha(1f).setDuration(220).start()
        }
    }

    fun hide() {
        if (!attached) return
        attached = false
        runCatching { wm.removeView(pill) }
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
        val h = maxOf(cut?.height() ?: 0, dp(34))
        pill.minimumHeight = h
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
}
