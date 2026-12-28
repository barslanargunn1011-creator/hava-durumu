package com.barslan.telefon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

/** Arama ekranı ve tuş takımının dolgun ikonları. */
enum class Dolgu { SESSIZ, TUSLAR, HOPARLOR, BEKLET, KISI, KISI_EKLE, ARA, KAPAT, YILDIZ, SAAT, SIL, BIRLESTIR, DEGISTIR }

private fun yol(s: String): Path = PathParser().parsePathString(s).toPath()
private val AHIZE by lazy { yol("M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z") }
private val HOPARLOR by lazy { yol("M3.5 9.5V14.5H7L11.5 18.8V5.2L7 9.5Z") }
private val DALGA by lazy { yol("M15 9a4.2 4.2 0 0 1 0 6M17.8 6.2a8.2 8.2 0 0 1 0 11.6") }
private val GOVDE by lazy { yol("M4.5 19.5c0-4 3.5-6 7.5-6s7.5 2 7.5 6c0 .6-.4 1-1 1h-13c-.6 0-1-.4-1-1z") }
private val GOVDE2 by lazy { yol("M2.5 19c0-3.8 3.2-5.6 7-5.6s7 1.8 7 5.6c0 .6-.4 1-1 1h-12c-.6 0-1-.4-1-1z") }
private val YILDIZ by lazy { yol("M12 3l2.7 5.6 6.1.8-4.5 4.2 1.1 6.1L12 16.8 6.6 19.7l1.1-6.100L3.2 9.4l6.1-.8z") }
private val SIL by lazy { yol("M8.5 5.500h11a1.5 1.5 0 0 1 1.5 1.500v10a1.5 1.5 0 0 1-1.5 1.500h-11L3 12z") }
private val AYAK by lazy { yol("M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3M8.5 21h7") }

@Composable
fun DolguIkon(i: Dolgu, renk: Color, boy: Dp) = Canvas(Modifier.size(boy).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
    scale(size.width / 24f, size.height / 24f, Offset.Zero) { ciz(i, renk) }
}

private fun DrawScope.ciz(i: Dolgu, c: Color) {
    fun cizgi(k: Float) = Stroke(k, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun dolu(p: Path) { drawPath(p, c); drawPath(p, c, style = cizgi(.9f)) }
    fun daire(x: Float, y: Float, r: Float) = drawCircle(c, r, Offset(x, y))
    fun hat(x1: Float, y1: Float, x2: Float, y2: Float, k: Float, sil: Boolean = false) = drawLine(c, Offset(x1, y1), Offset(x2, y2), k, StrokeCap.Round, blendMode = if (sil) BlendMode.Clear else BlendMode.SrcOver)
    when (i) {
        Dolgu.SESSIZ -> { drawPath(AYAK, c, style = cizgi(2f)); drawRoundRect(c, Offset(8.6f, 2f), Size(6.8f, 12.5f), CornerRadius(3.4f)); hat(4f, 3.5f, 20f, 20.5f, 5.2f, true); hat(4f, 3.5f, 20f, 20.5f, 2.2f) }
        Dolgu.TUSLAR -> { for (y in listOf(4f, 9.3f, 14.6f)) for (x in listOf(6f, 12f, 18f)) daire(x, y, 2f); daire(12f, 19.9f, 2f) }
        Dolgu.HOPARLOR -> { dolu(HOPARLOR); drawPath(DALGA, c, style = cizgi(2.1f)) }
        Dolgu.BEKLET -> { drawRoundRect(c, Offset(6f, 4.5f), Size(4.5f, 15f), CornerRadius(1.9f)); drawRoundRect(c, Offset(13.5f, 4.5f), Size(4.5f, 15f), CornerRadius(1.9f)) }
        Dolgu.KISI -> { daire(12f, 7.6f, 4.3f); dolu(GOVDE) }
        Dolgu.KISI_EKLE -> { daire(9.5f, 7.8f, 4f); dolu(GOVDE2); hat(19.5f, 6f, 19.5f, 12f, 2.2f); hat(16.5f, 9f, 22.5f, 9f, 2.2f) }
        Dolgu.ARA -> dolu(AHIZE)
        Dolgu.KAPAT -> rotate(135f, Offset(11.6f, 11.6f)) { dolu(AHIZE) }
        Dolgu.YILDIZ -> dolu(YILDIZ)
        Dolgu.SAAT -> { daire(12f, 12f, 9.5f); hat(12f, 6.8f, 12f, 12f, 2.1f, true); hat(12f, 12f, 15.3f, 14.2f, 2.1f, true) }
        Dolgu.SIL -> { dolu(SIL); hat(11.5f, 9.5f, 16.5f, 14.5f, 1.9f, true); hat(16.5f, 9.5f, 11.5f, 14.5f, 1.9f, true) }
        Dolgu.BIRLESTIR -> { hat(6f, 4f, 12f, 11f, 2.6f); hat(18f, 4f, 12f, 11f, 2.6f); hat(12f, 11f, 12f, 20f, 2.6f); hat(8.5f, 16.5f, 12f, 20f, 2.6f); hat(15.5f, 16.5f, 12f, 20f, 2.6f) }
        Dolgu.DEGISTIR -> { hat(4f, 8f, 19f, 8f, 2.4f); hat(15.500f, 4.5f, 19f, 8f, 2.4f); hat(15.5f, 11.5f, 19f, 8f, 2.4f); hat(5f, 16f, 20f, 16f, 2.4f); hat(8.5f, 12.5f, 5f, 16f, 2.4f); hat(8.5f, 19.5f, 5f, 16f, 2.4f) }
    }
}
