package com.barslan.tv

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

val Dim = Color(0xCCFFFFFF)
val Faint = Color(0x99FFFFFF)
val Accent = Color(0xFF2F95E8)
val Gold = Color(0xFFF4C766)
val Green = Color(0xFF3DDC97)

@Composable
fun TvTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(fontFamily = Inter, color = Color.White, fontSize = 16.sp),
        content = content,
    )
}

/**
 * HyperOS 4 "Soft Light Glass" ışığı: ortam rengi (odaktaki uygulamanın rengi) ve ışığın ekrandaki yeri.
 * Odak gezindikçe ışık o öğeye kayar, cam paneller bu renge göre tonlanır.
 */
object Light {
    var tint by mutableStateOf(Color(0xFF9C7AA8))
    /** Ekran oranı olarak (0..1). */
    var pos by mutableStateOf(Offset(0.25f, 0.55f))
}

/**
 * Yumuşak ışık camı: ortama duyarlı yarı saydam dolgu, üstten vuran ışık kenarı, iç parlama ve
 * odakta derinleşen gölge.
 */
fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), focused: Boolean = false): Modifier = this
    .shadow(
        elevation = if (focused) 26.dp else 8.dp,
        shape = shape,
        clip = false,
        ambientColor = Color.Black.copy(alpha = 0.35f),
        spotColor = if (focused) Light.tint.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.45f),
    )
    .clip(shape)
    .drawBehind {
        val tint = Light.tint
        // Ortam rengine göre tonlanmış buzlu dolgu
        drawRect(Color(0x26FFFFFF).compositeOver(tint.copy(alpha = if (focused) 0.34f else 0.18f)))
        drawRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = if (focused) 0.30f else 0.16f), Color.White.copy(alpha = 0.03f)),
            ),
        )
        // Işığın geldiği yerden iç parlama
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = if (focused) 0.22f else 0.10f), Color.Transparent),
                center = Offset(size.width * 0.18f, 0f), radius = size.maxDimension * 0.75f,
            ),
            radius = size.maxDimension * 0.75f, center = Offset(size.width * 0.18f, 0f),
        )
    }
    .border(
        if (focused) 2.5.dp else 1.2.dp,
        Brush.verticalGradient(
            if (focused) listOf(Color.White, Color.White.copy(alpha = 0.55f))
            else listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f)),
        ),
        shape,
    )

/** Yumuşak geçişli, ortam ışığı odağı izleyen duvar kâğıdı. */
@Composable
fun Wallpaper(modifier: Modifier = Modifier) {
    val dots = remember {
        val r = Random(7)
        List(42) { Triple(r.nextFloat(), r.nextFloat(), 1f + r.nextFloat() * 3.5f) }
    }
    val tint by animateColorAsState(Light.tint, tween(900), label = "tint")
    val lx by animateFloatAsState(Light.pos.x, tween(700), label = "lx")
    val ly by animateFloatAsState(Light.pos.y, tween(700), label = "ly")
    val breathe = rememberInfiniteTransition(label = "breathe")
    val glow by breathe.animateFloat(0.45f, 0.6f, infiniteRepeatable(tween(4000), RepeatMode.Reverse), label = "glow")
    Canvas(modifier.fillMaxSize()) {
        drawRect(
            Brush.linearGradient(
                listOf(Color(0xFF221B31), Color(0xFF443650), Color(0xFF7E6264), Color(0xFFA08074)),
                start = Offset(0f, 0f), end = Offset(size.width, size.height),
            )
        )
        val c = Offset(lx * size.width, ly * size.height)
        val r = size.width * 0.55f
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = glow), Color.Transparent), center = c, radius = r), r, c)
        drawRect(Brush.verticalGradient(listOf(Color(0x00000000), Color(0x55000000))))
        dots.forEach { (x, y, rr) ->
            drawCircle(Color.White.copy(alpha = 0.25f + rr / 8f), rr, Offset(x * size.width, y * size.height))
        }
    }
}

/**
 * Kumandayla odaklanan kutu: OK = tıkla, OK'a basılı tut ya da Menü tuşu = [onLongClick].
 * Dokunmatik/fare ile de çalışır.
 */
