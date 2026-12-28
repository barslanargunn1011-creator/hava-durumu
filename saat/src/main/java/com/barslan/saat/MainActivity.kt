package com.barslan.saat

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin

// ---------- iOS renkleri ----------
object L {
    var dark by mutableStateOf(true)
    val bg get() = if (dark) Color.Black else Color(0xFFF2F2F7)
    val card get() = if (dark) Color(0xFF1C1C1E) else Color.White
    val ink get() = if (dark) Color.White else Color.Black
    val muted get() = Color(0xFF8E8E93)
    val line get() = if (dark) Color(0xFF38383A) else Color(0xFFE5E5EA)
    val sel get() = if (dark) Color(0xFF2C2C2E) else Color(0xFFE3E3E8)
    val orange get() = if (dark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
    val green get() = if (dark) Color(0xFF30D158) else Color(0xFF34C759)
    val red get() = if (dark) Color(0xFFFF453A) else Color(0xFFFF3B30)
    val gray get() = if (dark) Color(0xFF333336) else Color(0xFFE5E5EA)
}

private val tnum = TextStyle(fontFeatureSettings = "tnum")

class MainActivity : ComponentActivity() {
    private var tab by mutableIntStateOf(0)
    private var newAlarm by mutableStateOf<Alarm?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Scheduler.channels(this)
        Scheduler.rescheduleAll(this)
        handle(intent)
        setContent {
            val ctx = LocalContext.current
            var look by remember { mutableIntStateOf(Store.look(ctx)) }
            val sys = isSystemInDarkTheme()
            L.dark = when (look) { 1 -> false; 2 -> true; else -> sys }
            LaunchedEffect(L.dark) {
                val st = if (L.dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(st, st)
            }
            MaterialTheme(colorScheme = if (L.dark) darkColorScheme(primary = L.orange) else lightColorScheme(primary = L.orange)) {
                App(tab, { tab = it }, newAlarm, { newAlarm = null }, look) { look = it; Store.setLook(ctx, it) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** Diğer uygulamalardan ve Google Asistan'dan gelen alarm/zamanlayıcı istekleri. */
    private fun handle(i: Intent?) {
        i ?: return
        when (i.action) {
            AlarmClock.ACTION_SET_ALARM -> {
                tab = 1
                if (!i.hasExtra(AlarmClock.EXTRA_HOUR)) { newAlarm = Alarm(Store.newId(this), 7, 0); return }
                val days = i.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS)?.map { cal -> if (cal == 1) 7 else cal - 1 }?.toSet() ?: emptySet()
                val a = Alarm(Store.newId(this), i.getIntExtra(AlarmClock.EXTRA_HOUR, 7).coerceIn(0, 23),
                    i.getIntExtra(AlarmClock.EXTRA_MINUTES, 0).coerceIn(0, 59), days, i.getStringExtra(AlarmClock.EXTRA_MESSAGE) ?: "",
                    vibrate = i.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true))
                if (i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)) {
                    Store.upsert(this, a)
                    a.next()?.let { Toast.makeText(this, "Alarm kuruldu: ${untilText(it)}", Toast.LENGTH_SHORT).show() }
                    finish()
                } else newAlarm = a
            }
            AlarmClock.ACTION_SHOW_ALARMS -> tab = 1
            AlarmClock.ACTION_SET_TIMER -> {
                tab = 3
                val sec = i.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
                if (sec > 0) {
                    Scheduler.startTimer(this, sec * 1000L)
                    if (i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)) finish()
                }
            }
            "android.intent.action.SHOW_TIMERS" -> tab = 3
            else -> if (i.hasExtra("tab")) tab = i.getIntExtra("tab", 0)
        }
    }
}

@Composable
fun App(tab: Int, setTab: (Int) -> Unit, incoming: Alarm?, consumed: () -> Unit, look: Int, setLook: (Int) -> Unit) {
    val c = LocalContext.current
    var alarms by remember { mutableStateOf(Store.alarms(c)) }
    var editing by remember { mutableStateOf<Alarm?>(null) }
    var settings by remember { mutableStateOf(false) }
    var appInfo by remember { mutableStateOf(false) }
    LaunchedEffect(incoming) { if (incoming != null) { editing = incoming; consumed() } }

    Box(Modifier.fillMaxSize().background(L.bg)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> WorldScreen()
                    1 -> AlarmsScreen(alarms, onEdit = { editing = it }, onAdd = { editing = Alarm(Store.newId(c), 7, 0) },
                        onToggle = { a, on -> Store.upsert(c, a.copy(enabled = on, snoozeUntil = 0)); alarms = Store.alarms(c)
                            if (on) Store.alarms(c).firstOrNull { it.id == a.id }?.next()?.let { Toast.makeText(c, untilText(it).replaceFirstChar { ch -> ch.uppercase() }, Toast.LENGTH_SHORT).show() } },
                        onSettings = { settings = true })
                    2 -> StopwatchScreen()
                    else -> TimerScreen()
                }
            }
            TabBar(tab, setTab)
        }
        editing?.let { e ->
            AlarmEditor(e, isNew = alarms.none { it.id == e.id }, onCancel = { editing = null },
                onDelete = { Store.saveAlarms(c, Store.alarms(c).filter { it.id != e.id }); alarms = Store.alarms(c); editing = null }) { a ->
                Store.upsert(c, a.copy(enabled = true, snoozeUntil = 0)); alarms = Store.alarms(c); editing = null
                a.copy(enabled = true, snoozeUntil = 0).next()?.let { Toast.makeText(c, untilText(it).replaceFirstChar { ch -> ch.uppercase() }, Toast.LENGTH_SHORT).show() }
            }
            BackHandler { editing = null }
        }
        if (settings) SettingsDialog(look, setLook, onAppInfo = { settings = false; appInfo = true }) { settings = false }
        if (appInfo) AppInfoScreen { appInfo = false }
    }
}

