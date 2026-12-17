package com.barslan.galeri

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val view = intent?.action == Intent.ACTION_VIEW || intent?.action == "com.android.camera.action.REVIEW"
        val incoming = if (view) intent.data else null
        val type = intent?.type
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color.Black) {
                    Box(Modifier.safeDrawingPadding()) { Gallery(resumes, incoming, type) { finish() } }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }
}

private val permissions = if (Build.VERSION.SDK_INT >= 33) {
    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
} else {
    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun allowed(context: Context): Boolean {
    val list = permissions.toMutableList()
    if (Build.VERSION.SDK_INT >= 34) list.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    return list.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}

private val turkish = Locale("tr", "TR")

@Composable
private fun Gallery(resumes: Int, incoming: Uri?, type: String?, onExit: () -> Unit) {
    val context = LocalContext.current
    var media by remember { mutableStateOf<List<Media>>(emptyList()) }
    var granted by remember { mutableStateOf(allowed(context)) }
    var tab by remember { mutableIntStateOf(0) }
    var album by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    var handled by remember { mutableStateOf(incoming == null) }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = allowed(context)
        reload++
    }
    LaunchedEffect(Unit) { if (!granted) ask.launch(permissions) }
    LaunchedEffect(resumes, reload) {
        granted = allowed(context)
        if (granted) {
            media = withContext(Dispatchers.IO) { loadMedia(context) }
            loaded = true
        }
    }

    // Kamera ya da başka bir uygulama bir dosya açtırdıysa
    if (incoming != null && !handled) {
        val id = if (incoming.authority == "media") incoming.lastPathSegment?.toLongOrNull() else null
        val found = media.firstOrNull { it.id == id && !it.trashed }
        if (found != null) {
            album = "b:${found.albumId}"
            open = listFor("b:${found.albumId}", media).indexOf(found)
            handled = true
        } else if (!granted || loaded || id == null) {
            BackHandler { onExit() }
            val item = remember { externalMedia(context, incoming, type) }
            Column(Modifier.fillMaxSize()) {
                Text(item.name, Modifier.padding(12.dp), maxLines = 1)
                Box(Modifier.weight(1f)) { if (item.video) VideoPlayer(item) else Zoomable(item) }
            }
        }
        return
    }

    if (!granted) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Fotoğraflarını gösterebilmem için izin gerekiyor.")
            Spacer(Modifier.height(16.dp))
            Button(onClick = { ask.launch(permissions) }) { Text("İzin ver") }
        }
        return
    }

    val live = media.filter { !it.trashed }
    val shown = album?.let { listFor(it, media) } ?: live
    if (open != null && shown.isEmpty()) open = null
    val index = open
    if (index != null && shown.isNotEmpty()) {
        BackHandler { if (incoming != null) onExit() else open = null }
        Viewer(shown, index.coerceAtMost(shown.lastIndex)) { reload++ }
        return
    }

    Column(Modifier.fillMaxSize()) {
        val key = album
        Box(Modifier.weight(1f)) {
            when {
                key != null -> {
                    BackHandler { album = null }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { album = null }) { Text("‹", fontSize = 32.sp, color = Color.White) }
                            Column {
                                Text(albumTitle(key, media), fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text("${shown.size} öge", fontSize = 13.sp, color = MUTED)
                            }
                        }
                        if (shown.isEmpty()) {
                            Text(if (key == "trash") "Çöp kutusu boş." else "Burada bir şey yok.", Modifier.padding(24.dp), color = MUTED)
                        } else {
                            Grid(shown, null) { open = it }
                        }
                    }
                }
                tab == 1 -> Albums(media) { album = it }
                live.isEmpty() -> Text("Henüz fotoğraf yok.", Modifier.padding(24.dp), color = MUTED)
                else -> Grid(live, "Fotoğraflar") { open = it }
            }
        }
        if (key == null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                NavItem("Fotoğraflar", tab == 0, Modifier.weight(1f), { PictureIcon(it) }) { tab = 0 }
                NavItem("Albümler", tab == 1, Modifier.weight(1f), { StackIcon(it) }) { tab = 1 }
            }
        }
    }
}

private val MUTED = Color(0xFF9C9CA6)
private val ACCENT = Color(0xFF9FB4FF)

/** Albüm anahtarları: all, fav, camera, video, shots, trash ya da b:<klasör id>. */
private fun listFor(key: String, media: List<Media>): List<Media> {
    val live = media.filter { !it.trashed }
    return when (key) {
        "all" -> live
        "fav" -> live.filter { it.favorite }
        "camera" -> live.filter { it.folder.equals("DCIM/Camera", ignoreCase = true) }
        "video" -> live.filter { it.video }
        "shots" -> live.filter { isScreenshot(it) }
        "trash" -> media.filter { it.trashed }
        else -> {
            val id = key.removePrefix("b:").toLongOrNull()
            live.filter { it.albumId == id }
        }
    }
}

