package com.barslan.tv

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.unit.toSize
import kotlin.random.Random

/** Tek dosyada bütün kalınlıklar var; ayar açıkça verilmezse hepsi ince (Normal) çizilir. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun inter(weight: FontWeight) = Font(
    R.font.inter, weight,
    variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(weight.weight)),
)

val Inter = FontFamily(
    inter(FontWeight.Normal),
    inter(FontWeight.Medium),
    inter(FontWeight.SemiBold),
    inter(FontWeight.Bold),
    inter(FontWeight.Black),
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
    val BASE = Color(0xFFB79BD0)
    var tint by mutableStateOf(BASE)
    /** Ekran oranı olarak (0..1). */
    var pos by mutableStateOf(Offset(0.25f, 0.55f))

    /** Odaktaki uygulama kutusunun arkasındaki renkli ışık. Duvar kâğıdında çizilir: satır kenarında kırpılmaz. */
    var glow by mutableStateOf(BASE)
        private set
    var glowOn by mutableStateOf(false)
        private set
    /** Kutunun ekrandaki yeri (piksel). */
    var glowRect by mutableStateOf(Rect.Zero)
        private set
    private var owner: Any? = null

    fun showGlow(who: Any, color: Color, rect: Rect) {
        owner = who
        glow = color
        glowRect = rect
        glowOn = true
    }

    fun moveGlow(who: Any, rect: Rect) {
        if (owner === who) glowRect = rect
    }

    fun hideGlow(who: Any) {
        if (owner !== who) return
        owner = null
        glowOn = false
    }
}

/**
 * Yumuşak ışık camı: ortama duyarlı yarı saydam dolgu, üstten vuran ışık kenarı, iç parlama ve
 * odakta derinleşen gölge.
 */
fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), focused: Boolean = false, shadow: Boolean = true): Modifier = this
    // Gölge yalnızca odakta: TV'nin zayıf GPU'sunda her kutuda gölge çizmek kaydırmayı yavaşlatıyor.
    .then(
        if (focused && shadow) Modifier.shadow(
            elevation = 14.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.35f),
            spotColor = Color.Black.copy(alpha = 0.5f),
        ) else Modifier
    )
    .clip(shape)
    .drawWithCache {
        // Fırçalar önbelleğe alınır; ışık değişince yeniden hesaplanır.
        val tint = Light.tint
        val fill = Color(0x24FFFFFF).compositeOver(tint.copy(alpha = if (focused) 0.34f else 0.14f))
        val sheen = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (focused) 0.28f else 0.16f), Color.White.copy(alpha = 0.06f)),
        )
        val glowCenter = Offset(size.width * 0.18f, 0f)
        val glowRadius = size.maxDimension * 0.75f
        val glow = Brush.radialGradient(
            listOf(Color.White.copy(alpha = if (focused) 0.12f else 0.10f), Color.Transparent),
            center = glowCenter, radius = glowRadius,
        )
        onDrawBehind {
            drawRect(fill)
            drawRect(sheen)
            drawCircle(glow, glowRadius, glowCenter)
        }
    }
    .border(
        if (focused) 3.dp else 1.dp,
        Brush.verticalGradient(
            if (focused) listOf(Color.White, Color.White.copy(alpha = 0.85f))
            else listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f)),
        ),
        shape,
    )

