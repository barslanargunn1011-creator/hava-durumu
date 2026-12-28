package com.barslan.takvim

import androidx.compose.foundation.combinedClickable

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import java.time.DayOfWeek
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.concurrent.Executors

private val RED = Color(0xFFFF3B30)
private val MUT get() = if (Look.dark) Color(0xFF9298A5) else Color(0xFF7B808C)
private val KART get() = if (Look.dark) Color(0xFF17181D) else Color.White
private val CIZGI get() = if (Look.dark) Color(0xFF26282F) else Color(0xFFE9EBF0)
private val SYNC = Executors.newSingleThreadExecutor()

class MainActivity : ComponentActivity() {
    private var open by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(applicationContext)
        CalendarIcon.sync(applicationContext)
        CalendarIcon.schedule(applicationContext)
        val crash = CrashLog.take(this)
        enableEdgeToEdge()
        open = intent?.getStringExtra("open")
        Ticker.scheduleTick(applicationContext)
        SyncJob.schedule(applicationContext)
        Alerts.channels(applicationContext)
        setContent {
            Themed(RED) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    App(open, crash)
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        open = intent.getStringExtra("open")
    }
}

private enum class Tab(val title: String) { Month("Ay"), Week("Hafta"), Day("Gün"), Matches("Maçlar"), Settings("Ayarlar") }

@Composable
private fun App(openTarget: String?, crash: String?) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.Month) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editing by remember { mutableStateOf<Event?>(null) }
    var creating by remember { mutableStateOf(false) }
    var crashShown by remember { mutableStateOf(crash) }
    var sheetDay by remember { mutableStateOf<LocalDate?>(null) }
    var look by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    val version = Changes.version

    LaunchedEffect(openTarget) {
        when {
            openTarget == null -> {}
            openTarget.startsWith("day/") -> { runCatching { selected = LocalDate.parse(openTarget.removePrefix("day/")) }; tab = Tab.Day }
            openTarget == "month" -> tab = Tab.Month
            openTarget == "matches" -> tab = Tab.Matches
        }
    }
    // Açılışta fikstürü bir kez çek
    LaunchedEffect(Unit) {
        val since = System.currentTimeMillis() - Store.long(context, "synced")
        // Uygulama güncellendiyse de bir kez çek
        val build = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        if (since > 6 * 3600_000L || build > Store.long(context, "synced") || since > 20 * 60_000L && Agenda.scoreMissing(context)) {
            SYNC.execute { Fixtures.sync(context); Changes.notify(context) }
        }
    }

    crashShown?.let { text ->
        AlertDialog(
            onDismissRequest = { crashShown = null },
            title = { Text("Uygulama son açılışta kapandı") },
            text = { Text(text.take(900), fontSize = 11.sp) },
            confirmButton = { TextButton(onClick = { crashShown = null }) { Text("Tamam") } }
        )
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(if (Look.dark) Color(0xFF0B0B0E) else Color(0xFFF4F5F8)))
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.fillMaxSize().padding(bottom = 86.dp)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + scaleIn(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.95f)) togetherWith
                            fadeOut(spring(stiffness = Spring.StiffnessMedium))
                    }, label = "sekme"
                ) { t ->
                    key(version) {
                        when (t) {
                            Tab.Month -> MonthScreen(month, selected, onMonth = { month = it }, onPick = { if (selected == it) sheetDay = it else selected = it }, onEdit = { editing = it }, onLook = { look = true }, onSearch = { searching = true })
                            Tab.Week -> WeekScreen(selected, onPrev = { selected = selected.minusWeeks(1) }, onNext = { selected = selected.plusWeeks(1) },
                                onPick = { selected = it; sheetDay = it }, onEdit = { editing = it })
                            Tab.Day -> DayScreen(selected, onPrev = { selected = selected.minusDays(1) }, onNext = { selected = selected.plusDays(1) },
                                onEdit = { editing = it })
                            Tab.Matches -> MatchesScreen()
                            Tab.Settings -> SettingsScreen { look = true }
                        }
                    }
                }
            }
            // Kayan "Bugün" düğmesi: başka bir aya/güne gidince belirir
            val away = (tab == Tab.Month && month != YearMonth.now()) || ((tab == Tab.Day || tab == Tab.Week) && selected != LocalDate.now())
            AnimatedVisibility(away, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp),
                enter = fadeIn() + scaleIn(spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), initialScale = 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 0.7f)) {
                Text("Bugün", Modifier.glass(RoundedCornerShape(22.dp), elevation = 12.dp, strong = true)
                    .clickable { month = YearMonth.now(); selected = LocalDate.now() }.padding(horizontal = 20.dp, vertical = 10.dp),
                    color = Look.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            if (tab == Tab.Month || tab == Tab.Week || tab == Tab.Day) Box(
                Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 96.dp).size(58.dp)
                    .shadow(10.dp, RoundedCornerShape(21.dp)).clip(RoundedCornerShape(21.dp)).background(if (Look.dark) Color.White else Color(0xFF15151C)).clickable { creating = true },
                contentAlignment = Alignment.Center
            ) { LineIcon(Line.PLUS, if (Look.dark) Color(0xFF15151C) else Color.White, 28.dp) }
            // Yüzen cam alt kapsül
            val cam = rememberSiviCam()
            Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth()
                .glass(RoundedCornerShape(32.dp), elevation = 14.dp).padding(5.dp).siviCam(cam, tab.ordinal, Look.ink, Look.dark)) {
                Tab.values().forEach { t ->
                    val on = tab == t
                    Column(Modifier.weight(1f).camYer(cam, t.ordinal).clip(RoundedCornerShape(28.dp)).clickable { tab = t }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        CubukIkon(t.ordinal, if (on) Look.ink else MUT, if (on) RED else MUT, 27.dp)
                        Text(t.title, Modifier.padding(top = 2.dp), fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            color = if (on) Look.ink else MUT)
                    }
                }
            }
        }
    }

    sheetDay?.let { d ->
        DaySheet(d,
            onDismiss = { sheetDay = null },
            onEdit = { editing = it; sheetDay = null },
            onAdd = { selected = d; creating = true; sheetDay = null })
    }
    if (look) LookDialog { look = false }
    if (searching) SearchDialog(onDismiss = { searching = false }, onEdit = { editing = it; searching = false })

    if (creating || editing != null) {
        EventDialog(
            existing = editing,
            initialDay = selected,
            onDismiss = { creating = false; editing = null },
        )
    }
}