@Composable
fun TabBar(tab: Int, onTab: (Int) -> Unit) {
    val items = listOf(Line.GLOBE to "Dünya Saati", Line.ALARM to "Alarmlar", Line.STOPWATCH to "Kronometre", Line.TIMER to "Zamanlayıcı")
    val cam = rememberSiviCam()
    Column(Modifier.fillMaxWidth().background(L.card.copy(alpha = 0.96f))) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(L.line))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 4.dp).siviCam(cam, tab, L.orange, L.card.red < .5f)) {
            items.forEachIndexed { i, (icon, t) ->
                Column(Modifier.weight(1f).camYer(cam, i).clip(RoundedCornerShape(24.dp)).clickable { onTab(i) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    LineIcon(icon, if (i == tab) L.orange else L.muted, 24.dp)
                    Text(t, fontSize = 11.sp, color = if (i == tab) L.orange else L.muted, fontWeight = if (i == tab) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
fun Title(t: String, left: (@Composable () -> Unit)? = null, right: (@Composable () -> Unit)? = null) {
    IsimSeridi(t, "", 0xFFD97706, 0xFFFFB03A, Modifier.statusBarsPadding().then(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp))) { left?.invoke(); right?.invoke() }
}

@Composable
fun TextBtn(t: String, color: Color = L.orange, enabled: Boolean = true, onClick: () -> Unit) {
    if (LocalSerit.current) { Text(t, Modifier.clip(CircleShape).background(Color(0x5C0C1016)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 13.dp, vertical = 11.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1); return }
    Text(t, color = if (enabled) color else L.muted, fontSize = 17.sp,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp))
}

@Composable
fun IconBtn(icon: Line, color: Color = L.orange, onClick: () -> Unit) {
    if (LocalSerit.current) { SeritDugme(onClick) { LineIcon(icon, Color.White, 21.dp) }; return }
    Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(6.dp)) { LineIcon(icon, color, 24.dp) }
}

@Composable
fun Hr() = Box(Modifier.fillMaxWidth().height(0.5.dp).background(L.line))

// ---------- Dünya saati ----------

@Composable
fun WorldScreen() {
    val c = LocalContext.current
    var zones by remember { mutableStateOf(Store.zones(c)) }
    var edit by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = ZonedDateTime.now(); delay(1000L - System.currentTimeMillis() % 1000) } }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm") }

    LazyColumn(Modifier.fillMaxSize()) {
        item { Title("Dünya Saati", left = { TextBtn(if (edit) "Bitti" else "Düzenle") { edit = !edit } }, right = { IconBtn(Line.PLUS) { adding = true } }) }
        item {
            Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                AnalogFace(now.toLocalTime(), Modifier.size(220.dp))
            }
        }
        itemsIndexed(zones) { i, z ->
            val there = now.withZoneSameInstant(ZoneId.of(z))
            Column(Modifier.padding(horizontal = 18.dp)) {
                Hr()
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (edit) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(L.red).clickable {
                            zones = zones.filterIndexed { j, _ -> j != i }; Store.saveZones(c, zones)
                        }, contentAlignment = Alignment.Center) { Text("−", color = Color.White, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(offsetText(z, now), color = L.muted, fontSize = 14.sp)
                        Text(CITIES.firstOrNull { it.zone == z }?.name ?: z.substringAfterLast('/').replace('_', ' '), color = L.ink, fontSize = 24.sp)
                    }
                    if (edit) {
                        if (i > 0) TextBtn("↑") { zones = zones.toMutableList().also { l -> val t = l[i]; l[i] = l[i - 1]; l[i - 1] = t }; Store.saveZones(c, zones) }
                    } else Text(there.format(fmt), color = L.ink, fontSize = 50.sp, fontWeight = FontWeight.Light, style = tnum)
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    if (adding) CityPicker(onDismiss = { adding = false }) { z ->
        if (z !in zones) { zones = zones + z; Store.saveZones(c, zones) }
        adding = false
    }
}

@Composable
fun CityPicker(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val all = remember {
        val known = CITIES.map { it.name to it.zone }
        val more = ZoneId.getAvailableZoneIds().filter { it.contains('/') && !it.startsWith("Etc") && !it.startsWith("SystemV") }
            .map { it.substringAfterLast('/').replace('_', ' ') to it }
        (known + more).distinctBy { it.first.lowercase() }
    }
    val shown = all.filter { q.isBlank() || it.first.contains(q, ignoreCase = true) || it.second.contains(q, ignoreCase = true) }.take(80)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = L.card,
        title = { Text("Şehir seç", color = L.ink) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(L.sel).padding(10.dp)) {
                    if (q.isEmpty()) Text("Ara", color = L.muted)
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = L.ink, fontSize = 17.sp),
                        cursorBrush = SolidColor(L.orange), modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(shown) { (n, z) ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(z) }.padding(vertical = 10.dp)) {
                            Text(n, color = L.ink, fontSize = 17.sp)
                            Text(offsetText(z), color = L.muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextBtn("Vazgeç", onClick = onDismiss) }
    )
}

/** iOS saat kadranı: beyaz zemin, çentikler, rakamlar, turuncu saniye. */
@Composable
fun AnalogFace(t: LocalTime, modifier: Modifier) {
    val ink = L.ink; val face = if (L.dark) Color(0xFF1C1C1E) else Color.White; val orange = L.orange; val muted = L.muted
    val density = LocalDensity.current
    val paint = remember(ink, density) {
        android.graphics.Paint().apply {
            isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER
            textSize = with(density) { 18.sp.toPx() }; color = android.graphics.Color.argb((ink.alpha * 255).toInt(), (ink.red * 255).toInt(), (ink.green * 255).toInt(), (ink.blue * 255).toInt())
        }
    }
    Canvas(modifier) {
        val r = size.minDimension / 2; val cx = size.width / 2; val cy = size.height / 2
        drawCircle(face, r)
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0)
            val big = i % 5 == 0
            val r1 = r * 0.95f; val r2 = if (big) r * 0.86f else r * 0.91f
            drawLine(if (big) ink else muted, Offset(cx + r1 * sin(a).toFloat(), cy - r1 * cos(a).toFloat()),
                Offset(cx + r2 * sin(a).toFloat(), cy - r2 * cos(a).toFloat()), if (big) 3f else 1.5f, StrokeCap.Round)
        }
        for (n in 1..12) {
            val a = Math.toRadians(n * 30.0)
            val rr = r * 0.72f
            drawContext.canvas.nativeCanvas.drawText(n.toString(), cx + rr * sin(a).toFloat(), cy - rr * cos(a).toFloat() + paint.textSize / 3, paint)
        }
        val h = (t.hour % 12 + t.minute / 60f) * 30f
        val m = (t.minute + t.second / 60f) * 6f
        val s = t.second * 6f
        rotate(h, Offset(cx, cy)) { drawLine(ink, Offset(cx, cy), Offset(cx, cy - r * 0.5f), 9f, StrokeCap.Round) }
        rotate(m, Offset(cx, cy)) { drawLine(ink, Offset(cx, cy), Offset(cx, cy - r * 0.78f), 6f, StrokeCap.Round) }
        rotate(s, Offset(cx, cy)) { drawLine(orange, Offset(cx, cy + r * 0.15f), Offset(cx, cy - r * 0.85f), 2.5f, StrokeCap.Round) }
        drawCircle(ink, 7f, Offset(cx, cy)); drawCircle(orange, 4f, Offset(cx, cy))
    }
}

