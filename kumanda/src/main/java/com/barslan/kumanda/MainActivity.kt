package com.barslan.kumanda

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Remote.init(this)
        setContent { AppTheme(Color(0xFF3B82F6), dark = true) { App() } }
    }
    override fun onStart() { super.onStart(); Remote.start() }
    override fun onStop() { super.onStop(); Remote.stop() }

    /** Telefonun ses tuşları TV'nin sesini ayarlar. */
    override fun onKeyDown(code: Int, e: KeyEvent): Boolean =
        if ((code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) && Remote.key(code)) true else super.onKeyDown(code, e)
    override fun onKeyUp(code: Int, e: KeyEvent): Boolean =
        if ((code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) && (Remote.link == Link.ON || Remote.link == Link.STANDBY)) true else super.onKeyUp(code, e)
}

private const val POWER = "M12 3.5V11.5M7 6.5A8 8 0 1 0 17 6.5"
private const val HOME = "M4 11L12 4L20 11M6 9.5V19.5H18V9.5"
private const val BACK = "M10 6L4.5 11.5L10 17M4.5 11.5H15A4.5 4.5 0 0 1 15 20.5H12"
private const val MENU = "M5 7H19M5 12H19M5 17H19"
private const val PLUS = "M12 5V19M5 12H19"
private const val MINUS = "M5 12H19"
private const val UP = "M6 15L12 9L18 15"
private const val DOWN = "M6 9L12 15L18 9"
private const val LEFT = "M15 6L9 12L15 18"
private const val RIGHT = "M9 6L15 12L9 18"
private const val MUTE = "M4 9.5V14.5H7.5L12 18.5V5.5L7.5 9.5ZM16 9.5L21 14.5M21 9.5L16 14.5"
private const val PLAY = "M5 6V18L13 12ZM16.5 6V18M20.5 6V18"
private const val REW = "M11.5 6V18L4 12ZM20 6V18L12.5 12Z"
private const val FFW = "M12.5 6V18L20 12ZM4 6V18L11.5 12Z"
private const val INPUT = "M12 4H18A2.5 2.5 0 0 1 20.5 6.5V17.5A2.5 2.5 0 0 1 18 20H12M3.5 12H14M10.5 8.5L14 12L10.5 15.5"
private const val DEL = "M9 6H20V18H9L3.5 12ZM12 10L16 14M16 10L12 14"
private const val ENTER = "M19.5 6V13H5M9 9L5 13L9 17"

@Composable
private fun Glyph(d: String, tint: Color, size: Dp = 26.dp) {
    val path = remember(d) { PathParser().parsePathString(d).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) { drawPath(path, tint, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

@Composable
private fun rememberPress(): (Int) -> Unit {
    val v = LocalView.current; val c = LocalContext.current
    return remember(v) { { code ->
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (!Remote.key(code)) Toast.makeText(c, "TV'ye bağlı değil", Toast.LENGTH_SHORT).show()
    } }
}

@Composable
private fun Key(d: String, code: Int, label: String, modifier: Modifier = Modifier, h: Int = 58, tint: Color = Color.White) {
    val press = rememberPress(); val p = LocalPal.current
    Box(modifier.height(h.dp).glass(p, RoundedCornerShape(24.dp)).clickable { press(code) }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Glyph(d, tint) }
}

@Composable
private fun ColorKey(color: Color, code: Int, label: String, modifier: Modifier = Modifier) {
    val press = rememberPress(); val p = LocalPal.current
    Box(modifier.height(44.dp).glass(p, RoundedCornerShape(22.dp)).clickable { press(code) }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(18.dp).background(color, CircleShape))
    }
}

@Composable
private fun TextKey(text: String, code: Int, label: String, modifier: Modifier = Modifier) {
    val press = rememberPress(); val p = LocalPal.current
    Box(modifier.height(44.dp).glass(p, RoundedCornerShape(22.dp)).clickable { press(code) }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun App() {
    var tab by remember { mutableIntStateOf(0) }
    var tvs by remember { mutableStateOf(Remote.current == null) }
    val c = LocalContext.current
    DisposableEffect(Unit) { val stop = discover(c) { Remote.seen(it) }; onDispose { stop() } }
    LaunchedEffect(Remote.current?.host) { Remote.fetchApps(ask = false) }
    if (tvs && (c as? android.app.Activity)?.intent?.getBooleanExtra("prizma", false) != true) { TvPicker(onDone = { tvs = false }); return }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            TopBar { tvs = true }
            Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = if (tab == 2) 0.dp else 104.dp).imePadding()) {
                when (tab) { 0 -> Pad(); 1 -> Apps(); 2 -> Typing(); else -> Numbers() }
            }
        }
        if (WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) == 0)
            PillNav(listOf(Line.TV to "Kumanda", Line.GRID to "Uygulamalar", Line.COMPOSE to "Klavye", Line.KEYPAD to "Rakamlar"), tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
    }
}

