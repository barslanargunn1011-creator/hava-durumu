package com.barslan.duvar

import android.graphics.*
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Telefonda çizilen, internetsiz duvar kâğıtları. Aynı tür ve sayı her zaman aynı resmi verir. */
object Cizim {
    val TURLER = listOf("Işık", "Dalga", "Cam", "Dağ", "Kıvrım", "Gece", "Pastel", "Halka")

    /** Koyudan açığa: zemin 1, zemin 2, vurgu 1, vurgu 2, vurgu 3 */
    private val RENK = listOf(
        intArrayOf(0x101A3D, 0x2B4FA8, 0x5EA0FF, 0xA99BFF, 0xFFB86B), intArrayOf(0x24103A, 0x7A2E8E, 0xFF5F9E, 0xFFA36B, 0xFFE0A3),
        intArrayOf(0x06282B, 0x0F6E6E, 0x2FD0B5, 0x9BF0C8, 0xF4F7B5), intArrayOf(0x2A0F14, 0x9C2F2F, 0xFF6B4A, 0xFFB35C, 0xFFE9C7),
        intArrayOf(0x0D1B2A, 0x33658A, 0x86BBD8, 0xF6AE2D, 0xF26419), intArrayOf(0x1B1033, 0x4B2FA0, 0x8E5CF6, 0x5EE0FF, 0xE6D8FF),
        intArrayOf(0x10241A, 0x2F6B46, 0x7CC47F, 0xD6E68A, 0xFFF1B8), intArrayOf(0x1E1A2B, 0x6B4E71, 0xE29AA6, 0xF6CDB6, 0xFFF3E3),
        intArrayOf(0x07142B, 0x123C69, 0x2F7BF6, 0x64D2FF, 0xEAF6FF), intArrayOf(0x1A1A1E, 0x3D3D47, 0x8A8A99, 0xC9C9D6, 0xFFFFFF),
    )

    private fun a(c: Int, alpha: Float) = (c and 0xFFFFFF) or ((alpha * 255).toInt().coerceIn(0, 255) shl 24)
    private fun mix(x: Int, y: Int, t: Float): Int {
        fun ch(s: Int) = ((x shr s and 255) * (1 - t) + (y shr s and 255) * t).toInt() shl s
        return ch(16) or ch(8) or ch(0)
    }