// ---------- Alarmlar ----------

@Composable
fun AlarmsScreen(alarms: List<Alarm>, onEdit: (Alarm) -> Unit, onAdd: () -> Unit, onToggle: (Alarm, Boolean) -> Unit, onSettings: () -> Unit) {
    val c = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val next = remember(alarms, tick) { alarms.mapNotNull { it.next() }.minOrNull() }
    val needFull = Build.VERSION.SDK_INT >= 34 && c.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == false
    val needExact = Build.VERSION.SDK_INT in 31..32 && c.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == false

    LazyColumn(Modifier.fillMaxSize()) {
        item { Title("Alarmlar", left = { TextBtn("Ayarlar", onClick = onSettings) }, right = { IconBtn(Line.PLUS, onClick = onAdd) }) }
        item {
            Text(next?.let { untilText(it).replaceFirstChar { ch -> ch.uppercase() } } ?: "Açık alarm yok",
                color = L.muted, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        }
        if (needFull || needExact) item {
            Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(L.card).clickable {
                val i = if (needFull) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${c.packageName}"))
                else Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}"))
                runCatching { c.startActivity(i) }
            }.padding(14.dp)) {
                Text("İzin gerekiyor", color = L.red, fontWeight = FontWeight.SemiBold)
                Text(if (needFull) "Alarmın kilit ekranında tam ekran açılması için izin ver." else "Alarmların tam vaktinde çalması için izin ver.",
                    color = L.ink, fontSize = 14.sp)
            }
        }
        if (!ShadeLink.enabled(c) && !c.getSharedPreferences("saat", Context.MODE_PRIVATE).getBoolean("hideLink", false)) item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(L.card).padding(14.dp)) {
                Text("Bildirim ekranındaki saati bağla", color = L.ink, fontWeight = FontWeight.SemiBold)
                Text("Xiaomi'nin bildirim ekranındaki saate dokununca bu uygulama, tarihe dokununca Takvim açılsın. Erişilebilirlik'te \"Saat kısayolu\"nu aç.",
                    color = L.muted, fontSize = 14.sp)
                Row(Modifier.padding(top = 6.dp)) {
                    TextBtn("Aç") { openLinkSettings(c) }
                    TextBtn("Gizle", color = L.muted) { c.getSharedPreferences("saat", Context.MODE_PRIVATE).edit().putBoolean("hideLink", true).apply(); tick++ }
                }
            }
        }
        item {
            var on by remember { mutableStateOf(Bedtime.on(c)) }
            var bed by remember { mutableIntStateOf(Bedtime.bed(c)) }
            var wake by remember { mutableIntStateOf(Bedtime.wake(c)) }
            fun pick(start: Int, done: (Int) -> Unit) = android.app.TimePickerDialog(c, { _, h, m -> done(h * 60 + m) }, start / 60, start % 60, true).show()
            fun save() = Bedtime.save(c, on, bed, wake, 15)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(L.card).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Uyku zamanı", color = L.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (on) "Yatmadan 15 dk önce hatırlatır · ${Bedtime.sleepText(c)} uyku" else "Kapalı", color = L.muted, fontSize = 13.sp)
                    }
                    Switch(on, { on = it; save() })
                }
                if (on) Row(Modifier.padding(top = 10.dp)) {
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { pick(bed) { bed = it; save() } }.padding(6.dp)) {
                        Text("Yatma", color = L.muted, fontSize = 12.sp); Text(Bedtime.hm(bed), color = L.ink, fontSize = 24.sp)
                    }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { pick(wake) { wake = it; save() } }.padding(6.dp)) {
                        Text("Uyanma", color = L.muted, fontSize = 12.sp); Text(Bedtime.hm(wake), color = L.ink, fontSize = 24.sp)
                    }
                }
            }
        }
        if (alarms.isEmpty()) item {
            Text("Alarm yok. + ile ekle.", color = L.muted, fontSize = 17.sp, modifier = Modifier.padding(18.dp))
        }
        items(alarms, key = { it.id }) { a ->
            Column(Modifier.padding(start = 18.dp)) {
                Hr()
                Row(Modifier.fillMaxWidth().clickable { onEdit(a) }.padding(end = 18.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val col = if (a.enabled) L.ink else L.muted
                        Text(a.timeText, color = col, fontSize = 56.sp, fontWeight = FontWeight.Light, style = tnum)
                        Text(a.subtitle + if (a.snoozeUntil > System.currentTimeMillis()) " · ertelendi" else "", color = col, fontSize = 15.sp)
                    }
                    Switch(a.enabled, { onToggle(a, it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = L.green, checkedThumbColor = Color.White,
                            uncheckedTrackColor = L.gray, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent))
                }
            }
        }
        item {
            Text("İpucu: Xiaomi'de alarmların kaçmaması için Ayarlar > Uygulamalar > Saat'te \"Otomatik başlatma\"yı aç ve pil kısıtlamasını kaldır.",
                color = L.muted, fontSize = 12.sp, modifier = Modifier.padding(18.dp))
        }
    }
}