/** Üstteki sade şerit: ad, kısa özet ve bugünün yaprağı. */
@Composable
private fun Serit(ad: String, alt: String, m: Modifier = Modifier, dugme: @Composable RowScope.() -> Unit = {}) = Box(m.padding(top = 8.dp).fillMaxWidth().height(76.dp).clip(RoundedCornerShape(26.dp)).background(KART).border(1.dp, CIZGI, RoundedCornerShape(26.dp))) {
    val g = LocalDate.now(); var en by remember { mutableIntStateOf(0) }; val bosluk = with(androidx.compose.ui.platform.LocalDensity.current) { en.toDp() }.let { if (it > 14.dp) it + 6.dp else 0.dp }; val k = if (bosluk > 0.dp) .82f else 1f
    Column(Modifier.align(Alignment.TopEnd).wrapContentSize(Alignment.TopEnd, unbounded = true).offset(6.dp - bosluk, (-2).dp).graphicsLayer(rotationZ = -10f, scaleX = k, scaleY = k).size(94.dp, 100.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).border(1.dp, Color(0x1F000000), RoundedCornerShape(22.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(monthName(g.monthValue).uppercase(TR), Modifier.fillMaxWidth().background(RED).padding(top = 6.dp, bottom = 5.dp), color = Color.White, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 1)
        Text("${g.dayOfMonth}", color = Color(0xFF15151C), fontSize = 42.sp, lineHeight = 54.sp, fontWeight = FontWeight.Bold)
    }
    Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = if (bosluk > 0.dp) bosluk + 88.dp else 106.dp)) {
        Text(ad, color = Look.ink, fontSize = if (ad.length > 14) 19.sp else 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (alt.isNotEmpty()) Text(alt, color = MUT, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Row(Modifier.align(Alignment.CenterEnd).onSizeChanged { en = it.width }.padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = dugme)
}
@Composable
private fun SeritDugme(i: Line, tik: () -> Unit) = Box(Modifier.size(42.dp).clip(CircleShape).background(Look.ink.copy(alpha = .08f)).clickable(onClick = tik), contentAlignment = Alignment.Center) { LineIcon(i, Look.ink, 20.dp) }
@Composable
private fun Ok(i: Line, tik: () -> Unit) = Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = tik), contentAlignment = Alignment.Center) { LineIcon(i, MUT, 18.dp) }

/** Bir etkinlik satırı: solda ince çizgi ya da maçta kulüp logosu, sağda ayrıntı. */
@Composable
private fun EtkinlikSatiri(item: DayItem, logo: androidx.compose.ui.graphics.ImageBitmap, onEdit: (Event) -> Unit) = Row(
    Modifier.fillMaxWidth().copyOnTap(enabled = item.event != null, text = listOf(item.title, item.subtitle).filter { it.isNotBlank() }.joinToString("\n")) { item.event?.let(onEdit) }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    if (item.match != null) Image(logo, null, Modifier.size(46.dp)) else Box(Modifier.size(4.dp, 32.dp).background(if (item.holiday) RED else MUT.copy(alpha = .6f), RoundedCornerShape(2.dp)))
    Column(Modifier.weight(1f).padding(start = 12.dp)) {
        Text(item.title, color = Look.ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (item.subtitle.isNotBlank()) Text(item.subtitle, color = MUT, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
@Composable
private fun EtkinlikKarti(l: List<DayItem>, logo: androidx.compose.ui.graphics.ImageBitmap, onEdit: (Event) -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(KART)) {
    if (l.isEmpty()) Text("Etkinlik yok", Modifier.padding(16.dp), color = MUT, fontSize = 14.sp)
    l.forEachIndexed { i, x -> if (i > 0) Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(CIZGI)); EtkinlikSatiri(x, logo, onEdit) }
}

@Composable
private fun MonthScreen(month: YearMonth, selected: LocalDate, onMonth: (YearMonth) -> Unit, onPick: (LocalDate) -> Unit, onEdit: (Event) -> Unit, onLook: () -> Unit, onSearch: () -> Unit) {
    val context = LocalContext.current; val logo = remember(Look.dark) { Fixtures.logo(context, 160, Look.dark).asImageBitmap() }; val today = LocalDate.now(); var drag by remember { mutableFloatStateOf(0f) }
    val bugun = remember(Changes.version) { Agenda.items(context, today).size }; val gun = remember(selected, Changes.version) { Agenda.items(context, selected) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Serit("${monthName(month.monthValue)} ${month.year}", if (bugun == 0) "Bugün etkinlik yok" else "Bugün $bugun etkinlik") { SeritDugme(Line.SEARCH, onSearch); SeritDugme(Line.CONTRAST, onLook) }
        Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(KART).pointerInput(month) {
            detectHorizontalDragGestures(onDragEnd = { if (drag < -120f) onMonth(month.plusMonths(1)) else if (drag > 120f) onMonth(month.minusMonths(1)); drag = 0f }, onDragCancel = { drag = 0f }) { _, d -> drag += d }
        }.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Ok(Line.BACK) { onMonth(month.minusMonths(1)) }
                Text("${selected.dayOfMonth} ${monthName(selected.monthValue)} ${dayName(selected.dayOfWeek)}", Modifier.weight(1f), color = MUT, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
                Ok(Line.NEXT) { onMonth(month.plusMonths(1)) }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) { for (d in listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")) Text(d, Modifier.weight(1f), textAlign = TextAlign.Center, color = MUT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
            AnimatedContent(month, transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { it * dir } + fadeIn()) togetherWith (slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { -it * dir / 3 } + fadeOut())
            }, label = "ay") { ay ->
                val start = gridStart(ay.atDay(1))
                Column(Modifier.fillMaxWidth()) {
                    for (w in 0 until weeksIn(ay.atDay(1))) Row(Modifier.fillMaxWidth().height(60.dp)) {
                        for (d in 0 until 7) {
                            val day = start.plusDays((w * 7 + d).toLong()); val icinde = YearMonth.from(day) == ay
                            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).clickable(enabled = icinde) { onPick(day) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                if (icinde) {
                                    val l = remember(day, Changes.version) { Agenda.items(context, day) }; val mac = l.any { it.match != null }; val secili = day == selected
                                    // Maç günü: büyük logo, altında günün sayısı
                                    if (mac) { Image(logo, null, Modifier.size(38.dp))
                                        Text("${day.dayOfMonth}", Modifier.clip(CircleShape).background(if (day == today) RED else if (secili) Look.ink else Color.Transparent).padding(horizontal = 7.dp), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = if (day == today) Color.White else if (secili) KART else Look.ink) }
                                    else Box(Modifier.size(34.dp).clip(CircleShape).background(if (day == today) RED else Color.Transparent).border(if (secili && day != today) 1.5.dp else 0.dp, if (secili && day != today) Look.ink else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                                        Text("${day.dayOfMonth}", fontSize = 16.sp, fontWeight = if (day == today || secili) FontWeight.Bold else FontWeight.Medium, color = if (day == today) Color.White else if (l.any { it.holiday }) RED else if (d >= 5) MUT else Look.ink)
                                    }
                                    if (!mac) Row(Modifier.padding(top = 3.dp).height(13.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(l.size.coerceAtMost(3)) { Box(Modifier.size(5.dp).clip(CircleShape).background(MUT.copy(alpha = .75f))) } }
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(if (selected == today) "Bugün" else "${selected.dayOfMonth} ${monthName(selected.monthValue)} ${dayName(selected.dayOfWeek)}", Modifier.padding(start = 6.dp, top = 16.dp, bottom = 8.dp), color = Look.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        EtkinlikKarti(gun, logo, onEdit); Spacer(Modifier.height(86.dp))
    }
}

@Composable
private fun DayScreen(day: LocalDate, onPrev: () -> Unit, onNext: () -> Unit, onEdit: (Event) -> Unit) {
    val context = LocalContext.current; val items = remember(day, Changes.version) { Agenda.items(context, day) }; val logo = remember(Look.dark) { Fixtures.logo(context, 160, Look.dark).asImageBitmap() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Serit(if (day == LocalDate.now()) "Bugün" else dayName(day.dayOfWeek), "${day.dayOfMonth} ${monthName(day.monthValue)} ${day.year}") { SeritDugme(Line.BACK, onPrev); SeritDugme(Line.NEXT, onNext) }
        Spacer(Modifier.height(12.dp)); EtkinlikKarti(items, logo, onEdit); Spacer(Modifier.height(86.dp))
    }
}

/** Haftalık görünüm: üstte yedi gün, altında dolu günlerin etkinlikleri. */
@Composable
private fun WeekScreen(anchor: LocalDate, onPrev: () -> Unit, onNext: () -> Unit, onPick: (LocalDate) -> Unit, onEdit: (Event) -> Unit) {
    val context = LocalContext.current; val pzt = anchor.with(DayOfWeek.MONDAY); val paz = pzt.plusDays(6); val bugun = LocalDate.now(); val logo = remember(Look.dark) { Fixtures.logo(context, 160, Look.dark).asImageBitmap() }
    val gunler = remember(pzt, Changes.version) { (0L..6L).map { pzt.plusDays(it).let { d -> d to Agenda.items(context, d) } } }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Serit(if (bugun in pzt..paz) "Bu hafta" else "Hafta", "${pzt.dayOfMonth} ${monthName(pzt.monthValue)} - ${paz.dayOfMonth} ${monthName(paz.monthValue)}") { SeritDugme(Line.BACK, onPrev); SeritDugme(Line.NEXT, onNext) }
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(KART).padding(6.dp)) {
            gunler.forEachIndexed { i, (d, l) -> val on = d == bugun
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) RED else Color.Transparent).clickable { onPick(d) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")[i], color = if (on) Color(0xD9FFFFFF) else MUT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("${d.dayOfMonth}", color = if (on) Color.White else Look.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (l.any { it.match != null }) Image(logo, null, Modifier.padding(top = 2.dp).size(28.dp)) else Box(Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(if (l.isEmpty()) Color.Transparent else if (on) Color.White else MUT))
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 100.dp)) {
            val dolu = gunler.filter { it.second.isNotEmpty() }
            if (dolu.isEmpty()) item { Text("Bu hafta etkinlik yok", Modifier.padding(6.dp, 18.dp), color = MUT) }
            items(dolu) { (d, l) -> Text((if (d == bugun) "Bugün, " else "") + "${d.dayOfMonth} ${monthName(d.monthValue)}" + if (d == bugun) "" else " ${dayName(d.dayOfWeek)}", Modifier.padding(start = 6.dp, top = 14.dp, bottom = 8.dp), color = Look.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold); EtkinlikKarti(l, logo, onEdit) }
        }
    }
}

/** Etkinlik arama: başlık ya da konumda geçen etkinlikleri listeler, dokununca düzenlenir. */
@Composable
private fun SearchDialog(onDismiss: () -> Unit, onEdit: (Event) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val all = remember { Store.events(context).sortedBy { it.start } }
    val hits = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) emptyList() else all.filter { it.title.contains(q, ignoreCase = true) || it.location.contains(q, ignoreCase = true) }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), strong = true).padding(16.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Başlık veya konum") }, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            when {
                query.isBlank() -> Text("Aramak için yaz.", color = MUT, fontSize = 13.sp)
                hits.isEmpty() -> Text("Eşleşen etkinlik yok.", color = MUT, fontSize = 13.sp)
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(hits) { e ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onEdit(e) }.padding(vertical = 10.dp, horizontal = 8.dp)) {
                            Text(e.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val d = e.startDate
                            Text(
                                "${d.dayOfMonth} ${monthName(d.monthValue)} ${d.year}" + if (e.location.isNotBlank()) " · ${e.location}" else "",
                                color = MUT, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

// Odak süresi ve çalışma dışı, ayrı bir veri alanı yerine başlığın başındaki simgeyle tutulur
private const val FOCUS_PREFIX = "🎯 "
private const val OOO_PREFIX = "⛔ "
private fun kindOfTitle(t: String?): Int = when {
    t?.startsWith(FOCUS_PREFIX) == true -> 1
    t?.startsWith(OOO_PREFIX) == true -> 2
    else -> 0
}
private fun plainTitle(t: String): String = t.removePrefix(FOCUS_PREFIX).removePrefix(OOO_PREFIX)

@Composable
private fun EventDialog(existing: Event?, initialDay: LocalDate, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(plainTitle(existing?.title ?: "")) }
    var location by remember { mutableStateOf(existing?.location ?: "") }
    var day by remember { mutableStateOf(existing?.startDate?.toString() ?: initialDay.toString()) }
    var startH by remember { mutableStateOf(existing?.let { java.time.Instant.ofEpochMilli(it.start).atZone(zone).hour.toString() } ?: "9") }
    var endH by remember { mutableStateOf(existing?.let { java.time.Instant.ofEpochMilli(it.end).atZone(zone).hour.toString() } ?: "10") }
    var allDay by remember { mutableStateOf(existing?.allDay ?: false) }
    var color by remember { mutableIntStateOf(existing?.color ?: 4) }
    var repeat by remember { mutableIntStateOf(existing?.repeat ?: 0) }
    var alert by remember { mutableIntStateOf(existing?.alert ?: 15) }
    var kind by remember { mutableIntStateOf(kindOfTitle(existing?.title)) }
    var alertPick by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Yeni Etkinlik" else "Etkinlik") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Başlık") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(location, { location = it }, label = { Text("Konum") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(day, { day = it }, label = { Text("Tarih (yyyy-aa-gg)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(allDay, { allDay = it }); Text("Tüm gün")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Etkinlik", "Odak süresi", "Çalışma dışı").forEachIndexed { i, label ->
                        Text(label, Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (kind == i) MUT else Color.Transparent)
                            .clickable { kind = i }.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 12.sp)
                    }
                }
                if (!allDay) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(startH, { startH = it }, label = { Text("Başlangıç saat") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(endH, { endH = it }, label = { Text("Bitiş saat") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Renk", fontSize = 12.sp, color = MUT)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EVENT_COLORS.forEachIndexed { i, c ->
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(c))
                            .clickable { color = i }, contentAlignment = Alignment.Center) {
                            if (color == i) Text("✓", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                Text("Tekrar: " + REPEAT_NAMES[repeat], modifier = Modifier.clickable { repeat = (repeat + 1) % REPEAT_NAMES.size }, color = RED)
                Text("Hatırlatma: " + alertName(alert), modifier = Modifier.clickable { alertPick = true }, color = RED)
                if (alertPick) AlertDialog(
                    onDismissRequest = { alertPick = false },
                    title = { Text("Hatırlatma zamanı") },
                    text = {
                        Column {
                            ALERT_OPTIONS.forEach { m ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { alert = m; alertPick = false }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = alert == m, onClick = { alert = m; alertPick = false })
                                    Text(alertName(m), modifier = Modifier.padding(start = 4.dp))
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { alertPick = false }) { Text("Kapat") } }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val d = runCatching { LocalDate.parse(day.trim()) }.getOrNull() ?: return@TextButton
                val sh = startH.toIntOrNull()?.coerceIn(0, 23) ?: 9
                val eh = endH.toIntOrNull()?.coerceIn(0, 23) ?: (sh + 1)
                val s = if (allDay) d.atStartOfDay(zone) else LocalDateTime.of(d, java.time.LocalTime.of(sh, 0)).atZone(zone)
                val e = if (allDay) d.plusDays(0).atTime(23, 59).atZone(zone) else LocalDateTime.of(d, java.time.LocalTime.of(maxOf(eh, sh), 0)).atZone(zone)
                Store.upsert(context, Event(
                    id = existing?.id ?: System.currentTimeMillis(), title = listOf("", FOCUS_PREFIX, OOO_PREFIX)[kind] + title.trim(), location = location.trim(),
                    allDay = allDay, start = s.toInstant().toEpochMilli(), end = e.toInstant().toEpochMilli(),
                    color = color, repeat = repeat, alert = alert
                ))
                onDismiss()
            }) { Text("Kaydet") }
        },
        dismissButton = {
            Row {
                if (existing != null) TextButton(onClick = { Store.delete(context, existing.id); onDismiss() }) { Text("Sil", color = RED) }
                TextButton(onClick = onDismiss) { Text("İptal") }
            }
        }
    )
}

@Composable
private fun MatchesScreen() {
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(Store.string(context, "sync_info")) }
    val matches = remember(Changes.version) { Store.matches(context) }
    val logo = remember(Look.dark) { Fixtures.logo(context, 160, Look.dark).asImageBitmap() }
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Serit("Maçlar", if (busy) "Güncelleniyor…" else "Beşiktaş fikstürü") { SeritDugme(Line.REFRESH) { if (!busy) { busy = true
            SYNC.execute { Fixtures.sync(context); Changes.notify(context); info = Store.string(context, "sync_info"); busy = false } } } }
        Spacer(Modifier.height(10.dp))
        Text(info.ifBlank { "Henüz çekilmedi (bjk.com.tr · TFF · UEFA · FIFA)" }, color = MUT, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        if (matches.isEmpty()) Text("Maç bulunamadı. İnternet bağlantını kontrol edip Güncelle'ye bas.", color = MUT)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(matches) { m ->
                val past = m.date.isBefore(today)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (m.date == today) Color(0xFF000000) else KART)
                    .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(logo, null, Modifier.size(44.dp))
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(m.label, fontWeight = FontWeight.SemiBold, color = if (m.date == today) Color.White else MaterialTheme.colorScheme.onSurface)
                        Text("${m.whenText} · ${m.competition}",
                            fontSize = 12.sp, color = MUT)
                    }
                    if (m.score.isNotEmpty()) ScoreBadge(m)
                    else if (past) Text("—", color = MUT)
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(gorunum: () -> Unit) {
    val context = LocalContext.current
    var showMatches by remember { mutableStateOf(Store.showMatches(context)) }
    var showHolidays by remember { mutableStateOf(Store.showHolidays(context)) }
    var showBdays by remember { mutableStateOf(Birthdays.enabled(context)) }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        showBdays = ok; Store.setFlag(context, "show_birthdays", ok); Birthdays.reset()
    }
    var matchNotify by remember { mutableStateOf(Store.matchNotify(context)) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Serit("Ayarlar", "Görünüm ve bildirimler") { SeritDugme(Line.CONTRAST, gorunum) }
        SettingRow("Beşiktaş maç günlerini göster", showMatches) {
            showMatches = it; Store.setFlag(context, "show_matches", it)
            Thread { runCatching { Alerts.schedule(context.applicationContext) } }.start()
        }
        SettingRow("Resmi tatilleri göster", showHolidays) { showHolidays = it; Store.setFlag(context, "show_holidays", it) }
        SettingRow("Rehberdeki doğum günlerini göster", showBdays) {
            if (it && context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            else { showBdays = it; Store.setFlag(context, "show_birthdays", it); Birthdays.reset() }
        }
        SettingRow("Maç günü bildirimi", matchNotify) {
            matchNotify = it; Store.setFlag(context, "match_notify", it)
            Thread { runCatching { Alerts.schedule(context.applicationContext) } }.start()
            if (it && Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        var linked by remember { mutableStateOf(ShadeLink.enabled(context)) }
        val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val o = androidx.lifecycle.LifecycleEventObserver { _, ev -> if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) linked = ShadeLink.enabled(context) }
            owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
        }
        Column(Modifier.fillMaxWidth().clickable { ShadeLink.openSettings(context) }) {
            Text(if (linked) "Bildirim ekranındaki tarih bağlı ✓" else "Bildirim ekranındaki tarihi bu Takvim'e bağla", fontWeight = FontWeight.SemiBold)
            Text("Xiaomi'nin bildirim ekranında tarihe dokununca bu Takvim açılır. Erişilebilirlik'te \"Takvim kısayolu\"nu aç.",
                fontSize = 13.sp, color = MUT)
        }
        Text("Maç verileri: TFF (Süper Lig), UEFA (Avrupa/Şampiyonlar/Konferans), FIFA (kupalar). Logo: UEFA/FIFA.",
            fontSize = 12.sp, color = MUT)
    }
}

@Composable
private fun SettingRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(KART).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Look.ink)
        Switch(checked = value, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Look.ink, checkedThumbColor = if (Look.dark) Color(0xFF15151C) else Color.White))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(day: LocalDate, onDismiss: () -> Unit, onEdit: (Event) -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    val list = remember(day, Changes.version) { Agenda.items(context, day) }
    val logo = remember(Look.dark) { Fixtures.logo(context, 160, Look.dark).asImageBitmap() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            Text(dayName(day.dayOfWeek), color = RED, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("${day.dayOfMonth} ${monthName(day.monthValue)} ${day.year}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                list.forEach { item ->
                    Column(
                        Modifier.width(84.dp).clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .copyOnTap(enabled = item.event != null, text = listOf(item.title, item.subtitle).filter { it.isNotBlank() }.joinToString("\n")) { item.event?.let(onEdit) }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(
                            when {
                                item.match != null -> Color.Black
                                item.holiday -> Color(item.color)
                                else -> Color(item.color)
                            }), contentAlignment = Alignment.Center) {
                            when {
                                item.match != null -> Image(logo, null, Modifier.size(44.dp))
                                item.holiday -> Text("★", color = Color.White, fontSize = 20.sp)
                                else -> Text(item.title.take(1).uppercase(TR), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(item.title, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Column(
                    Modifier.width(84.dp).clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onAdd() }
                        .padding(vertical = 12.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(46.dp).clip(CircleShape).background(RED), contentAlignment = Alignment.Center) {
                        LineIcon(Line.PLUS, Color.White, 24.dp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Ekle", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            if (list.isEmpty()) Text("Bu gün için etkinlik yok", color = MUT, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

/** Etkinlik satırı: dokununca açılır, uzun basınca başlık ve açıklama panoya kopyalanır. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@androidx.compose.runtime.Composable
private fun Modifier.copyOnTap(enabled: Boolean, text: String, onClick: () -> Unit): Modifier {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return this.combinedClickable(enabled = enabled, onClick = onClick, onLongClick = {
        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java) ?: return@combinedClickable
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Etkinlik", text))
        android.widget.Toast.makeText(ctx, "Kopyalandı", android.widget.Toast.LENGTH_SHORT).show()
    })
}

/** Skor: galibiyet yeşil, beraberlik sarı, yenilgi kırmızı zeminde. */
@Composable
private fun ScoreBadge(m: Match) {
    val (bg, ink) = when (m.result) {
        1 -> Color(0xFF34C759) to Color.White
        0 -> Color(0xFFFFCC00) to Color(0xFF1C1C1E)
        -1 -> Color(0xFFFF3B30) to Color.White
        else -> Color.Transparent to Color.Unspecified
    }
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(bg).widthIn(min = 41.dp).padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) { Text(m.score, color = ink, fontWeight = FontWeight.Bold, maxLines = 1) }
}
