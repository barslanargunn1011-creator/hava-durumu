@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.barslan.klavye

import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun KeyboardUi(s: KeyboardService) {
    val st = s.ui
    val p = palette(LocalView.current.context, st.settings.theme, st.dark, st.settings.keyBorders)
    val rowH = (52f * st.settings.height).dp
    val mode = if ((st.panel == Panel.TRANSLATE || st.panel == Panel.AI) && st.mode == Mode.NUMPAD) Mode.LETTERS else st.mode
    val rows = layoutFor(mode, st.settings.numberRow && mode == Mode.LETTERS)
    val keysH = rowH * rows.size
    Box(Modifier.fillMaxWidth().background(p.bg)) {
        if (p.image) PhotoBackground(Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 3.dp, end = 3.dp, top = 2.dp, bottom = 4.dp)) {
            TopStrip(s, p)
            when (st.panel) {
                Panel.MENU -> MenuPanel(s, p, keysH)
                Panel.THEME -> ThemePanel(s, p, keysH)
                Panel.EMOJI -> EmojiPanel(s, p, keysH)
                Panel.CLIPBOARD -> ClipPanel(s, p, keysH)
                Panel.EDITOR -> EditorPanel(s, p, keysH)
                Panel.VOICE -> VoicePanel(s, p, keysH)
                Panel.TRANSLATE, Panel.AI -> { BufferPanel(s, p); KeysArea(s, p, rows, rowH) }
                null -> KeysArea(s, p, rows, rowH)
            }
        }
    }
}

@Composable
private fun Pill(text: String, p: Pal, modifier: Modifier = Modifier, active: Boolean = false, onClick: () -> Unit) {
    Text(
        text, modifier.clip(RoundedCornerShape(18.dp)).background(if (active) p.accent else p.key).clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        color = if (active) p.onAccent else p.ink, fontSize = 14.sp, maxLines = 1, fontWeight = FontWeight.Medium
    )
}

// ——— Üst şerit: öneriler ya da yüzen araç çubuğu ———

private val TOOLS = mapOf(
    "ai" to "✦ AI Sohbet", "translate" to "文A Çeviri", "voice" to "🎤 Sesle yaz", "editor" to "⌖ Düzenleyici",
    "numpad" to "123 Hesap", "clip" to "📋 Pano", "emoji" to "😊 Emoji"
)