/** iOS benzeri kaydırmalı seçici (sonsuz döner). */
@Composable
fun Wheel(count: Int, value: Int, width: Dp, label: (Int) -> String, onChange: (Int) -> Unit) {
    val itemH = 44.dp
    val loops = 400
    val state = rememberLazyListState(count * (loops / 2) + value - 2)
    val px = with(LocalDensity.current) { itemH.toPx() }
    val center by remember { derivedStateOf { state.firstVisibleItemIndex + (if (state.firstVisibleItemScrollOffset > px / 2) 1 else 0) + 2 } }
    LaunchedEffect(state.isScrollInProgress) {
        if (!state.isScrollInProgress) {
            val target = center - 2
            if (state.firstVisibleItemScrollOffset != 0 || state.firstVisibleItemIndex != target) state.animateScrollToItem(target)
            onChange(center % count)
        }
    }
    Box(Modifier.width(width).height(itemH * 5)) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            items(count * loops) { i ->
                val sel = i == center
                Box(Modifier.fillMaxWidth().height(itemH), contentAlignment = Alignment.Center) {
                    Text(label(i % count), color = if (sel) L.ink else L.muted, fontSize = if (sel) 24.sp else 20.sp, style = tnum)
                }
            }
        }
    }
}

@Composable
fun WheelFrame(content: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp)).background(L.sel))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, content = content)
    }
}

