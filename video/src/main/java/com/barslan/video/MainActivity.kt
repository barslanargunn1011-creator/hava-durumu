package com.barslan.video

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Clip(val uri: Uri, val name: String, val date: Long, val duration: Long, val folder: String)

private val MUTED = Color(0xFF9C9CA6)
private val turkish = Locale("tr", "TR")

private fun loadClips(context: Context): List<Clip> {
    val list = mutableListOf<Clip>()
    context.contentResolver.query(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        arrayOf("_id", "_display_name", "datetaken", "date_added", "duration", "relative_path"),
        null, null, null
    )?.use { c ->
        while (c.moveToNext()) {
            val taken = c.getLong(2)
            list.add(Clip(
                ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0)),
                c.getString(1).orEmpty(), if (taken > 0) taken else c.getLong(3) * 1000, c.getLong(4),
                c.getString(5).orEmpty().trimEnd('/')
            ))
        }
    }
    return list.sortedByDescending { it.date }
}

private fun duration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private fun dayTitle(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (day) {
        today -> "Bugün"
        today.minusDays(1) -> "Dün"
        else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", turkish))
    }
}

private val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Başka bir uygulamadan açılan video doğrudan oynatılır
        val incoming = intent?.data?.takeIf { intent.action == Intent.ACTION_VIEW }?.let { uri ->
            val name = runCatching {
                contentResolver.query(uri, arrayOf("_display_name"), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment.orEmpty()
            Clip(uri, name, 0, 0, "")
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
                    Box(Modifier.safeDrawingPadding()) { Screen(incoming) { finish() } }
                }
            }
        }
    }
}

@Composable
private fun Screen(incoming: Clip?, onExit: () -> Unit) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(incoming) }
    var granted by remember { mutableStateOf(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) }
    var clips by remember { mutableStateOf<List<Clip>?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted && incoming == null) ask.launch(permission) }
    LaunchedEffect(granted) { if (granted) clips = withContext(Dispatchers.IO) { loadClips(context) } }

    val current = playing
    if (current != null) {
        BackHandler { if (incoming != null && current == incoming) onExit() else playing = null }
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(current.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (current.folder.isNotEmpty()) Text(current.folder, color = MUTED, fontSize = 12.sp, maxLines = 1)
            }
            Box(Modifier.weight(1f)) { key(current.uri) { VideoPlayer(current) } }
        }
        return
    }
    if (!granted) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Videolarını gösterebilmem için izin gerekiyor.")
            Button(onClick = { ask.launch(permission) }, Modifier.padding(top = 16.dp)) { Text("İzin ver") }
        }
        return
    }
    val list = clips
    val groups = remember(list) { list.orEmpty().groupBy { dayTitle(it.date) } }
    LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(start = 24.dp, top = 24.dp, bottom = 8.dp)) {
                Text("Videolar", fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(if (list == null) "Yükleniyor…" else "${list.size} video", color = MUTED, fontSize = 14.sp)
            }
        }
        groups.forEach { (day, items) ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(day, Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp), fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            items(items, key = { it.uri.toString() }) { clip ->
                Box(Modifier.aspectRatio(1f).background(Color(0xFF1C1C22)).clickable { playing = clip }) {
                    Thumb(clip)
                    Text(
                        "▶ " + duration(clip.duration), Modifier.align(Alignment.BottomStart).padding(6.dp),
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 6f))
                    )
                }
            }
        }
    }
}

@Composable
private fun Thumb(clip: Clip) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, clip.uri) {
        value = withContext(Dispatchers.IO) { runCatching { context.contentResolver.loadThumbnail(clip.uri, Size(320, 320), null) }.getOrNull() }
    }
    bmp?.let { Image(it.asImageBitmap(), clip.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}
