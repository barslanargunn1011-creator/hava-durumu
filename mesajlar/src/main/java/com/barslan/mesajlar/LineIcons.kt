package com.barslan.mesajlar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Telefon, Kişiler ve Mesajlar'ın ortak ikon seti (HyperOS 4 tarzı):
 * hepsi 24'lük ızgarada, aynı kalınlıkta, yuvarlak uçlu çizgilerle çizilir.
 * Üç uygulamada da bu dosyanın aynısı bulunur; değiştirirken üçünü birlikte güncelle.
 */
enum class Line {
    SEARCH, PHONE, CHAT, CHAT_PLUS, MAIL, PERSON, PERSON_ADD, PLUS, STAR, STAR_ON, CLOCK, KEYPAD, CONTRAST, SHARE,
    COMPOSE, DOTS, MUTE, SPEAKER, HOLD, BLOCK, TRASH, ARCHIVE, SHIELD, CHECK, CLOSE, BACKSPACE, ALARM, UNDO, COPY,
    LOCK, SEND, WARNING, BACK, PIN, TIMER, NEXT, GRID, COLUMNS, LIST, BALL, GEAR, GLOBE, STOPWATCH, TODAY, REFRESH, LOCATION, HEART, HEART_ON, PHOTO, FOLDER, FILE, BROOM, CHART, CLOUD, WIFI, TV, PHONE_DEVICE, ZIP, DOWNLOAD, UPLOAD, SPARKLE, INFO, BANDAGE, LIST_CHECK, FLASK, PLAY, CALENDAR, VIDEO,
    HDR_COMPOSE, HDR_MORE, M_ARCHIVE, M_TRASH, M_REPORT, M_SHIELD_CHECK, M_DONE_ALL, M_CONTRAST
}