    fun ciz(tur: Int, tohum: Int, w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); val r = Random(tohum * 31L + tur)
        val p = RENK[r.nextInt(RENK.size)]
        val W = w.toFloat(); val H = h.toFloat()
        val f = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        fun zemin(ust: Int, alt: Int) { f.shader = LinearGradient(0f, 0f, W * 0.3f, H, a(ust, 1f), a(alt, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, f) }
        fun isik(x: Float, y: Float, rad: Float, col: Int, al: Float) {
            f.shader = RadialGradient(x, y, rad, intArrayOf(a(col, al), a(col, al * 0.45f), a(col, 0f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, f)
        }
        when (tur) {
            0 -> { // Işık: birbirine karışan büyük renk lekeleri
                zemin(p[1], p[0])
                repeat(7) { i -> isik(W * r.nextFloat(), H * (0.05f + 0.15f * i), W * (0.7f + r.nextFloat() * 0.6f), p[2 + i % 3], 0.45f + r.nextFloat() * 0.35f) }
            }
            1 -> { // Dalga: üst üste yumuşak katmanlar
                zemin(p[3], p[2]); isik(W * (0.2f + 0.6f * r.nextFloat()), H * 0.2f, W * 0.7f, p[4], 0.8f)
                val n = 7
                repeat(n) { i ->
                    val y0 = H * (0.32f + 0.1f * i); val amp = H * (0.03f + r.nextFloat() * 0.035f); val fr = 0.7f + r.nextFloat() * 0.9f; val ph = r.nextFloat() * 6.28f
                    val path = Path().apply { moveTo(0f, H); var x = 0f; while (x <= W + 8) { lineTo(x, y0 + amp * sin(ph + fr * 2 * PI.toFloat() * x / W) + amp * 0.4f * sin(ph * 2 + fr * 4.6f * PI.toFloat() * x / W)); x += 8 }; lineTo(W + 8, H); close() }
                    val t = i / (n - 1f)
                    f.shader = LinearGradient(0f, y0 - amp, 0f, y0 + H * 0.32f, a(mix(p[2], p[1], t), 0.95f), a(mix(p[1], p[0], t), 1f), Shader.TileMode.CLAMP)
                    c.drawPath(path, f)
                }
            }
            2 -> { // Cam: ışık vuran yarı saydam diskler
                zemin(p[1], p[0]); isik(W * 0.8f, H * 0.2f, W, p[3], 0.6f); isik(W * 0.1f, H * 0.8f, W, p[2], 0.6f)
                repeat(6) { i ->
                    val x = W * r.nextFloat(); val y = H * (0.12f + 0.15f * i + 0.05f * r.nextFloat()); val rad = W * (0.22f + 0.3f * r.nextFloat())
                    isik(x + rad * 0.1f, y + rad * 0.25f, rad * 1.25f, 0x000000, 0.22f)
                    f.shader = LinearGradient(x - rad, y - rad, x + rad, y + rad, a(mix(p[2 + i % 3], 0xFFFFFF, 0.35f), 0.75f), a(p[2 + (i + 1) % 3], 0.22f), Shader.TileMode.CLAMP)
                    c.drawCircle(x, y, rad, f)
                    f.style = Paint.Style.STROKE; f.strokeWidth = W * 0.003f
                    f.shader = LinearGradient(x - rad, y - rad, x + rad * 0.5f, y + rad, a(0xFFFFFF, 0.85f), a(0xFFFFFF, 0f), Shader.TileMode.CLAMP)
                    c.drawCircle(x, y, rad - f.strokeWidth, f); f.style = Paint.Style.FILL
                }
            }
            3 -> { // Dağ: sisli sıralar ve güneş
                f.shader = LinearGradient(0f, 0f, 0f, H * 0.75f, intArrayOf(a(p[1], 1f), a(p[2], 1f), a(p[4], 1f)), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, f)
                val gx = W * (0.25f + 0.5f * r.nextFloat()); val gy = H * (0.3f + 0.12f * r.nextFloat())
                isik(gx, gy, W * 0.6f, 0xFFFFFF, 0.5f); f.shader = null; f.color = a(mix(p[4], 0xFFFFFF, 0.5f), 1f); c.drawCircle(gx, gy, W * 0.11f, f)
                val n = 5
                repeat(n) { i ->
                    val base = H * (0.47f + 0.105f * i); val t = (i + 1f) / n
                    // Orta nokta kaydırma ile dağ çizgisi
                    var pts = floatArrayOf(r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() - 0.5f); var amp = 0.55f
                    repeat(7) { pts = FloatArray(pts.size * 2 - 1) { k -> if (k % 2 == 0) pts[k / 2] else (pts[k / 2] + pts[k / 2 + 1]) / 2 + (r.nextFloat() - 0.5f) * amp }; amp *= 0.5f }
                    val path = Path().apply { moveTo(0f, H); pts.forEachIndexed { k, v -> lineTo(W * k / (pts.size - 1), base + v * H * 0.12f) }; lineTo(W, H); close() }
                    val col = mix(mix(p[2], p[4], 0.35f), p[0], t.pow(0.8f))
                    f.shader = LinearGradient(0f, base - H * 0.08f, 0f, base + H * 0.18f, a(col, 1f), a(mix(col, p[3], 0.45f * (1 - t)), 1f), Shader.TileMode.CLAMP)
                    c.drawPath(path, f)
                }
            }
            4 -> { // Kıvrım: ipek gibi ince çizgiler
                zemin(p[0], mix(p[0], 0x000000, 0.4f)); isik(W * 0.5f, H * 0.5f, W * 1.1f, p[1], 0.7f)
                f.shader = null; f.style = Paint.Style.STROKE; f.strokeWidth = W * 0.0035f; f.strokeCap = Paint.Cap.ROUND
                val o = FloatArray(8) { r.nextFloat() }; val n = 130
                repeat(n) { i ->
                    val t = i / (n - 1f)
                    f.color = a(if (t < 0.5f) mix(p[2], p[3], t * 2) else mix(p[3], p[4], t * 2 - 1), 0.25f + 0.55f * sin(PI.toFloat() * t))
                    val s = sin(t * 3f + o[6] * 6) * 0.12f
                    c.drawPath(Path().apply {
                        moveTo(-W * 0.1f, H * (0.15f + 0.5f * o[0] + 0.3f * t))
                        cubicTo(W * (0.3f + 0.4f * o[1]), H * (o[2] + 0.35f * t * o[3] + s), W * (0.3f + 0.5f * o[4]), H * (1f - o[5] * 0.6f - 0.35f * t - s), W * 1.1f, H * (0.25f + 0.5f * o[7] + 0.25f * (1 - t)))
                    }, f)
                }
                f.style = Paint.Style.FILL
            }
            6 -> { // Pastel: HyperOS 4 yumuşak ışık yumakları, açık tonlarda
                zemin(mix(p[2], 0xFFFFFF, 0.6f), mix(p[1], 0xFFFFFF, 0.45f))
                repeat(6) { i -> isik(W * r.nextFloat(), H * r.nextFloat(), W * (0.5f + 0.5f * r.nextFloat()), mix(p[2 + i % 3], 0xFFFFFF, 0.3f), 0.5f + 0.3f * r.nextFloat()) }
                isik(W * 0.5f, H * 0.45f, W * 0.35f, 0xFFFFFF, 0.5f)
            }
            7 -> { // Halka: buzlu cam halkaları ve yumuşak ışık
                zemin(p[1], p[0]); isik(W * 0.7f, H * 0.25f, W * 0.9f, p[4], 0.55f)
                repeat(4) { i ->
                    val x = W * (0.2f + 0.6f * r.nextFloat()); val y = H * (0.2f + 0.2f * i + 0.05f * r.nextFloat()); val rad = W * (0.28f + 0.12f * i)
                    f.style = Paint.Style.STROKE; f.strokeWidth = W * (0.02f + 0.01f * i)
                    f.shader = LinearGradient(x - rad, y - rad, x + rad, y + rad, a(0xFFFFFF, 0.55f), a(p[2 + i % 3], 0.05f), Shader.TileMode.CLAMP)
                    c.drawCircle(x, y, rad, f)
                    f.style = Paint.Style.FILL
                }
            }
            else -> { // Gece: yıldızlar, ay ve tepeler
                f.shader = LinearGradient(0f, 0f, 0f, H, intArrayOf(a(mix(p[0], 0x000000, 0.45f), 1f), a(p[0], 1f), a(p[1], 1f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, f)
                f.shader = null
                repeat(260) { f.color = a(0xFFFFFF, 0.15f + 0.85f * r.nextFloat().pow(3)); c.drawCircle(W * r.nextFloat(), H * 0.8f * r.nextFloat(), W * (0.0008f + 0.0022f * r.nextFloat().pow(4)), f) }
                f.alpha = 255
                val x = W * (0.25f + 0.5f * r.nextFloat()); val y = H * (0.2f + 0.12f * r.nextFloat()); val rad = W * 0.12f
                isik(x, y, rad * 4, p[4], 0.35f)
                f.shader = LinearGradient(x - rad, y - rad, x + rad, y + rad, a(0xFFFFFF, 1f), a(mix(p[4], p[2], 0.4f), 1f), Shader.TileMode.CLAMP); c.drawCircle(x, y, rad, f)
                repeat(3) { i ->
                    val y0 = H * (0.76f + 0.07f * i); val ph = r.nextFloat() * 6.28f
                    val path = Path().apply { moveTo(0f, H); var q = 0f; while (q <= W + 8) { lineTo(q, y0 + H * 0.025f * sin(ph + 4f * q / W) + H * 0.01f * sin(ph * 3 + 9f * q / W)); q += 8 }; lineTo(W + 8, H); close() }
                    f.shader = null; f.color = a(mix(mix(p[1], p[0], 0.5f), 0x000000, 0.25f + 0.25f * i), 1f); c.drawPath(path, f)
                }
            }
        }
        return b
    }
}
