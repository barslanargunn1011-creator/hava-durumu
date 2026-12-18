package com.barslan.galeri

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun DrawScope.line(color: Color, x1: Float, y1: Float, x2: Float, y2: Float) {
    val w = size.width
    drawLine(color, Offset(x1 * w, y1 * w), Offset(x2 * w, y2 * w), w * 0.08f, StrokeCap.Round)
}

private fun DrawScope.stroke() = Stroke(size.width * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)

@Composable
private fun Icon(draw: DrawScope.() -> Unit) = Canvas(Modifier.size(26.dp), onDraw = draw)

@Composable fun ShareIcon(c: Color) = Icon {
    val w = size.width
    drawPath(Path().apply {
        moveTo(w * 0.42f, w * 0.2f); lineTo(w * 0.18f, w * 0.2f); lineTo(w * 0.18f, w * 0.84f)
        lineTo(w * 0.82f, w * 0.84f); lineTo(w * 0.82f, w * 0.58f)
    }, c, style = stroke())
    line(c, 0.46f, 0.54f, 0.84f, 0.16f); line(c, 0.58f, 0.16f, 0.84f, 0.16f); line(c, 0.84f, 0.16f, 0.84f, 0.42f)
}

@Composable fun HeartIcon(c: Color, filled: Boolean) = Icon {
    val w = size.width
    val p = Path().apply {
        moveTo(w * 0.5f, w * 0.86f)
        cubicTo(w * 0.05f, w * 0.55f, w * 0.1f, w * 0.12f, w * 0.5f, w * 0.3f)
        cubicTo(w * 0.9f, w * 0.12f, w * 0.95f, w * 0.55f, w * 0.5f, w * 0.86f)
    }
    if (filled) drawPath(p, Color(0xFFFF5A7A)) else drawPath(p, c, style = stroke())
}

@Composable fun AlbumAddIcon(c: Color) = Icon {
    val w = size.width
    drawRoundRect(c, Offset(w * 0.14f, w * 0.14f), Size(w * 0.72f, w * 0.72f), CornerRadius(w * 0.14f), style = stroke())
    line(c, 0.5f, 0.32f, 0.5f, 0.68f); line(c, 0.32f, 0.5f, 0.68f, 0.5f)
}

@Composable fun TrashIcon(c: Color) = Icon {
    val w = size.width
    line(c, 0.16f, 0.26f, 0.84f, 0.26f); line(c, 0.4f, 0.14f, 0.6f, 0.14f)
    drawPath(Path().apply {
        moveTo(w * 0.24f, w * 0.3f); lineTo(w * 0.3f, w * 0.86f); lineTo(w * 0.7f, w * 0.86f); lineTo(w * 0.76f, w * 0.3f)
    }, c, style = stroke())
    line(c, 0.43f, 0.42f, 0.44f, 0.72f); line(c, 0.57f, 0.42f, 0.56f, 0.72f)
}

@Composable fun RestoreIcon(c: Color) = Icon {
    val w = size.width
    drawArc(c, 200f, 290f, false, Offset(w * 0.18f, w * 0.18f), Size(w * 0.64f, w * 0.64f), style = stroke())
    line(c, 0.2f, 0.18f, 0.2f, 0.4f); line(c, 0.2f, 0.4f, 0.42f, 0.4f)
}

@Composable fun SearchIcon(c: Color) = Icon {
    val w = size.width
    drawCircle(c, w * 0.28f, Offset(w * 0.43f, w * 0.43f), style = stroke())
    line(c, 0.64f, 0.64f, 0.86f, 0.86f)
}

@Composable fun CloseIcon(c: Color) = Icon { line(c, 0.22f, 0.22f, 0.78f, 0.78f); line(c, 0.78f, 0.22f, 0.22f, 0.78f) }

@Composable fun BackIcon(c: Color) = Icon { line(c, 0.2f, 0.5f, 0.82f, 0.5f); line(c, 0.2f, 0.5f, 0.42f, 0.28f); line(c, 0.2f, 0.5f, 0.42f, 0.72f) }

@Composable
fun IconSlot(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.padding(2.dp).size(44.dp).glass(CircleShape, elevation = 6.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

@Composable
fun CheckCircle(on: Boolean) {
    if (on) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xFF3D7BFF)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(14.dp)) {
                val w = size.width
                drawPath(Path().apply { moveTo(w * 0.1f, w * 0.52f); lineTo(w * 0.4f, w * 0.8f); lineTo(w * 0.9f, w * 0.2f) },
                    Color.White, style = Stroke(w * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    } else {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.2f)).border(2.dp, Color.White, CircleShape))
    }
}

@Composable
fun ActionItem(title: String, modifier: Modifier, icon: @Composable (Color) -> Unit, onClick: () -> Unit) {
    Column(
        modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        icon(Color.White)
        Text(title, color = Color(0xFFE5E5EA), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
    }
}
