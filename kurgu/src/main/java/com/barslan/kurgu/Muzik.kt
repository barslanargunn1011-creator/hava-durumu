package com.barslan.kurgu

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

val HAZIR_MUZIK = listOf("Sakin", "Neşeli", "Duygulu", "Yolda", "Enerjik")

class Ses(val pcm: ShortArray, val hiz: Int, val kanal: Int)

/** Telif sorunu olmasın diye müzik telefonda üretilir: yumuşak akorlar ve arpej. */
fun muzikUret(sn: Float, tarz: Int): Ses {
    val hiz = 44100; val n = (sn * hiz).toInt(); val sol = FloatArray(n); val sag = FloatArray(n)
    val akorlar = when (tarz) {   // MIDI notaları
        1, 4 -> listOf(intArrayOf(48, 60, 64, 67, 72), intArrayOf(55, 59, 62, 67, 74), intArrayOf(57, 60, 64, 69, 76), intArrayOf(53, 60, 65, 69, 72))
        2, 3 -> listOf(intArrayOf(45, 57, 60, 64, 71), intArrayOf(41, 57, 60, 65, 69), intArrayOf(48, 55, 60, 64, 67), intArrayOf(43, 55, 59, 62, 69))
        else -> listOf(intArrayOf(53, 60, 65, 69, 76), intArrayOf(48, 60, 64, 67, 74), intArrayOf(50, 62, 65, 69, 72), intArrayOf(46, 58, 62, 65, 72))
    }
    val vurus = when (tarz) { 1 -> 0.25f; 2 -> 0.42f; 3 -> 0.2857f; 4 -> 0.2344f; else -> 0.34f }
    val desen = if (tarz == 1 || tarz == 4) intArrayOf(1, 3, 2, 4, 3, 2, 4, 3) else intArrayOf(1, 2, 3, 4, 3, 2, 3, 2)
    fun nota(m: Int, bas: Float, uzun: Float, guc: Float, yon: Float) {
        val f = 440.0 * 2.0.pow((m - 69) / 12.0); val b = (bas * hiz).toInt(); val u = (uzun * hiz).toInt()
        val w = 2 * PI * f / hiz
        for (i in 0 until minOf(u, n - b)) {
            if (b + i < 0) continue
            val t = i.toFloat() / hiz
            val zarf = minOf(1f, t / 0.008f) * exp(-t * 2.2f / uzun * 1.6f) * minOf(1f, (u - i) / (0.05f * hiz))
            val x = (sin(w * i) + 0.35 * sin(2 * w * i) * exp(-t * 3.0) + 0.12 * sin(3 * w * i) * exp(-t * 6.0)).toFloat() * zarf * guc
            sol[b + i] += x * (1 - yon); sag[b + i] += x * yon
        }
    }
    val olcu = vurus * 8; var t = 0f; var k = 0
    while (t < sn) {
        val a = akorlar[k % 4]
        nota(a[0] - 12, t, olcu * 1.1f, 0.30f, 0.5f)
        for (j in 0 until 8) nota(a[desen[j]] + if (tarz == 1 || k % 8 >= 4 && j % 4 == 3) 12 else 0, t + j * vurus, 1.6f, if (j == 0) 0.22f else 0.15f, 0.3f + 0.4f * (j % 2))
        t += olcu; k++
    }
    // Vuruşlu tarzlar: bas davul, trampet ve zil
    if (tarz >= 3) {
        val rnd = java.util.Random(7); var v = 0; var z = 0f
        fun vur(bas: Float, uzun: Float, f: (Float) -> Float) { val b = (bas * hiz).toInt(); for (i in 0 until minOf((uzun * hiz).toInt(), n - b)) { val x = f(i.toFloat() / hiz); sol[b + i] += x; sag[b + i] += x } }
        while (z < sn) {
            if (v % 8 == 0 || v % 8 == 4 || tarz == 3 && v % 8 == 7 || tarz == 4 && v % 2 == 0) vur(z, .28f) { t -> (sin(2 * PI * (48 * t + 6 * (1 - exp(-t * 28)))) * exp(-t * 11)).toFloat() * .85f }
            if (v % 8 == 4) vur(z, .18f) { t -> rnd.nextGaussian().toFloat() * .13f * exp(-t * 22) }
            vur(z, .05f) { t -> rnd.nextGaussian().toFloat() * (if (v % 2 == 1) .055f else .03f) * exp(-t * 75) }
            z += vurus; v++
        }
    }
    // Basit yankı
    val g = (0.31f * hiz).toInt()
    for (i in g until n) { val s = sol[i - g]; sol[i] += sag[i - g] * 0.28f; sag[i] += s * 0.28f }
    val tepe = maxOf(0.01f, sol.maxOf { kotlin.math.abs(it) }, sag.maxOf { kotlin.math.abs(it) })
    val out = ShortArray(n * 2); val kis = 0.25f * hiz
    for (i in 0 until n) { val z = minOf(1f, i / (0.02f * hiz), (n - i) / kis) * 0.82f / tepe * 32767; out[i * 2] = (sol[i] * z).toInt().toShort(); out[i * 2 + 1] = (sag[i] * z).toInt().toShort() }
    return Ses(out, hiz, 2)
}

fun wavYaz(s: Ses, f: File) {
    val n = s.pcm.size * 2; val b = ByteBuffer.allocate(44 + n).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()).putInt(36 + n).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(s.kanal.toShort()).putInt(s.hiz).putInt(s.hiz * s.kanal * 2).putShort((s.kanal * 2).toShort()).putShort(16).put("data".toByteArray()).putInt(n)
    b.asShortBuffer().put(s.pcm); f.writeBytes(b.array())
}
