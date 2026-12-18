package com.barslan.muzik

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Koyu, kapak odaklı kendi tasarımımız
private val BG = Color(0xFF030303)
private val CARD = Color(0xFF1A1A1A)
private val CHIP = Color(0xFF272727)
private val MUTED = Color(0xFFAAAAAA)
private val ACCENT = Color(0xFFFF4E45)
private val TOP_BAR_H = 56.dp

/** Üst bar yüksekliği (durum çubuğu dahil); sayfa içerikleri bu kadar boşluk bırakır. */
val LocalTopPad = compositionLocalOf { 0.dp }

private fun mmss(ms: Int): String = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

class MusicActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Başka bir uygulamadan açılan tek ses dosyası doğrudan çalınır
        intent?.data?.takeIf { intent.action == android.content.Intent.ACTION_VIEW }?.let { uri ->
            val name = runCatching {
                contentResolver.query(uri, arrayOf("_display_name"), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment.orEmpty()
            Player.play(this, listOf(Song(uri, name.substringBeforeLast('.'), "", "", 0)), 0)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color.White, background = BG, surface = BG)) {
                Box(Modifier.fillMaxSize().background(BG)) { MusicScreen() }
            }
        }
    }
}

private val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

private enum class Tab(val title: String) { HOME("Ana sayfa"), SEARCH("Ara"), LIBRARY("Kitaplık") }
private sealed interface Page {
    data class Album(val name: String) : Page
    data class Artist(val name: String) : Page
    data class Collection(val title: String, val kind: Int) : Page // 0 sevilenler, 1 son çalınanlar, 2 tüm şarkılar
}

@Composable
private fun Cover(s: Song?, size: Dp, round: Dp = 8.dp, circle: Boolean = false) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, s?.uri) { value = s?.let { withContext(Dispatchers.IO) { cover(context, it) } } }
    val shape = if (circle) CircleShape else RoundedCornerShape(round)
    Box(Modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(Color(0xFF3A2A5E), Color(0xFF7A2E4A)))), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text("♪", color = Color.White.copy(alpha = 0.8f), fontSize = (size.value * 0.4f).sp)
    }
}

@Composable
private fun MusicScreen() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED) }
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    var tab by remember { mutableStateOf(Tab.HOME) }
    var page by remember { mutableStateOf<Page?>(null) }
    var full by remember { mutableStateOf(Player.current != null && Player.queue.size == 1) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = context.checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED
    }
    LaunchedEffect(Unit) {
        val needed = mutableListOf(audioPermission)
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        if (!granted) ask.launch(needed.toTypedArray())
    }
    LaunchedEffect(granted) { if (granted) songs = withContext(Dispatchers.IO) { loadSongs(context) } }

    // Çalan şarkının kapağından iki ton: arka plan, cam paneller ve alt çubuk bunlarla renklenir
    val cur = Player.current
    val art by produceState<Bitmap?>(null, cur?.uri) { value = cur?.let { withContext(Dispatchers.IO) { cover(context, it, 200) } } }
    val raw = remember(art) { tonesOf(art) }
    val toneA by animateColorAsState(raw.main, tween(900), label = "tonA")
    val toneB by animateColorAsState(raw.second, tween(900), label = "tonB")
    val tones = Tones(toneA, toneB)
    val haze = remember { HazeState() }
    // iOS tarzı yaylanan kaydırma (BitChord'dan)
    val overscroll = rememberIosOverscrollFactory()
    val topPad = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TOP_BAR_H
    val sheetOpen = full && Player.current != null
    val scrolled = remember { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var infoSong by remember { mutableStateOf<Song?>(null) }
    // Geri tuşu: önce oynatıcı kapanır, sonra alt sayfa, en son ana sekme
    BackHandler(enabled = sheetOpen) { full = false }
    BackHandler(enabled = !sheetOpen && (page != null || tab != Tab.HOME)) {
        if (page != null) { page = null } else { tab = Tab.HOME }
    }
    CompositionLocalProvider(
        LocalTones provides tones, LocalHaze provides haze, LocalTopPad provides topPad,
        LocalScrolled provides scrolled, LocalOverscrollFactory provides overscroll,
        LocalSongMenu provides { menuSong = it },
        LocalShowInfo provides { infoSong = it }
    ) {
        Box(Modifier.fillMaxSize()) {
            // Bulanıklık kaynağı: arka plan ve sayfalar. Cam çubuklar bunun üstünde durur.
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                ToneBackdrop(tones)
                Shell(granted, songs, tab, page, { tab = it }, { page = it }, { ask.launch(arrayOf(audioPermission)) })
            }
            if (!sheetOpen) Chrome(tab, page, { tab = it }, { page = it }) { full = true }
            menuSong?.let { s -> SongSheet(s) { menuSong = null } }
            infoSong?.let { s -> AudioInfoDialog(s) { infoSong = null } }
            // Oynatıcı: alttan kayarak açılır, aşağı çekilerek kapanır
            AnimatedVisibility(
                visible = sheetOpen,
                enter = fadeIn(tween(220)) + slideInVertically(tween(340)) { it / 4 },
                exit = fadeOut(tween(200)) + slideOutVertically(tween(280)) { it }
            ) {
                NowPlaying { full = false }
            }
        }
    }
}