@Composable
fun TvBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    focusRequester: FocusRequester? = null,
    focusScale: Float = 1.07f,
    glass: Boolean = true,
    onFocusChange: (Boolean) -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var longFired by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    val focusChange by rememberUpdatedState(onFocusChange)
    val scale by animateFloatAsState(if (focused) focusScale else 1f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "scale")
    val sweep = remember { Animatable(0f) }
    var center by remember { mutableStateOf(Offset.Zero) }
    val view = LocalView.current
    LaunchedEffect(focused) {
        if (focused) {
            if (view.width > 0) Light.pos = Offset(center.x / view.width, center.y / view.height)
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(1100))
        }
    }
    Box(
        modifier
            .onGloballyPositioned { center = it.boundsInRoot().center }
            .scale(scale)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                if (focused != it.isFocused) {
                    focused = it.isFocused
                    focusChange(it.isFocused)
                }
            }
            .onPreviewKeyEvent { e ->
                val k = e.nativeKeyEvent
                when (k.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                        if (k.action == KeyEvent.ACTION_DOWN) {
                            if (k.repeatCount == 0) {
                                longFired = false
                            } else if (!longFired && longClick != null) {
                                longFired = true
                                longClick?.invoke()
                            }
                        } else if (k.action == KeyEvent.ACTION_UP) {
                            if (!longFired) click()
                            longFired = false
                        }
                        true
                    }
                    KeyEvent.KEYCODE_MENU -> {
                        if (k.action == KeyEvent.ACTION_UP) longClick?.invoke()
                        longClick != null
                    }
                    else -> false
                }
            }
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { click() }, onLongPress = { longClick?.invoke() })
            }
            .then(if (glass) Modifier.glass(shape, focused) else Modifier.clip(shape))
            // Odakta camın üstünden geçen ışık yansıması
            .drawWithContent {
                drawContent()
                if (focused && sweep.value < 1f) {
                    val x = -size.width * 0.6f + sweep.value * size.width * 2.2f
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                            start = Offset(x, 0f), end = Offset(x + size.width * 0.45f, size.height),
                        ),
                    )
                }
            },
    ) {
        content(focused)
    }
}

@Composable
fun WeatherIcon(code: Int, day: Boolean, size: Dp) {
    Canvas(Modifier.size(size)) {
        drawIntoCanvas { drawWeatherIcon(it.nativeCanvas, this.size.minDimension, code, day) }
    }
}

/** Kare mavi buton (1. görseldeki + / uygulamalar / ayarlar). */
@Composable
fun SquareButton(icon: ImageVector, size: Dp = 84.dp, focusRequester: FocusRequester? = null, onClick: () -> Unit) {
    TvBox(
        Modifier.size(size), shape = RoundedCornerShape(size * 0.28f), glass = false,
        focusRequester = focusRequester, onClick = onClick,
    ) { focused ->
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF2F95E8), Color(0xFF1E7FD6))))
                .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(size * 0.28f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.42f))
        }
    }
}

/** Uygulama kartı: TV banner'ı varsa onu, yoksa ikon + adı gösterir. */
@Composable
fun AppTile(
    app: TvApp,
    art: Art?,
    width: Dp,
    focusRequester: FocusRequester? = null,
    locked: Boolean = false,
    onFocus: () -> Unit = {},
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
    val height = width * 9f / 16f
    TvBox(
        Modifier.size(width, height),
        shape = RoundedCornerShape(18.dp),
        focusRequester = focusRequester,
        onFocusChange = {
            if (it) {
                art?.tint?.let { t -> Light.tint = t }
                onFocus()
            }
        },
        onLongClick = onLongClick,
        onClick = onClick,
    ) { _ ->
        val banner = art?.banner
        if (banner != null) {
            Image(banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    art?.icon?.let { Image(it, null, Modifier.size(height * 0.5f)) }
                }
                Text(
                    app.label, fontSize = if (width < 150.dp) 11.sp else 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (locked) {
            Icon(
                Icons.Rounded.Lock, null, tint = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp)
                    .background(Color(0x88000000), RoundedCornerShape(9.dp)).padding(2.dp),
            )
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Dim, modifier = Modifier.padding(bottom = 10.dp))
}

/** İnce ilerleme çubuğu. */
@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).background(color, RoundedCornerShape(3.dp)))
    }
}