private fun isScreenshot(m: Media) =
    m.folder.contains("Screenshots", ignoreCase = true) || m.folder.contains("ScreenRecord", ignoreCase = true)

private fun albumTitle(key: String, media: List<Media>) = when (key) {
    "all" -> "Tüm fotoğraflar"
    "fav" -> "Favoriler"
    "camera" -> "Kamera"
    "video" -> "Videolar"
    "shots" -> "Ekran görüntüleri"
    "trash" -> "Çöp kutusu"
    else -> media.firstOrNull { "b:${it.albumId}" == key }?.album ?: ""
}

/** "Bugün", "Dün", bu yılsa "15 Aralık", eskiyse "15 Aralık 2025". */
private fun dayTitle(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when {
        day == today -> "Bugün"
        day == today.minusDays(1) -> "Dün"
        else -> day.format(
            DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", turkish)
        )
    }
}

private fun duration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun Grid(list: List<Media>, title: String?, onOpen: (Int) -> Unit) {
    val groups = remember(list) { list.withIndex().groupBy { dayTitle(it.value.date) } }
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (title != null) item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                title, Modifier.padding(start = 24.dp, top = 24.dp, bottom = 8.dp),
                fontSize = 38.sp, fontWeight = FontWeight.Bold
            )
        }
        groups.forEach { (day, entries) ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                // Gün başlığı ve o gün fotoğrafların geldiği albümler
                val sources = entries.map { it.value.album }.distinct().take(3).joinToString(", ")
                Row(
                    Modifier.padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(day, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    if (sources.isNotEmpty()) {
                        Text("  |  ", color = MUTED, fontSize = 18.sp)
                        Text(sources, color = MUTED, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            items(entries, key = { it.value.uri.toString() }) {
                Box(Modifier.aspectRatio(1f).clickable { onOpen(it.index) }) {
                    Thumb(it.value)
                    if (it.value.video) {
                        Text(
                            "▶ " + duration(it.value.duration),
                            Modifier.align(Alignment.BottomStart).padding(6.dp),
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 6f))
                        )
                    }
                    if (it.value.favorite) {
                        Text("♥", Modifier.align(Alignment.BottomEnd).padding(6.dp), color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

private data class AlbumCard(val key: String, val title: String, val items: List<Media>, val cover: Media?)

@Composable
private fun Albums(media: List<Media>, onOpen: (String) -> Unit) {
    val sections = remember(media) {
        val live = media.filter { !it.trashed }
        val main = listOf("all", "fav", "camera", "video", "shots", "trash").mapNotNull { key ->
            val items = listFor(key, media)
            if (items.isEmpty() && key !in setOf("all", "fav", "trash")) null
            else AlbumCard(key, albumTitle(key, media), items, items.firstOrNull())
        }
        val buckets = live.groupBy { it.albumId }.values
            .filter { list -> list.first().folder != "DCIM/Camera" && !isScreenshot(list.first()) }
            .map { AlbumCard("b:${it.first().albumId}", it.first().album, it, it.first()) }
        // Kullanıcının oluşturduğu albümler ile uygulama albümleri ayrı
        val mine = buckets.filter {
            val f = it.cover?.folder.orEmpty()
            f.startsWith("Pictures/Gallery/owner", ignoreCase = true) ||
                (f.startsWith("DCIM/", ignoreCase = true) && f.count { c -> c == '/' } == 1) ||
                (f.startsWith("Pictures/", ignoreCase = true) && f.count { c -> c == '/' } == 1)
        }.sortedByDescending { it.cover?.date }
        val others = (buckets - mine.toSet()).sortedByDescending { it.items.size }
        listOf("" to main, "Albümlerim" to mine, "Diğer albümler" to others).filter { it.second.isNotEmpty() }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Albümler", Modifier.padding(start = 8.dp, top = 24.dp, bottom = 16.dp), fontSize = 38.sp, fontWeight = FontWeight.Bold)
        }
        sections.forEach { (header, cards) ->
            if (header.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color(0xFF26262C))
                    Text(header, Modifier.padding(start = 4.dp, bottom = 8.dp), color = ACCENT, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            items(cards, key = { it.key }) { card ->
                Column(Modifier.clickable { onOpen(card.key) }.padding(bottom = 10.dp)) {
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1C1C22))) {
                        card.cover?.let { Thumb(it) }
                        val badge = when (card.key) { "fav" -> "♥"; "trash" -> "🗑"; else -> if (card.cover?.video == true) "▶" else "" }
                        if (badge.isNotEmpty()) Text(
                            badge, Modifier.align(Alignment.BottomStart).padding(8.dp), color = Color.White, fontSize = 18.sp,
                            style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 6f))
                        )
                    }
                    Text(
                        card.title, Modifier.padding(top = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Text("${card.items.size}", color = MUTED, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun NavItem(title: String, selected: Boolean, modifier: Modifier, icon: @Composable (Color) -> Unit, onClick: () -> Unit) {
    val color = if (selected) Color.White else MUTED
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        icon(color)
        Text(title, color = color, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun PictureIcon(color: Color) {
    Canvas(Modifier.size(26.dp)) {
        val w = size.width
        drawRoundRect(color, Offset(w * 0.08f, w * 0.16f), Size(w * 0.84f, w * 0.68f), CornerRadius(w * 0.1f), style = Stroke(w * 0.08f))
        drawPath(Path().apply {
            moveTo(w * 0.18f, w * 0.74f); lineTo(w * 0.4f, w * 0.46f); lineTo(w * 0.56f, w * 0.62f)
            lineTo(w * 0.66f, w * 0.52f); lineTo(w * 0.82f, w * 0.74f); close()
        }, color)
    }
}

@Composable
private fun StackIcon(color: Color) {
    Canvas(Modifier.size(26.dp)) {
        val w = size.width
        drawRoundRect(color.copy(alpha = 0.6f), Offset(w * 0.2f, w * 0.1f), Size(w * 0.6f, w * 0.12f), CornerRadius(w * 0.05f))
        drawRoundRect(color, Offset(w * 0.08f, w * 0.28f), Size(w * 0.84f, w * 0.6f), CornerRadius(w * 0.12f))
    }
}

@Composable
private fun Thumb(item: Media) {
    val context = LocalContext.current
    val image by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) { thumbnail(context, item.uri) }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF222222))) {
        image?.let {
            Image(it.asImageBitmap(), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun Viewer(list: List<Media>, start: Int, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState(initialPage = start) { list.size }
    var info by remember { mutableStateOf(false) }
    val item = list[pager.currentPage.coerceIn(0, list.lastIndex)]

    // Onayları Android kendisi sorar
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) onDeleted()
    }
    fun run(request: PendingIntent) =
        confirm.launch(IntentSenderRequest.Builder(request.intentSender).build())
    val resolver = context.contentResolver

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(item.name, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(item.folder, fontSize = 12.sp, color = Color.Gray, maxLines = 1)
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            val m = list[page]
            if (!m.video) {
                Zoomable(m)
            } else if (pager.settledPage == page && !m.trashed) {
                key(m.uri) { VideoPlayer(m) }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Thumb(m)
                    Text("▶", fontSize = 72.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            if (item.trashed) {
                TextButton(onClick = { run(MediaStore.createTrashRequest(resolver, listOf(item.uri), false)) }) {
                    Text("Geri yükle")
                }
                TextButton(onClick = { run(MediaStore.createDeleteRequest(resolver, listOf(item.uri))) }) {
                    Text("Kalıcı sil", color = Color(0xFFFF6B6B))
                }
            } else {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType(if (item.video) "video/*" else "image/*")
                        .putExtra(Intent.EXTRA_STREAM, item.uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, "Paylaş"))
                }) { Text("Paylaş") }
                TextButton(onClick = {
                    run(MediaStore.createFavoriteRequest(resolver, listOf(item.uri), !item.favorite))
                }) { Text(if (item.favorite) "♥ Favori" else "♡ Favori") }
                TextButton(onClick = { info = true }) { Text("Bilgi") }
                TextButton(onClick = { run(MediaStore.createTrashRequest(resolver, listOf(item.uri), true)) }) {
                    Text("Çöpe at", color = Color(0xFFFF6B6B))
                }
            }
        }
    }

    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            confirmButton = { TextButton(onClick = { info = false }) { Text("Tamam") } },
            title = { Text(item.name) },
            text = {
                Text(
                    "Tarih: ${SimpleDateFormat("d MMMM yyyy HH:mm", turkish).format(Date(item.date))}\n" +
                        "Klasör: ${item.folder}\nBoyut: ${Formatter.formatFileSize(context, item.size)}"
                )
            }
        )
    }
}

@Composable
private fun Zoomable(item: Media) {
    val context = LocalContext.current
    val image by produceState<Bitmap?>(null, item.uri) {
        value = withContext(Dispatchers.IO) { fullImage(context, item.uri) }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    // Tek parmak kaydırma, yakınlaştırılmamışken sayfa değiştirir
                    if (event.changes.size > 1 || scale > 1f) {
                        scale = (scale * event.calculateZoom()).coerceIn(1f, 6f)
                        offset = if (scale == 1f) Offset.Zero else offset + event.calculatePan()
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    ) {
        image?.let {
            Image(
                it.asImageBitmap(), item.name,
                Modifier.fillMaxSize().graphicsLayer(
                    scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y
                ),
                contentScale = ContentScale.Fit
            )
        }
    }
}