@Composable
fun LineIcon(icon: Line, color: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).camIkon(), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
        val k = this.size.width / 24f
        val w = 2f * k
        val st = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun o(x: Float, y: Float) = Offset(x * k, y * k)
        fun ln(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, o(x1, y1), o(x2, y2), w, StrokeCap.Round)
        fun path(fill: Boolean = false, b: Path.() -> Unit) {
            val p = Path().apply(b)
            if (fill) drawPath(p, color) else drawPath(p, color, style = st)
        }
        fun Path.m(x: Float, y: Float) = moveTo(x * k, y * k)
        fun Path.l(x: Float, y: Float) = lineTo(x * k, y * k)
        fun Path.c(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) = cubicTo(a * k, b * k, c * k, d * k, e * k, f * k)
        fun ring(x: Float, y: Float, r: Float) = drawCircle(color, r * k, o(x, y), style = st)
        fun rrect(x: Float, y: Float, ww: Float, hh: Float, r: Float) =
            drawRoundRect(color, o(x, y), Size(ww * k, hh * k), CornerRadius(r * k), style = st)
        fun bubble(p: Path) = p.apply {
            m(12f, 4f); c(6.9f, 4f, 3f, 7.4f, 3f, 11.5f); c(3f, 13.8f, 4.2f, 15.8f, 6.2f, 17.2f); l(5.6f, 20.5f); l(9.2f, 18.6f)
            c(10.1f, 18.9f, 11f, 19f, 12f, 19f); c(17.1f, 19f, 21f, 15.6f, 21f, 11.5f); c(21f, 7.4f, 17.1f, 4f, 12f, 4f); close()
        }
        fun person(cx: Float) {
            ring(cx, 8f, 3.8f)
            path { m(cx - 7.2f, 20f); c(cx - 6.7f, 16f, cx - 3.8f, 14.2f, cx, 14.2f); c(cx + 3.8f, 14.2f, cx + 6.7f, 16f, cx + 7.2f, 20f) }
        }
        fun star(fill: Boolean) = path(fill) {
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) 9f else 4.1f
                val a = Math.toRadians((-90 + i * 36).toDouble())
                val x = 12f + (r * Math.cos(a)).toFloat(); val y = 12.8f + (r * Math.sin(a)).toFloat()
                if (i == 0) m(x, y) else l(x, y)
            }
            close()
        }
        when (icon) {
            Line.SEARCH -> { ring(10.5f, 10.5f, 6.5f); ln(15.3f, 15.3f, 20f, 20f) }
            Line.PHONE -> path {
                m(6.6f, 10.8f); c(8f, 13.6f, 10.4f, 15.9f, 13.2f, 17.4f); l(15.4f, 15.2f); c(15.7f, 14.9f, 16.1f, 14.8f, 16.4f, 15f)
                c(17.5f, 15.4f, 18.7f, 15.6f, 20f, 15.6f); l(20f, 20f); c(11f, 20f, 4f, 13f, 4f, 4f); l(8.4f, 4f)
                c(8.4f, 5.3f, 8.6f, 6.5f, 9f, 7.6f); c(9.1f, 7.9f, 9f, 8.3f, 8.8f, 8.6f); close()
            }
            Line.CHAT -> path { bubble(this) }
            Line.CHAT_PLUS -> { path { bubble(this) }; ln(12f, 8f, 12f, 15f); ln(8.5f, 11.5f, 15.5f, 11.5f) }
            Line.MAIL -> { rrect(3f, 5.5f, 18f, 13f, 2.5f); path { m(4f, 7f); l(12f, 12.6f); l(20f, 7f) } }
            Line.PERSON -> person(12f)
            Line.PERSON_ADD -> {
                ring(9.5f, 8f, 3.6f)
                path { m(3f, 20f); c(3.5f, 16.2f, 6.2f, 14.3f, 9.5f, 14.3f); c(11.2f, 14.3f, 12.7f, 14.8f, 13.8f, 15.7f) }
                ln(18.5f, 12.5f, 18.5f, 20.5f); ln(14.5f, 16.5f, 22.5f, 16.5f)
            }
            Line.PLUS -> { ln(12f, 5f, 12f, 19f); ln(5f, 12f, 19f, 12f) }
            Line.STAR -> star(false)
            Line.STAR_ON -> star(true)
            Line.CLOCK -> { ring(12f, 12f, 8.5f); path { m(12f, 7.5f); l(12f, 12f); l(15f, 14f) } }
            Line.KEYPAD -> for (r in 0..3) for (cc in 0..2) if (r < 3 || cc == 1) drawCircle(color, 1.55f * k, o(6f + cc * 6f, 3.5f + r * 5.7f))
            Line.CONTRAST -> {
                ring(12f, 12f, 8.5f)
                path(fill = true) { m(12f, 3.5f); c(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f); c(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f); close() }
            }
            Line.SHARE -> {
                path { m(8f, 10f); l(6f, 10f); c(5f, 10f, 4.5f, 10.5f, 4.5f, 11.5f); l(4.5f, 19f); c(4.5f, 20f, 5f, 20.5f, 6f, 20.5f)
                    l(18f, 20.5f); c(19f, 20.5f, 19.5f, 20f, 19.5f, 19f); l(19.5f, 11.5f); c(19.5f, 10.5f, 19f, 10f, 18f, 10f); l(16f, 10f) }
                ln(12f, 3.5f, 12f, 14.5f); path { m(8.5f, 7f); l(12f, 3.5f); l(15.5f, 7f) }
            }
            Line.COMPOSE -> {
                path { m(11f, 4f); l(7f, 4f); c(5.3f, 4f, 4f, 5.3f, 4f, 7f); l(4f, 17f); c(4f, 18.7f, 5.3f, 20f, 7f, 20f); l(17f, 20f)
                    c(18.7f, 20f, 20f, 18.7f, 20f, 17f); l(20f, 13f) }
                path { m(17.6f, 3.4f); c(18.4f, 2.6f, 19.6f, 2.6f, 20.4f, 3.4f); c(21.2f, 4.2f, 21.2f, 5.4f, 20.4f, 6.2f)
                    l(12.5f, 14.1f); l(9f, 15f); l(9.9f, 11.5f); close() }
            }
            Line.DOTS -> listOf(5f, 12f, 19f).forEach { x -> drawCircle(color, 2f * k, o(x, 12f)) }
            Line.MUTE -> {
                rrect(9f, 3f, 6f, 11f, 3f)
                path { m(5.5f, 11f); c(5.5f, 14.8f, 8.4f, 17.5f, 12f, 17.5f); c(15.6f, 17.5f, 18.5f, 14.8f, 18.5f, 11f) }
                ln(12f, 17.5f, 12f, 21f); ln(9f, 21f, 15f, 21f); ln(4f, 3.5f, 20f, 20.5f)
            }
            Line.SPEAKER -> {
                path { m(3.5f, 9f); l(7f, 9f); l(11.5f, 5f); l(11.5f, 19f); l(7f, 15f); l(3.5f, 15f); close() }
                path { m(15f, 9f); c(16.4f, 10.4f, 16.4f, 13.6f, 15f, 15f) }
                path { m(17.8f, 6.2f); c(21f, 9.4f, 21f, 14.6f, 17.8f, 17.8f) }
            }
            Line.HOLD -> { rrect(6.5f, 5f, 3.5f, 14f, 1.2f); rrect(14f, 5f, 3.5f, 14f, 1.2f) }
            Line.BLOCK -> { ring(12f, 12f, 8.5f); ln(6f, 6f, 18f, 18f) }
            Line.TRASH -> {
                ln(4f, 6.5f, 20f, 6.5f)
                path { m(9f, 6.5f); l(9.5f, 4f); l(14.5f, 4f); l(15f, 6.5f) }
                path { m(6f, 6.5f); l(7f, 20f); l(17f, 20f); l(18f, 6.5f) }
                ln(10f, 10f, 10f, 16.5f); ln(14f, 10f, 14f, 16.5f)
            }
            Line.ARCHIVE -> { rrect(3.5f, 4f, 17f, 4.5f, 1.2f); path { m(5f, 8.5f); l(5f, 18f); c(5f, 19.1f, 5.9f, 20f, 7f, 20f); l(17f, 20f); c(18.1f, 20f, 19f, 19.1f, 19f, 18f); l(19f, 8.5f) }; ln(10f, 12.5f, 14f, 12.5f) }
            Line.SHIELD -> path { m(12f, 3.5f); l(19f, 6f); l(19f, 11.5f); c(19f, 15.8f, 16f, 19.2f, 12f, 20.5f); c(8f, 19.2f, 5f, 15.8f, 5f, 11.5f); l(5f, 6f); close() }
            Line.CHECK -> path { m(5f, 12.5f); l(9.8f, 17.2f); l(19f, 7f) }
            // Güncel (yuvarlak uçlu, 2 birim kalınlıkta) başlık ve menü ikonları
            Line.HDR_COMPOSE -> {
                path { m(12f, 4.5f); l(7.5f, 4.5f); c(5.6f, 4.5f, 4.5f, 5.6f, 4.5f, 7.5f); l(4.5f, 16.5f); c(4.5f, 18.4f, 5.6f, 19.5f, 7.5f, 19.5f); l(16.5f, 19.5f); c(18.4f, 19.5f, 19.5f, 18.4f, 19.5f, 16.5f); l(19.5f, 12f) }
                ln(9.5f, 14.5f, 17.8f, 6.2f); ln(14.8f, 4.6f, 19.4f, 9.2f); ln(9.5f, 14.5f, 8.8f, 15.2f)
            }
            Line.HDR_MORE -> listOf(5f, 12f, 19f).forEach { x -> drawCircle(color, 2.2f * k, o(x, 12f)) }
            Line.M_ARCHIVE -> { rrect(3f, 4f, 18f, 4.5f, 1.5f); path { m(5f, 8.5f); l(5f, 17.5f); c(5f, 18.9f, 6.1f, 20f, 7.5f, 20f); l(16.5f, 20f); c(17.9f, 20f, 19f, 18.9f, 19f, 17.5f); l(19f, 8.5f) }; ln(12f, 11f, 12f, 16f); path { m(9.5f, 13.5f); l(12f, 16f); l(14.5f, 13.5f) } }
            Line.M_TRASH -> { ln(4f, 6.5f, 20f, 6.5f); path { m(9f, 6.5f); l(9f, 4.5f); l(15f, 4.5f); l(15f, 6.5f) }; path { m(6f, 6.5f); l(7f, 18.5f); c(7.1f, 19.3f, 7.7f, 20f, 8.6f, 20f); l(15.4f, 20f); c(16.3f, 20f, 16.9f, 19.3f, 17f, 18.5f); l(18f, 6.5f) }; ln(10f, 10.5f, 10f, 16.5f); ln(14f, 10.5f, 14f, 16.5f) }
            Line.M_REPORT -> { path { m(12f, 3.5f); l(19f, 6f); l(19f, 11.5f); c(19f, 15.8f, 16f, 19.2f, 12f, 20.5f); c(8f, 19.2f, 5f, 15.8f, 5f, 11.5f); l(5f, 6f); close() }; ln(12f, 8.5f, 12f, 12.8f); drawCircle(color, 1.2f * k, o(12f, 15.5f)) }
            Line.M_SHIELD_CHECK -> { path { m(12f, 3.5f); l(19f, 6f); l(19f, 11.5f); c(19f, 15.8f, 16f, 19.2f, 12f, 20.5f); c(8f, 19.2f, 5f, 15.8f, 5f, 11.5f); l(5f, 6f); close() }; path { m(9f, 11.8f); l(11f, 13.8f); l(15f, 9.8f) } }
            Line.M_DONE_ALL -> { path { m(2f, 13f); l(6f, 17f); l(13.5f, 9.5f) }; path { m(11f, 16f); l(12f, 17f); l(22f, 7f) } }
            Line.M_CONTRAST -> { drawArc(color, -90f, 180f, true, o(3.5f, 3.5f), Size(17f * k, 17f * k)); ring(12f, 12f, 8.5f) }
            Line.CLOSE -> { ln(6f, 6f, 18f, 18f); ln(18f, 6f, 6f, 18f) }
            Line.BACKSPACE -> {
                path { m(9f, 5f); l(19f, 5f); c(20.1f, 5f, 21f, 5.9f, 21f, 7f); l(21f, 17f); c(21f, 18.1f, 20.1f, 19f, 19f, 19f); l(9f, 19f); l(2.5f, 12f); close() }
                ln(11.5f, 9.5f, 16.5f, 14.5f); ln(16.5f, 9.5f, 11.5f, 14.5f)
            }
            Line.ALARM -> { ring(12f, 13f, 7.5f); path { m(12f, 9f); l(12f, 13f); l(14.5f, 14.8f) }; ln(4f, 5.5f, 6.5f, 3.5f); ln(20f, 5.5f, 17.5f, 3.5f) }
            Line.UNDO -> { path { m(8f, 5f); l(4f, 9f); l(8f, 13f) }; path { m(4f, 9f); l(14.5f, 9f); c(17.5f, 9f, 20f, 11.5f, 20f, 14.5f); c(20f, 17.5f, 17.5f, 20f, 14.5f, 20f); l(10f, 20f) } }
            Line.COPY -> { rrect(8.5f, 8.5f, 12f, 12f, 2.2f); path { m(15.5f, 8.5f); l(15.5f, 5.5f); c(15.5f, 4.4f, 14.6f, 3.5f, 13.5f, 3.5f); l(5.5f, 3.5f); c(4.4f, 3.5f, 3.5f, 4.4f, 3.5f, 5.5f); l(3.5f, 13.5f); c(3.5f, 14.6f, 4.4f, 15.5f, 5.5f, 15.5f); l(8.5f, 15.5f) } }
            Line.LOCK -> { rrect(5f, 10.5f, 14f, 10f, 2.2f); path { m(8f, 10.5f); l(8f, 8f); c(8f, 5.8f, 9.8f, 4f, 12f, 4f); c(14.2f, 4f, 16f, 5.8f, 16f, 8f); l(16f, 10.5f) }; ln(12f, 14.5f, 12f, 16.5f) }
            Line.SEND -> { ln(12f, 19f, 12f, 5f); path { m(6f, 11f); l(12f, 5f); l(18f, 11f) } }
            Line.WARNING -> { path { m(12f, 4f); l(21f, 19.5f); l(3f, 19.5f); close() }; ln(12f, 10f, 12f, 14f); drawCircle(color, 1.2f * k, o(12f, 16.8f)) }
            Line.BACK -> path { m(15f, 4.5f); l(7.5f, 12f); l(15f, 19.5f) }
            Line.NEXT -> path { m(9f, 4.5f); l(16.5f, 12f); l(9f, 19.5f) }
            Line.GRID -> { rrect(3.5f, 4.5f, 17f, 16f, 3f); ln(3.5f, 9.5f, 20.5f, 9.5f); ln(3.5f, 15f, 20.5f, 15f); ln(9.2f, 9.5f, 9.2f, 20.5f); ln(14.8f, 9.5f, 14.8f, 20.5f) }
            Line.COLUMNS -> { rrect(3.5f, 4.5f, 17f, 16f, 3f); ln(3.5f, 9.5f, 20.5f, 9.5f); ln(9.2f, 9.5f, 9.2f, 20.5f); ln(14.8f, 9.5f, 14.8f, 20.5f) }
            Line.LIST -> { rrect(3.5f, 4.5f, 17f, 16f, 3f); ln(3.5f, 9.5f, 20.5f, 9.5f); ln(7f, 13f, 17f, 13f); ln(7f, 16.5f, 14f, 16.5f) }
            Line.BALL -> {
                ring(12f, 12f, 8.5f)
                path { m(12f, 8.5f); l(15.3f, 10.9f); l(14f, 14.8f); l(10f, 14.8f); l(8.7f, 10.9f); close() }
                ln(12f, 8.5f, 12f, 3.5f); ln(15.3f, 10.9f, 20.2f, 9.6f); ln(14f, 14.8f, 16.8f, 19f); ln(10f, 14.8f, 7.2f, 19f); ln(8.7f, 10.9f, 3.8f, 9.6f)
            }
            Line.GEAR -> {
                ring(12f, 12f, 3f)
                path {
                    for (i in 0 until 16) {
                        val r = if (i % 2 == 0) 8.8f else 6.8f
                        val a = Math.toRadians((i * 22.5 - 11.25))
                        val x = 12f + (r * Math.cos(a)).toFloat(); val y = 12f + (r * Math.sin(a)).toFloat()
                        if (i == 0) m(x, y) else l(x, y)
                    }
                    close()
                }
            }
            Line.GLOBE -> { ring(12f, 12f, 8.5f); ln(3.5f, 12f, 20.5f, 12f); path { m(12f, 3.5f); c(9.3f, 6f, 9.3f, 18f, 12f, 20.5f) }; path { m(12f, 3.5f); c(14.7f, 6f, 14.7f, 18f, 12f, 20.5f) } }
            Line.STOPWATCH -> { ring(12f, 13.5f, 7.5f); ln(12f, 13.5f, 12f, 9.5f); ln(10f, 3f, 14f, 3f); ln(12f, 3f, 12f, 6f); ln(18.2f, 7.3f, 19.6f, 5.9f) }
            Line.TODAY -> { path { m(4.5f, 12f); c(4.5f, 7.9f, 7.9f, 4.5f, 12f, 4.5f); c(16.1f, 4.5f, 19.5f, 7.9f, 19.5f, 12f); c(19.5f, 16.1f, 16.1f, 19.5f, 12f, 19.5f) }; path { m(4.5f, 8f); l(4.5f, 12f); l(8.5f, 12f) } }
            Line.REFRESH -> { path { m(19.5f, 12f); c(19.5f, 16.1f, 16.1f, 19.5f, 12f, 19.5f); c(7.9f, 19.5f, 4.5f, 16.1f, 4.5f, 12f); c(4.5f, 7.9f, 7.9f, 4.5f, 12f, 4.5f); c(14.6f, 4.5f, 16.9f, 5.8f, 18.2f, 7.8f) }; path { m(18.5f, 3.5f); l(18.5f, 8f); l(14f, 8f) } }
            Line.LOCATION -> { path { m(12f, 21f); c(12f, 21f, 5f, 14.5f, 5f, 9.5f); c(5f, 5.6f, 8.1f, 3f, 12f, 3f); c(15.9f, 3f, 19f, 5.6f, 19f, 9.5f); c(19f, 14.5f, 12f, 21f, 12f, 21f); close() }; ring(12f, 9.5f, 2.5f) }
            Line.HEART, Line.HEART_ON -> path(icon == Line.HEART_ON) { m(12f, 20f); c(5f, 15f, 3f, 11.5f, 3f, 8.5f); c(3f, 5.8f, 5.1f, 4f, 7.5f, 4f); c(9.4f, 4f, 11f, 5.1f, 12f, 6.8f); c(13f, 5.1f, 14.6f, 4f, 16.5f, 4f); c(18.9f, 4f, 21f, 5.8f, 21f, 8.5f); c(21f, 11.5f, 19f, 15f, 12f, 20f); close() }
            Line.PHOTO -> { rrect(3f, 4.5f, 18f, 15f, 3f); ring(8.5f, 9.5f, 1.7f); path { m(3.5f, 17f); l(9f, 12.5f); l(13f, 16f); l(16f, 13.5f); l(20.5f, 17f) } }
            Line.FOLDER -> path { m(3.5f, 7f); c(3.5f, 5.9f, 4.4f, 5f, 5.5f, 5f); l(9.5f, 5f); l(11.5f, 7f); l(18.5f, 7f); c(19.6f, 7f, 20.5f, 7.9f, 20.5f, 9f); l(20.5f, 17f); c(20.5f, 18.1f, 19.6f, 19f, 18.5f, 19f); l(5.5f, 19f); c(4.4f, 19f, 3.5f, 18.1f, 3.5f, 17f); close() }
            Line.FILE -> { path { m(13.5f, 3.5f); l(7f, 3.5f); c(5.9f, 3.5f, 5f, 4.4f, 5f, 5.5f); l(5f, 18.5f); c(5f, 19.6f, 5.9f, 20.5f, 7f, 20.5f); l(17f, 20.5f); c(18.1f, 20.5f, 19f, 19.6f, 19f, 18.5f); l(19f, 9f); close() }; path { m(13.5f, 3.5f); l(13.5f, 9f); l(19f, 9f) } }
            Line.BROOM -> { ln(18.5f, 3.5f, 12f, 11f); path { m(9.5f, 10f); l(14f, 13.5f); l(11.5f, 20.5f); l(4f, 15f); close() }; ln(8f, 17.5f, 10f, 14.5f) }
            Line.CHART -> { ln(4f, 20f, 20f, 20f); rrect(5.5f, 12f, 3f, 6f, 1f); rrect(10.5f, 7f, 3f, 11f, 1f); rrect(15.5f, 10f, 3f, 8f, 1f) }
            Line.CLOUD -> path { m(7f, 18.5f); c(4.5f, 18.5f, 3f, 16.8f, 3f, 14.8f); c(3f, 12.9f, 4.4f, 11.4f, 6.2f, 11.2f); c(6.7f, 8.2f, 9.1f, 6f, 12f, 6f); c(14.6f, 6f, 16.8f, 7.7f, 17.5f, 10.1f); c(19.5f, 10.4f, 21f, 12.1f, 21f, 14.2f); c(21f, 16.6f, 19.1f, 18.5f, 16.7f, 18.5f); close() }
            Line.WIFI -> { path { m(2.5f, 9.5f); c(7.8f, 4.8f, 16.2f, 4.8f, 21.5f, 9.5f) }; path { m(5.8f, 13f); c(9.3f, 10f, 14.7f, 10f, 18.2f, 13f) }; path { m(9f, 16.4f); c(10.7f, 15f, 13.3f, 15f, 15f, 16.4f) }; drawCircle(color, 1.4f * k, o(12f, 19.5f)) }
            Line.TV -> { rrect(3f, 5f, 18f, 12f, 2.5f); ln(8.5f, 20.5f, 15.5f, 20.5f); ln(12f, 17f, 12f, 20.5f) }
            Line.PHONE_DEVICE -> { rrect(6.5f, 2.5f, 11f, 19f, 3f); ln(10.5f, 18.5f, 13.5f, 18.5f) }
            Line.ZIP -> { rrect(5f, 3.5f, 14f, 17f, 2.5f); ln(12f, 3.5f, 12f, 5f); ln(12f, 7f, 12f, 8f); ln(12f, 10f, 12f, 11f); rrect(10.5f, 13f, 3f, 4f, 1f) }
            Line.DOWNLOAD -> { ln(12f, 4f, 12f, 15f); path { m(7.5f, 10.5f); l(12f, 15f); l(16.5f, 10.5f) }; ln(5f, 19.5f, 19f, 19.5f) }
            Line.UPLOAD -> { ln(12f, 15f, 12f, 4f); path { m(7.5f, 8.5f); l(12f, 4f); l(16.5f, 8.5f) }; ln(5f, 19.5f, 19f, 19.5f) }
            Line.SPARKLE -> { path { m(12f, 3f); c(12.6f, 8.2f, 13.8f, 9.4f, 19f, 10f); c(13.8f, 10.6f, 12.6f, 11.8f, 12f, 17f); c(11.4f, 11.8f, 10.2f, 10.6f, 5f, 10f); c(10.2f, 9.4f, 11.4f, 8.2f, 12f, 3f); close() }; ln(18.5f, 16f, 18.5f, 20f); ln(16.5f, 18f, 20.5f, 18f) }
            Line.INFO -> { ring(12f, 12f, 8.5f); ln(12f, 11f, 12f, 16.5f); drawCircle(color, 1.2f * k, o(12f, 7.8f)) }
            Line.BANDAGE -> { rrect(2.5f, 8.5f, 19f, 7f, 3.5f); drawCircle(color, 0.9f * k, o(10.8f, 11f)); drawCircle(color, 0.9f * k, o(13.2f, 11f)); drawCircle(color, 0.9f * k, o(10.8f, 13f)); drawCircle(color, 0.9f * k, o(13.2f, 13f)) }
            Line.LIST_CHECK -> { path { m(3.5f, 6.5f); l(5f, 8f); l(7.5f, 5f) }; path { m(3.5f, 12.5f); l(5f, 14f); l(7.5f, 11f) }; ln(10.5f, 6.5f, 20f, 6.5f); ln(10.5f, 12.5f, 20f, 12.5f); ln(10.5f, 18.5f, 20f, 18.5f); ring(5.3f, 18.5f, 1.4f) }
            Line.FLASK -> { path { m(9.5f, 3.5f); l(9.5f, 9.5f); l(4.5f, 18.5f); c(4f, 19.5f, 4.7f, 20.5f, 5.8f, 20.5f); l(18.2f, 20.5f); c(19.3f, 20.5f, 20f, 19.5f, 19.5f, 18.5f); l(14.5f, 9.5f); l(14.5f, 3.5f) }; ln(8f, 3.5f, 16f, 3.5f); ln(7f, 15f, 17f, 15f) }
            Line.PLAY -> path(true) { m(8f, 5f); l(19f, 12f); l(8f, 19f); close() }
            Line.CALENDAR -> { rrect(3.5f, 5f, 17f, 15.5f, 3f); ln(3.5f, 10f, 20.5f, 10f); ln(8f, 3f, 8f, 7f); ln(16f, 3f, 16f, 7f) }
            Line.VIDEO -> { rrect(2.5f, 6.5f, 13.5f, 11f, 2.5f); path { m(16f, 10.5f); l(21.5f, 7.5f); l(21.5f, 16.5f); l(16f, 13.5f) } }
            Line.PIN -> { path { m(9f, 3.5f); l(15f, 3.5f); l(14f, 9.5f); l(17.5f, 13f); l(6.5f, 13f); l(10f, 9.5f); close() }; ln(12f, 13f, 12f, 20.5f) }
            Line.TIMER -> { ring(12f, 13f, 7.5f); path { m(12f, 9f); l(12f, 13f); l(14.8f, 14.6f) }; ln(10f, 3f, 14f, 3f); ln(18f, 6.5f, 19.5f, 5f) }
        }
    }
    }
}

// Galeri'deki "Soft Light Glass" yüzeyi, daire biçiminde (GlassCircle ile aynı).
private fun Modifier.camIkon(): Modifier = this
    .shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.6f))
    .clip(CircleShape)
    .background(Color(0xB31B1B21))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.02f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.08f))), CircleShape)
    .padding(3.dp)