/** Yumuşak geçişli, ortam ışığı odağı izleyen duvar kâğıdı. Sürekli animasyon yok. */
@Composable
fun Wallpaper(colors: List<Color>, photo: ImageBitmap?, modifier: Modifier = Modifier) {
    val dots = remember {
        val r = Random(7)
        List(42) { Triple(r.nextFloat(), r.nextFloat(), 1f + r.nextFloat() * 3.5f) }
    }
    val tint by animateColorAsState(Light.tint, tween(900), label = "tint")
    val lx by animateFloatAsState(Light.pos.x, tween(700), label = "lx")
    val ly by animateFloatAsState(Light.pos.y, tween(700), label = "ly")
    val glow by animateColorAsState(Light.glow, tween(300), label = "glow")
    val glowAlpha by animateFloatAsState(if (Light.glowOn) 1f else 0f, tween(300), label = "glowAlpha")
    val glowAt by animateOffsetAsState(Light.glowRect.center, tween(220), label = "glowAt")
    if (photo != null) Image(photo, null, modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Canvas(modifier.fillMaxSize()) {
        if (photo == null) {
            drawRect(Brush.linearGradient(colors, start = Offset(0f, 0f), end = Offset(size.width, size.height)))
        } else {
            // Yazılar parlak fotoğrafta da okunsun.
            drawRect(Color.Black.copy(alpha = 0.32f))
        }
        val c = Offset(lx * size.width, ly * size.height)
        val r = size.width * 0.55f
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = if (photo == null) 0.5f else 0.15f), Color.Transparent), center = c, radius = r), r, c)
        drawRect(Brush.verticalGradient(listOf(Color(0x00000000), Color(0x55000000))))
        if (glowAlpha > 0f) {
            // Kutudan biraz büyük, kenara doğru sönen yatay elips.
            val gr = Light.glowRect.width * 1.15f
            val squash = if (gr > 0f) Light.glowRect.height * 1.45f / gr else 1f
            if (gr > 0f) scale(1f, squash, glowAt) {
                drawCircle(
                    Brush.radialGradient(
                        0f to glow.copy(alpha = glowAlpha),
                        0.48f to glow.copy(alpha = 0.92f * glowAlpha),
                        0.64f to glow.copy(alpha = 0.62f * glowAlpha),
                        0.82f to glow.copy(alpha = 0.2f * glowAlpha),
                        1f to glow.copy(alpha = 0f),
                        center = glowAt, radius = gr,
                    ),
                    gr, glowAt,
                )
            }
        }
        if (photo == null) dots.forEach { (x, y, rr) ->
            drawCircle(Color.White.copy(alpha = 0.25f + rr / 8f), rr, Offset(x * size.width, y * size.height))
        }
    }
}

/** Gece modu: ana ekranın üstüne inen yumuşak karartma; kumandayı ve dokunmayı engellemez. */
@Composable
fun NightShade(alpha: Float) {
    val a = animateFloatAsState(alpha, tween(1500), label = "night")
    Canvas(Modifier.fillMaxSize()) { if (a.value > 0f) drawRect(Color.Black.copy(alpha = a.value)) }
}

/** Menü açılınca düğmelerin hemen tıklanmaması için bekleme; tüm menülerde aynı süre. */
const val MENU_ARM_MS = 800L

/** Bilgi/ipucu satırının ekranda kalma süresi. */
const val HINT_MS = 8000L

/** Menü açıldıktan [MENU_ARM_MS] sonra true olur; uzun basışın bırakılması ilk düğmeyi tıklatmaz. */
@Composable
fun rememberMenuArmed(): Boolean {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(MENU_ARM_MS); armed = true }
    return armed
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
    focusScale: Float = 1.12f,
    glass: Boolean = true,
    shadow: Boolean = true,
    onFocusChange: (Boolean) -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var longFired by remember { mutableStateOf(false) }
    // Tuşa bu kutuda basılmış mı: uzun basıştan açılan menünün ilk düğmesi, bırakma olayını yemesin.
    var downHere by remember { mutableStateOf(false) }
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
                                downHere = true
                            } else if (!longFired && longClick != null) {
                                longFired = true
                                longClick?.invoke()
                            }
                        } else if (k.action == KeyEvent.ACTION_UP) {
                            if (downHere && !longFired) click()
                            downHere = false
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
            .then(if (glass) Modifier.glass(shape, focused, shadow) else Modifier.clip(shape))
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

/** Cam kısayol: ikon kutusu ve altında adı (tüm uygulamalar, ayarlar vb.). */
@Composable
fun Shortcut(icon: ImageVector, label: String, width: Dp = TILE_W, focusRequester: FocusRequester? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        TvBox(
            Modifier.size(width, width * 9f / 16f), shape = RoundedCornerShape(16.dp), focusScale = 1.06f,
            focusRequester = focusRequester, onFocusChange = { focused = it }, onLongClick = onLongClick, onClick = onClick,
        ) { _ ->
            Icon(icon, label, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(26.dp))
        }
        TileLabel(label, focused)
    }
}

val TILE_W = 128.dp