fun soundName(c: Context, s: String): String =
    if (s.isBlank()) "Varsayılan" else runCatching { RingtoneManager.getRingtone(c, Uri.parse(s))?.getTitle(c) }.getOrNull() ?: "Seçilen ses"

@Composable
fun SoundRow(sound: String, onPick: (String) -> Unit) {
    val c = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        @Suppress("DEPRECATION")
        val u = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (u != null) onPick(u.toString())
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            onPick(u.toString())
        }
    }
    var menu by remember { mutableStateOf(false) }
    val name = if (sound.startsWith("content://") && !sound.contains("media/internal") && !sound.contains("media/external/audio/media"))
        runCatching { c.contentResolver.query(Uri.parse(sound), null, null, null, null)?.use { cur ->
            if (cur.moveToFirst()) cur.getString(cur.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)) else null } }.getOrNull()
            ?: soundName(c, sound)
    else soundName(c, sound)
    Box {
        Row(Modifier.fillMaxWidth().clickable { menu = true }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ses", color = L.ink, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text("$name ›", color = L.muted, fontSize = 17.sp, maxLines = 1)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("Zil sesleri") }, {
                menu = false
                picker.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, sound.takeIf { it.isNotBlank() }?.let(Uri::parse)))
            })
            DropdownMenuItem({ Text("Müzik dosyası seç") }, { menu = false; file.launch(arrayOf("audio/*")) })
            DropdownMenuItem({ Text("Varsayılan") }, { menu = false; onPick("") })
        }
    }
}

