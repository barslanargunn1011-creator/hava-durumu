package com.barslan.takvim

import android.content.Context
import android.graphics.Color as AColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** Uygulamaya özel tema: 0 = sistemle aynı, 1 = açık, 2 = siyah. */
object Look {
    var mode by mutableIntStateOf(-1)
    var systemDark by mutableStateOf(false)
    val dark get() = when (mode) { 1 -> false; 2 -> true; else -> systemDark }

    fun load(c: Context) { if (mode < 0) mode = c.getSharedPreferences("look", Context.MODE_PRIVATE).getInt("mode", 0) }
    fun set(c: Context, m: Int) { mode = m; c.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putInt("mode", m).apply() }

    // Açık tema iOS benzeri beyaz/açık gri, koyu tema tam siyah
    val bg get() = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val surface get() = if (dark) Color(0xFF000000) else Color(0xFFFFFFFF)
    val card get() = if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val field get() = if (dark) Color(0xFF1C1C1E) else Color(0xFFE3E3E8)
    val ink get() = if (dark) Color(0xFFFFFFFF) else Color(0xFF000000)
    val muted get() = Color(0xFF8E8E93)
    val line get() = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
}

/** Temayı uygular; durum çubuğu simgelerini de arka plana göre ayarlar. */
@Composable
fun Themed(accent: Color, content: @Composable () -> Unit) {
    val context = LocalContext.current
    Look.load(context)
    Look.systemDark = isSystemInDarkTheme()
    val dark = Look.dark
    LaunchedEffect(dark) {
        (context as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
            navigationBarStyle = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        )
    }
    val scheme = if (dark) darkColorScheme(primary = accent, background = Color.Black, surface = Color(0xFF1C1C1E),
        surfaceContainerHigh = Color(0xFF1C1C1E), surfaceContainerLow = Color(0xFF1C1C1E), onSurface = Color.White)
    else lightColorScheme(primary = accent, background = Color(0xFFF2F2F7), surface = Color.White,
        surfaceContainerHigh = Color.White, surfaceContainerLow = Color(0xFFF2F2F7))
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Görünüm seçimi penceresi. */
@Composable
fun LookDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Görünüm") },
        text = {
            Column {
                listOf(1 to "Açık", 2 to "Siyah", 0 to "Sistemle aynı").forEach { (m, label) ->
                    Row(Modifier.fillMaxWidth().clickable { Look.set(context, m) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = Look.mode == m, onClick = { Look.set(context, m) })
                        Text(label, fontSize = 17.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tamam") } }
    )
}

/** Buzlu cam: tema rengine göre yarı saydam zemin, üstten ışık ve parlak ince kenar. */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp), elevation: androidx.compose.ui.unit.Dp = 6.dp, strong: Boolean = false): Modifier = this
    .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = if (Look.dark) 0.5f else 0.12f),
        spotColor = Color.Black.copy(alpha = if (Look.dark) 0.6f else 0.18f)) else Modifier)
    .clip(shape)
    .background(if (Look.dark) Color(0xFF1C1C21).copy(alpha = if (strong) 0.9f else 0.7f) else Color.White.copy(alpha = if (strong) 0.94f else 0.68f))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (Look.dark) 0.12f else 0.5f), Color.White.copy(alpha = 0.02f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (Look.dark) 0.3f else 0.95f),
        (if (Look.dark) Color.White else Color.Black).copy(alpha = 0.06f))), shape)

/** Arka plan: temaya göre yumuşak renkli ışık bulutları. */
@Composable
fun Aurora() = androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
    drawRect(if (Look.dark) Color(0xFF07070A) else Color(0xFFF3F1F6))
    fun blob(c: Color, x: Float, y: Float, r: Float) {
        val center = Offset(size.width * x, size.height * y)
        drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), center, size.width * r), size.width * r, center)
    }
    if (Look.dark) {
        blob(Color(0x55FF3B30), 0.0f, 0.0f, 0.8f); blob(Color(0x443D5AFE), 1.0f, 0.5f, 0.8f); blob(Color(0x3322D1B0), 0.2f, 1.0f, 0.8f)
    } else {
        blob(Color(0x55FF8A80), 0.0f, 0.0f, 0.85f); blob(Color(0x447CA8FF), 1.0f, 0.5f, 0.8f); blob(Color(0x4490E0C8), 0.2f, 1.0f, 0.85f)
    }
}

/** Parmağı takip eden hafif ışık yansıması (dokunma ve kaydırmada). */
fun Modifier.lightFollow(): Modifier = composed {
    var pos by remember { mutableStateOf(Offset.Unspecified) }
    var down by remember { mutableStateOf(false) }
    val glow by animateFloatAsState(if (down) 1f else 0f, spring(stiffness = Spring.StiffnessLow), label = "isik")
    this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                e.changes.firstOrNull()?.let { pos = it.position }
                down = e.changes.any { it.pressed }
            }
        }
    }.drawWithContent {
        drawContent()
        if (glow > 0.01f && pos != Offset.Unspecified) {
            val r = size.minDimension * 0.45f
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = (if (Look.dark) 0.14f else 0.35f) * glow), Color.Transparent), pos, r), r, pos)
        }
    }
}
