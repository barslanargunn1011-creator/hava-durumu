package com.barslan.tv

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SignalWifi0Bar
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Wifi1Bar
import androidx.compose.material.icons.rounded.Wifi2Bar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TR = Locale("tr", "TR")

private val GAP = 20.dp

@Composable
fun HomeScreen(s: LauncherState) {
    val listState = rememberLazyListState()
    val firstTile = remember { FocusRequester() }

    LaunchedEffect(s.homeTick, s.apps.isNotEmpty()) {
        runCatching { listState.scrollToItem(0) }
        delay(120)
        runCatching { firstTile.requestFocus() }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 44.dp, end = 44.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Marka(26.dp, Modifier.padding(start = 4.dp, bottom = 8.dp))
                TopBar(s)
            }
        }
        item { AppGrid(s, firstTile) }
        item { ShortcutRow(s) }
        item { KanalSection(s) }
        item { ContinueSection(s) }
    }
}

// ---------------- Üst çubuk: saat · tarih · Wi-Fi | hava · bildirim · profil ----------------

private val BAR_H = 48.dp

@Composable
private fun TopBar(s: LauncherState) {
    val scope = rememberCoroutineScope()
    var wifiFocused by remember { mutableStateOf(false) }
    val now by produceState(Date()) {
        while (true) {
            value = Date()
            delay(60_000 - System.currentTimeMillis() % 60_000)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            s.refreshNet()
            delay(15_000)
        }
    }
    Row(Modifier.fillMaxWidth().height(BAR_H), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.height(BAR_H).glass(RoundedCornerShape(24.dp)).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(SimpleDateFormat("HH:mm", TR).format(now), fontSize = 24.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            Text(SimpleDateFormat("d MMMM EEEE", TR).format(now), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(20.dp).background(Color(0x40FFFFFF)))
            TvBox(
                Modifier.size(38.dp), shape = CircleShape, glass = false,
                onFocusChange = { f ->
                    wifiFocused = f
                    if (f) {
                        s.refreshNet()
                        scope.launch { s.speedTest() }
                    }
                },
                onClick = {
                    s.start(
                        android.content.Intent(android.provider.Settings.ACTION_WIFI_SETTINGS),
                        android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS),
                    )
                },
            ) { focused ->
                Box(
                    Modifier.fillMaxSize().background(if (focused) Color(0x40FFFFFF) else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(netIcon(s.net), "Ağ", tint = Color.White, modifier = Modifier.size(20.dp)) }
                if (wifiFocused) {
                    val y = with(LocalDensity.current) { 46.dp.roundToPx() }
                    Popup(offset = IntOffset(0, y), properties = PopupProperties(focusable = false)) {
                        TvTheme { NetPanel(s) }
                    }
                }
            }
        }
        // Kart boşluğu doldurur; bütün kutuların arası eşit (10 dp).
        Box(Modifier.weight(1f).padding(horizontal = 10.dp)) { MatchPill(s, BAR_H, Modifier.fillMaxWidth()) }
        WeatherPill(s)
        Spacer(Modifier.width(10.dp))
        val notifs by TvListener.items.collectAsState()
        TvBox(Modifier.size(BAR_H), shape = CircleShape, onClick = { s.showNotifications = true }) { _ ->
            Image(androidx.compose.ui.res.painterResource(R.drawable.ic_zil), "Bildirimler", Modifier.align(Alignment.Center).size(25.dp))
            if (notifs.isNotEmpty()) {
                Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(9.dp).background(Color(0xFFFF6B6B), CircleShape))
            }
        }
        Spacer(Modifier.width(10.dp))
        TvBox(Modifier.height(BAR_H), shape = RoundedCornerShape(24.dp), onClick = { s.showProfile = true }) { _ ->
            Row(Modifier.fillMaxHeight().padding(start = 7.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(34.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(greeting(now), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(s.name.ifBlank { "Profil" }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun WeatherPill(s: LauncherState) {
    val w = s.weather
    TvBox(
        Modifier.height(BAR_H), shape = RoundedCornerShape(24.dp),
        onClick = { SettingsMemory.open = SettingsItem.Home; s.screen = Screen.Settings },
    ) { _ ->
        Row(Modifier.fillMaxHeight().padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (w == null) {
                Text(if (s.weatherError) "Hava alınamadı" else "Hava…", fontSize = 13.sp, color = Dim, modifier = Modifier.padding(start = 6.dp))
            } else {
                WeatherIcon(w.code, w.day, 30.dp)
                Spacer(Modifier.width(6.dp))
                Text("${w.temp.roundToInt()}°", fontSize = 18.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.widthIn(max = 158.dp)) {
                    FitText(s.place?.let { shortAddress(it.address) } ?: "", 12f, FontWeight.Bold, Color.White)
                    val today = w.days.firstOrNull()
                    FitText(
                        weatherLabel(w.code) + (today?.let { " · ${it.max.roundToInt()}° / ${it.min.roundToInt()}°" } ?: ""),
                        11f, FontWeight.SemiBold, Color.White,
                    )
                }
            }
        }
    }
}

fun greeting(d: Date): String = when (Calendar.getInstance().apply { time = d }.get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Günaydın"
    in 12..17 -> "İyi günler"
    in 18..21 -> "İyi akşamlar"
    else -> "İyi geceler"
}

/** Profil simgesi: canlı mavi yuvarlak üstünde belirgin beyaz B. */
@Composable
fun Avatar(size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF4FA3FF), Color(0xFF1F6BFF), Color(0xFF0A45D8))))
            .border(size * 0.045f, Color(0xE6FFFFFF), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val letter = with(LocalDensity.current) { (size * 0.62f).toSp() }
        Text("B", fontSize = letter, lineHeight = letter, fontWeight = FontWeight.Black, color = Color.White)
    }
}

fun netIcon(n: NetInfo): ImageVector = when {
    !n.connected -> Icons.Rounded.SignalWifiOff
    n.ethernet -> Icons.Rounded.SettingsEthernet
    n.level >= 3 -> Icons.Rounded.Wifi
    n.level == 2 -> Icons.Rounded.Wifi2Bar
    n.level == 1 -> Icons.Rounded.Wifi1Bar
    else -> Icons.Rounded.SignalWifi0Bar
}

fun signalText(level: Int) = when (level) {
    4 -> "Mükemmel"
    3 -> "İyi"
    2 -> "Orta"
    1 -> "Zayıf"
    else -> "Çok zayıf"
}

/** Wi-Fi'ye gelince altında açılan hız bilgisi. */
@Composable
fun NetPanel(s: LauncherState) {
    val n = s.net
    Column(Modifier.glass(RoundedCornerShape(20.dp)).background(Color(0x99302A44)).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Text(
            when {
                !n.connected -> "İnternet bağlantısı yok"
                n.ethernet -> "Kablolu bağlantı (Ethernet)"
                else -> "Wi-Fi" + (n.ssid?.let { ": $it" } ?: "")
            },
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        )
        if (n.connected) {
            Spacer(Modifier.height(8.dp))
            if (n.wifi) InfoLine("Sinyal", signalText(n.level))
            n.linkMbps?.let { InfoLine("Bağlantı hızı", "$it Mbps") }
            InfoLine(
                "İndirme hızı",
                when {
                    s.speedRunning -> "ölçülüyor…"
                    s.speedMbps != null -> "${s.speedMbps!!.roundToInt()} Mbps"
                    else -> "ölçülemedi"
                },
            )
            n.ip?.let { InfoLine("IP adresi", it) }
        }
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text("$label: ", fontSize = 13.sp, color = Faint)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}


// ---------------- 12 uygulama (6×2) ve kısayollar ----------------

@Composable
private fun AppGrid(s: LauncherState, firstTile: FocusRequester) {
    // İlk karo Canlı TV; sonra en çok 11 uygulama. Toplam 12 karo, 6×2.
    val apps = s.main.mapNotNull { s.byPkg[it] }.take(Prefs.MAX - 1)
    val slots: List<TvApp?> = if (apps.size < Prefs.MAX - 1) apps + null else apps
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val liveApp = s.apps.firstOrNull { Apps.isLiveTvApp(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            if (liveApp != null) {
                LaunchedEffect(liveApp.pkg) { s.loadArt(liveApp) }
                AppTile(liveApp, s.art[liveApp.pkg], focusRequester = firstTile, onLongClick = { s.menuFor = liveApp }) { s.openLiveTv() }
            } else {
                Shortcut(Icons.Rounded.LiveTv, "Canlı TV", focusRequester = firstTile) { s.openLiveTv() }
            }
            slots.take(5).forEach { app -> GridSlot(s, app, null) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            slots.drop(5).take(6).forEach { app -> GridSlot(s, app, null) }
        }
    }
}

@Composable
private fun GridSlot(s: LauncherState, app: TvApp?, fr: FocusRequester?) {
    if (app == null) {
        Shortcut(Icons.Rounded.Add, "Ekle", focusRequester = fr) { s.showPicker = true }
    } else {
        LaunchedEffect(app.pkg) { s.loadArt(app) }
        AppTile(app, s.art[app.pkg], focusRequester = fr, locked = app.pkg in s.locked, onLongClick = { s.menuFor = app }) {
            s.launch(app)
        }
    }
}

/** Öğeyi iki yana [amount] kadar taşırır; ölçüm ve yerleşim çevresi değişmez. */
private fun Modifier.bleed(amount: Dp): Modifier = layout { measurable, constraints ->
    val px = amount.roundToPx()
    val width = constraints.maxWidth + px * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-px, 0) }
}

@Composable
private fun ShortcutRow(s: LauncherState) {
    val installing = s.installs.items.associateBy { it.pkg }
    // Yüklenenler satırın başında; kurulunca kısa süre sonra çıkar, uygulama Tüm uygulamalar'da kalır.
    val others = installing.values.filter { it.pkg !in s.other }.map { s.byPkg[it.pkg] ?: it.app } +
        s.other.mapNotNull { s.byPkg[it] ?: installing[it]?.app }
    val rowState = rememberLazyListState()
    LaunchedEffect(installing.size) {
        // Satır eski ilk kutuda sabit kalır; yeni kutu solda gizlenmesin.
        if (installing.isNotEmpty() && rowState.firstVisibleItemIndex <= installing.size) rowState.animateScrollToItem(0)
    }
    // Kutular ızgarayla aynı hizada. Satır iki yana 16dp taşar, içerik aynı oranda içeri alınır;
    // böylece odakta büyüyen kutunun kenarı satır dışında kırpılmaz.
    LazyRow(
        state = rowState,
        modifier = Modifier.bleed(16.dp),
        horizontalArrangement = Arrangement.spacedBy(GAP),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        items(others, key = { it.pkg }) { app ->
            val item = installing[app.pkg]
            val inst = item?.takeIf { !it.done }
            LaunchedEffect(app.pkg, inst == null) { if (inst == null) s.loadArt(app) }
            Box(Modifier.animateItem().onFocusChanged { item?.focused = it.hasFocus }) {
                AppTile(
                    app, if (inst != null) inst.art else s.art[app.pkg], locked = app.pkg in s.locked, installing = inst,
                    onLongClick = { if (inst == null) s.menuFor = app },
                ) {
                    if (inst == null) s.launch(app) else s.start(Installs.storeIntent(app.pkg))
                }
            }
        }
        items(s.shortcutOrder, key = { "sc-$it" }) { key -> ShortcutFor(s, key) }
    }
}

/** Kısayol anahtarına göre tek bir kısayol; uzun basınca sıra menüsü açılır. */
@Composable
private fun ShortcutFor(s: LauncherState, key: String) {
    val label = SHORTCUT_LABELS[key].orEmpty()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val menu = { s.shortcutMenu = key }
    when (key) {
        "pick" -> Shortcut(Icons.Rounded.Add, label, onLongClick = menu) { s.showPicker = true }
        "all" -> Shortcut(Icons.Rounded.Apps, label, onLongClick = menu) { s.screen = Screen.AllApps }
        "files" -> Shortcut(Icons.Rounded.SwapHoriz, label, onLongClick = menu) { s.screen = Screen.Files }
        "cast" -> Shortcut(Icons.Rounded.Cast, label, onLongClick = menu) {
            s.start(android.content.Intent(android.provider.Settings.ACTION_CAST_SETTINGS), android.content.Intent("android.settings.WIFI_DISPLAY_SETTINGS"))
        }
        "update" -> Shortcut(Icons.Rounded.SystemUpdate, label, onLongClick = menu) {
            // Ayarları açmadan doğrudan denetler ve bekleyen güncellemeleri kurar.
            if (!Comeback.askFirst(s, ctx)) Updater.get(ctx).updateNow { msg -> s.toast(msg) }
        }
        "closeall" -> Shortcut(Icons.Rounded.Close, label, onLongClick = menu) { s.closeBackgroundApps() }
        "settings" -> Shortcut(Icons.Rounded.Settings, label, onLongClick = menu) { s.screen = Screen.Settings }
    }
}

// ---------------- İzlemeye devam et ----------------

@Composable
private fun ContinueSection(s: LauncherState) {
    val history by s.history.entries.collectAsState()
    val wn by remember(s) { s.watchNext.entries }.collectAsState(initial = emptyMap())
    val items = (wn.values + history.values)
        .sortedByDescending { it.updatedAt }
        .distinctBy { it.packageName + "|" + it.title.lowercase() }
        .take(5)
    Column {
        SectionTitle("İzlemeye devam et")
        if (items.isEmpty()) {
            Text(
                if (TvListener.enabled(androidx.compose.ui.platform.LocalContext.current)) {
                    "Bir dizi ya da film izlediğinde burada görünecek."
                } else {
                    "İzlediklerinin burada görünmesi için Ayarlar › Ana Ekran'dan bildirim erişimini aç."
                },
                fontSize = 13.sp, color = Faint,
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)) {
                itemsIndexed(items, key = { _, e -> e.packageName + "|" + e.title }) { _, e -> ContinueCard(s, e) }
            }
        }
    }
}

@Composable
private fun ContinueCard(s: LauncherState, e: LastPlayed) {
    val app = s.byPkg[e.packageName]
    LaunchedEffect(app) { app?.let { s.loadArt(it) } }
    val image by produceState<ImageBitmap?>(null, e.artworkPath, e.title) {
        value = withContext(Dispatchers.IO) {
            val file = runCatching { s.tmdb.backdrop(e) }.getOrNull()?.path ?: e.artworkPath
            file?.let { runCatching { BitmapFactory.decodeFile(it)?.asImageBitmap() }.getOrNull() }
        }
    }
    TvBox(Modifier.size(156.dp, 88.dp), shape = RoundedCornerShape(14.dp), onClick = { s.openContinue(e) }) { _ ->
        val bg = image ?: app?.let { s.art[it.pkg]?.banner }
        if (bg != null) Image(bg, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)), startY = 40f)))
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text(e.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(e.subtitle, app?.label).joinToString(" · "),
                fontSize = 11.sp, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            e.progress?.let { Bar(it, Color(0xFFFF4D5E), Modifier.padding(top = 4.dp).width(136.dp)) }
        }
    }
}
