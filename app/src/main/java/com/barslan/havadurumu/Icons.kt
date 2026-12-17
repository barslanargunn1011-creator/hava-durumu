package com.barslan.havadurumu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.cos
import kotlin.math.sin

private const val SUN = 0xFFFFD21F.toInt()
private const val MOON = 0xFFFFE9A8.toInt()
private const val CLOUD = 0xFFFFFFFF.toInt()
private const val DARK_CLOUD = 0xFFC3D0E0.toInt()
private const val RAIN = 0xFF4FC3FF.toInt()

private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color
    strokeCap = Paint.Cap.ROUND
}

/** 100x100 birimlik alanda hava ikonu çizer; uygulama ve widget ortak kullanır. */
fun drawWeatherIcon(canvas: Canvas, size: Float, code: Int, day: Boolean) {
    canvas.save()
    canvas.scale(size / 100f, size / 100f)
    when (code) {
        0 -> if (day) sun(canvas, 50f, 50f, 24f) else moon(canvas, 50f, 50f, 32f)
        1, 2 -> {
            if (day) sun(canvas, 64f, 36f, 18f) else moon(canvas, 66f, 34f, 24f)
            cloud(canvas, -6f, 14f, 0.9f, CLOUD)
        }
        45, 48 -> {
            cloud(canvas, 0f, -10f, 1f, DARK_CLOUD)
            val p = paint(CLOUD).apply { strokeWidth = 7f }
            canvas.drawLine(16f, 76f, 84f, 76f, p)
            canvas.drawLine(26f, 90f, 74f, 90f, p)
        }
        in 51..67, in 80..82 -> {
            cloud(canvas, 0f, -12f, 1f, DARK_CLOUD)
            val p = paint(RAIN).apply { strokeWidth = 8f }
            for (x in listOf(32f, 52f, 72f)) canvas.drawLine(x, 72f, x - 8f, 90f, p)
        }
        in 71..77, 85, 86 -> {
            cloud(canvas, 0f, -12f, 1f, CLOUD)
            val p = paint(RAIN)
            for ((x, y) in listOf(28f to 76f, 50f to 89f, 72f to 76f)) canvas.drawCircle(x, y, 6f, p)
        }
        in 95..99 -> {
            cloud(canvas, 0f, -12f, 1f, DARK_CLOUD)
            val bolt = Path().apply {
                moveTo(54f, 56f); lineTo(36f, 80f); lineTo(48f, 80f); lineTo(42f, 100f)
                lineTo(66f, 72f); lineTo(53f, 72f); lineTo(62f, 56f); close()
            }
            canvas.drawPath(bolt, paint(SUN))
        }
        else -> {
            cloud(canvas, 14f, -10f, 0.75f, DARK_CLOUD)
            cloud(canvas, -5f, 10f, 0.95f, CLOUD)
        }
    }
    canvas.restore()
}

private fun sun(canvas: Canvas, x: Float, y: Float, r: Float) {
    val p = paint(SUN)
    canvas.drawCircle(x, y, r, p)
    p.strokeWidth = r * 0.28f
    for (i in 0 until 8) {
        val a = i * Math.PI / 4
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        canvas.drawLine(x + c * r * 1.38f, y + s * r * 1.38f, x + c * r * 1.75f, y + s * r * 1.75f, p)
    }
}

private fun moon(canvas: Canvas, x: Float, y: Float, r: Float) {
    canvas.saveLayer(0f, 0f, 100f, 100f, null)
    canvas.drawCircle(x, y, r, paint(MOON))
    val cut = paint(MOON).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    canvas.drawCircle(x + r * 0.55f, y - r * 0.35f, r * 0.82f, cut)
    canvas.restore()
}

private fun cloud(canvas: Canvas, dx: Float, dy: Float, scale: Float, color: Int) {
    val p = paint(color)
    canvas.save()
    canvas.translate(dx + 50f * (1 - scale), dy + 50f * (1 - scale))
    canvas.scale(scale, scale)
    canvas.drawCircle(30f, 58f, 18f, p)
    canvas.drawCircle(52f, 46f, 25f, p)
    canvas.drawCircle(73f, 59f, 17f, p)
    canvas.drawRect(30f, 55f, 73f, 76f, p)
    canvas.restore()
}

fun weatherBitmap(size: Int, code: Int, day: Boolean): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    drawWeatherIcon(Canvas(bitmap), size.toFloat(), code, day)
    return bitmap
}
