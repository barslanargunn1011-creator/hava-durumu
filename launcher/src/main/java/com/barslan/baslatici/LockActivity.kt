package com.barslan.baslatici

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LockActivity : ComponentActivity() {
    private val km by lazy { getSystemService(KeyguardManager::class.java) }
    private val uiScope = MainScope()
    val resetTick = mutableIntStateOf(0)
    val torchOn = mutableStateOf(false)

    private val present = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_USER_PRESENT) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        ContextCompat.registerReceiver(this, present, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_EXPORTED)
        // Servis henüz başlamadıysa pil bilgisini doğrudan al
        registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { i ->
            val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            Bus.battery.value = Battery(lvl, i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
        }
        if (Bus.weather.value == null) Bus.weather.value = Weather.cached(this)
        val root = window.decorView as ViewGroup
        uiScope.launch { Bus.charge.collect { lvl -> if (Bus.lockVisible) showChargeIn(root, lvl) } }
        uiScope.launch { Bus.headset.collect { h -> if (Bus.lockVisible) showHeadsetIn(root, h) } }
        setContent { LockScreen(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        resetTick.intValue++
    }

    override fun onResume() {
        super.onResume()
        Bus.lockVisible = true
        resetTick.intValue++
    }

    override fun onPause() {
        super.onPause()
        Bus.lockVisible = false
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(present) }
        uiScope.cancel()
        if (torchOn.value) toggleTorch()
        super.onDestroy()
    }

    /** Kilidi aç; gerekiyorsa sistem PIN/parmak izi ekranı gelir. Sonra isteğe bağlı işi yap. */
    fun unlock(then: (() -> Unit)? = null) {
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    then?.invoke()
                    finish()
                }

                override fun onDismissCancelled() { resetTick.intValue++ }
                override fun onDismissError() {
                    then?.invoke()
                    finish()
                }
            })
        } else {
            then?.invoke()
            finish()
        }
    }

    fun openPending(pi: PendingIntent?) {
        unlock {
            runCatching {
                if (pi == null) return@runCatching
                if (Build.VERSION.SDK_INT >= 34) {
                    val o = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    pi.send(this, 0, null, null, null, null, o.toBundle())
                } else pi.send()
            }
        }
    }

    fun camera() = runCatching {
        startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun toggleTorch() {
        runCatching {
            val cm = getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            cm.setTorchMode(id, !torchOn.value)
            torchOn.value = !torchOn.value
        }
    }
}

private fun loadLockWall(ctx: Context): Bitmap? = runCatching {
    val f = File(ctx.filesDir, "lock.jpg")
    if (f.exists()) BitmapFactory.decodeFile(f.path) else null
}.getOrNull()

