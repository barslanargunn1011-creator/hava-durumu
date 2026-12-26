package com.barslan.ada

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Ayarlardaki "Dene" düğmeleri: gerçek bildirim beklemeden adayı gösterir, 9 saniye sonra kapanır. */
object Demo {
    private val handler = Handler(Looper.getMainLooper())
    private var island: IslandOverlay? = null
    var running = false
        private set
    private val end = Runnable { stop() }
    private var at = 0L
    private var from = 0L
    private var playing = true

    private fun stop() {
        handler.removeCallbacks(end)
        island?.hide()
        running = false
        IslandListener.live?.render()
    }

    fun play(c: Context, what: String, ms: Long = 9000L) {
        running = true
        IslandListener.live?.render()
        val v = island ?: IslandOverlay(c).also { island = it }
        v.onDismiss = { stop() }
        handler.removeCallbacks(end)
        handler.postDelayed(end, ms)
        when (what) {
            "muzik", "hap" -> {
                val art = cover()
                playing = true
                from = 72000L
                at = SystemClock.elapsedRealtime()
                fun now() = if (playing) from + SystemClock.elapsedRealtime() - at else from
                fun item() = Show(
                    "demo", c.packageName, "Gece Vapuru", "Boğaz Hattı", media = true, playing = playing,
                    image = art, duration = 214000L, position = { now() }
                )
                v.onSeek = { from = it; at = SystemClock.elapsedRealtime(); v.show(item()) }
                v.onControl = { a ->
                    from = if (a == "toggle") now() else 0L
                    at = SystemClock.elapsedRealtime()
                    if (a == "toggle") playing = !playing
                    v.show(item())
                }
                v.show(item(), what == "muzik")
            }
            "arama" -> v.show(
                Show(
                    "demo-arama", c.packageName, "Örnek Kişi", "Gelen arama", call = true,
                    acts = listOf(Act("Reddet", IslandOverlay.RED) { stop() }, Act("Yanıtla", IslandOverlay.GREEN) { stop() })
                ), true
            )
            else -> v.show(
                Show(
                    "demo-bildirim", c.packageName, "Örnek Kişi", "Akşam 8'de sahilde buluşuyoruz, geç kalma!",
                    brief = true, acts = listOf(Act("Okundu işaretle") { stop() })
                ), true
            )
        }
    }

    /** Örnek albüm kapağı: gece denizinde ay ışığı halkaları. */
    private fun cover(): Bitmap {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(
            0f, 0f, 256f, 256f,
            intArrayOf(0xFF1B1464.toInt(), 0xFF6A2FD0.toInt(), 0xFF18B6C9.toInt()), null, Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, 0f, 256f, 256f, p)
        p.shader = null
        for (i in 5 downTo 1) {
            p.color = Glass.alpha(0xFFFFFFFF.toInt(), 22 + (5 - i) * 14)
            cv.drawCircle(176f, 86f, i * 24f, p)
        }
        return b
    }
}