@Composable
private fun Shell(granted: Boolean, songs: List<Song>?, tab: Tab, page: Page?, setTab: (Tab) -> Unit, setPage: (Page?) -> Unit, askPermission: () -> Unit) {
    val all = songs.orEmpty()
    val top = LocalTopPad.current
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            when {
                !granted -> Column(Modifier.padding(start = 24.dp, end = 24.dp, top = top + 12.dp)) {
                    Text("Şarkılarını gösterebilmem için izin gerekiyor.", color = MUTED, modifier = Modifier.padding(top = 20.dp))
                    Button(onClick = askPermission, Modifier.padding(top = 12.dp)) { Text("İzin ver", color = Color.Black) }
                }
                page != null -> Detail(page, all, { setPage(null) }) { setPage(it) }
                tab == Tab.HOME -> Home(all, songs == null, { setTab(Tab.SEARCH) }) { setPage(it) }
                tab == Tab.SEARCH -> Search(all) { setPage(it) }
                else -> LibraryTab(all) { setPage(it) }
            }
        }
    }
}

/** Üst cam bar ve alt cam dock: sayfaların üstünde durur, arkasındaki içeriği bulanıklaştırır. */
@Composable
private fun Chrome(tab: Tab, page: Page?, setTab: (Tab) -> Unit, setPage: (Page?) -> Unit, openFull: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        TopBar(tab, page, setTab, setPage, Modifier.align(Alignment.TopCenter))
        Dock(tab, page, setTab, setPage, openFull, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun TopBar(tab: Tab, page: Page?, setTab: (Tab) -> Unit, setPage: (Page?) -> Unit, modifier: Modifier) {
    val haze = LocalHaze.current
    val tones = LocalTones.current
    val top = LocalTopPad.current
    val home = page == null && tab == Tab.HOME
    // Sayfa kayınca alt çizgi belirir
    val lineAlpha by animateFloatAsState(if (LocalScrolled.current.value) 0.16f else 0f, tween(200), label = "üstÇizgi")
    val title = when (page) {
        is Page.Album -> page.name
        is Page.Artist -> page.name
        is Page.Collection -> page.title
        null -> tab.title
    }
    Box(modifier.fillMaxWidth().height(top).frost(tones.main, RectangleShape, haze, border = false)) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(TOP_BAR_H), contentAlignment = Alignment.Center) {
            if (home) Brand()
            else Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 56.dp))
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                if (page != null) Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { setPage(null) }.padding(horizontal = 14.dp))
                Spacer(Modifier.weight(1f))
                if (home) Text("⌕", color = Color.White, fontSize = 26.sp, modifier = Modifier.clickable { setTab(Tab.SEARCH) }.padding(horizontal = 14.dp))
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = lineAlpha)))
    }
}

