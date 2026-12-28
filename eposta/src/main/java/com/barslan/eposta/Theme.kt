package com.barslan.eposta

import android.content.Context
import android.graphics.Color as AColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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

/** Yumuşak ışıklı cam yüzey: yarı saydam katman, üstten ışık, parlak ince kenar ve yumuşak gölge. */
fun androidx.compose.ui.Modifier.glass(
    shape: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    strong: Boolean = false, elevation: androidx.compose.ui.unit.Dp = 10.dp
): androidx.compose.ui.Modifier = this
    .then(androidx.compose.ui.Modifier.shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = if (Look.dark) 0.5f else 0.12f),
        spotColor = Color.Black.copy(alpha = if (Look.dark) 0.6f else 0.18f)))
    .clip(shape)
    .background(if (Look.dark) Color(if (strong) 0xE01C1C21 else 0xB81C1C21) else Color(if (strong) 0xF2FFFFFF else 0xCCFFFFFF))
    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = if (Look.dark) 0.14f else 0.6f), Color.White.copy(alpha = 0.02f))))
    .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = if (Look.dark) 0.34f else 0.9f),
        (if (Look.dark) Color.White else Color.Black).copy(alpha = 0.06f))), shape)

/** Listedeki satırlar için sade cam: gölgesiz ve tek katman, kaydırırken telefonu yormaz. */
fun Modifier.satirCam(secili: Boolean = false): Modifier { val sekil = androidx.compose.foundation.shape.RoundedCornerShape(22.dp)
    return clip(sekil).background(if (secili) (if (Look.dark) Color(0xFF3A2028) else Color(0xFFFDEEF0)) else if (Look.dark) Color(0xD6232329) else Color(0xE6FFFFFF)).border(1.dp, if (secili) VURGU.copy(alpha = 0.4f) else if (Look.dark) Color(0x24FFFFFF) else Color(0x12000000), sekil) }

/** Arka plan: temaya göre yumuşak renk bulutları. Küçük bir resme bir kez çizilir, her karede yalnızca o resim gösterilir. */
@Composable
fun Aurora() { val koyu = Look.dark
    val resim = remember(koyu) {
        val w = 90; val h = 200; val b = androidx.compose.ui.graphics.ImageBitmap(w, h); val t = androidx.compose.ui.graphics.Canvas(b); val p = androidx.compose.ui.graphics.Paint()
        val alan = androidx.compose.ui.geometry.Rect(0f, 0f, w.toFloat(), h.toFloat())
        p.color = if (koyu) Color(0xFF060609) else Color(0xFFF4F6FB); t.drawRect(alan, p); p.color = Color.Black
        for ((c, x, y) in if (koyu) listOf(Triple(Color(0x552F7BF6), 0f, 0.02f), Triple(Color(0x4422C7A9), 1f, 0.45f), Triple(Color(0x33B05CFF), 0.15f, 1f)) else listOf(Triple(Color(0x553D8BFF), 0f, 0.02f), Triple(Color(0x4434D6B5), 1f, 0.45f), Triple(Color(0x33C08CFF), 0.15f, 1f))) {
            p.shader = androidx.compose.ui.graphics.RadialGradientShader(androidx.compose.ui.geometry.Offset(w * x, h * y), w * 0.85f, listOf(c, Color.Transparent)); t.drawRect(alan, p) }
        b
    }
    androidx.compose.foundation.Image(resim, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
}
