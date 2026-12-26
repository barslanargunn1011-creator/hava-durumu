package com.barslan.ada

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
            "indirme", "indirme-hap" -> v.show(
                Show("demo-indirme", c.packageName, "Tatil videosu.mp4", "İndiriliyor", progress = 0.64f), what == "indirme"
            )
            "sayac", "sayac-hap" -> v.show(
                Show(
                    "demo-sayac", c.packageName, "Zamanlayıcı", "Çay demleniyor",
                    timer = System.currentTimeMillis() + 300000L, countDown = true
                ), what == "sayac"
            )
            "suren", "suren-hap" -> v.show(
                Show(
                    "demo-suren", c.packageName, "Örnek Kişi", "Süren arama", call = true,
                    timer = System.currentTimeMillis() - 83000L, acts = listOf(Act("Kapat", IslandOverlay.RED) { stop() })
                ), what == "suren"
            )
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

    /** Örnek albüm kapağı: alacakaranlıkta tepeler ve hilal. */
    private fun cover(): Bitmap {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(
            0f, 0f, 0f, 256f,
            intArrayOf(0xFF3A1C71.toInt(), 0xFFD7467A.toInt(), 0xFFFF8A4C.toInt(), 0xFFFFC371.toInt()),
            floatArrayOf(0f, 0.4f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, 0f, 256f, 256f, p)
        p.shader = null
        p.color = 0xFFFFF1D6.toInt()
        cv.drawCircle(178f, 74f, 26f, p)
        p.color = 0xFF7A2E78.toInt()
        cv.drawCircle(166f, 66f, 24f, p)
        p.color = 0xFFB5406F.toInt()
        cv.drawPath(hill(196f, 158f), p)
        p.color = 0xFF5A235E.toInt()
        cv.drawPath(hill(168f, 214f), p)
        return b
    }

    private fun hill(left: Float, right: Float) = Path().apply {
        moveTo(0f, left)
        cubicTo(80f, left - 50f, 150f, right + 50f, 256f, right)
        lineTo(256f, 256f)
        lineTo(0f, 256f)
        close()
    }
}