@Composable
private fun Dock(tab: Tab, page: Page?, setTab: (Tab) -> Unit, setPage: (Page?) -> Unit, openFull: () -> Unit, modifier: Modifier) {
    val haze = LocalHaze.current
    val tones = LocalTones.current
    val pillAlpha by animateFloatAsState(if (page == null) 0.18f else 0f, tween(200), label = "hapAlfa")
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MiniPlayer(openFull)
        BoxWithConstraints(Modifier.fillMaxWidth().frost(tones.main, RoundedCornerShape(34.dp).continuous(), haze, elevation = 14.dp).padding(5.dp)) {
            val slot = maxWidth / 3f
            // Seçili sekmenin altındaki kayan kapsül: yaylı hareketle yan sekmeye kayar
            val pillX by animateDpAsState(slot * tab.ordinal.toFloat(), spring<Dp>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "hapX")
            Box(Modifier.matchParentSize().width(slot).offset { IntOffset(pillX.roundToPx(), 0) }
                .clip(RoundedCornerShape(30.dp)).background(Color.White.copy(alpha = pillAlpha)))
            Row(Modifier.fillMaxWidth()) {
                Tab.entries.forEach { t ->
                    val on = tab == t && page == null
                    val ink by animateColorAsState(if (on) Color.White else MUTED, tween(200), label = "sekmeRengi")
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(30.dp)).clickable { setTab(t); setPage(null) }.padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        when (t) { Tab.HOME -> HomeIcon(ink, 22.dp); Tab.SEARCH -> SearchIcon(ink, 22.dp); Tab.LIBRARY -> LibraryIcon(ink, 22.dp) }
                        Text(t.title, color = ink, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable
private fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(ACCENT), contentAlignment = Alignment.Center) { Text("♪", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        Text("Müzik", Modifier.padding(start = 8.dp), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val tones = LocalTones.current
    Text(text, (if (on) Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White) else Modifier.glass(tones.main, RoundedCornerShape(18.dp)))
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        color = if (on) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun Shelf(title: String, sub: String? = null, action: String? = null, onAction: () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 26.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (sub != null) Text(sub.uppercase(), color = MUTED, fontSize = 12.sp)
                Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            if (action != null) Text(action, Modifier.clip(RoundedCornerShape(16.dp)).background(Color.Transparent)
                .clickable(onClick = onAction).padding(horizontal = 12.dp, vertical = 6.dp), color = Color.White, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun Home(all: List<Song>, loading: Boolean, onSearch: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    var filter by remember { mutableIntStateOf(0) }
    val v = Library.version
    val liked = remember(v, all) { Library.liked(context).let { set -> all.filter { it.uri.toString() in set } } }
    val recent = remember(v, all) { Library.recent(context).mapNotNull { k -> all.firstOrNull { it.uri.toString() == k } } }
    val newest = remember(all) { all.sortedByDescending { it.added }.take(20) }
    val albums = remember(all) { all.filter { it.album.isNotBlank() }.groupBy { it.album }.toList().sortedByDescending { (_, l) -> l.maxOf { it.added } } }
    val artists = remember(all) { all.filter { it.artist.isNotBlank() }.groupBy { it.artist }.toList().sortedByDescending { it.second.size } }
    val quick = remember(all, filter, v) {
        when (filter) { 1 -> liked; 2 -> recent; 3 -> newest; else -> (recent + all.shuffled(java.util.Random(java.time.LocalDate.now().toEpochDay()))).distinct() }.take(16)
    }

    val top = LocalTopPad.current
    LazyColumn(Modifier.fillMaxSize(), state = rememberTrackedList(), contentPadding = PaddingValues(top = top, bottom = 170.dp)) {
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(listOf("Senin için", "Sevilenler", "Son çalınanlar", "Yeni eklenenler")) { i, t -> Chip(t, filter == i) { filter = i } }
            }
        }
        if (loading) item { Text("Yükleniyor…", Modifier.padding(16.dp), color = MUTED) }
        else if (all.isEmpty()) item { Text("Telefonda müzik dosyası bulunamadı.", Modifier.padding(16.dp), color = MUTED) }
        if (quick.isNotEmpty()) item {
            Shelf("Hızlı seçimler", sub = "Bunlarla başla", action = "Tümünü çal", onAction = { Player.play(context, quick, 0) }) {
                // Dört satırlık, yana kayan şarkı sütunları
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(quick.chunked(4)) { col ->
                        Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            col.forEach { s -> SongRow(s, small = true) { Player.play(context, quick, quick.indexOf(s)) } }
                        }
                    }
                }
            }
        } else if (filter == 1 && !loading) item { Text("Henüz sevdiğin şarkı yok. Çalarken ♡'ye dokun.", Modifier.padding(16.dp), color = MUTED) }
        if (albums.isNotEmpty()) item {
            Shelf("Albümler", action = "Daha fazla", onAction = { open(Page.Collection("Tüm şarkılar", 2)) }) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(albums.take(20)) { (name, list) ->
                        Column(Modifier.width(150.dp).clickable { open(Page.Album(name)) }) {
                            Cover(list.first(), 150.dp)
                            Text(name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                            Text("Albüm · " + list.first().artist.ifBlank { "Çeşitli" }, color = MUTED, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (artists.isNotEmpty()) item {
            Shelf("Sanatçılar") {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(artists.take(20)) { (name, list) ->
                        Column(Modifier.width(120.dp).clickable { open(Page.Artist(name)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Cover(list.first(), 120.dp, circle = true)
                            Text(name, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                            Text("${list.size} şarkı", color = MUTED, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        if (newest.isNotEmpty()) item {
            Shelf("Yeni eklenenler") {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(newest) { s ->
                        Column(Modifier.width(150.dp).clickable { Player.play(context, newest, newest.indexOf(s)) }) {
                            Cover(s, 150.dp)
                            Text(s.title, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                            Text(s.artist.ifBlank { "Bilinmeyen sanatçı" }, color = MUTED, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun SongRow(s: Song, small: Boolean = false, index: Int? = null, onClick: () -> Unit) {
    val openMenu = LocalSongMenu.current
    val context = LocalContext.current
    val on = Player.current?.uri == s.uri
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { openMenu(s) }).padding(vertical = if (small) 0.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (index != null) Text("$index", Modifier.width(28.dp), color = MUTED, fontSize = 14.sp, textAlign = TextAlign.Center)
        else Cover(s, if (small) 52.dp else 56.dp, 4.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(s.title, color = if (on) ACCENT else Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text((if (Library.version >= 0 && Library.isLiked(context, s)) "♥ " else "") + listOf(s.artist, s.album).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Bilinmeyen sanatçı" },
                color = MUTED, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!small) Text(mmss(s.duration.toInt()), color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun Search(all: List<Song>, open: (Page) -> Unit) {
    val context = LocalContext.current
    var q by remember { mutableStateOf("") }
    val hits = remember(q, all) { if (q.isBlank()) emptyList() else all.filter { it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) } }
    // YouTube araması: yazma durunca 600 ms sonra başlar; yazı değişince önceki arama iptal edilir
    var yt by remember { mutableStateOf<Result<List<YtVideo>>?>(null) }
    var ytOpen by remember { mutableStateOf<YtVideo?>(null) }
    LaunchedEffect(q) {
        yt = null
        if (q.isNotBlank() && YouTube.hasKey) {
            delay(600)
            yt = withContext(Dispatchers.IO) { YouTube.search(q.trim()) }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(LocalTopPad.current))
        BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
            modifier = Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(24.dp)).background(CHIP).padding(horizontal = 18.dp, vertical = 13.dp),
            decorationBox = { inner -> if (q.isEmpty()) Text("Şarkı, sanatçı ya da albüm ara", color = MUTED); inner() })
        LazyColumn(Modifier.weight(1f), state = rememberTrackedList(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 170.dp)) {
            if (q.isBlank()) {
                val artists = all.map { it.artist }.filter { it.isNotBlank() }.distinct().take(12)
                if (artists.isNotEmpty()) item { Text("Sanatçılara göz at", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp)) }
                items(artists) { a -> Text(a, Modifier.fillMaxWidth().clickable { open(Page.Artist(a)) }.padding(vertical = 12.dp), color = Color.White, fontSize = 15.sp) }
            } else {
                if (hits.isEmpty()) item { Text("Sonuç yok", color = MUTED, modifier = Modifier.padding(8.dp)) }
                items(hits, key = { it.uri.toString() }) { s -> SongRow(s) { Player.play(context, hits, hits.indexOf(s)) } }
                item { Text("YouTube", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)) }
                val r = yt
                when {
                    !YouTube.hasKey -> item { Text("YouTube araması kapalı: depoya YOUTUBE_API_KEY sırrı eklenmeli.", color = MUTED, fontSize = 13.sp, modifier = Modifier.padding(8.dp)) }
                    r == null -> item { Text("Aranıyor…", color = MUTED, modifier = Modifier.padding(8.dp)) }
                    r.isFailure -> item { Text(r.exceptionOrNull()?.message ?: "Arama başarısız", color = MUTED, fontSize = 13.sp, modifier = Modifier.padding(8.dp)) }
                    else -> {
                        val vids = r.getOrNull().orEmpty()
                        if (vids.isEmpty()) item { Text("YouTube'da sonuç yok", color = MUTED, modifier = Modifier.padding(8.dp)) }
                        items(vids, key = { it.id }) { v -> YtRow(v) { Player.send(context, MusicService.STOP); ytOpen = v } }
                    }
                }
            }
        }
        ytOpen?.let { v -> YouTubePlayer(v) { ytOpen = null } }
    }
}

@Composable
private fun LibraryTab(all: List<Song>, open: (Page) -> Unit) {
    val context = LocalContext.current
    var view by remember { mutableIntStateOf(0) }
    val v = Library.version
    val albums = remember(all) { all.filter { it.album.isNotBlank() }.groupBy { it.album }.toList().sortedBy { it.first.lowercase() } }
    val artists = remember(all) { all.filter { it.artist.isNotBlank() }.groupBy { it.artist }.toList().sortedBy { it.first.lowercase() } }
    val likedCount = remember(v, all) { Library.liked(context).count { k -> all.any { it.uri.toString() == k } } }
    LazyColumn(Modifier.fillMaxSize(), state = rememberTrackedList(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = LocalTopPad.current, bottom = 170.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp, bottom = 12.dp)) {
                listOf("Listeler", "Şarkılar", "Albümler", "Sanatçılar").forEachIndexed { i, t -> Chip(t, view == i) { view = i } }
            }
        }
        when (view) {
            0 -> {
                item { ListTile("♥", "Sevilen şarkılar", "Otomatik liste · $likedCount şarkı", Brush.linearGradient(listOf(Color(0xFFFF4E45), Color(0xFFB0306A)))) { open(Page.Collection("Sevilen şarkılar", 0)) } }
                item { ListTile("↺", "Son çalınanlar", "Otomatik liste", Brush.linearGradient(listOf(Color(0xFF4E7BFF), Color(0xFF2EC4B6)))) { open(Page.Collection("Son çalınanlar", 1)) } }
                item { ListTile("♪", "Tüm şarkılar", "${all.size} şarkı", Brush.linearGradient(listOf(Color(0xFF8E5BFF), Color(0xFF3A2A5E)))) { open(Page.Collection("Tüm şarkılar", 2)) } }
            }
            1 -> items(all, key = { it.uri.toString() }) { s -> SongRow(s) { Player.play(context, all, all.indexOf(s)) } }
            2 -> items(albums) { (name, list) ->
                Row(Modifier.fillMaxWidth().clickable { open(Page.Album(name)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(list.first(), 64.dp, 6.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(name, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Albüm · ${list.first().artist.ifBlank { "Çeşitli" }} · ${list.size} şarkı", color = MUTED, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
            else -> items(artists) { (name, list) ->
                Row(Modifier.fillMaxWidth().clickable { open(Page.Artist(name)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(list.first(), 64.dp, circle = true)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(name, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Sanatçı · ${list.size} şarkı", color = MUTED, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ListTile(icon: String, title: String, sub: String, brush: Brush, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(6.dp)).background(brush), contentAlignment = Alignment.Center) { Text(icon, color = Color.White, fontSize = 26.sp) }
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = MUTED, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Detail(page: Page, all: List<Song>, onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    val v = Library.version
    val (title, sub, list) = remember(page, all, v) {
        when (page) {
            is Page.Album -> all.filter { it.album == page.name }.let { Triple(page.name, "Albüm · " + (it.firstOrNull()?.artist ?: ""), it) }
            is Page.Artist -> all.filter { it.artist == page.name }.let { Triple(page.name, "Sanatçı · ${it.size} şarkı", it) }
            is Page.Collection -> when (page.kind) {
                0 -> Library.liked(context).let { set -> all.filter { it.uri.toString() in set } }
                1 -> Library.recent(context).mapNotNull { k -> all.firstOrNull { it.uri.toString() == k } }
                else -> all
            }.let { Triple(page.title, "${it.size} şarkı", it) }
        }
    }
    val tones = LocalTones.current
    LazyColumn(Modifier.fillMaxSize(), state = rememberTrackedList(), contentPadding = PaddingValues(top = LocalTopPad.current, bottom = 170.dp)) {
        item {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(tones.main.copy(alpha = 0.6f), Color.Transparent))).padding(16.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Cover(list.firstOrNull(), 220.dp, 10.dp, circle = page is Page.Artist)
                    Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
                    Text(sub, color = MUTED, fontSize = 14.sp)
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(CHIP).clickable { Player.shufflePlay(context, list) }, contentAlignment = Alignment.Center) {
                            Text("⤨", color = Color.White, fontSize = 22.sp) }
                        Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White).clickable { Player.shuffle = false; Player.play(context, list, 0) }, contentAlignment = Alignment.Center) {
                            Text("▶", color = Color.Black, fontSize = 28.sp) }
                    }
                }
            }
        }
        itemsIndexed(list, key = { _, s -> s.uri.toString() }) { i, s ->
            Box(Modifier.padding(horizontal = 16.dp)) { SongRow(s, index = if (page is Page.Album) i + 1 else null) { Player.play(context, list, i) } }
        }
        if (page is Page.Album && list.firstOrNull()?.artist?.isNotBlank() == true) item {
            Text("${list.first().artist} sanatçısının diğer şarkıları ›", Modifier.clickable { open(Page.Artist(list.first().artist)) }.padding(16.dp), color = MUTED, fontSize = 14.sp)
        }
    }
}

@Composable
private fun MiniPlayer(onOpen: () -> Unit) {
    val context = LocalContext.current
    val s = Player.current ?: return
    val tones = LocalTones.current
    val haze = LocalHaze.current
    Column(Modifier.fillMaxWidth().frost(tones.second, RoundedCornerShape(24.dp).continuous(), haze, elevation = 10.dp).clickable(onClick = onOpen)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(s, 44.dp, 12.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(s.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.artist.ifBlank { "Bilinmeyen sanatçı" }, color = MUTED, fontSize = 12.sp, maxLines = 1)
            }
            Box(Modifier.size(42.dp).clip(CircleShape).clickable { Player.send(context, MusicService.TOGGLE) }, contentAlignment = Alignment.Center) {
                if (Player.playing) PauseIcon(Color.White, 24.dp) else PlayIcon(Color.White, 24.dp)
            }
            Box(Modifier.size(42.dp).clip(CircleShape).clickable { Player.send(context, MusicService.NEXT) }, contentAlignment = Alignment.Center) { NextIcon(Color.White, 22.dp) }
        }
        val p = if (Player.duration > 0) Player.position / Player.duration.toFloat() else 0f
        Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) { Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).fillMaxHeight().background(Color.White)) }
    }
}

/** Kapağın baskın rengi, oynatıcı arka planı için. */
private fun tone(b: Bitmap?): Color {
    if (b == null) return Color(0xFF2A1F45)
    val s = Bitmap.createScaledBitmap(b, 12, 12, true)
    var r = 0L; var g = 0L; var bl = 0L
    for (x in 0 until 12) for (y in 0 until 12) { val c = s.getPixel(x, y); r += (c shr 16) and 255; g += (c shr 8) and 255; bl += c and 255 }
    val k = 144 * 1.6f
    return Color((r / k).toInt().coerceIn(0, 255), (g / k).toInt().coerceIn(0, 255), (bl / k).toInt().coerceIn(0, 255))
}

@Composable
private fun NowPlaying(onClose: () -> Unit) {
    val context = LocalContext.current
    val s = Player.current ?: return
    var dragging by remember { mutableStateOf<Float?>(null) }
    var showQueue by remember { mutableStateOf(false) }
    val bmp by produceState<Bitmap?>(null, s.uri) { value = withContext(Dispatchers.IO) { cover(context, s, 720) } }
    val tones = LocalTones.current
    val liked = Library.version >= 0 && Library.isLiked(context, s)
    // Sözler, ses bilgisi ve kapak süzülmesi
    var lyricsOn by remember { mutableStateOf(false) }
    var lyricsText by remember(s.uri) { mutableStateOf(Lyrics.get(context, s)) }
    // Kayıtlı söz yoksa dosyanın içindeki gömülü sözlere bakılır (ID3, MP4, FLAC, Vorbis)
    val embedded by produceState<List<LyricLine>?>(null, s.uri) { value = EmbeddedLyrics.forUri(context, s.uri.toString()) }
    val lyricLines = remember(lyricsText, embedded) {
        if (!lyricsText.isNullOrBlank()) parseLyrics(lyricsText.orEmpty())
        else embedded.orEmpty().let { e -> if (EmbeddedLyrics.isSynced(e)) e else e.map { it.copy(ms = -1L) } }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val t = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            if (!t.isNullOrBlank()) {
                Lyrics.set(context, s, t)
                lyricsText = t
            }
        }
    }
    val showInfo = LocalShowInfo.current
    val drift by rememberInfiniteTransition(label = "kapakSüz").animateFloat(
        initialValue = 1f, targetValue = 1.05f,
        animationSpec = infiniteRepeatable(animation = tween(9000, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "kapakSüzme"
    )
    val kenBurns = if (Player.playing) drift else 1f
    // Aşağı çekince oynatıcı kapanır; çekilmezse yerine oturur. Sıra görünümünde kaydırma listeye ait.
    var drag by remember { mutableFloatStateOf(0f) }
    val shownDrag by animateFloatAsState(drag, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium), label = "sürükle")
    // Kapak, çalarken büyük, duraklayınca küçülür (Apple Music'teki gibi)
    val artScale by animateFloatAsState(if (Player.playing) 1f else 0.84f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "kapakBoyu")
    Box(Modifier.fillMaxSize()
        .offset { IntOffset(0, shownDrag.roundToInt()) }
        // Altındaki sayfaya dokunuşu geçirmez
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        .pointerInput(showQueue) {
            if (!showQueue && !lyricsOn) detectVerticalDragGestures(
                onDragEnd = { if (drag > 180f) { onClose() } else { drag = 0f } },
                onDragCancel = { drag = 0f }
            ) { change, amount ->
                change.consume()
                drag = max(0f, drag + amount)
            }
        }) {
    // Arka plan: kapağın büyütülmüş, buzlu (bulanık) hali ve kapak tonlarında geçiş
    ToneBackdrop(tones)
    bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().blur(80.dp).graphicsLayer { alpha = 0.55f }, contentScale = ContentScale.Crop) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(tones.main.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.75f)))))
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).glass(tones.main, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) { ChevronDown(Color.White, 22.dp) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) { Row(Modifier.glass(tones.main, RoundedCornerShape(20.dp)).padding(3.dp)) {
                Text("Şarkı", Modifier.clip(RoundedCornerShape(16.dp)).background(if (!showQueue && !lyricsOn) Color(0x33FFFFFF) else Color.Transparent)
                    .clickable { showQueue = false; lyricsOn = false }.padding(horizontal = 14.dp, vertical = 6.dp), color = Color.White, fontSize = 14.sp)
                Text("Sıradaki", Modifier.clip(RoundedCornerShape(16.dp)).background(if (showQueue) Color(0x33FFFFFF) else Color.Transparent)
                    .clickable { showQueue = true; lyricsOn = false }.padding(horizontal = 14.dp, vertical = 6.dp), color = Color.White, fontSize = 14.sp)
                Text("Sözler", Modifier.clip(RoundedCornerShape(16.dp)).background(if (lyricsOn) Color(0x33FFFFFF) else Color.Transparent)
                    .clickable { showQueue = false; lyricsOn = true }.padding(horizontal = 14.dp, vertical = 6.dp), color = Color.White, fontSize = 14.sp)
            } }
            Spacer(Modifier.width(42.dp))
        }
        if (showQueue) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(Player.queue) { i, q ->
                    Box(Modifier.background(if (i == Player.index) Color(0x22FFFFFF) else Color.Transparent).padding(horizontal = 6.dp)) {
                        SongRow(q) { Player.play(context, Player.queue, i) }
                    }
                }
            }
        } else if (lyricsOn) {
            LyricsView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                lines = lyricLines,
                pos = Player.position.toLong(),
                onImport = { pick.launch(arrayOf("text/*", "*/*")) }
            )
        } else {
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer { scaleX = artScale * kenBurns; scaleY = artScale * kenBurns }.shadow(28.dp, RoundedCornerShape(26.dp).continuous(), spotColor = tones.main).clip(RoundedCornerShape(26.dp).continuous())
                .background(Brush.linearGradient(listOf(tones.main, tones.second))),
                contentAlignment = Alignment.Center) {
                val b = bmp
                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Text("♪", color = Color.White.copy(alpha = 0.85f), fontSize = 120.sp)
            }
            Spacer(Modifier.weight(1f))
        }
        Column(Modifier.padding(top = 18.dp, bottom = 12.dp).fillMaxWidth().glass(tones.main, RoundedCornerShape(30.dp).continuous(), elevation = 12.dp)
            .padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.artist.ifBlank { "Bilinmeyen sanatçı" }, color = MUTED, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x22FFFFFF)).clickable { Library.toggleLike(context, s) }, contentAlignment = Alignment.Center) {
                HeartIcon(if (liked) ACCENT else Color.White, 24.dp, liked)
            }
        }
        Slider(
            value = dragging ?: Player.position.toFloat(),
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let { Player.send(context, MusicService.SEEK, it.toInt()) }; dragging = null },
            valueRange = 0f..Player.duration.coerceAtLeast(1).toFloat(),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color(0x44FFFFFF)),
            modifier = Modifier.padding(top = 8.dp)
        )
        Row(Modifier.fillMaxWidth()) {
            Text(mmss((dragging ?: Player.position.toFloat()).toInt()), color = MUTED, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(mmss(Player.duration), color = MUTED, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable {
                Player.shuffle = !Player.shuffle
                if (Player.shuffle) { val cur = Player.current; val rest = Player.queue.filter { it != cur }.shuffled()
                    Player.queue = listOfNotNull(cur) + rest; Player.index = 0 }
            }, contentAlignment = Alignment.Center) { ShuffleIcon(if (Player.shuffle) ACCENT else Color.White, 24.dp) }
            Box(Modifier.size(54.dp).clip(CircleShape).clickable { Player.send(context, MusicService.PREV) }, contentAlignment = Alignment.Center) { NextIcon(Color.White, 32.dp, back = true) }
            Box(Modifier.size(74.dp).clip(CircleShape).background(Color.White).clickable { Player.send(context, MusicService.TOGGLE) }, contentAlignment = Alignment.Center) {
                if (Player.playing) PauseIcon(Color.Black, 32.dp) else PlayIcon(Color.Black, 32.dp)
            }
            Box(Modifier.size(54.dp).clip(CircleShape).clickable { Player.send(context, MusicService.NEXT) }, contentAlignment = Alignment.Center) { NextIcon(Color.White, 32.dp) }
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { Player.repeat = (Player.repeat + 1) % 3 }, contentAlignment = Alignment.Center) {
                RepeatIcon(if (Player.repeat > 0) ACCENT else Color.White, 24.dp)
                if (Player.repeat == 2) Text("1", color = ACCENT, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            ToolChip(if (Player.speed == 1f) "1x" else "${Player.speed}x") {
                Player.setSpeed(context, SPEEDS[(SPEEDS.indexOf(Player.speed) + 1) % SPEEDS.size])
            }
            ToolChip(if (Player.sleepMin == 0) "Uyku kapalı" else "Uyku ${Player.sleepMin} dk") {
                Player.setSleep(context, SLEEPS[(SLEEPS.indexOf(Player.sleepMin) + 1) % SLEEPS.size])
            }
            ToolChip("Ses bilgisi") { showInfo(s) }
        }
        }
        Spacer(Modifier.height(8.dp))
    }
    }
}
