package com.barslan.ankara

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** HyperOS 4 "Soft Light Glass" renkleri. Kumanda, Duvar Kâğıdı ve Paylaş'ta aynı dosya bulunur. */
class Pal(val dark: Boolean, val accent: Color) {
    val bg = if (dark) Color(0xFF0E1015) else Color(0xFFF1F4FA)
    val glass = if (dark) Color(0xD11C1F27) else Color(0xE0FFFFFF)
    val ink = if (dark) Color.White else Color(0xFF111318)
    val muted = if (dark) Color(0xFF9CA3AF) else Color(0xFF5F6673)
    val rimTop = if (dark) Color(0x4DFFFFFF) else Color(0xFFFFFFFF)
    val rimBottom = if (dark) Color(0x0FFFFFFF) else Color(0x14000000)
    val press = if (dark) Color(0x1FFFFFFF) else Color(0x12000000)
    val red = Color(0xFFFF453A)
    val green = Color(0xFF30D158)
}

val LocalPal = staticCompositionLocalOf { Pal(true, Color(0xFF2F7BF6)) }

@Composable
fun AppTheme(accent: Color, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = remember(dark, accent) { Pal(dark, accent) }
    CompositionLocalProvider(LocalPal provides p) {
        MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = accent) else lightColorScheme(primary = accent)) {
            Box(Modifier.fillMaxSize().background(p.bg)) { if (Depo.arka == 2) Aurora(p) else AnkaraArka(p, Depo.arka); content() }
        }
    }
}

@Composable
private fun Aurora(p: Pal) = Canvas(Modifier.fillMaxSize()) {
    val a = if (p.dark) 0.20f else 0.26f
    fun blob(x: Float, y: Float, r: Float, c: Color) {
        val o = Offset(size.width * x, size.height * y); val rr = size.width * r
        drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), o, rr), rr, o)
    }
    blob(0.08f, 0.08f, 0.85f, p.accent.copy(alpha = a))
    blob(1f, 0.45f, 0.8f, Color(0xFFFFB86B).copy(alpha = a * 0.6f))
    blob(0.15f, 0.95f, 0.9f, Color(0xFFA99BFF).copy(alpha = a * 0.9f))
}

fun Modifier.glass(p: Pal, shape: Shape = RoundedCornerShape(26.dp)): Modifier = this.clip(shape).background(p.glass)
    .border(1.dp, Brush.verticalGradient(listOf(p.rimTop, p.rimBottom)), shape)

@Composable
fun PillNav(items: List<Pair<Line, String>>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val p = LocalPal.current
    Row(modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth().glass(p, RoundedCornerShape(32.dp))
        .background(p.bg.copy(alpha = 0.85f)).padding(6.dp)) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Column(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(if (on) p.accent.copy(alpha = 0.18f) else Color.Transparent)
                .clickable { onSelect(i) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LineIcon(icon, if (on) p.accent else p.muted, 22.dp)
                Text(label, color = if (on) p.accent else p.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, icon: Line? = null, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    val fg = (if (filled) Color.White else p.ink).copy(alpha = if (enabled) 1f else 0.45f)
    val base = if (filled) modifier.clip(RoundedCornerShape(24.dp)).background(p.accent.copy(alpha = if (enabled) 1f else 0.4f)) else modifier.glass(p, RoundedCornerShape(24.dp))
    Row(base.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { LineIcon(icon, fg, 20.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun RoundIcon(icon: Line, size: Int = 44, tint: Color = LocalPal.current.ink, onClick: () -> Unit) {
    if (LocalSerit.current) { SeritDugme(onClick) { LineIcon(icon, Color.White, 20.dp) }; return }
    val p = LocalPal.current
    Box(Modifier.size(size.dp).glass(p, CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { LineIcon(icon, tint, (size * 0.48f).dp) }
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = LocalPal.current.ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 6.dp, top = 14.dp, bottom = 8.dp), color = LocalPal.current.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = LocalPal.current.muted, fontSize = 13.sp, lineHeight = 18.sp)
