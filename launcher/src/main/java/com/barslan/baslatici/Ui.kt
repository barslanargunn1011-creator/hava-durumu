package com.barslan.baslatici

import android.app.AlarmManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

val SquircleShape = GenericShape { size, _ ->
    squirclePoints(size.width, size.height).forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
    close()
}

/** HyperOS 4 widget köşe yarıçapı. */
val WidgetShape = RoundedCornerShape(26.dp)
val CardShape = RoundedCornerShape(22.dp)

val SoftShadow = Shadow(Color(0x55000000), Offset(0f, 1.5f), 6f)

fun hm(t: Long): String = SimpleDateFormat("HH:mm", TR).format(Date(t))
fun dateLong(t: Long): String = SimpleDateFormat("d MMMM EEEE", TR).format(Date(t))
fun dateShort(t: Long): String = SimpleDateFormat("d MMMM EEE", TR).format(Date(t))

@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(1000 - value % 1000)
    }
}

fun nextAlarm(ctx: Context): Long? = runCatching {
    ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
}.getOrNull()

fun Modifier.noRippleClick(onClick: () -> Unit) = composed {
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
}

fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = WidgetShape, alpha: Float = 0.24f) =
    this.clip(shape).background(Color.White.copy(alpha = alpha)).border(0.6.dp, Color.White.copy(alpha = 0.28f), shape)

/* ---------------- Çizim simgeleri ---------------- */

fun weatherColors(code: Int, day: Boolean): List<Color> = when {
    !day -> listOf(Color(0xFF16213F), Color(0xFF34497E))
    code in listOf(61, 63, 65, 66, 67, 80, 81, 82, 51, 53, 55, 56, 57, 95, 96, 99) -> listOf(Color(0xFF465568), Color(0xFF7F90A6))
    code in listOf(71, 73, 75, 77, 85, 86) -> listOf(Color(0xFF7A93B5), Color(0xFFC4D3E8))
    code == 3 || code == 45 || code == 48 -> listOf(Color(0xFF5E7894), Color(0xFF9DB3CB))
    else -> listOf(Color(0xFF2F7FF0), Color(0xFF76BBFF))
}

@Composable
fun WeatherGlyph(code: Int, day: Boolean, size: Dp) {
    Canvas(Modifier.size(size)) { drawWeather(code, day) }
}

fun DrawScope.drawWeather(code: Int, day: Boolean) {
    val w = size.width
    val sunColor = Color(0xFFFFC93C)
    fun sun(cx: Float, cy: Float, r: Float) {
        if (day) {
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0)
                drawLine(
                    sunColor, Offset(cx + (r * 1.35f) * cos(a).toFloat(), cy + (r * 1.35f) * sin(a).toFloat()),
                    Offset(cx + (r * 1.75f) * cos(a).toFloat(), cy + (r * 1.75f) * sin(a).toFloat()),
                    strokeWidth = r * 0.22f, cap = StrokeCap.Round
                )
            }
            drawCircle(sunColor, r, Offset(cx, cy))
        } else {
            drawCircle(Color(0xFFF3E9B5), r, Offset(cx, cy))
            drawCircle(Color(0xFF26355F), r * 0.85f, Offset(cx + r * 0.45f, cy - r * 0.35f))
        }
    }
    fun cloud(cx: Float, cy: Float, s: Float, c: Color = Color.White) {
        drawCircle(c, s * 0.28f, Offset(cx - s * 0.2f, cy))
        drawCircle(c, s * 0.36f, Offset(cx + s * 0.08f, cy - s * 0.12f))
        drawCircle(c, s * 0.24f, Offset(cx + s * 0.36f, cy + s * 0.04f))
        drawRoundRect(c, Offset(cx - s * 0.46f, cy), Size(s * 1.06f, s * 0.28f), CornerRadius(s * 0.14f))
    }
    when (code) {
        0 -> sun(w / 2, w / 2, w * 0.24f)
        1, 2 -> {
            sun(w * 0.62f, w * 0.36f, w * 0.18f)
            cloud(w * 0.44f, w * 0.6f, w * 0.62f)
        }
        3, 45, 48 -> {
            cloud(w * 0.58f, w * 0.38f, w * 0.48f, Color(0xFFD5DEE9))
            cloud(w * 0.44f, w * 0.58f, w * 0.66f)
        }
        71, 73, 75, 77, 85, 86 -> {
            cloud(w * 0.5f, w * 0.4f, w * 0.7f)
            for (k in 0 until 3) drawCircle(Color.White, w * 0.05f, Offset(w * (0.32f + k * 0.18f), w * (0.78f + (k % 2) * 0.08f)))
        }
        95, 96, 99 -> {
            cloud(w * 0.5f, w * 0.38f, w * 0.7f, Color(0xFFDDE3EC))
            val p = Path().apply {
                moveTo(w * 0.52f, w * 0.56f); lineTo(w * 0.38f, w * 0.78f); lineTo(w * 0.5f, w * 0.78f)
                lineTo(w * 0.44f, w * 0.96f); lineTo(w * 0.64f, w * 0.7f); lineTo(w * 0.52f, w * 0.7f); close()
            }
            drawPath(p, sunColor)
        }
        else -> {
            cloud(w * 0.5f, w * 0.4f, w * 0.7f)
            for (k in 0 until 3) {
                val x = w * (0.32f + k * 0.18f)
                drawLine(Color(0xFF8FD0FF), Offset(x, w * 0.68f), Offset(x - w * 0.05f, w * 0.86f), w * 0.05f, StrokeCap.Round)
            }
        }
    }
}