@Composable
private fun TopBar(onTvs: () -> Unit) {
    val p = LocalPal.current; val press = rememberPress()
    val (txt, col) = when (Remote.link) {
        Link.ON -> "Bağlı" to p.green
        Link.STANDBY -> "Bağlı, TV uykuda" to Color(0xFFFFB020)
        Link.CONNECTING -> "Bağlanıyor…" to p.muted
        Link.UNPAIRED -> "Yeniden eşleştir: dokun" to p.red
        Link.CHANGED -> "TV kimliği değişti, yeniden eşleştir" to p.red
        Link.LOST -> "TV'ye ulaşılamıyor, deneniyor…" to p.red
        Link.NONE -> "Bağlı değil" to p.muted
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).glass(p, RoundedCornerShape(28.dp)).clickable(onClick = onTvs).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Line.TV, p.ink, 24.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(Remote.current?.name ?: "TV seç", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(col, CircleShape)); Text(txt, Modifier.padding(start = 6.dp), color = p.muted, fontSize = 12.sp, maxLines = 1)
                }
            }
            LineIcon(Line.NEXT, p.muted, 16.dp)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(58.dp).glass(p, CircleShape).background(p.red.copy(alpha = 0.22f)).clickable { press(26) }.semantics { contentDescription = "Aç / kapat" }, contentAlignment = Alignment.Center) { Glyph(POWER, Color(0xFFFF6B61)) }
    }
}

@Composable
private fun Pad() {
    val p = LocalPal.current
    var touch by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val cam = rememberSiviCam()
        Row(Modifier.glass(p, RoundedCornerShape(22.dp)).padding(4.dp).siviCam(cam, if (touch) 1 else 0, p.accent, p.dark)) {
            listOf("Tuşlar" to false, "Dokunmatik" to true).forEach { (t, v) ->
                Text(t, Modifier.camYer(cam, if (v) 1 else 0).clip(RoundedCornerShape(18.dp)).clickable { touch = v }.padding(horizontal = 18.dp, vertical = 8.dp),
                    color = if (touch == v) Color.White else p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (touch) TouchArea() else Ring()
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Key(BACK, 4, "Geri", Modifier.weight(1f)); Key(HOME, 3, "Ana ekran", Modifier.weight(1f)); Key(MENU, 82, "Menü", Modifier.weight(1f)); Key(INPUT, 178, "Kaynak", Modifier.weight(1f))
        }
        AppKeys()
        PrizmaBolumu()
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Key(MINUS, 25, "Sesi azalt", Modifier.weight(1f)); Key(MUTE, 164, "Sessiz", Modifier.weight(1f), tint = if (Remote.muted) p.red else Color.White); Key(PLUS, 24, "Sesi artır", Modifier.weight(1f))
        }
        Remote.volume?.let { (v, m) -> LinearProgressIndicator({ v.toFloat() / m }, Modifier.fillMaxWidth().height(4.dp), trackColor = p.press) }
        // Renk tuşları (TV'lerde kırmızı/yeşil/sarı/mavi) ve sık kullanılan ek tuşlar
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ColorKey(Color(0xFFFF453A), 183, "Kırmızı tuş", Modifier.weight(1f)); ColorKey(Color(0xFF30D158), 184, "Yeşil tuş", Modifier.weight(1f))
            ColorKey(Color(0xFFFFD60A), 185, "Sarı tuş", Modifier.weight(1f)); ColorKey(Color(0xFF0A84FF), 186, "Mavi tuş", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextKey("Bilgi", 165, "Bilgi", Modifier.weight(1f)); TextKey("Altyazı", 175, "Altyazı", Modifier.weight(1f)); TextKey("Önceki kanal", 229, "Önceki kanal", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Key(REW, 89, "Geri sar", Modifier.weight(1f)); Key(PLAY, 85, "Oynat / duraklat", Modifier.weight(1f)); Key(FFW, 90, "İleri sar", Modifier.weight(1f))
        }
    }
}

@Composable
private fun AppIcon(a: TvApp, size: Dp) {
    val icon = Remote.icons[a.pkg]
    if (icon != null) androidx.compose.foundation.Image(icon, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)))
    else Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Color(a.color)), contentAlignment = Alignment.Center) {
        Text(a.name.take(1), color = Color.White, fontSize = (size.value * 0.46f).sp, fontWeight = FontWeight.Bold)
    }
}

