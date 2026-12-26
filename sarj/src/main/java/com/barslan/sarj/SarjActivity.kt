package com.barslan.sarj

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.roundToInt

class SarjActivity : ComponentActivity() {
    private var pil by mutableStateOf(Pil())
    private var acilis by mutableIntStateOf(0)
    private var takiliydi = false
    private val alici = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            pil = pilOku(c, i)
            if (pil.takili) takiliydi = true else if (takiliydi && !intent.getBooleanExtra("dene", false)) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            val yatay = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            var simdi by remember { mutableStateOf(Date()) }
            LaunchedEffect(Unit) { while (true) { simdi = Date(); delay(60_000 - System.currentTimeMillis() % 60_000) } }
            LaunchedEffect(yatay, acilis) {
                parlaklik(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
                val sure = Ayar.sure(this@SarjActivity)
                if (sure > 0 && !(yatay && Ayar.yatayKalsin(this@SarjActivity))) { delay(sure * 1000L); finish() }
                else { delay(60_000); parlaklik(0.04f) }   // uzun süre açık kalacaksa kıs
            }
            // Ekranda iz kalmasın: her dakika birkaç piksel kayar
            val dk = (simdi.time / 60_000).toInt()
            Box(Modifier.fillMaxSize().background(Color.Black)
                .clickable(remember { MutableInteractionSource() }, null) { finish() }
                .offset(((dk % 5 - 2) * 3).dp, ((dk / 5 % 5 - 2) * 3).dp)) {
                if (yatay) Yatay(pil, simdi, remember(simdi) { alarm(this@SarjActivity) }) else Dikey(pil, simdi)
            }
        }
    }

    private fun parlaklik(v: Float) { window.attributes = window.attributes.apply { screenBrightness = v } }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); takiliydi = false; acilis++ }
    override fun onStart() { super.onStart(); registerReceiver(alici, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    override fun onStop() { super.onStop(); unregisterReceiver(alici) }
}

private val Soluk = Color(0xFFB6C0CC)
private val Turuncu = Color(0xFFFFB37A)

/** Yazı boyutu ayarından etkilenmeyen büyük yazılar için. */
@Composable
private fun Dp.yazi() = with(LocalDensity.current) { toSp() }

private fun saat(d: Date) = SimpleDateFormat("HH:mm", TR).format(d)
private fun gun(d: Date) = SimpleDateFormat("d MMMM EEEE", TR).format(d)

@Composable
private fun Dikey(p: Pil, d: Date) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val cap = minOf(maxWidth * 0.82f, maxHeight * 0.4f)
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.75f))
        Text(saat(d), color = Color.White, fontSize = 76.dp.yazi(), lineHeight = 80.dp.yazi(), fontWeight = FontWeight.Light)
        Text(gun(d), color = Soluk, fontSize = 18.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.weight(0.6f))
        Halka(p, cap)
        Spacer(Modifier.height(28.dp))
        Text(p.durum, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Text(p.kalan, color = Soluk, fontSize = 17.sp, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.weight(1f))
        Text("Kapatmak için dokun", color = Color(0xFFA3AFBC), fontSize = 15.sp)
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Halka(p: Pil, cap: Dp) {
    var basla by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { basla = true }
    val dolum by animateFloatAsState(if (basla) p.yuzde / 100f else 0f, tween(1400, easing = FastOutSlowInEasing), label = "dolum")
    val nefes by rememberInfiniteTransition(label = "nefes").animateFloat(0.45f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "nefes")
    val az = p.yuzde <= 20
    val acik = if (az) Color(0xFFFFC27A) else Color(0xFF8DFFD0)
    val koyu = if (az) Color(0xFFF07A2B) else Color(0xFF1FBF86)
    Box(Modifier.size(cap), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.375f
            val kalin = size.minDimension * 0.05f
            drawCircle(Brush.radialGradient(0f to Color.Transparent, 0.62f to Color.Transparent, 0.75f to koyu.copy(alpha = 0.5f * nefes), 1f to Color.Transparent, center = center, radius = size.minDimension / 2), size.minDimension / 2)
            drawCircle(Color(0xFF1A242C), r, style = Stroke(kalin))
            drawArc(Brush.linearGradient(listOf(acik, koyu), Offset(center.x - r, center.y + r), Offset(center.x + r, center.y - r)), -90f, 360f * dolum, false,
                Offset(center.x - r, center.y - r), Size(r * 2, r * 2), style = Stroke(kalin, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(24.dp, 30.dp)) {
                val w = size.width / 24f; val h = size.height / 30f
                drawPath(Path().apply { moveTo(14 * w, 1 * h); lineTo(3 * w, 17 * h); lineTo(11 * w, 17 * h); lineTo(10 * w, 29 * h); lineTo(21 * w, 13 * h); lineTo(13 * w, 13 * h); close() }, acik)
            }
            Text("%${(dolum * 100).roundToInt()}", color = Color.White, fontSize = (cap * 0.21f).yazi(), lineHeight = (cap * 0.24f).yazi(), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Yatay(p: Pil, d: Date, alarm: String) = BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp)) {
    val boy = minOf((maxWidth - 180.dp) * 0.36f, maxHeight * 0.66f)
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(saat(d), color = Turuncu, fontSize = boy.yazi(), lineHeight = boy.yazi(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(gun(d), color = Color(0xFFC9C2BC), fontSize = 24.dp.yazi(), modifier = Modifier.padding(start = 6.dp, top = 8.dp))
        }
        Column(Modifier.width(150.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                Bilgi("Pil", "%${p.yuzde}")
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF2B2623))) {
                    Box(Modifier.fillMaxWidth(p.yuzde / 100f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Turuncu))
                }
            }
            Bilgi("Pil sıcaklığı", "${p.derece.roundToInt()}°")
            Bilgi("Alarm", alarm)
        }
    }
}

@Composable
private fun Bilgi(ad: String, deger: String) = Column {
    Text(ad, color = Color(0xFFB8B0AA), fontSize = 16.dp.yazi(), lineHeight = 20.dp.yazi())
    Text(deger, color = Color.White, fontSize = 36.dp.yazi(), lineHeight = 42.dp.yazi(), fontWeight = FontWeight.SemiBold)
}
