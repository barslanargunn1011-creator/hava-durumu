package com.barslan.tvtarayici

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Prizma Home kendini güncellerken önde duran ekran. Android güncellenen uygulamayı kapatır ve altta kalan uygulamayı
 * (YouTube gibi) öne getirir; bu ekran başka bir uygulamaya ait olduğu için kapanmaz ve bitince Prizma Home'u açar.
 */
class UpdateCover : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var before = 0L
    private var started = 0L
    private var updatedAt = 0L
    private var opens = 0
    private var resumed = false

    private fun lastUpdate() = runCatching { packageManager.getPackageInfo(LAUNCHER, 0).lastUpdateTime }.getOrDefault(0L)

    private val check = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            if (updatedAt == 0L && lastUpdate().let { it != 0L && it != before }) updatedAt = now
            when {
                // Yeni sürüm kuruldu: kısa bir an sonra aç, öne gelene kadar birkaç kez dene
                updatedAt > 0 && now - updatedAt > 800 -> {
                    if (opens >= 6 || (opens > 0 && !resumed)) return finishAndRemoveTask()
                    opens++
                    openLauncher()
                }
                now - started > 120_000 -> {
                    if (resumed) openLauncher()
                    return finishAndRemoveTask()
                }
            }
            main.postDelayed(this, if (opens > 0) 1500 else 400)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF221B31.toInt(), 0xFF443650.toInt(), 0xFF7E6264.toInt()))
            // Prizma Home simgesi, yuvarlak köşeli
            addView(android.widget.ImageView(context).apply {
                setImageResource(R.drawable.prizma_simge)
                scaleX = 1.3f; scaleY = 1.3f
                val kutu = this
                (kutu as android.view.View).outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(v: android.view.View, o: android.graphics.Outline) {
                        val k = (v.width * 0.115f).toInt()
                        o.setRoundRect(k, k, v.width - k, v.height - k, v.width * 0.22f)
                    }
                }
                clipToOutline = true
            }, LinearLayout.LayoutParams((104 * dp).toInt(), (104 * dp).toInt()).apply { bottomMargin = (30 * dp).toInt() })
            addView(ProgressBar(context).apply { indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.WHITE) }, (44 * dp).toInt(), (44 * dp).toInt())
            // Ayarlar'daki yazı stili: Inter, "Prizma" kalın, gerisi ince
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(0, (20 * dp).toInt(), 0, 0)
                fun yazi(t: String, kalinlik: Int, renk: Int) = addView(TextView(context).apply {
                    text = t
                    textSize = 24f
                    typeface = resources.getFont(R.font.inter)
                    fontVariationSettings = "'wght' $kalinlik"
                    setTextColor(renk)
                })
                yazi("Prizma", 700, Color.WHITE)
                yazi(" Home güncelleniyor…", 400, 0xCCFFFFFF.toInt())
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
        begin(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        begin(intent)
    }

    private fun begin(i: Intent) {
        before = i.getLongExtra("before", 0L).takeIf { it > 0 } ?: lastUpdate()
        started = SystemClock.elapsedRealtime()
        updatedAt = 0
        opens = 0
        main.removeCallbacks(check)
        main.post(check)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacks(check)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        openLauncher()
        finishAndRemoveTask()
    }

    private fun openLauncher() {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_MAIN).setComponent(ComponentName(LAUNCHER, "com.barslan.tv.MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private companion object {
        const val LAUNCHER = "com.barslan.anaekran"
    }
}