fun DrawScope.drawBolt(color: Color) {
    val w = size.width
    val h = size.height
    val p = Path().apply {
        moveTo(w * 0.58f, 0f); lineTo(w * 0.12f, h * 0.56f); lineTo(w * 0.46f, h * 0.56f)
        lineTo(w * 0.38f, h); lineTo(w * 0.88f, h * 0.42f); lineTo(w * 0.54f, h * 0.42f); close()
    }
    drawPath(p, color)
}

@Composable
fun Glyph(kind: String, size: Dp, color: Color = Color.White) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        when (kind) {
            "bolt" -> drawBolt(color)
            "play" -> drawPath(Path().apply { moveTo(w * 0.25f, w * 0.15f); lineTo(w * 0.85f, w * 0.5f); lineTo(w * 0.25f, w * 0.85f); close() }, color)
            "pause" -> {
                drawRoundRect(color, Offset(w * 0.22f, w * 0.15f), Size(w * 0.18f, w * 0.7f), CornerRadius(w * 0.05f))
                drawRoundRect(color, Offset(w * 0.6f, w * 0.15f), Size(w * 0.18f, w * 0.7f), CornerRadius(w * 0.05f))
            }
            "next", "prev" -> rotate(if (kind == "prev") 180f else 0f) {
                drawPath(Path().apply { moveTo(w * 0.15f, w * 0.2f); lineTo(w * 0.6f, w * 0.5f); lineTo(w * 0.15f, w * 0.8f); close() }, color)
                drawRoundRect(color, Offset(w * 0.66f, w * 0.2f), Size(w * 0.13f, w * 0.6f), CornerRadius(w * 0.04f))
            }
            "torch" -> {
                drawPath(Path().apply {
                    moveTo(w * 0.28f, w * 0.1f); lineTo(w * 0.72f, w * 0.1f); lineTo(w * 0.72f, w * 0.28f)
                    lineTo(w * 0.6f, w * 0.44f); lineTo(w * 0.6f, w * 0.9f); lineTo(w * 0.4f, w * 0.9f)
                    lineTo(w * 0.4f, w * 0.44f); lineTo(w * 0.28f, w * 0.28f); close()
                }, color)
            }
            "camera" -> {
                drawRoundRect(color, Offset(w * 0.08f, w * 0.26f), Size(w * 0.84f, w * 0.58f), CornerRadius(w * 0.12f))
                drawRoundRect(color, Offset(w * 0.34f, w * 0.16f), Size(w * 0.32f, w * 0.14f), CornerRadius(w * 0.04f))
                drawCircle(Color.Black.copy(alpha = 0.55f), w * 0.17f, Offset(w * 0.5f, w * 0.55f))
            }
            "alarm" -> {
                drawCircle(color, w * 0.36f, Offset(w * 0.5f, w * 0.54f), style = Stroke(w * 0.09f))
                drawLine(color, Offset(w * 0.5f, w * 0.54f), Offset(w * 0.5f, w * 0.34f), w * 0.08f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.5f, w * 0.54f), Offset(w * 0.64f, w * 0.62f), w * 0.08f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.14f, w * 0.2f), Offset(w * 0.28f, w * 0.08f), w * 0.08f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.86f, w * 0.2f), Offset(w * 0.72f, w * 0.08f), w * 0.08f, StrokeCap.Round)
            }
            "search" -> {
                drawCircle(color, w * 0.28f, Offset(w * 0.44f, w * 0.44f), style = Stroke(w * 0.1f))
                drawLine(color, Offset(w * 0.64f, w * 0.64f), Offset(w * 0.86f, w * 0.86f), w * 0.11f, StrokeCap.Round)
            }
            "up" -> {
                drawLine(color, Offset(w * 0.2f, w * 0.65f), Offset(w * 0.5f, w * 0.35f), w * 0.1f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.8f, w * 0.65f), Offset(w * 0.5f, w * 0.35f), w * 0.1f, StrokeCap.Round)
            }
            "close" -> {
                drawLine(color, Offset(w * 0.28f, w * 0.28f), Offset(w * 0.72f, w * 0.72f), w * 0.12f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.72f, w * 0.28f), Offset(w * 0.28f, w * 0.72f), w * 0.12f, StrokeCap.Round)
            }
            "ball" -> {
                drawCircle(color, w * 0.46f, Offset(w * 0.5f, w * 0.5f), style = Stroke(w * 0.08f))
                drawPath(Path().apply {
                    moveTo(w * 0.5f, w * 0.3f); lineTo(w * 0.69f, w * 0.44f); lineTo(w * 0.62f, w * 0.66f)
                    lineTo(w * 0.38f, w * 0.66f); lineTo(w * 0.31f, w * 0.44f); close()
                }, color)
            }
            "plus" -> {
                drawLine(color, Offset(w * 0.5f, w * 0.2f), Offset(w * 0.5f, w * 0.8f), w * 0.11f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.2f, w * 0.5f), Offset(w * 0.8f, w * 0.5f), w * 0.11f, StrokeCap.Round)
            }
        }
    }
}