/** Uygulama tuşları: dokun = TV'de aç, basılı tut = değiştir, + = ekle. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppKeys() {
    val p = LocalPal.current; val c = LocalContext.current; val v = LocalView.current
    var pick by remember { mutableStateOf<Int?>(null) }
    val n = Remote.keys.size
    val cells = if (n % 4 != 0 || n == 0) n + 1 else n
    for (row in 0 until (cells + 3) / 4) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (i in row * 4 until row * 4 + 4) {
            val a = Remote.keys.getOrNull(i)
            when {
                a != null -> Column(Modifier.weight(1f).glass(p, RoundedCornerShape(24.dp)).combinedClickable(onLongClickLabel = "Değiştir", onLongClick = { pick = i }) {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    if (!Remote.launch(a.pkg)) Toast.makeText(c, "TV'ye bağlı değil", Toast.LENGTH_SHORT).show()
                }.padding(vertical = 7.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIcon(a, 34.dp)
                    Text(a.name, Modifier.padding(top = 3.dp), color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                i == n && n < 8 -> Column(Modifier.weight(1f).glass(p, RoundedCornerShape(24.dp)).clickable { pick = i }.padding(vertical = 7.dp, horizontal = 4.dp).semantics { contentDescription = "Uygulama tuşu ekle" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) { Glyph(PLUS, Color.White) }
                    Text("Ekle", Modifier.padding(top = 3.dp), color = p.muted, fontSize = 11.sp, maxLines = 1)
                }
                else -> Spacer(Modifier.weight(1f))
            }
        }
    }
    if (n == 4) Text("+ Uygulama tuşu ekle", Modifier.clip(RoundedCornerShape(16.dp)).clickable { pick = n }.padding(horizontal = 16.dp, vertical = 6.dp), color = p.muted, fontSize = 13.sp)
    pick?.let { i ->
        val real = Remote.installed.isNotEmpty()
        AlertDialog(onDismissRequest = { pick = null }, title = { Text(if (i < n) "Bu tuş hangi uygulamayı açsın?" else "Uygulama tuşu ekle") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(if (real) Remote.installed else Remote.apps, key = { it.pkg }) { a ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { Remote.setKey(i, a); pick = null }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(a, 40.dp); Text(a.name, Modifier.padding(start = 14.dp), color = p.ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (!real) item {
                        TextButton({ Remote.fetchApps(ask = true) { e -> if (e != null) Toast.makeText(c, e, Toast.LENGTH_LONG).show() } }, enabled = !Remote.fetching) {
                            Text(if (Remote.fetching) "TV ekranında izin bekleniyor…" else "TV'deki bütün uygulamaları getir")
                        }
                    }
                }
            },
            confirmButton = { TextButton({ pick = null }) { Text("Vazgeç") } },
            dismissButton = { if (i < n) TextButton({ Remote.setKey(i, null); pick = null }) { Text("Tuşu kaldır") } })
    }
}

/** Yön halkası. Basılı tutunca yön tekrarlanır; ortada basılı tutmak TV'de uzun basmadır. */
@Composable
private fun Ring() {
    val p = LocalPal.current; val press = rememberPress(); val scope = rememberCoroutineScope()
    var lit by remember { mutableIntStateOf(0) }
    Box(Modifier.size(264.dp).glass(p, CircleShape).pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume()
            val x = d.position.x - size.width / 2f; val y = d.position.y - size.height / 2f
            if (hypot(x, y) > size.width / 2f) return@awaitEachGesture
            val code = when {
                hypot(x, y) < size.width * 0.19f -> 23
                else -> when (atan2(y, x)) { in -2.356f..-0.785f -> 19; in -0.785f..0.785f -> 22; in 0.785f..2.356f -> 20; else -> 21 }
            }
            lit = code
            var held = false
            if (code != 23) press(code)
            val job = scope.launch {
                delay(450); held = true
                if (code == 23) press23(true) else while (true) { Remote.key(code); delay(140) }
            }
            try { while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break } }
            finally { job.cancel(); lit = 0; if (code == 23) { if (held) press23(false) else press(23) } }
        }
    }, contentAlignment = Alignment.Center) {
        fun t(c: Int) = if (lit == c) p.accent else Color.White
        Box(Modifier.align(Alignment.TopCenter).padding(top = 20.dp)) { Glyph(UP, t(19), 32.dp) }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)) { Glyph(DOWN, t(20), 32.dp) }
        Box(Modifier.align(Alignment.CenterStart).padding(start = 20.dp)) { Glyph(LEFT, t(21), 32.dp) }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 20.dp)) { Glyph(RIGHT, t(22), 32.dp) }
        Box(Modifier.size(100.dp).clip(CircleShape).background(p.accent.copy(alpha = if (lit == 23) 1f else 0.85f)), contentAlignment = Alignment.Center) {
            Text("OK", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}
private fun press23(down: Boolean) { Remote.hold(23, down) }

/** Parmağı kaydırınca yön, dokununca OK. */
@Composable
private fun TouchArea() {
    val p = LocalPal.current; val press = rememberPress()
    Box(Modifier.fillMaxWidth().height(264.dp).glass(p, RoundedCornerShape(36.dp)).pointerInput(Unit) {
        val step = 44.dp.toPx()
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume()
            var acc = Offset.Zero; var moved = false
            while (true) {
                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == d.id } ?: break
                acc += ch.positionChange(); ch.consume()
                if (abs(acc.x) > step || abs(acc.y) > step) {
                    moved = true
                    press(if (abs(acc.x) > abs(acc.y)) (if (acc.x > 0) 22 else 21) else (if (acc.y > 0) 20 else 19)); acc = Offset.Zero
                }
                if (!ch.pressed) break
            }
            if (!moved) press(23)
        }
    }, contentAlignment = Alignment.Center) { Hint("Kaydır: yön   ·   Dokun: OK") }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Apps() {
    val p = LocalPal.current; val c = LocalContext.current
    var naming by remember { mutableStateOf<String?>(null) }
    val open = Remote.openApp
    val real = Remote.installed.isNotEmpty()
    val shown = if (real) Remote.installed else Remote.apps
    LazyVerticalGrid(GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(shown, key = { it.pkg }) { a ->
            Column(Modifier.glass(p).combinedClickable(onLongClick = { if (!real) Remote.removeApp(a) }) {
                if (!Remote.launch(a.pkg)) Toast.makeText(c, "TV'ye bağlı değil", Toast.LENGTH_SHORT).show()
            }.padding(vertical = 14.dp, horizontal = 6.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(a, 52.dp)
                Text(a.name, Modifier.padding(top = 8.dp), color = p.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn(if (Remote.fetching) "TV'den yanıt bekleniyor…" else if (real) "Listeyi yenile" else "TV'deki uygulamaları getir", Modifier.fillMaxWidth(), filled = !real, enabled = !Remote.fetching && Remote.current != null) {
                    Remote.fetchApps(ask = true) { e -> if (e != null) Toast.makeText(c, e, Toast.LENGTH_LONG).show() }
                }
                if (real) Hint("TV'de kurulu uygulamalar. Yenisini kurunca kendiliğinden gelir.")
                else Hint("TV'de Prizma Home kuruluysa bütün uygulamaların simgeleriyle buraya gelir. İlk seferde TV ekranında izin sorulur.")
                if (!real && open.isNotEmpty() && Remote.apps.none { it.pkg == open })
                    Btn("TV'de açık olanı ekle: $open", Modifier.fillMaxWidth(), Line.PLUS, filled = false) { naming = open }
                if (!real) Hint("Başka bir uygulama eklemek için onu TV'de aç, burada ekleme düğmesi çıkar. Eklediğini silmek için üstüne basılı tut. Uygulama TV'de kurulu olmalı.")
            }
        }
    }
    naming?.let { pkg ->
        var n by remember { mutableStateOf(pkg.split('.').filter { it !in setOf("com", "tv", "android", "org", "net", "app") }.lastOrNull().orEmpty().replaceFirstChar { it.uppercase() }) }
        AlertDialog(onDismissRequest = { naming = null }, title = { Text("Uygulamanın adı") }, text = { OutlinedTextField(n, { n = it }, singleLine = true) },
            confirmButton = { TextButton({ if (n.isNotBlank()) { Remote.addApp(pkg, n.trim()); naming = null } }) { Text("Ekle") } }, dismissButton = { TextButton({ naming = null }) { Text("Vazgeç") } })
    }
}

@Composable
private fun Typing() {
    val c = LocalContext.current
    var t by remember { mutableStateOf("") }
    fun send() {
        if (t.isEmpty()) return
        if (Remote.text(t)) t = "" else Toast.makeText(c, "TV'ye bağlı değil", Toast.LENGTH_SHORT).show()
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint("Önce TV'de yazı alanını seç, sonra buraya yazıp gönder.")
        OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), placeholder = { Text("TV'ye yaz") }, singleLine = true, shape = RoundedCornerShape(22.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }))
        Btn("TV'ye gönder", Modifier.fillMaxWidth(), Line.SEND, enabled = t.isNotEmpty()) { send() }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Key(DEL, 67, "TV'de sil", Modifier.weight(1f)); Key(LEFT, 21, "Sola", Modifier.weight(1f)); Key(RIGHT, 22, "Sağa", Modifier.weight(1f)); Key(ENTER, 66, "TV'de giriş", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Numbers() {
    val p = LocalPal.current; val press = rememberPress()
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("123", "456", "789", "-0+").forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                r.forEach { ch ->
                    val (code, label) = when (ch) { '-' -> 167 to "Kanal −"; '+' -> 166 to "Kanal +"; else -> (7 + ch.digitToInt()) to "$ch" }
                    Box(Modifier.weight(1f).height(76.dp).glass(p).clickable { press(code) }, contentAlignment = Alignment.Center) {
                        Text(label, color = Color.White, fontSize = if (ch.isDigit()) 28.sp else 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPicker(onDone: () -> Unit) {
    val p = LocalPal.current; val c = LocalContext.current; val scope = rememberCoroutineScope()
    val found = remember { mutableStateListOf<Tv>() }
    var ip by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var pairing by remember { mutableStateOf<Pair<Tv, Pairing>?>(null) }
    var code by remember { mutableStateOf("") }
    val canClose = Remote.current != null
    var ag by remember { mutableStateOf<List<AgCihaz>>(emptyList()) }
    var agBitti by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { ag = taraAg(c); agBitti = true }
    BackHandler(canClose || pairing != null) { val x = pairing; if (x != null) { pairing = null; Remote.work.execute { x.second.close() } } else onDone() }
    DisposableEffect(Unit) {
        val stop = discover(c) { t -> if (found.none { it.host == t.host }) found += t }
        onDispose { stop(); pairing?.let { x -> Remote.work.execute { x.second.close() } } }
    }

    fun pair(tv: Tv) {
        busy = tv.host; err = null; code = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val x = Pairing(Remote.id(), tv.host, "TV Kumandası (${android.os.Build.MODEL})")
                    try { x.start() } catch (e: Exception) { x.close(); throw e }
                    x
                }
            }
            busy = null
            r.onSuccess { pairing = tv to it }.onFailure { err = "${tv.name}: bağlanılamadı. TV açık, aynı Wi-Fi'da ve Android TV / Google TV olmalı." }
        }
    }
    fun finish() {
        val (tv, x) = pairing ?: return
        busy = tv.host; err = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { x.finish(code) } }
            busy = null
            r.onSuccess { withContext(Dispatchers.IO) { x.close() }; pairing = null; Remote.paired(tv); onDone() }
                .onFailure { withContext(Dispatchers.IO) { x.close() }; pairing = null; err = if (it is WrongCode) "Kod yanlış. TV'yi yeniden seç, yeni kod çıkar." else "Eşleştirme tamamlanamadı, yeniden dene." }
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (canClose) { RoundIcon(Line.BACK) { onDone() }; Spacer(Modifier.width(12.dp)) }
            Title("TV Kumandası")
        }
        err?.let { Text(it, color = p.red, fontSize = 14.sp) }
        val pr = pairing
        if (pr != null) {
            Text("${pr.first.name} ekranında çıkan 6 haneli kodu yaz", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(code, { v -> code = v.uppercase(java.util.Locale.ROOT).filter { it in "0123456789ABCDEF" }.take(6) }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(22.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 30.sp, letterSpacing = 10.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = p.ink),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (code.length == 6) finish() }))
            Btn(if (busy != null) "Eşleştiriliyor…" else "Eşleştir", Modifier.fillMaxWidth(), Line.CHECK, enabled = code.length == 6 && busy == null) { finish() }
            return@Column
        }
        if (Remote.saved.isNotEmpty()) {
            Label("Kayıtlı TV'ler")
            Remote.saved.forEach { tv ->
                TvRow(tv, if (tv.host == Remote.current?.host) "Seçili" else "Seç", { Remote.select(tv); onDone() }) { RoundIcon(Line.TRASH, 38, p.muted) { Remote.forget(tv) } }
            }
        }
        Label("Ağdaki TV'ler")
        found.forEach { tv -> TvRow(tv, if (busy == tv.host) "Bağlanıyor…" else "Eşleştir", { if (busy == null) pair(tv) }) {} }
        if (found.isEmpty()) Row(Modifier.fillMaxWidth().glass(p).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Text("TV aranıyor…", Modifier.padding(start = 14.dp), color = p.muted, fontSize = 14.sp)
        }
        val digerler = ag.filter { a -> found.none { it.host == a.ip } }
        if (digerler.isNotEmpty()) {
            Label("Ağdaki diğer cihazlar")
            digerler.forEach { a -> AgRow(a, busy != null) { pair(Tv(a.ad, a.ip)) } }
        }
        if (!agBitti) Hint("Ağ taranıyor… Birkaç saniye sürebilir.")
        else if (found.isEmpty() && digerler.isEmpty()) Hint("Ağda TV bulunamadı. TV açık ve aynı Wi-Fi'da olmalı.")
        Hint("Telefon ve TV aynı Wi-Fi'da olmalı. TV'ye uygulama kurman gerekmez, Android TV ve Google TV'lerle çalışır.")
        Label("Listede yoksa TV'nin IP adresi")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(ip, { ip = it.trim() }, Modifier.weight(1f), placeholder = { Text("192.168.1.20") }, singleLine = true, shape = RoundedCornerShape(22.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            Btn("Bağlan", enabled = ip.isNotBlank() && busy == null) { pair(Tv("TV ($ip)", ip)) }
        }
    }
}

@Composable
private fun TvRow(tv: Tv, action: String, onClick: () -> Unit, tail: @Composable () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().glass(p).clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(Line.TV, p.ink, 26.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(tv.name, color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tv.host, color = p.muted, fontSize = 12.sp)
        }
        Text(action, color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 8.dp))
        tail()
    }
}

/** Taramayla bulunan cihaz satırı: açık portlar görünür; yalnızca Android TV'ler eşleştirilebilir. */
@Composable
private fun AgRow(a: AgCihaz, busy: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    val ok = a.androidTv && !busy
    Row(Modifier.fillMaxWidth().glass(p).clickable(enabled = ok, onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(Line.TV, if (a.androidTv) p.ink else p.muted, 26.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(a.ad, color = if (a.androidTv) p.ink else p.muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val portYazi = if (a.portlar.isEmpty()) "açık port yok" else "açık portlar: ${a.portlar.joinToString()}"
            Text("${a.ip} · $portYazi", color = p.muted, fontSize = 12.sp)
        }
        Text(
            if (a.androidTv) "Eşleştir" else "Kontrol edilemez",
            color = if (a.androidTv) p.accent else p.muted,
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(end = 4.dp)
        )
    }
}