@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(L.card), content = content)
}

@Composable
fun SwitchRow(t: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = L.ink, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Switch(v, onChange, colors = SwitchDefaults.colors(checkedTrackColor = L.green, checkedThumbColor = Color.White,
            uncheckedTrackColor = L.gray, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent))
    }
}

@Composable
fun AlarmEditor(orig: Alarm, isNew: Boolean, onCancel: () -> Unit, onDelete: () -> Unit, onSave: (Alarm) -> Unit) {
    var a by remember(orig.id) { mutableStateOf(orig) }
    Column(Modifier.fillMaxSize().background(if (L.dark) Color(0xFF0E0E10) else L.bg).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextBtn("Vazgeç", onClick = onCancel)
            Text(if (isNew) "Alarm Ekle" else "Alarmı Düzenle", color = L.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("Kaydet", color = L.orange, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSave(a) }.padding(6.dp))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            WheelFrame {
                Wheel(24, orig.hour, 90.dp, { "%02d".format(it) }) { a = a.copy(hour = it) }
                Text(":", color = L.ink, fontSize = 24.sp)
                Wheel(60, orig.minute, 90.dp, { "%02d".format(it) }) { a = a.copy(minute = it) }
            }
            Text("Tekrarla", color = L.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, top = 16.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                (1..7).forEach { d ->
                    val on = d in a.days
                    Box(Modifier.size(42.dp).clip(CircleShape).background(if (on) L.orange else L.card)
                        .clickable { a = a.copy(days = if (on) a.days - d else a.days + d) }, contentAlignment = Alignment.Center) {
                        Text(shortDay(d).take(2), color = if (on) Color.Black else L.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp)) {
                listOf("Her gün" to (1..7).toSet(), "Hafta içi" to (1..5).toSet(), "Hafta sonu" to setOf(6, 7), "Bir kez" to emptySet<Int>()).forEach { (t, s) ->
                    Text(t, color = if (a.days == s) L.orange else L.muted, fontSize = 14.sp,
                        modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).clickable { a = a.copy(days = s) }.padding(horizontal = 8.dp, vertical = 6.dp))
                }
            }
            Group {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Etiket", color = L.ink, fontSize = 17.sp)
                    Spacer(Modifier.width(16.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        if (a.label.isEmpty()) Text("Alarm", color = L.muted, fontSize = 17.sp)
                        BasicTextField(a.label, { a = a.copy(label = it.take(40)) }, singleLine = true,
                            textStyle = TextStyle(color = L.muted, fontSize = 17.sp, textAlign = TextAlign.End),
                            cursorBrush = SolidColor(L.orange), modifier = Modifier.fillMaxWidth())
                    }
                }
                Hr()
                SoundRow(a.sound) { a = a.copy(sound = it) }
                Hr()
                SwitchRow("Titreşim", a.vibrate) { a = a.copy(vibrate = it) }
                Hr()
                SwitchRow("Ertele", a.snooze) { a = a.copy(snooze = it) }
                if (a.snooze) Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    listOf(5, 9, 10, 15, 20).forEach { m ->
                        Text("$m dk", color = if (a.snoozeMin == m) L.orange else L.muted, fontSize = 14.sp,
                            modifier = Modifier.padding(end = 4.dp).clip(RoundedCornerShape(50)).clickable { a = a.copy(snoozeMin = m) }.padding(horizontal = 8.dp, vertical = 6.dp))
                    }
                }
            }
            if (!isNew) Group {
                Text("Alarmı Sil", color = L.red, fontSize = 17.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onDelete).padding(14.dp))
            }
        }
    }
}

