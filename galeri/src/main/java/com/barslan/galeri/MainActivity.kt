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
import androidx.compose.ui.text.font.FontWeight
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
    var album by remember { mutableStateOf<Long?>(null) }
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
            album = found.albumId
            open = media.filter { !it.trashed && it.albumId == found.albumId }.indexOf(found)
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
    val shown = when {
        album != null -> live.filter { it.albumId == album }
        tab == 2 -> live.filter { it.favorite }
        tab == 3 -> media.filter { it.trashed }
        else -> live
    }
    if (open != null && shown.isEmpty()) open = null
    val index = open
    if (index != null && shown.isNotEmpty()) {
        BackHandler { if (incoming != null) onExit() else open = null }
        Viewer(shown, index.coerceAtMost(shown.lastIndex)) { reload++ }
        return
    }

    Column(Modifier.fillMaxSize()) {
        if (album != null) {
            BackHandler { album = null }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { album = null }) { Text("‹ Geri", fontSize = 18.sp) }
                Text(shown.firstOrNull()?.album ?: "", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            TabRow(selectedTabIndex = tab, containerColor = Color.Black) {
                listOf("Fotoğraf", "Albüm", "Favori", "Çöp").forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title, fontSize = 15.sp, maxLines = 1) })
                }
            }
        }
        when {
            album == null && tab == 1 -> Albums(live) { album = it }
            shown.isEmpty() -> Text(
                when (tab) {
                    2 -> "Henüz favorin yok."
                    3 -> "Çöp kutusu boş."
                    else -> "Henüz fotoğraf yok."
                },
                Modifier.padding(24.dp)
            )
            else -> Grid(shown) { open = it }
        }
    }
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

@Composable
private fun Grid(list: List<Media>, onOpen: (Int) -> Unit) {
    val groups = remember(list) {
        list.withIndex().groupBy { dayTitle(it.value.date) }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(92.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        groups.forEach { (day, entries) ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(day, Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
            }
            items(entries, key = { it.value.uri.toString() }) {
                Box(Modifier.aspectRatio(1f).clickable { onOpen(it.index) }) {
                    Thumb(it.value)
                    if (it.value.video) Text("▶", Modifier.align(Alignment.Center), fontSize = 28.sp)
                }
            }
        }
    }
}

@Composable
private fun Albums(media: List<Media>, onOpen: (Long) -> Unit) {
    val albums = remember(media) { media.groupBy { it.albumId }.values.toList() }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(albums, key = { it.first().albumId }) { list ->
            Column(Modifier.clickable { onOpen(list.first().albumId) }) {
                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp))) { Thumb(list.first()) }
                Text(list.first().album, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    "${list.size} · ${list.first().folder}",
                    fontSize = 12.sp, color = Color.Gray, maxLines = 1
                )
            }
        }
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
