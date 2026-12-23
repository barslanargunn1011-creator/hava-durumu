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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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
        addOnPictureInPictureModeChangedListener { Pip.active = it.isInPictureInPictureMode }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
                    Screen(incoming) { finish() }
                }
            }
        }
    }

    // Android 12 öncesi: ana ekrana dönünce oynayan video kayan pencereye geçer
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && Pip.playing) Pip.enter(this)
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
        // Listeden açılan video bitince aynı listedeki bir sonraki (daha eski) video oynar
        val all = clips.orEmpty()
        val idx = all.indexOfFirst { it.uri == current.uri }
        val next = if (idx >= 0) all.getOrNull(idx + 1) else null
        key(current.uri) {
            VideoPlayer(current, next?.let { n -> { playing = n } }, next?.name) { if (incoming != null && current == incoming) onExit() else playing = null }
        }
        return
    }
    if (!granted) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Videolarını gösterebilmem için izin gerekiyor.")
            Button(onClick = { ask.launch(permission) }, Modifier.padding(top = 16.dp)) { Text("İzin ver") }
        }
        return
    }
    val list = clips
    // Sıralama: 0 = tarih (güne göre gruplu), 1 = ad, 2 = süre
    var sortMode by remember { mutableStateOf(0) }
    val groups = remember(list, sortMode) {
        val l = list.orEmpty()
        when (sortMode) {
            1 -> listOf("" to l.sortedBy { it.name.lowercase() })
            2 -> listOf("" to l.sortedByDescending { it.duration })
            else -> l.groupBy { dayTitle(it.date) }.toList()
        }
    }
    // Kaldığın yerden: konumu kaydedilmiş videolar (oynatıcıdan dönünce yenilenir)
    val saved = remember(list, current) { positions(context).all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap() }
    val resume = remember(list, saved) { list.orEmpty().filter { saved.containsKey(it.uri.toString()) }.take(12) }
    fun progress(c: Clip) = if (c.duration > 0) ((saved[c.uri.toString()] ?: 0L).toFloat() / c.duration).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxSize()) {
        Aurora()
        LazyVerticalGrid(
            columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(start = 12.dp, top = 18.dp, bottom = 6.dp)) {
                    Text("Videolar", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(if (list == null) "Yükleniyor…" else "${list.size} video", color = MUTED, fontSize = 14.sp)
                    var auto by remember { mutableStateOf(autoNext(context)) }
                    Row(Modifier.padding(top = 8.dp).glass(RoundedCornerShape(16.dp)).clickable { auto = !auto; setAutoNext(context, auto) }
                        .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (auto) "Otomatik sıradaki: Açık" else "Otomatik sıradaki: Kapalı", color = if (auto) Color.White else MUTED, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    var bg by remember { mutableStateOf(bgPlay(context)) }
                    val notifAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                    Row(Modifier.padding(top = 8.dp).glass(RoundedCornerShape(16.dp)).clickable {
                        bg = !bg; setBgPlay(context, bg)
                        // Bildirim (oynatma kontrolleri) için izin; reddedilirse ses yine çalar, bildirim görünmez
                        if (bg && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (bg) "Arka planda çal: Açık" else "Arka planda çal: Kapalı", color = if (bg) Color.White else MUTED, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.padding(start = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tarih", "Ad", "Süre").forEachIndexed { i, t ->
                        Text(t, Modifier.glass(RoundedCornerShape(16.dp)).clickable { sortMode = i }.padding(horizontal = 12.dp, vertical = 7.dp),
                            color = if (sortMode == i) Color.White else MUTED, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (resume.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text("Kaldığın yerden", Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(resume, key = { "r" + it.uri }) { clip ->
                            Column(Modifier.width(210.dp).glass(RoundedCornerShape(20.dp)).clickable { playing = clip }.padding(6.dp)) {
                                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(15.dp)).background(Color(0xFF1C1C22))) {
                                    Thumb(clip)
                                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
                                        Box(Modifier.fillMaxHeight().fillMaxWidth(progress(clip)).background(Color.White))
                                    }
                                }
                                Text(clip.name, Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp), color = Color.White, fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(duration((saved[clip.uri.toString()] ?: 0L)) + " / " + duration(clip.duration), Modifier.padding(start = 6.dp, bottom = 2.dp),
                                    color = MUTED, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
            groups.forEach { (day, items) ->
                if (day.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(day, Modifier.padding(start = 12.dp, top = 18.dp, bottom = 4.dp), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                items(items, key = { it.uri.toString() }) { clip ->
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1C1C22)).clickable { playing = clip }) {
                        Thumb(clip)
                        Text(duration(clip.duration), Modifier.align(Alignment.BottomEnd).padding(6.dp).glass(RoundedCornerShape(10.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        val p = progress(clip)
                        if (p > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.25f))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(p).background(Color.White))
                        }
                    }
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