@Composable
fun SettingsDialog(look: Int, setLook: (Int) -> Unit, onAppInfo: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalContext.current
    var cresc by remember { mutableStateOf(Store.crescendo(c)) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = L.card,
        title = { Text("Ayarlar", color = L.ink) },
        text = {
            Column {
                Text("Görünüm", color = L.muted, fontSize = 13.sp)
                Row { listOf(0 to "Sistem", 1 to "Açık", 2 to "Koyu").forEach { (v, t) ->
                    Text(t, color = if (look == v) L.orange else L.ink, fontSize = 16.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { setLook(v) }.padding(horizontal = 10.dp, vertical = 8.dp))
                } }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sesi yavaşça yükselt", color = L.ink, modifier = Modifier.weight(1f))
                    Switch(cresc, { cresc = it; Store.setCrescendo(c, it) })
                }
                Spacer(Modifier.height(8.dp))
                Text(if (ShadeLink.enabled(c)) "Bildirim ekranı saati bağlı ✓" else "Bildirim ekranındaki saati bu uygulamaya bağla", color = L.orange, fontSize = 15.sp,
                    modifier = Modifier.clickable { openLinkSettings(c) }.padding(vertical = 8.dp))
                Text("Xiaomi izinleri (otomatik başlatma, kilit ekranında göster, pil)", color = L.orange, fontSize = 15.sp,
                    modifier = Modifier.clickable {
                        runCatching { c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))) }
                    }.padding(vertical = 8.dp))
                Text("Uygulama bilgisi", color = L.orange, fontSize = 15.sp,
                    modifier = Modifier.clickable { onAppInfo() }.padding(vertical = 8.dp))
                Text("Saat uygulamasını varsayılan yapmak için Xiaomi'nin Saat'ini devre dışı bırakabilirsin; diğer uygulamalar alarm kurarken bunu seçer.",
                    color = L.muted, fontSize = 12.sp)
            }
        },
        confirmButton = { TextBtn("Tamam", onClick = onDismiss) }
    )
}

// ---------- Kronometre ----------

