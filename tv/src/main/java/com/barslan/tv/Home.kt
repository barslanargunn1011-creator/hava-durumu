package com.barslan.tv

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

@Composable
fun HomeScreen(s: LauncherState) {
    val listState = rememberLazyListState()
    val firstTile = remember { FocusRequester() }
    var wifiFocused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(s.homeTick, s.apps.isNotEmpty()) {
        runCatching { listState.scrollToItem(0) }
        delay(120)
        runCatching { firstTile.requestFocus() }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 44.dp, end = 44.dp, top = 26.dp, bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item {
            TopBar(s, onWifiFocus = { f ->
                wifiFocused = f
                if (f) {
                    s.refreshNet()
                    scope.launch { s.speedTest() }
                }
            })
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1f).padding(end = 24.dp)) {
                    if (wifiFocused) NetPanel(s)
                }
                WeatherCard(s)
            }
        }
        item { MainRow(s, firstTile) }
        item { OtherRow(s) }
        item { ContinueSection(s) }
    }
}

// ---------------- Üst çubuk ----------------

@Composable
private fun TopBar(s: LauncherState, onWifiFocus: (Boolean) -> Unit) {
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Sol üst: saat · tarih · Wi-Fi
        Row(
            Modifier.glass(RoundedCornerShape(36.dp)).padding(start = 28.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(SimpleDateFormat("HH:mm", TR).format(now), fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(20.dp))
            Text(SimpleDateFormat("d MMMM EEEE yyyy", TR).format(now), fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Dim)
            Box(Modifier.padding(horizontal = 16.dp).width(1.dp).height(30.dp).background(Color(0x55FFFFFF)))
            TvBox(
                Modifier.size(52.dp), shape = CircleShape,
                onFocusChange = onWifiFocus,
                onClick = {
                    s.start(
                        android.content.Intent(android.provider.Settings.ACTION_WIFI_SETTINGS),
                        android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS),
                    )
                },
            ) { _ ->
                Icon(netIcon(s.net), "Ağ", tint = Color.White, modifier = Modifier.align(Alignment.Center).size(26.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        // Sağ üst: bildirimler ve profil
        val notifs by TvListener.items.collectAsState()
        TvBox(Modifier.size(60.dp), shape = CircleShape, onClick = { s.showNotifications = true }) { _ ->
            Icon(Icons.Rounded.Notifications, "Bildirimler", tint = Color.White, modifier = Modifier.align(Alignment.Center).size(28.dp))
            if (notifs.isNotEmpty()) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(9.dp).size(18.dp).background(Color(0xFFFF5A5F), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text(if (notifs.size > 9) "9+" else "${notifs.size}", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.width(14.dp))
        TvBox(shape = RoundedCornerShape(30.dp), onClick = { s.showProfile = true }) { _ ->
            Row(Modifier.padding(start = 8.dp, end = 22.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(46.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(greeting(now), fontSize = 13.sp, color = Dim)
                    Text(s.name.ifBlank { "Profil" }, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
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

@Composable
fun Avatar(size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).background(Gold, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Person, null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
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
    Column(Modifier.glass(RoundedCornerShape(24.dp)).padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text(
            when {
                !n.connected -> "İnternet bağlantısı yok"
                n.ethernet -> "Kablolu bağlantı (Ethernet)"
                else -> "Wi-Fi" + (n.ssid?.let { ": $it" } ?: "")
            },
            fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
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
        Text("$label: ", fontSize = 15.sp, color = Faint)
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

// ---------------- Hava durumu ----------------

@Composable
private fun WeatherCard(s: LauncherState) {
    val w = s.weather
    TvBox(
        Modifier.width(500.dp), shape = RoundedCornerShape(28.dp), focusScale = 1.03f,
        onClick = { s.screen = Screen.Settings; SettingsMemory.open = SettingsItem.Home },
    ) { _ ->
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            if (w == null) {
                Text(if (s.weatherError) "Hava durumu alınamadı" else "Hava durumu yükleniyor…", fontSize = 17.sp, color = Dim)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(w.code, w.day, 64.dp)
                    Spacer(Modifier.width(14.dp))
                    Text("${w.temp.roundToInt()}°", fontSize = 46.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(weatherLabel(w.code), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Hissedilen ${w.feels.roundToInt()}° · Nem %${w.humidity} · Rüzgâr ${w.wind.roundToInt()} km/s",
                            fontSize = 13.sp, color = Dim,
                        )
                    }
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocationOn, null, tint = Dim, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.place?.address ?: "Konum bulunamadı", fontSize = 13.sp, color = Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    w.days.take(5).forEachIndexed { i, d ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (i == 0) "Bugün" else LocalDate.parse(d.date).dayOfWeek.getDisplayName(TextStyle.SHORT, TR),
                                fontSize = 13.sp, color = Dim,
                            )
                            WeatherIcon(d.code, true, 34.dp)
                            Text("${d.max.roundToInt()}° / ${d.min.roundToInt()}°", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            if (d.rain >= 20) Text("%${d.rain}", fontSize = 11.sp, color = Color(0xFF8FD3FF))
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Uygulama sıraları ----------------

@Composable
private fun MainRow(s: LauncherState, firstTile: FocusRequester) {
    val apps = s.main.mapNotNull { s.byPkg[it] }
    Column {
        SectionTitle("Uygulamalar")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp)) {
            item { LiveTvTile(firstTile) { s.openLiveTv() } }
            items(apps, key = { it.pkg }) { app ->
                LaunchedEffect(app.pkg) { s.loadArt(app) }
                AppTile(app, s.art[app.pkg], 200.dp, locked = app.pkg in s.locked, onLongClick = { s.menuFor = app }) { s.launch(app) }
            }
        }
    }
}

@Composable
private fun LiveTvTile(focusRequester: FocusRequester, onClick: () -> Unit) {
    TvBox(Modifier.size(200.dp, 112.5.dp), shape = RoundedCornerShape(18.dp), focusRequester = focusRequester, onClick = onClick) { _ ->
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFE53950), Color(0xFF8E1E3A)))))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.LiveTv, null, tint = Color.White, modifier = Modifier.size(40.dp))
            Text("Canlı TV", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OtherRow(s: LauncherState) {
    val apps = s.other.mapNotNull { s.byPkg[it] }
    Column {
        SectionTitle("Diğer uygulamalar")
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(apps, key = { it.pkg }) { app ->
                LaunchedEffect(app.pkg) { s.loadArt(app) }
                AppTile(app, s.art[app.pkg], 136.dp, locked = app.pkg in s.locked, onLongClick = { s.menuFor = app }) { s.launch(app) }
            }
            item {
                Row(
                    Modifier.glass(RoundedCornerShape(30.dp)).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SquareButton(Icons.Rounded.Add, 62.dp) { s.showPicker = true }
                    SquareButton(Icons.Rounded.Apps, 62.dp) { s.screen = Screen.AllApps }
                    SquareButton(Icons.Rounded.SwapHoriz, 62.dp) { s.screen = Screen.Files }
                    SquareButton(Icons.Rounded.Settings, 62.dp) { s.screen = Screen.Settings }
                }
            }
        }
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
        .take(15)
    Column {
        SectionTitle("İzlemeye devam et")
        if (items.isEmpty()) {
            Text(
                if (TvListener.enabled(androidx.compose.ui.platform.LocalContext.current)) {
                    "Bir dizi ya da film izlediğinde burada görünecek."
                } else {
                    "İzlediklerinin burada görünmesi için Ayarlar › Ana Ekran'dan bildirim erişimini aç."
                },
                fontSize = 15.sp, color = Faint,
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp)) {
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
    TvBox(Modifier.size(272.dp, 153.dp), shape = RoundedCornerShape(18.dp), onClick = { s.openContinue(e) }) { _ ->
        val bg = image ?: app?.let { s.art[it.pkg]?.banner }
        if (bg != null) Image(bg, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)), startY = 120f)))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(e.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(e.subtitle, app?.label).joinToString(" · "),
                fontSize = 12.sp, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            e.progress?.let { Bar(it, Color(0xFFFF4D5E), Modifier.padding(top = 6.dp).width(248.dp)) }
        }
    }
}
