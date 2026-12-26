package com.barslan.kenar

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.SweepGradient
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.RoundedCorner
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator

val RENKLER = listOf(0xFF22D47F, 0xFF3D8BFF, 0xFFFF4F8B, 0xFFFFB02E, 0xFFA06BFF, 0xFF22D3EE, 0xFFFF5A45, 0xFFFFFFFF).map { it.toInt() }

object Ayar {
    fun p(c: Context) = c.getSharedPreferences("kenar", Context.MODE_PRIVATE)
    fun acik(c: Context, k: String, v: Boolean = true) = p(c).getBoolean(k, v)
    fun sure(c: Context) = p(c).getInt("sure", 6)
    fun gorulen(c: Context): Set<String> = p(c).getStringSet("gorulen", emptySet())!!.toSet()
    fun ekle(c: Context, pkg: String) { val s = gorulen(c); if (pkg !in s) p(c).edit().putStringSet("gorulen", s + pkg).apply() }
    fun kapali(c: Context, pkg: String) = p(c).getBoolean("kapali_$pkg", false)
    /** Kullanıcının seçtiği renk; yoksa uygulama adına göre sabit bir renk. */
    fun renk(c: Context, pkg: String): Int = RENKLER[p(c).getInt("renk_$pkg", varsayilan(pkg)).coerceIn(RENKLER.indices)]
    fun renkNo(c: Context, pkg: String) = p(c).getInt("renk_$pkg", varsayilan(pkg))
    private fun varsayilan(pkg: String) = when {
        listOf("whatsapp", "mesaj", "messag", "sms", "mms").any { it in pkg } -> 0
        listOf("telefon", "dialer", "incallui", "phone").any { it in pkg } -> 1
        listOf("instagram", "facebook", "twitter", "tiktok", "musically", "snapchat").any { it in pkg } -> 2
        listOf("takvim", "calendar", "saat", "clock").any { it in pkg } -> 3
        else -> (pkg.hashCode() and 0x7fffffff) % 7
    }
    /** Seçilmediyse telefonun "kilit ekranında bildirim içeriğini göster" ayarına uyar. */
    fun icerik(c: Context) = p(c).getBoolean("icerik", runCatching { Settings.Secure.getInt(c.contentResolver, "lock_screen_allow_private_notifications", 1) }.getOrDefault(1) == 1)
}

/** Ekranın çevresinde dolaşan ışık. */
class IsikView(c: Context, private val renk: Int) : View(c) {
    private val boya = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val m = Matrix()
    private var aci = 0f
    private var parlak = 0f
    private var kose = 40f * resources.displayMetrics.density
    private var degrade: SweepGradient? = null
    private val don = ValueAnimator.ofFloat(0f, 360f).apply { duration = 2600; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator(); addUpdateListener { aci = it.animatedValue as Float; invalidate() } }
    private val belir = ValueAnimator.ofFloat(0f, 1f).apply { duration = 450; addUpdateListener { parlak = it.animatedValue as Float; invalidate() } }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT >= 31) rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.takeIf { it > 0 }?.let { kose = it.toFloat() }
        don.start(); belir.start()
    }
    override fun onDetachedFromWindow() { don.cancel(); belir.cancel(); super.onDetachedFromWindow() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val s = renk and 0xFFFFFF
        fun a(x: Int) = (x shl 24) or s
        degrade = SweepGradient(w / 2f, h / 2f, intArrayOf(a(255), a(40), a(120), a(255), a(40), a(120), a(255)), floatArrayOf(0f, .18f, .36f, .5f, .68f, .86f, 1f))
    }
    override fun onDraw(cv: Canvas) {
        val g = degrade ?: return
        m.setRotate(aci, width / 2f, height / 2f); g.setLocalMatrix(m); boya.shader = g
        val d = resources.displayMetrics.density
        // Dıştan içe sönen katmanlar yumuşak parıltı verir
        for (i in 9 downTo 1) {
            val k = i * 4.5f * d
            boya.strokeWidth = k * 2; boya.alpha = (20 * parlak).toInt()
            cv.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), kose, kose, boya)
        }
        val ince = 4f * d
        boya.strokeWidth = ince; boya.alpha = (255 * parlak).toInt()
        cv.drawRoundRect(ince / 2, ince / 2, width - ince / 2, height - ince / 2, kose, kose, boya)
    }
}

/** Telefon açıkken ışığı her uygulamanın üstünde gösterir; dokunmaları engellemez. */
object Katman {
    private var view: IsikView? = null
    private val el = android.os.Handler(android.os.Looper.getMainLooper())
    private val kaldir = Runnable { gizle() }

    fun goster(c: Context, renk: Int, ms: Long) {
        if (!Settings.canDrawOverlays(c)) return
        gizle()
        val wm = c.applicationContext.getSystemService(WindowManager::class.java)
        val v = IsikView(c.applicationContext, renk)
        val lp = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            // Android 12+ dokunmayı geçirmek için yarı saydamlık ister; sistemin izin verdiği üst sınır kullanılır
            if (Build.VERSION.SDK_INT >= 31) {
                alpha = c.getSystemService(android.hardware.input.InputManager::class.java).maximumObscuringOpacityForTouch
                setFitInsetsTypes(0)
            }
        }
        if (runCatching { wm.addView(v, lp) }.isSuccess) { view = v; el.postDelayed(kaldir, ms) }
    }
    fun gizle() {
        el.removeCallbacks(kaldir)
        view?.let { v -> runCatching { v.context.getSystemService(WindowManager::class.java).removeViewImmediate(v) } }
        view = null
    }
}
