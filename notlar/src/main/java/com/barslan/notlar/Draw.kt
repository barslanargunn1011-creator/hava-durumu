package com.barslan.notlar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Serbest çizgiyi düzgün şekle çevirir: düz çizgi, dikdörtgen veya elips.
 * Eşleşmeyen çizgiler olduğu gibi kalır.
 */
fun snapShape(pts: List<Offset>): List<Offset> {
    if (pts.size < 8) return pts
    var len = 0f
    for (i in 1 until pts.size) len += (pts[i] - pts[i - 1]).getDistance()
    if (len < 60f) return pts
    val a = pts.first()
    val b = pts.last()
    val chord = (a - b).getDistance()
    if (chord > 0.9f * len) return listOf(a, b)                       // düz çizgi
    val minX = pts.minOf { it.x }
    val maxX = pts.maxOf { it.x }
    val minY = pts.minOf { it.y }
    val maxY = pts.maxOf { it.y }
    val w = maxX - minX
    val h = maxY - minY
    if (w < 30f || h < 30f) return pts
    if (chord > 0.25f * maxOf(w, h)) return pts                       // kapalı değil
    val tol = 0.12f * minOf(w, h)
    if (pts.all { p ->
            minOf(minOf(abs(p.x - minX), abs(p.x - maxX)), minOf(abs(p.y - minY), abs(p.y - maxY))) < tol
        }) {
        return listOf(Offset(minX, minY), Offset(maxX, minY), Offset(maxX, maxY), Offset(minX, maxY), Offset(minX, minY))
    }
    val cx = (minX + maxX) / 2f
    val cy = (minY + maxY) / 2f
    val rx = w / 2f
    val ry = h / 2f
    val elliptic = pts.all { p ->
        val nx = (p.x - cx) / rx
        val ny = (p.y - cy) / ry
        abs(sqrt(nx * nx + ny * ny) - 1f) < 0.22f
    }
    if (!elliptic) return pts
    return (0..72).map { i ->
        val t = 2.0 * PI * i / 72.0
        Offset((cx + rx * cos(t)).toFloat(), (cy + ry * sin(t)).toFloat())
    }
}

private fun toPath(pts: List<Offset>): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
}

/** Çizimi PNG olarak notlar klasörüne yazar ve dosya adını döndürür. */
private fun writeDrawing(context: Context, strokes: List<List<Offset>>, w: Int, h: Int, strokePx: Float): String? {
    if (w <= 0 || h <= 0) return null
    return try {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(android.graphics.Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(0x1C, 0x1C, 0x1E)
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { pts ->
            if (pts.size >= 2) {
                val path = android.graphics.Path()
                path.moveTo(pts[0].x, pts[0].y)
                for (i in 1 until pts.size) path.lineTo(pts[i].x, pts[i].y)
                c.drawPath(path, paint)
            }
        }
        val name = "cizim_${System.currentTimeMillis()}.png"
        FileOutputStream(File(imageDir(context), name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        name
    } catch (e: Exception) {
        null
    }
}

/** Tam ekran çizim alanı. Kaydedilen çizim, notun görsel listesine eklenir. */
@Composable
fun DrawScreen(onCancel: () -> Unit, onSave: (String) -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    val current = remember { mutableStateListOf<Offset>() }
    var area by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }
    val ink = Color(0xFF1C1C1E)
    val chip = Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0x12000000)).padding(horizontal = 14.dp, vertical = 9.dp)

    fun save() {
        if (saving || strokes.isEmpty()) return
        saving = true
        val snapshot = strokes.toList()
        val w = area.width
        val h = area.height
        scope.launch {
            val name = withContext(Dispatchers.IO) { writeDrawing(context, snapshot, w, h, 5f * density) }
            saving = false
            if (name != null) onSave(name) else Toast.makeText(context, "Çizim kaydedilemedi.", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("İptal", chip.clickable(onClick = onCancel), color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("Geri al", chip.clickable { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Temizle", chip.clickable { strokes.clear() }, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Kaydet",
                Modifier.clip(RoundedCornerShape(18.dp)).background(ink).clickable { save() }.padding(horizontal = 14.dp, vertical = 9.dp),
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
            )
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().onSizeChanged { area = it }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p -> current.clear(); current.add(p) },
                        onDrag = { change, _ -> current.add(change.position); change.consume() },
                        onDragEnd = { if (current.size > 1) strokes.add(snapShape(current.toList())); current.clear() },
                        onDragCancel = { current.clear() }
                    )
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                strokes.forEach { drawPath(toPath(it), ink, style = style) }
                if (current.size > 1) drawPath(toPath(current.toList()), ink, style = style)
            }
        }
    }
}