@Composable
fun BatteryRing(level: Int, charging: Boolean, size: Dp, stroke: Dp, track: Color, fg: Color? = null) {
    val color = fg ?: when {
        charging -> Color(0xFF34C759)
        level <= 20 -> Color(0xFFFF453A)
        else -> Color(0xFF34C759)
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val r = Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), r, style = Stroke(s))
            drawArc(color, -90f, 360f * level / 100f, false, Offset(s / 2, s / 2), r, style = Stroke(s, cap = StrokeCap.Round))
        }
        if (charging) Glyph("bolt", size * 0.34f, color)
    }
}

@Composable
fun NetImage(url: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<android.graphics.Bitmap?>(null, url) { value = Img.load(ctx, url) }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), null, modifier, contentScale = ContentScale.Fit) else Box(modifier)
}

/* ---------------- Kilit ekranı saatleri ---------------- */

@Composable
fun LockClock(style: Int, color: Color, now: Long, weather: WeatherNow?, scale: Float = 1f) {
    val time = hm(now)
    val hh = time.substring(0, 2)
    val mm = time.substring(3, 5)
    val date = dateLong(now)
    val shadow = if (color == Color(0xFF1C1C1E)) null else SoftShadow
    fun st(sp: Float, w: FontWeight, lh: Float? = null, family: FontFamily = FontFamily.Default) = TextStyle(
        color = color, fontSize = (sp * scale).sp, fontWeight = w, shadow = shadow, fontFamily = family,
        lineHeight = ((lh ?: sp * 1.1f) * scale).sp
    )
    val wline = weather?.let { "${it.temp}°  ${weatherText(it.code)}" }.orEmpty()
    when (style) {
        0 -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(date, style = st(17f, FontWeight.Medium))
            Text(time, style = st(92f, FontWeight.Light, 100f))
            if (wline.isNotBlank()) Text(wline, style = st(15f, FontWeight.Normal))
        }
        1 -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(date, style = st(18f, FontWeight.SemiBold))
            Text(time, style = st(104f, FontWeight.Bold, 112f))
        }
        2 -> Column(Modifier.fillMaxWidth().padding(start = (6 * scale).dp)) {
            Text(hh, style = st(130f, FontWeight.Black, 118f))
            Text(mm, style = st(130f, FontWeight.Black, 124f))
            Text(date, style = st(17f, FontWeight.Medium))
            if (wline.isNotBlank()) Text(wline, style = st(15f, FontWeight.Normal))
        }
        3 -> Column(Modifier.fillMaxWidth().padding(start = (6 * scale).dp)) {
            Text(time, style = st(78f, FontWeight.Normal, 84f))
            Text(date, style = st(17f, FontWeight.Medium))
            if (wline.isNotBlank()) Text(wline, style = st(15f, FontWeight.Normal))
        }
        4 -> Box(Modifier.fillMaxWidth().height((230 * scale).dp)) {
            Text(hh, style = st(120f, FontWeight.ExtraLight, 120f), modifier = Modifier.align(Alignment.TopStart))
            Text(
                date + if (wline.isNotBlank()) "\n$wline" else "", style = st(14f, FontWeight.Medium, 19f),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = (4 * scale).dp), textAlign = TextAlign.End
            )
            Text(mm, style = st(120f, FontWeight.ExtraLight, 120f), modifier = Modifier.align(Alignment.BottomEnd))
        }
        else -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            AnalogClock(now, (190 * scale).dp, color)
            Spacer(Modifier.height((10 * scale).dp))
            Text(date, style = st(17f, FontWeight.Medium))
        }
    }
}