@Composable
fun RoundBtn(t: String, bg: Color, fg: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(86.dp).clip(CircleShape).background(bg.copy(alpha = if (enabled) 1f else 0.5f)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(80.dp).clip(CircleShape).background(L.bg).padding(3.dp).clip(CircleShape).background(bg.copy(alpha = if (enabled) 1f else 0.5f)),
            contentAlignment = Alignment.Center) {
            Text(t, color = fg.copy(alpha = if (enabled) 1f else 0.6f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun StopwatchScreen() {
    val c = LocalContext.current
    var w by remember { mutableStateOf(Store.watch(c)) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(w.running) { while (w.running) { withFrameMillis { }; now = SystemClock.elapsedRealtime() } }
    fun save(n: Store.Watch) { w = n; Store.saveWatch(c, n); now = SystemClock.elapsedRealtime() }
    val total = w.elapsed(now)
    val lapDur = w.laps.mapIndexed { i, t -> t - (if (i == 0) 0 else w.laps[i - 1]) }
    val best = if (lapDur.size >= 2) lapDur.min() else -1L
    val worst = if (lapDur.size >= 2) lapDur.max() else -1L

    Column(Modifier.fillMaxSize()) {
        Title("Kronometre")
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Text(fmtWatch(total), color = L.ink, fontSize = 80.sp, fontWeight = FontWeight.Thin, style = tnum, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (w.running) RoundBtn("Tur", L.gray, L.ink) { save(w.copy(laps = w.laps + total)) }
            else RoundBtn("Sıfırla", L.gray, L.ink, enabled = total > 0) { save(Store.Watch(0, 0, emptyList())) }
            if (w.running) RoundBtn("Durdur", L.red.copy(alpha = 0.3f), L.red) {
                val t = SystemClock.elapsedRealtime(); save(Store.Watch(0, w.acc + (t - w.startedAt), w.laps))
            } else RoundBtn("Başlat", L.green.copy(alpha = 0.3f), L.green) { save(w.copy(startedAt = SystemClock.elapsedRealtime())) }
        }
        LazyColumn(Modifier.weight(1.1f).padding(horizontal = 18.dp)) {
            if (total > 0) item {
                Hr()
                LapRow("Tur ${w.laps.size + 1}", total - (w.laps.lastOrNull() ?: 0), L.ink)
            }
            items(lapDur.size) { k ->
                val i = lapDur.size - 1 - k
                Hr()
                LapRow("Tur ${i + 1}", lapDur[i], when (lapDur[i]) { best -> L.green; worst -> L.red; else -> L.ink })
            }
        }
    }
}

@Composable
fun LapRow(name: String, ms: Long, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(name, color = color, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Text(fmtWatch(ms), color = color, fontSize = 17.sp, style = tnum)
    }
}

// ---------- Zamanlayıcı ----------

@Composable
fun TimerScreen() {
    val c = LocalContext.current
    var t by remember { mutableStateOf(Store.timer(c)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { t = Store.timer(c); now = System.currentTimeMillis(); delay(200) } }
    val last = remember { Store.lastTimer(c) }
    var h by remember { mutableIntStateOf((last / 3600000).toInt()) }
    var m by remember { mutableIntStateOf(((last / 60000) % 60).toInt()) }
    var s by remember { mutableIntStateOf(((last / 1000) % 60).toInt()) }
    var sound by remember { mutableStateOf(t.sound) }
    val setMs = (h * 3600L + m * 60L + s) * 1000L

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Title("Zamanlayıcı")
        Spacer(Modifier.height(12.dp))
        if (!t.active) {
            WheelFrame {
                Wheel(24, h, 70.dp, { "$it" }) { h = it }; Text("sa", color = L.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Wheel(60, m, 70.dp, { "$it" }) { m = it }; Text("dk", color = L.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Wheel(60, s, 70.dp, { "$it" }) { s = it }; Text("sn", color = L.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            val rem = t.remaining(now)
            val frac = if (t.total > 0) rem.toFloat() / t.total else 0f
            val orange = L.orange; val track = L.gray
            Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(280.dp)) {
                    val sw = 14.dp.toPx()
                    drawArc(track, 0f, 360f, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = Stroke(sw))
                    drawArc(orange, -90f, 360f * frac, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(fmtTimer(rem), color = L.ink, fontSize = 64.sp, fontWeight = FontWeight.Thin, style = tnum)
                    if (t.running) Text("🔔 " + java.time.Instant.ofEpochMilli(t.endAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")),
                        color = L.muted, fontSize = 17.sp)
                    else Text("Duraklatıldı", color = L.muted, fontSize = 17.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            RoundBtn("İptal", L.gray, L.ink, enabled = t.active) { Scheduler.cancelTimer(c); t = Store.timer(c) }
            when {
                t.running -> RoundBtn("Duraklat", L.orange.copy(alpha = 0.3f), L.orange) { Scheduler.pauseTimer(c); t = Store.timer(c) }
                t.paused > 0 -> RoundBtn("Devam", L.green.copy(alpha = 0.3f), L.green) { Scheduler.resumeTimer(c); t = Store.timer(c) }
                else -> RoundBtn("Başlat", L.green.copy(alpha = 0.3f), L.green, enabled = setMs > 0) {
                    Scheduler.startTimer(c, setMs, sound); t = Store.timer(c)
                }
            }
        }
        if (!t.active) {
            Text("Hızlı", color = L.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, top = 8.dp))
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                listOf(1, 3, 5, 10, 15, 30, 60).forEach { mins ->
                    Box(Modifier.padding(end = 6.dp).clip(RoundedCornerShape(50)).background(L.card)
                        .clickable { Scheduler.startTimer(c, mins * 60_000L, sound); t = Store.timer(c) }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(if (mins == 60) "1 sa" else "$mins dk", color = L.ink, fontSize = 13.sp)
                    }
                }
            }
            Group { SoundRow(sound) { sound = it; Store.saveTimer(c, t.copy(sound = it)) } }
        }
        Spacer(Modifier.height(30.dp))
    }
}

/** Erişilebilirlik ayarlarını açar (Saat kısayolu servisi için). */
fun openLinkSettings(c: Context) {
    Toast.makeText(c, "\"Yüklü uygulamalar\" > \"Saat kısayolu\"nu aç", Toast.LENGTH_LONG).show()
    runCatching { c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