@Composable
fun TileLabel(text: String, focused: Boolean) {
    // Odakta yazının altında ortadan iki yana açılan çizgi: bir kez oynar, yalnızca çizim aşamasında okunur (TV'yi yormaz).
    val line = animateFloatAsState(if (focused) 1f else 0f, tween(if (focused) 280 else 120), label = "line")
    Text(
        text, fontSize = if (focused) 14.sp else 12.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        color = if (focused) Color.White else Faint, fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
        style = LocalTextStyle.current.copy(
            shadow = if (focused) androidx.compose.ui.graphics.Shadow(Color(0xB3000000), Offset(0f, 2f), 8f) else null,
        ),
        // Karo odakta büyüdüğü için yazı biraz aşağıda durur
        modifier = Modifier.padding(top = 8.dp).drawWithContent {
            drawContent()
            val p = line.value
            if (p > 0f) {
                val half = size.width * 0.5f * p
                val y = size.height + 2.dp.toPx()
                drawLine(
                    Color.White, Offset(size.width / 2 - half, y), Offset(size.width / 2 + half, y),
                    strokeWidth = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
        },
    )
}

/** Uygulama kartı: TV banner'ı ya da ikonu, altında adı. */
@Composable
fun AppTile(
    app: TvApp,
    art: Art?,
    width: Dp = TILE_W,
    focusRequester: FocusRequester? = null,
    locked: Boolean = false,
    installing: Installing? = null,
    onFocus: () -> Unit = {},
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val height = width * 9f / 16f
    // Kurulum: ilerleme yalnızca çizim aşamasında okunur; bitince kutudan bir kez ışık geçer.
    val progress = animateFloatAsState(installing?.progress ?: 1f, tween(450), label = "install")
    val cover = animateFloatAsState(if (installing != null) 1f else 0f, tween(450), label = "cover")
    val shine = remember { Animatable(1f) }
    // Odaktayken arkasında uygulamanın kendi rengiyle ışık; kaydırınca kutuyla birlikte gider.
    val glowKey = remember { Any() }
    val rect = remember { arrayOf(Rect.Zero) }
    val glowColor = art?.tint ?: Light.BASE
    DisposableEffect(focused, glowColor) {
        if (focused) Light.showGlow(glowKey, glowColor, rect[0])
        onDispose { Light.hideGlow(glowKey) }
    }
    var wasInstalling by remember { mutableStateOf(false) }
    LaunchedEffect(installing != null) {
        if (installing != null) wasInstalling = true
        else if (wasInstalling) {
            wasInstalling = false
            shine.snapTo(0f)
            shine.animateTo(1f, tween(1200))
        }
    }
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        TvBox(
            Modifier.size(width, height).onGloballyPositioned {
                rect[0] = Rect(it.positionInRoot(), it.size.toSize())
                Light.moveGlow(glowKey, rect[0])
            },
            shape = RoundedCornerShape(16.dp),
            shadow = false,
            focusRequester = focusRequester,
            onFocusChange = {
                focused = it
                if (it) onFocus()
            },
            onLongClick = onLongClick,
            onClick = onClick,
        ) { _ ->
            val banner = art?.banner
            if (banner == null && installing != null) {
                Box(Modifier.fillMaxSize().background(art?.tint ?: Color(0xFF5A6072)))
            }
            if (banner != null) {
                Image(banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                art?.icon?.let { Image(it, null, Modifier.align(Alignment.Center).size(height * 0.56f)) }
            }
            if (installing != null || cover.value > 0f || shine.value < 1f) {
                Canvas(Modifier.fillMaxSize()) { drawInstall(progress.value, cover.value, shine.value) }
            }
            if (locked) {
                Icon(
                    Icons.Rounded.Lock, null, tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp)
                        .background(Color(0x88000000), RoundedCornerShape(8.dp)).padding(2.dp),
                )
            }
        }
        TileLabel(
            when {
                installing == null -> app.label
                installing.active -> "Yükleniyor %${(installing.progress * 100).toInt()}"
                else -> "Bekliyor"
            },
            focused,
        )
    }
}

/** Yüklenmeyen kısmı koyu gri örter, altta ince çubuk çizer; [shine] 1'den küçükken üstünden ışık geçirir. */
private fun DrawScope.drawInstall(progress: Float, cover: Float, shine: Float) {
    if (cover > 0f) {
        val edge = size.width * 0.08f
        val x = -edge + progress * (size.width + edge * 2)
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, Color(0xFF34373D).copy(alpha = 0.84f * cover)),
                startX = x - edge, endX = x + edge,
            ),
        )
        val h = 3.dp.toPx()
        val w = size.width * 0.76f
        val at = Offset((size.width - w) / 2, size.height * 0.86f)
        val round = CornerRadius(h / 2)
        drawRoundRect(Color.Black.copy(alpha = 0.45f * cover), at, Size(w, h), round)
        if (progress > 0f) drawRoundRect(Color.White.copy(alpha = cover), at, Size(w * progress, h), round)
    }
    if (shine < 1f) {
        val x = -size.width * 0.6f + shine * size.width * 2.2f
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                start = Offset(x, 0f), end = Offset(x + size.width * 0.4f, size.height * 0.5f),
            ),
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Faint, modifier = Modifier.padding(bottom = 6.dp))
}

/** İnce ilerleme çubuğu. */
@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).background(color, RoundedCornerShape(3.dp)))
    }
}