@Composable
fun AnalogClock(now: Long, size: Dp, color: Color) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val h = cal.get(Calendar.HOUR) + cal.get(Calendar.MINUTE) / 60f
    val m = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f
    val s = cal.get(Calendar.SECOND).toFloat()
    Canvas(Modifier.size(size)) {
        val r = min(this.size.width, this.size.height) / 2
        val c = Offset(r, r)
        drawCircle(Color.Black.copy(alpha = 0.18f), r, c)
        for (k in 0 until 60) {
            val a = Math.toRadians(k * 6.0 - 90)
            val len = if (k % 5 == 0) r * 0.12f else r * 0.05f
            drawLine(
                color.copy(alpha = if (k % 5 == 0) 1f else 0.45f),
                Offset(c.x + (r * 0.92f) * cos(a).toFloat(), c.y + (r * 0.92f) * sin(a).toFloat()),
                Offset(c.x + (r * 0.92f - len) * cos(a).toFloat(), c.y + (r * 0.92f - len) * sin(a).toFloat()),
                if (k % 5 == 0) r * 0.03f else r * 0.015f, StrokeCap.Round
            )
        }
        fun hand(v: Float, len: Float, wdt: Float, col: Color) {
            val a = Math.toRadians(v * 6.0 - 90)
            drawLine(col, c, Offset(c.x + len * cos(a).toFloat(), c.y + len * sin(a).toFloat()), wdt, StrokeCap.Round)
        }
        hand(h * 5, r * 0.5f, r * 0.07f, color)
        hand(m, r * 0.75f, r * 0.045f, color)
        hand(s, r * 0.82f, r * 0.018f, Color(0xFFFF9F0A))
        drawCircle(Color(0xFFFF9F0A), r * 0.04f, c)
    }
}

/* ---------------- FotMob tarzı canlı skor kartı ---------------- */

@Composable
fun LiveCard(l: Live, modifier: Modifier = Modifier, compact: Boolean = false, onClick: () -> Unit = {}) {
    val live = l.state == "in"
    Column(
        modifier.clip(WidgetShape).background(Color(0xE617191F)).noRippleClick(onClick)
            .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                l.league, color = Color(0xFF9A9CA3), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (live) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF2DD36F)))
                Spacer(Modifier.width(4.dp))
                Text("CANLI", color = Color(0xFF2DD36F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamCol(l.home, l.homeLogo, compact, Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (l.state == "pre") l.clock else "${l.homeScore} - ${l.awayScore}",
                    color = Color.White, fontSize = if (compact) 24.sp else 30.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    when (l.state) {
                        "pre" -> if (isToday(l.time)) "Bugün" else dateShort(l.time)
                        else -> l.clock
                    },
                    color = if (live) Color(0xFF2DD36F) else Color(0xFF9A9CA3), fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                )
            }
            TeamCol(l.away, l.awayLogo, compact, Modifier.weight(1f))
        }
    }
}

fun isToday(t: Long): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = t }
    val b = Calendar.getInstance()
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

@Composable
private fun TeamCol(name: String, logo: String, compact: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        NetImage(logo, Modifier.size(if (compact) 30.dp else 38.dp))
        Spacer(Modifier.height(4.dp))
        Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/* ---------------- Müzik kartı ---------------- */

@Composable
fun MediaCard(m: Media, modifier: Modifier = Modifier, dark: Boolean = true) {
    val fg = if (dark) Color.White else Color(0xFF1C1C1E)
    Row(
        modifier.clip(WidgetShape).background(if (dark) Color(0x66000000) else Color.White.copy(alpha = 0.9f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val art = m.art
        if (art != null) {
            Image(art.asImageBitmap(), null, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color(0xFFFF5E7E), Color(0xFFFF9A5A)))))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.title.ifBlank { "Müzik" }, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.artist, color = fg.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val t = m.controller.transportControls
        Box(Modifier.size(36.dp).noRippleClick { runCatching { t.skipToPrevious() } }, contentAlignment = Alignment.Center) { Glyph("prev", 18.dp, fg) }
        Box(Modifier.size(40.dp).noRippleClick { runCatching { if (m.playing) t.pause() else t.play() } }, contentAlignment = Alignment.Center) {
            Glyph(if (m.playing) "pause" else "play", 22.dp, fg)
        }
        Box(Modifier.size(36.dp).noRippleClick { runCatching { t.skipToNext() } }, contentAlignment = Alignment.Center) { Glyph("next", 18.dp, fg) }
    }
}