@Composable
private fun TopStrip(s: KeyboardService, p: Pal) {
    val st = s.ui
    val context = LocalView.current.context
    Box(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
        when {
            st.panel != null -> PanelHeader(s, p)
            st.mode == Mode.NUMPAD && st.calc.isNotEmpty() -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(st.calc, Modifier.weight(1f).padding(start = 8.dp), color = p.ink, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                Pill("= Sonucu yaz", p, active = true) { s.calcEquals() }
            }
            st.strip.isNotEmpty() -> {
                val list = st.strip
                val middle = list.getOrNull(st.stripBest) ?: list.getOrNull(1) ?: list[0]
                val rest = list.filter { it != middle }
                val cells = listOfNotNull(rest.getOrNull(0), middle, rest.getOrNull(1))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn({ st.panel = Panel.MENU }) { GridIcon(p.muted, 22.dp) }
                    cells.forEachIndexed { i, w ->
                        if (i > 0) Box(Modifier.width(1.dp).height(20.dp).background(p.muted.copy(alpha = 0.3f)))
                        Text(w, Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { if (s.isGlideStrip) s.replaceGlide(w) else s.pick(w) }
                            .padding(vertical = 9.dp), color = p.ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (w == middle) FontWeight.Bold else FontWeight.Normal, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            else -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconBtn({ st.panel = Panel.MENU }) { GridIcon(p.muted, 22.dp) }
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    st.freshClip?.let { clip ->
                        Pill("📋 " + clip.replace('\n', ' ').take(18) + if (clip.length > 18) "…" else "", p, Modifier.padding(horizontal = 4.dp), active = true) {
                            s.commitText(clip); st.freshClip = null
                        }
                    }
                    STRIP_TOOLS.forEach { id -> IconBtn({ openTool(s, id) }) { ToolIcon(id, p.muted) } }
                }
                IconBtn({ openTool(s, "voice") }) { MicIcon(p.muted, 22.dp) }
            }
        }
    }
}

@Composable
private fun PanelHeader(s: KeyboardService, p: Pal) {
    val st = s.ui
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill("‹", p) { if (st.panel == Panel.VOICE) s.stopVoice(); st.panel = null; st.buffer = ""; st.selecting = false; s.refresh() }
        when (st.panel) {
            Panel.TRANSLATE -> {
                Pill(Translator.name(st.from), p) { st.from = next(st.from, st.to); s.retranslate() }
                Pill("⇄", p) { val f = st.from; st.from = st.to; st.to = f; s.retranslate() }
                Pill(Translator.name(st.to), p, active = true) { st.to = next(st.to, st.from); s.retranslate() }
            }
            Panel.AI -> Text("✦ AI Sohbet ve yazım araçları", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Panel.CLIPBOARD -> { Text("Pano", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); if (st.clips.isNotEmpty()) Pill("Temizle", p) { s.clearClips() } }
            Panel.EDITOR -> Text("Düzenleyici", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Panel.EMOJI -> Text("Emoji", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Panel.VOICE -> Text("Sesle yazma", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Panel.MENU -> Text("Araçlar", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Panel.THEME -> {
                Text("Tema", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Pill(if (st.settings.keyBorders) "Tuş kenarlıkları: açık" else "Tuş kenarlıkları: kapalı", p, active = st.settings.keyBorders) {
                    s.setBorders(!st.settings.keyBorders)
                }
            }
            null -> {}
        }
    }
}

private fun next(code: String, avoid: String): String {
    val codes = Translator.LANGS.map { it.first }
    var i = codes.indexOf(code)
    do { i = (i + 1) % codes.size } while (codes[i] == avoid)
    return codes[i]
}

// ——— Çeviri / yapay zekâ kutusu ———

@Composable
private fun BufferPanel(s: KeyboardService, p: Pal) {
    val st = s.ui
    val caret = rememberInfiniteTransition(label = "imlec").animateFloat(1f, 0f, infiniteRepeatable(tween(530), RepeatMode.Reverse), label = "imlec")
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.key).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                st.buffer.ifEmpty { if (st.panel == Panel.TRANSLATE) "Çevrilecek metni yaz…" else "Asistana ne sormak istersin? (ör. daha kibar yaz)" },
                Modifier.weight(1f, fill = false), color = if (st.buffer.isEmpty()) p.muted else p.ink, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Box(Modifier.padding(start = 1.dp).width(2.dp).height(20.dp).background(p.accent.copy(alpha = caret.value)))
        }
        if (st.panel == Panel.TRANSLATE) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(st.translated.ifEmpty { st.status.ifEmpty { "Çeviri burada görünür" } }, Modifier.weight(1f).padding(start = 6.dp),
                    color = if (st.translated.isEmpty()) p.muted else p.ink, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Pill("Ekle", p, active = true) { s.insertTranslation() }
            }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Alandaki metni çevir", p) { s.translateField() }
                if (st.status.isNotEmpty() && st.translated.isNotEmpty()) Text(st.status, color = p.muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
        } else {
            val apps = remember { s.assistants() }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                apps.forEach { (name, pkg) -> Pill("✦ $name'e sor", p, active = true) { s.askAssistant(pkg) } }
                if (apps.isEmpty()) Pill("✦ Asistana gönder", p, active = true) { s.askAssistant(null) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("✓ Yazımı düzelt", p) { s.tidy("fix") }
                Pill("BÜYÜK HARF", p) { s.tidy("upper") }
                Pill("küçük harf", p) { s.tidy("lower") }
                Pill("Başlık Düzeni", p) { s.tidy("title") }
            }
        }
    }
}

// ——— Tuşlar ———

private class KeyBox(val key: Key, val rect: Rect)
private class Touch(var box: KeyBox?, val start: Offset) {
    var pos = start
    val path = ArrayList<Offset>().apply { add(start) }
    var mode = 0            // 0 dokunma, 1 seçenekler, 2 kaydırarak yazma, 3 imleç, 4 kelime silme, 5 bitti
    var alts: List<String> = emptyList()
    var alt = 0
    var job: Job? = null
    var steps = 0
    var words = 0
}

private fun boxesFor(rows: List<List<Key>>, size: IntSize, hg: Float, vg: Float): List<KeyBox> {
    if (size.width == 0 || size.height == 0) return emptyList()
    val units = rows.maxOf { r -> r.sumOf { it.w.toDouble() } }.toFloat()
    val unitW = size.width / units
    val rowH = size.height.toFloat() / rows.size
    val out = ArrayList<KeyBox>()
    rows.forEachIndexed { ri, r ->
        val rowUnits = r.sumOf { it.w.toDouble() }.toFloat()
        var x = (units - rowUnits) / 2f * unitW
        r.forEach { k ->
            val w = k.w * unitW
            out.add(KeyBox(k, Rect(x + hg, ri * rowH + vg, x + w - hg, (ri + 1) * rowH - vg)))
            x += w
        }
    }
    return out
}

@Composable
private fun Keys(s: KeyboardService, p: Pal, rows: List<List<Key>>, rowH: Dp) {
    val st = s.ui
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(80)
    var size by remember { mutableStateOf(IntSize.Zero) }
    val hg = with(density) { 2.6.dp.toPx() }
    val vg = with(density) { 4.dp.toPx() }
    val boxes = remember(rows, size) { boxesFor(rows, size, hg, vg) }
    val unit = remember(boxes) { boxes.firstOrNull { it.key.code == Code.CHAR }?.let { it.rect.width + 2 * hg } ?: 1f }
    LaunchedEffect(boxes) {
        if (boxes.any { it.key.label == "q" }) s.centers = boxes.filter { it.key.code == Code.CHAR && it.key.label.length == 1 && it.key.label[0].isLetter() }
            .associate { it.key.label[0] to it.rect.center }
    }
    val touches = remember { mutableMapOf<PointerId, Touch>() }
    var frame by remember { mutableIntStateOf(0) }
    var trail by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val trailAlpha = remember { Animatable(0f) }

    fun hit(pt: Offset): KeyBox? =
        boxes.firstOrNull { Rect(it.rect.left - hg, it.rect.top - vg, it.rect.right + hg, it.rect.bottom + vg).contains(pt) }
            ?: boxes.minByOrNull { (it.rect.center - pt).getDistanceSquared() }

    fun altGeometry(t: Touch): Pair<Float, Float> {
        val b = t.box!!.rect
        val cell = b.width * 1.05f
        val width = cell * t.alts.size
        val left = (b.center.x - width / 2f).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
        return left to cell
    }

    fun shown(label: String) = if (st.shift > 0 && label.length == 1 && label[0].isLetter()) label.uppercase(Dict.tr) else label

    fun tap(k: Key) {
        when (k.code) {
            Code.CHAR -> s.typeChar(if (k.label == "−") "-" else k.label)
            Code.SPACE -> { if (st.mode == Mode.SYMBOLS || st.mode == Mode.MORE) st.mode = Mode.LETTERS; s.space() }
            Code.SHIFT -> s.shiftTap()
            Code.ENTER -> s.enter()
            Code.TO_SYMBOLS -> st.mode = Mode.SYMBOLS
            Code.TO_LETTERS -> { st.mode = Mode.LETTERS; s.refresh() }
            Code.TO_MORE -> st.mode = Mode.MORE
            Code.TO_NUMPAD -> { st.mode = Mode.NUMPAD; s.refresh() }
            Code.EMOJI -> { st.panel = Panel.EMOJI; s.useTool("emoji") }
            Code.EQUALS -> s.calcEquals()
            Code.DELETE -> {}
        }
    }

    fun finish(t: Touch) {
        t.job?.cancel()
        val k = t.box?.key ?: return
        when (t.mode) {
            1 -> t.alts.getOrNull(t.alt)?.let { s.typeChar(it) }
            2 -> {
                val path = t.path.toList()
                val centers = s.centers
                scope.launch {
                    val words = withContext(Dispatchers.Default) { Dict.glide(path, centers, unit) }
                    if (words.isNotEmpty()) s.commitGlide(words)
                }
                scope.launch { trailAlpha.snapTo(1f); trailAlpha.animateTo(0f, tween(380)); trail = emptyList() }
            }
            3, 5 -> {}
            4 -> if (t.words > 0) s.deleteWords(t.words)
            else -> tap(k)
        }
        t.mode = 5
    }

    fun down(t: Touch) {
        val k = t.box?.key ?: return
        when (k.code) {
            Code.DELETE -> {
                s.delete()
                t.job = scope.launch {
                    delay(420)
                    var n = 0
                    while (t.mode == 0) {
                        if (n > 22) s.deleteWords(1) else s.delete()
                        n++
                        delay(if (n > 22) 150 else 55)
                    }
                }
            }
            Code.CHAR -> if (k.alts.isNotEmpty()) t.job = scope.launch {
                delay(330)
                if (t.mode == 0) {
                    t.mode = 1
                    t.alts = k.alts.map { shown(it) }
                    t.alt = 0
                    s.haptic(view)
                    frame++
                }
            }
            Code.SPACE -> t.job = scope.launch { delay(650); if (t.mode == 0) { t.mode = 5; s.switchKeyboard() } }
            else -> {}
        }
    }

    fun move(t: Touch, pos: Offset) {
        t.pos = pos
        val k = t.box?.key ?: return
        val dx = pos.x - t.start.x
        val dist = (pos - t.start).getDistance()
        when {
            t.mode == 1 -> { val (left, cell) = altGeometry(t); t.alt = ((pos.x - left) / cell).toInt().coerceIn(0, t.alts.lastIndex) }
            k.code == Code.SPACE && t.mode != 5 -> {
                if (t.mode == 0 && abs(dx) > unit * 0.4f) { t.mode = 3; t.job?.cancel() }
                if (t.mode == 3) {
                    val steps = (dx / (unit * 0.42f)).toInt()
                    if (steps != t.steps) { s.moveCursor(steps - t.steps); t.steps = steps; s.haptic(view) }
                }
            }
            k.code == Code.DELETE -> {
                if (dx < -unit * 0.6f) { t.mode = 4; t.job?.cancel(); t.words = ((-dx) / (unit * 0.9f)).toInt().coerceAtLeast(1) }
                else if (t.mode == 4) t.words = 0
            }
            k.code == Code.CHAR && t.mode == 0 && st.settings.glide && touches.size == 1 && s.centers.isNotEmpty() &&
                k.label.length == 1 && k.label[0].isLetter() && dist > unit * 0.6f -> { t.mode = 2; t.job?.cancel() }
            t.mode == 0 && k.code == Code.CHAR && !st.settings.glide -> { hit(pos)?.takeIf { it.key.code == Code.CHAR }?.let { t.box = it } }
        }
        if (t.mode == 2) {
            if ((pos - t.path.last()).getDistance() > 3f) t.path.add(pos)
            trail = t.path.toList()
            if (trailAlpha.value < 1f) scope.launch { trailAlpha.snapTo(1f) }
        }
    }

    Canvas(
        Modifier.fillMaxWidth().height(rowH * rows.size).onSizeChanged { size = it }
            .pointerInput(boxes, st.settings.glide, unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        for (c in ev.changes) {
                            val id = c.id
                            if (c.changedToDownIgnoreConsumed()) {
                                // Hızlı iki başparmak: önceki tuşu hemen bitir
                                touches.entries.filter { it.value.mode == 0 && it.value.box?.key?.code != Code.DELETE }.toList().forEach { (oid, o) -> finish(o); touches.remove(oid) }
                                val t = Touch(hit(c.position), c.position)
                                touches[id] = t
                                s.haptic(view)
                                down(t)
                            } else if (c.changedToUpIgnoreConsumed()) {
                                touches.remove(id)?.let { finish(it) }
                            } else if (c.pressed) {
                                touches[id]?.let { move(it, c.position) }
                            }
                            c.consume()
                        }
                        frame++
                    }
                }
            }
    ) {
        frame
        val r = 8.dp.toPx()
        val active = touches.values.filter { it.mode == 0 || it.mode == 3 || it.mode == 4 }.mapNotNull { it.box }.toSet()
        for (b in boxes) {
            val k = b.key
            val pressed = b in active
            val bg = when {
                pressed -> p.keyPressed
                k.code == Code.ENTER -> p.accent
                k.code == Code.SHIFT && st.shift == 2 -> p.accent
                k.special -> p.keySpecial
                else -> p.key
            }
            drawRoundRect(bg, b.rect.topLeft, b.rect.size, CornerRadius(r))
            val isIcon = k.code == Code.SHIFT || k.code == Code.DELETE || k.code == Code.EMOJI || (k.code == Code.ENTER && st.enterLabel == "↵")
            if (isIcon) {
                val color = when {
                    k.code == Code.ENTER || (k.code == Code.SHIFT && st.shift == 2) -> p.onAccent
                    k.code == Code.SHIFT && st.shift == 1 -> p.accent
                    else -> p.ink
                }
                drawKeyIcon(k.code, st.shift, b.rect.center, color)
            } else {
                val text = when (k.code) {
                    Code.CHAR -> shown(k.label)
                    Code.ENTER -> st.enterLabel
                    Code.SPACE -> ""
                    else -> k.label
                }
                if (text.isNotEmpty()) {
                    val big = k.code == Code.CHAR && text.length <= 2
                    val style = TextStyle(
                        color = when { k.code == Code.ENTER -> p.onAccent; k.code == Code.SPACE -> p.muted; else -> p.ink },
                        fontSize = when { big -> 22.sp; k.code == Code.EMOJI -> 20.sp; k.code == Code.SPACE -> 14.sp; else -> 16.sp },
                        fontWeight = if (big) FontWeight.Normal else FontWeight.Medium
                    )
                    val lay = measurer.measure(text, style, maxLines = 1)
                    drawText(lay, topLeft = Offset(b.rect.center.x - lay.size.width / 2f, b.rect.center.y - lay.size.height / 2f))
                }
            }
            k.hint?.let { h ->
                val lay = measurer.measure(h, TextStyle(color = p.muted, fontSize = 10.sp))
                drawText(lay, topLeft = Offset(b.rect.right - lay.size.width - 4.dp.toPx(), b.rect.top + 1.dp.toPx()))
            }
        }
        // Kaydırarak yazma izi
        if (trail.size > 1 && trailAlpha.value > 0f) {
            val path = Path().apply { moveTo(trail[0].x, trail[0].y); for (i in 1 until trail.size) lineTo(trail[i].x, trail[i].y) }
            drawPath(path, p.accent.copy(alpha = 0.35f * trailAlpha.value), style = Stroke(16.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, p.accent.copy(alpha = 0.9f * trailAlpha.value), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // Basılan harfin büyük önizlemesi
        if (st.settings.popup) touches.values.filter { it.mode == 0 && it.box?.key?.code == Code.CHAR }.forEach { t ->
            val b = t.box!!.rect
            val w = b.width * 1.3f
            val h = b.height * 1.05f
            val left = (b.center.x - w / 2f).coerceIn(0f, size.width - w)
            val top = b.top - h * 0.85f
            drawRoundRect(Color(0x33000000), Offset(left, top + 3.dp.toPx()), Size(w, h), CornerRadius(r * 1.4f))
            drawRoundRect(p.popup, Offset(left, top), Size(w, h), CornerRadius(r * 1.4f))
            val lay = measurer.measure(shown(t.box!!.key.label), TextStyle(color = p.ink, fontSize = 28.sp))
            drawText(lay, topLeft = Offset(left + w / 2f - lay.size.width / 2f, top + h / 2f - lay.size.height / 2f))
        }
        // Uzun basma seçenekleri
        touches.values.filter { it.mode == 1 }.forEach { t ->
            val b = t.box!!.rect
            val (left, cell) = altGeometry(t)
            val h = b.height * 0.85f
            val top = b.top - h - 6.dp.toPx()
            drawRoundRect(Color(0x33000000), Offset(left, top + 3.dp.toPx()), Size(cell * t.alts.size, h), CornerRadius(r * 1.4f))
            drawRoundRect(p.popup, Offset(left, top), Size(cell * t.alts.size, h), CornerRadius(r * 1.4f))
            t.alts.forEachIndexed { i, a ->
                val x = left + i * cell
                if (i == t.alt) drawRoundRect(p.accent, Offset(x + 3f, top + 3f), Size(cell - 6f, h - 6f), CornerRadius(r))
                val lay = measurer.measure(a, TextStyle(color = if (i == t.alt) p.onAccent else p.ink, fontSize = 20.sp))
                drawText(lay, topLeft = Offset(x + cell / 2f - lay.size.width / 2f, top + h / 2f - lay.size.height / 2f))
            }
        }
        // Silme kaydırması: kaç kelime silineceğini göster
        touches.values.filter { it.mode == 4 && it.words > 0 }.forEach { t ->
            val b = t.box!!.rect
            val lay = measurer.measure("−${t.words} kelime", TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
            val w = lay.size.width + 24.dp.toPx(); val h = lay.size.height + 12.dp.toPx()
            val left = (b.center.x - w).coerceAtLeast(0f); val top = b.top - h - 6.dp.toPx()
            drawRoundRect(Color(0xFFE5484D), Offset(left, top), Size(w, h), CornerRadius(h / 2))
            drawText(lay, topLeft = Offset(left + 12.dp.toPx(), top + 6.dp.toPx()))
        }
    }
}

/** Gboard tarzı özel tuş ikonları (⌫ ⇧ ↵), çizgiyle. */
private fun DrawScope.drawKeyIcon(code: Code, shift: Int, c: Offset, color: Color) {
    val s = 20.dp.toPx()
    val w = 2.dp.toPx()
    when (code) {
        Code.EMOJI -> {
            drawCircle(color, s * 0.46f, c, style = Stroke(w))
            drawCircle(color, s * 0.06f, Offset(c.x - s * 0.17f, c.y - s * 0.1f))
            drawCircle(color, s * 0.06f, Offset(c.x + s * 0.17f, c.y - s * 0.1f))
            drawArc(color, 25f, 130f, false, Offset(c.x - s * 0.24f, c.y - s * 0.12f), Size(s * 0.48f, s * 0.4f), style = Stroke(w, cap = StrokeCap.Round))
        }
        Code.DELETE -> {
            val body = Path().apply {
                moveTo(c.x - s * 0.5f, c.y)
                lineTo(c.x - s * 0.15f, c.y - s * 0.42f)
                lineTo(c.x + s * 0.5f, c.y - s * 0.42f)
                lineTo(c.x + s * 0.5f, c.y + s * 0.42f)
                lineTo(c.x - s * 0.15f, c.y + s * 0.42f)
                close()
            }
            drawPath(body, color, style = Stroke(w, join = StrokeJoin.Round))
            drawLine(color, Offset(c.x + s * 0.06f, c.y - s * 0.17f), Offset(c.x + s * 0.3f, c.y + s * 0.17f), w, StrokeCap.Round)
            drawLine(color, Offset(c.x + s * 0.3f, c.y - s * 0.17f), Offset(c.x + s * 0.06f, c.y + s * 0.17f), w, StrokeCap.Round)
        }
        Code.SHIFT -> {
            val arrow = Path().apply {
                moveTo(c.x, c.y - s * 0.5f)
                lineTo(c.x + s * 0.42f, c.y - s * 0.02f)
                lineTo(c.x + s * 0.2f, c.y - s * 0.02f)
                lineTo(c.x + s * 0.2f, c.y + s * 0.42f)
                lineTo(c.x - s * 0.2f, c.y + s * 0.42f)
                lineTo(c.x - s * 0.2f, c.y - s * 0.02f)
                lineTo(c.x - s * 0.42f, c.y - s * 0.02f)
                close()
            }
            if (shift == 2) drawPath(arrow, color) else drawPath(arrow, color, style = Stroke(w, join = StrokeJoin.Round))
            if (shift == 2) drawLine(color, Offset(c.x - s * 0.4f, c.y + s * 0.52f), Offset(c.x + s * 0.4f, c.y + s * 0.52f), w, StrokeCap.Round)
        }
        else -> {
            val ret = Path().apply {
                moveTo(c.x + s * 0.42f, c.y - s * 0.4f)
                lineTo(c.x + s * 0.42f, c.y + s * 0.08f)
                lineTo(c.x - s * 0.42f, c.y + s * 0.08f)
            }
            val head = Path().apply {
                moveTo(c.x - s * 0.14f, c.y - s * 0.16f)
                lineTo(c.x - s * 0.42f, c.y + s * 0.08f)
                lineTo(c.x - s * 0.14f, c.y + s * 0.32f)
            }
            drawPath(ret, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(head, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// ——— Paneller ———

private val EMOJI = listOf(
    "😀" to "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🥸 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🫣 🤭 🫢 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👿 🤡 💩 👻 💀 👽 🤖 🎃 😺 😸 😹 😻 😼 😽 🙀 😿 😾",
    "👋" to "👋 🤚 🖐️ ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🫰 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 🫶 👐 🤲 🤝 🙏 ✍️ 💅 🤳 💪 👀 👁️ 👅 👄 👶 🧒 👦 👧 🧑 👱 👨 🧔 👩 🧓 👴 👵 🙋 🙇 🤦 🤷 💁 🙆 🙅 👪 💑 💏 🧕 🤰 🤱 👮 👷 💂 🕵️ 👩‍⚕️ 👨‍⚕️ 👩‍🍳 👨‍🍳 👩‍🎓 👨‍🎓 👩‍🏫 👨‍🏫 👩‍💻 👨‍💻",
    "❤️" to "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 ✅ ❌ ⭕ ❗ ❓ ‼️ ⁉️ 💯 🔥 ✨ ⭐ 🌟 💫 ⚡ 💥 💢 💤 🎉 🎊 🔔 📌 ✔️ ☑️ ➕ ➖ ➗ ✖️ ♻️ 🆗 🆕 🆒 🔝 🔴 🟠 🟡 🟢 🔵 🟣 ⚫ ⚪ 🟥 🟧 🟨 🟩 🟦 🟪 ⬛ ⬜ ♈ ♉ ♊ ♋ ♌ ♍ ♎ ♏ ♐ ♑ ♒ ♓",
    "🐶" to "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🐺 🐴 🦄 🐝 🦋 🐌 🐞 🐢 🐍 🐙 🐠 🐬 🐳 🦈 🐊 🐘 🐪 🦒 🐄 🐑 🐐 🐈 🐕 🌵 🎄 🌲 🌳 🌴 🌱 🌿 🍀 🍁 🍂 🌷 🌹 🥀 🌺 🌸 🌼 🌻 🌞 🌝 🌙 ☀️ ⛅ ☁️ 🌧️ ⛈️ ❄️ ☃️ 🌈 🌊 💧",
    "🍔" to "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🫐 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🥬 🥒 🌶️ 🌽 🥕 🧄 🧅 🥔 🍠 🥐 🥖 🍞 🥨 🧀 🥚 🍳 🥞 🧇 🥓 🥩 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🌯 🥙 🧆 🥗 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍚 🍰 🎂 🧁 🍮 🍭 🍬 🍫 🍿 🍩 🍪 🥛 ☕ 🫖 🍵 🧃 🥤 🍺 🍷 🧉",
    "⚽" to "⚽ 🏀 🏈 ⚾ 🎾 🏐 🏉 🎱 🏓 🏸 🥊 🥋 ⛳ 🏆 🥇 🥈 🥉 🎮 🎲 🎯 🎳 🎸 🎹 🎤 🎧 🎬 🎨 🚗 🚕 🚌 🚑 🚒 🚓 🏍️ 🚲 ✈️ 🚀 🚢 🏠 🏡 🏢 🕌 ⛪ 🏥 🏫 ⌚ 📱 💻 ⌨️ 🖥️ 🖨️ 📷 📺 📻 ⏰ 💡 🔦 💸 💵 💳 💎 🔧 🔨 🛠️ 🔑 🚪 🛏️ 🛋️ 🎁 🎈 📦 ✉️ 📅 📎 ✂️ 📝 📚 🔒",
    "🏳️" to "🇹🇷 🏳️ 🏴 🏁 🚩 🇦🇿 🇩🇪 🇬🇧 🇺🇸 🇫🇷 🇮🇹 🇪🇸 🇳🇱 🇧🇪 🇷🇺 🇺🇦 🇬🇷 🇧🇬 🇸🇦 🇦🇪 🇶🇦 🇪🇬 🇯🇵 🇰🇷 🇨🇳 🇮🇳 🇧🇷 🇦🇷 🇨🇦 🇦🇺 🇸🇪 🇳🇴 🇩🇰 🇫🇮 🇨🇭 🇦🇹 🇵🇱 🇵🇹 🇮🇪 🇰🇿 🇺🇿 🇹🇲 🇰🇬 🇬🇪 🇮🇷 🇮🇶 🇸🇾 🇵🇸 🇱🇧 🇯🇴 🇧🇦 🇦🇱 🇲🇰 🇷🇸 🇭🇺 🇷🇴 🇨🇿 🇸🇰 🇭🇷 🇸🇮 🇨🇾"
).map { it.first to it.second.split(" ").filter { e -> e.isNotBlank() } }

@Composable
private fun EmojiPanel(s: KeyboardService, p: Pal, height: Dp) {
    val st = s.ui
    var cat by remember { mutableIntStateOf(if (st.recentEmoji.isEmpty()) 1 else 0) }
    val lists = remember(st.recentEmoji) { listOf("🕘" to st.recentEmoji) + EMOJI }
    Column(Modifier.fillMaxWidth().height(height)) {
        LazyVerticalGrid(GridCells.Fixed(8), Modifier.weight(1f).fillMaxWidth()) {
            val list = lists[cat].second
            items(list.size) { i ->
                Text(list[i], Modifier.clip(RoundedCornerShape(12.dp)).clickable { s.emoji(list[i]) }.padding(vertical = 6.dp),
                    fontSize = 26.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            if (list.isEmpty()) item { Text("Son kullanılan yok", color = p.muted, modifier = Modifier.padding(12.dp)) }
        }
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill("ABC", p) { st.panel = null; st.mode = Mode.LETTERS }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceEvenly) {
                lists.forEachIndexed { i, (icon, _) ->
                    Text(icon, Modifier.padding(horizontal = 2.dp).clip(CircleShape).background(if (i == cat) p.key else Color.Transparent)
                        .clickable { cat = i }.padding(6.dp), fontSize = 20.sp, color = p.ink)
                }
            }
            Pill("⌫", p) { s.delete() }
        }
    }
}

@Composable
private fun ClipPanel(s: KeyboardService, p: Pal, height: Dp) {
    val st = s.ui
    Box(Modifier.fillMaxWidth().height(height)) {
        if (st.clips.isEmpty()) Text("Kopyaladığın metinler burada görünür. Dokunarak yapıştır, uzun basarak sil.", Modifier.align(Alignment.Center).padding(24.dp),
            color = p.muted, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(st.clips) { c ->
                Text(c, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.key)
                    .combinedClickable(onClick = { s.commitText(c) }, onLongClick = { s.removeClip(c) }).padding(horizontal = 14.dp, vertical = 10.dp),
                    color = p.ink, fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun EditorPanel(s: KeyboardService, p: Pal, height: Dp) {
    val st = s.ui
    val view = LocalView.current
    Column(Modifier.fillMaxWidth().height(height).padding(horizontal = 2.dp)) {
        Row(Modifier.weight(1f)) {
            EdKey(s, p, view, "⇤ Satır başı", false, 1f) { s.arrow(android.view.KeyEvent.KEYCODE_MOVE_HOME) }
            EdKey(s, p, view, "▲", false, 1f) { s.arrow(android.view.KeyEvent.KEYCODE_DPAD_UP) }
            EdKey(s, p, view, "Satır sonu ⇥", false, 1f) { s.arrow(android.view.KeyEvent.KEYCODE_MOVE_END) }
            EdKey(s, p, view, "Tümünü seç", false, 1.1f) { s.menuAction(android.R.id.selectAll) }
        }
        Row(Modifier.weight(1f)) {
            EdKey(s, p, view, "◀", false, 1f) { s.arrow(android.view.KeyEvent.KEYCODE_DPAD_LEFT) }
            EdKey(s, p, view, if (st.selecting) "Seçiliyor" else "Seç", st.selecting, 1f) { st.selecting = !st.selecting }
            EdKey(s, p, view, "▶", false, 1f) { s.arrow(android.view.KeyEvent.KEYCODE_DPAD_RIGHT) }
            EdKey(s, p, view, "Kopyala", false, 1.1f) { s.menuAction(android.R.id.copy); st.selecting = false }
        }
        Row(Modifier.weight(1f)) {
            EdKey(s, p, view, "⇠ Kelime", false, 1f) { s.arrowWord(false) }
            EdKey(s, p, view, "▼", false, 1f) { s.arrow(android.view.KeyEvent.KEYCODE_DPAD_DOWN) }
            EdKey(s, p, view, "Kelime ⇢", false, 1f) { s.arrowWord(true) }
            EdKey(s, p, view, "Kes", false, 1.1f) { s.menuAction(android.R.id.cut); st.selecting = false }
        }
        Row(Modifier.weight(1f)) {
            EdKey(s, p, view, "ABC", false, 1f) { st.panel = null; st.selecting = false; s.refresh() }
            EdKey(s, p, view, "⌫ Sil", false, 1f) { s.delete() }
            EdKey(s, p, view, "↵", false, 1f) { s.enter() }
            EdKey(s, p, view, "Yapıştır", false, 1.1f) { s.menuAction(android.R.id.paste) }
        }
    }
}

@Composable
private fun VoicePanel(s: KeyboardService, p: Pal, height: Dp) {
    val st = s.ui
    val pulse = rememberInfiniteTransition(label = "ses").animateFloat(0.85f, 1.15f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "ses")
    Column(Modifier.fillMaxWidth().height(height), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(84.dp).scale(pulse.value).clip(CircleShape).background(p.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(62.dp).clip(CircleShape).background(p.accent).clickable { s.stopVoice() }, contentAlignment = Alignment.Center) {
                Text("🎤", fontSize = 26.sp)
            }
        }
        Text(st.voiceText.ifEmpty { "Dinliyorum… konuş, yazıya dökeyim" }, Modifier.padding(top = 16.dp, start = 20.dp, end = 20.dp), color = if (st.voiceText.isEmpty()) p.muted else p.ink,
            fontSize = 16.sp, maxLines = 3, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Pill("Durdur", p, Modifier.padding(top = 14.dp)) { s.stopVoice() }
    }
}

@Composable
private fun RowScope.EdKey(s: KeyboardService, p: Pal, view: android.view.View, label: String, active: Boolean, weight: Float, onClick: () -> Unit) {
    Box(Modifier.weight(weight).fillMaxHeight().padding(3.dp).clip(RoundedCornerShape(8.dp)).background(if (active) p.accent else p.keySpecial)
        .clickable { s.haptic(view); onClick() }, contentAlignment = Alignment.Center) {
        Text(label, color = if (active) p.onAccent else p.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}


// ——— Gboard tarzı araçlar ———

private val STRIP_TOOLS = listOf("emoji", "clip", "translate", "ai", "theme", "editor", "onehand", "numpad", "settings", "switch")

@Composable
private fun IconBtn(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun ToolIcon(id: String, c: Color) {
    when (id) {
        "ai" -> Text("✦", color = c, fontSize = 19.sp)
        "translate" -> Text("文A", color = c, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        "editor" -> CursorIcon(c, 22.dp)
        "numpad" -> Text("123", color = c, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        "clip" -> ClipIcon(c, 22.dp)
        "emoji" -> SmileIcon(c, 22.dp)
        "voice" -> MicIcon(c, 22.dp)
        "theme" -> ThemeIcon(c, 22.dp)
        "settings" -> GearIcon(c, 22.dp)
        "switch" -> GlobeIcon(c, 22.dp)
        "onehand" -> OneHandIcon(c, 22.dp)
    }
}

private fun openTool(s: KeyboardService, id: String) {
    val st = s.ui
    when (id) {
        "ai" -> st.panel = Panel.AI
        "translate" -> { st.panel = Panel.TRANSLATE; st.buffer = ""; st.translated = ""; st.status = "" }
        "voice" -> s.startVoice()
        "editor" -> st.panel = Panel.EDITOR
        "numpad" -> { st.panel = null; st.mode = Mode.NUMPAD; s.refresh() }
        "clip" -> st.panel = Panel.CLIPBOARD
        "emoji" -> st.panel = Panel.EMOJI
        "theme" -> st.panel = Panel.THEME
        "onehand" -> { st.panel = null; s.setOneHand(if (st.settings.oneHand == 0) 2 else 0) }
        "settings" -> { st.panel = null; s.openSettings() }
        "switch" -> { st.panel = null; s.switchKeyboard() }
    }
}

/** ⊞ menüsü: tüm araçlar tek ekranda. */
@Composable
private fun MenuPanel(s: KeyboardService, p: Pal, height: Dp) {
    val tiles = listOf(
        "theme" to "Tema", "clip" to "Pano", "translate" to "Çeviri", "ai" to "AI Sohbet",
        "editor" to "Metin düzenleme", "onehand" to "Tek elle mod", "voice" to "Sesle yaz", "numpad" to "Hesap makinesi",
        "emoji" to "Emoji", "settings" to "Ayarlar", "switch" to "Klavye değiştir"
    )
    Column(Modifier.fillMaxWidth().height(height).padding(horizontal = 6.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        tiles.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (id, label) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { openTool(s, id) }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(50.dp).clip(CircleShape).background(p.keySpecial), contentAlignment = Alignment.Center) { ToolIcon(id, p.ink) }
                        Text(label, Modifier.padding(top = 5.dp), color = p.ink, fontSize = 12.sp, maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 14.sp)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}


/** Tek elle mod: klavye bir yana daralır, kenarda büyüt/yan değiştir düğmeleri. */
@Composable
private fun KeysArea(s: KeyboardService, p: Pal, rows: List<List<Key>>, rowH: Dp) {
    val side = s.ui.settings.oneHand
    if (side == 0) { Keys(s, p, rows, rowH); return }
    Row(Modifier.fillMaxWidth()) {
        if (side == 2) OneHandBar(s, p, rowH * rows.size)
        Box(Modifier.weight(1f)) { Keys(s, p, rows, rowH) }
        if (side == 1) OneHandBar(s, p, rowH * rows.size)
    }
}

@Composable
private fun OneHandBar(s: KeyboardService, p: Pal, height: Dp) {
    Column(Modifier.width(54.dp).height(height), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
        IconBtn({ s.setOneHand(0) }) { Text("⤢", color = p.muted, fontSize = 22.sp) }
        IconBtn({ s.setOneHand(if (s.ui.settings.oneHand == 1) 2 else 1) }) { Text(if (s.ui.settings.oneHand == 1) "›" else "‹", color = p.muted, fontSize = 30.sp) }
    }
}

@Composable
private fun PhotoBackground(modifier: Modifier) {
    val context = LocalView.current.context
    val stamp = themePhoto(context).lastModified()
    val bmp = remember(stamp) { loadThemePhoto(context) }
    if (bmp != null) Box(modifier) {
        androidx.compose.foundation.Image(bmp, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color(0x5C000000)))
    }
}

/** Gboard'daki gibi tema seçici: gruplar halinde önizlemeler. */
@Composable
private fun ThemePanel(s: KeyboardService, p: Pal, height: Dp) {
    val st = s.ui
    val context = LocalView.current.context
    val photo = remember(themePhoto(context).lastModified()) { loadThemePhoto(context, 8) }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().height(height).padding(horizontal = 4.dp)) {
        THEME_GROUPS.forEach { (group, list) ->
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text(group, Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            items(list.size) { i ->
                val (id, name) = list[i]
                ThemeSwatch(palette(context, id, st.dark), name, st.settings.theme == id, p.ink, p.accent, photo) {
                    if (id == THEME_PHOTO && photo == null) s.openSettings(photo = true) else s.chooseTheme(id)
                }
            }
        }
    }
}