@Composable
fun LockScreen(a: LockActivity) {
    val reset = a.resetTick.intValue
    val p = remember(reset) { Prefs(a) }
    val now by rememberNow()
    val weather by Bus.weather.collectAsState()
    val live by Bus.live.collectAsState()
    val notifs by Bus.notifs.collectAsState()
    val media by Bus.media.collectAsState()
    val bat by Bus.battery.collectAsState()
    val wall = remember(reset) { loadLockWall(a) }
    val color = Color(LOCK_COLORS.getOrElse(p.lockColor) { 0xFFFFFFFF })
    val drag = remember { Animatable(0f) }
    LaunchedEffect(reset) { drag.snapTo(0f) }
    val scope = rememberCoroutineScope()
    val alarm = remember(reset) { nextAlarm(a) }

    BackHandler { }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (wall == null) 0.0f else 1f))) {
        val h = constraints.maxHeight.toFloat()
        if (wall != null) {
            Image(wall.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (p.lockDim) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x40000000), Color(0x00000000), Color(0x66000000)))))
        }
        Column(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (drag.value < -h * 0.16f) {
                                    drag.animateTo(-h, tween(220))
                                    a.unlock()
                                } else drag.animateTo(0f, tween(250))
                            }
                        },
                        onDragCancel = { scope.launch { drag.animateTo(0f) } }
                    ) { ch, d ->
                        ch.consume()
                        scope.launch { drag.snapTo((drag.value + d).coerceAtMost(0f)) }
                    }
                }
                .graphicsLayer {
                    translationY = drag.value * 0.5f
                    alpha = (1f + drag.value / (h * 0.45f)).coerceIn(0f, 1f)
                }
                .statusBarsPadding()
                .padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(36.dp))
            LockClock(p.lockStyle, color, now, weather)
            Spacer(Modifier.height(14.dp))
            Complications(bat, weather, alarm, now)
            Spacer(Modifier.height(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val l = live
                if (l != null && Score.showable(l)) {
                    LiveCard(l, Modifier.fillMaxWidth()) { a.unlock { openScoreApp(a) } }
                }
                media?.let { MediaCard(it, Modifier.fillMaxWidth()) }
                if (p.lockNotifs) {
                    val maxN = when {
                        l != null && Score.showable(l) && media != null -> 1
                        (l != null && Score.showable(l)) || media != null -> 2
                        else -> 3
                    }
                    notifs.take(maxN).forEach { n -> NotifCard(a, n, now) }
                    if (notifs.size > maxN) {
                        Text(
                            "+${notifs.size - maxN} bildirim daha", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            }
            if (bat.charging) {
                Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    Glyph("bolt", 14.dp, Color(0xFF34C759))
                    Spacer(Modifier.width(4.dp))
                    Text("Şarj oluyor · %${bat.level}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                val torch by a.torchOn
                Box(
                    Modifier.size(54.dp).clip(CircleShape)
                        .background(if (torch) Color.White.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.28f))
                        .noRippleClick { a.toggleTorch() },
                    contentAlignment = Alignment.Center
                ) { Glyph("torch", 24.dp, if (torch) Color(0xFF1C1C1E) else Color.White) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val t = rememberInfiniteTransition(label = "u")
                    val y by t.animateFloat(0f, -6f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "y")
                    Box(Modifier.graphicsLayer { translationY = y * density }) { Glyph("up", 18.dp, Color.White.copy(alpha = 0.85f)) }
                    Text("Kilidi açmak için yukarı kaydırın", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                }
                Box(
                    Modifier.size(54.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).noRippleClick { a.camera() },
                    contentAlignment = Alignment.Center
                ) { Glyph("camera", 24.dp) }
            }
        }
    }
}

@Composable
private fun Complications(bat: Battery, w: WeatherNow?, alarm: Long?, now: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        Comp {
            BatteryRing(bat.level, bat.charging, 34.dp, 4.dp, Color.White.copy(alpha = 0.25f), Color.White)
            Text("%${bat.level}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        if (w != null) Comp {
            WeatherGlyph(w.code, w.day, 30.dp)
            Text("${w.temp}°", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        if (alarm != null) Comp {
            Glyph("alarm", 24.dp)
            Text(hm(alarm), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Comp {
            Text(java.text.SimpleDateFormat("EEE", TR).format(java.util.Date(now)).uppercase(TR), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(java.text.SimpleDateFormat("d", TR).format(java.util.Date(now)), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Comp(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.size(width = 72.dp, height = 72.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.22f)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, content = content
    )
}

@Composable
private fun NotifCard(a: LockActivity, n: Notif, now: Long) {
    val icon = remember(n.pkg) { Apps.iconFor(a, n.pkg)?.asImageBitmap() }
    val ago = ((now - n.time) / 60_000L).let {
        when {
            it < 1 -> "şimdi"
            it < 60 -> "$it dk"
            it < 24 * 60 -> "${it / 60} sa"
            else -> "${it / (24 * 60)} g"
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.86f))
            .noRippleClick { a.openPending(n.intent) }.padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Image(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(n.app, color = Color(0xFF6C6C70), fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Text(ago, color = Color(0xFF8A8A8E), fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        if (n.title.isNotBlank()) Text(n.title, color = Color(0xFF1C1C1E), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (n.text.isNotBlank()) Text(n.text, color = Color(0xFF3A3A3C), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
