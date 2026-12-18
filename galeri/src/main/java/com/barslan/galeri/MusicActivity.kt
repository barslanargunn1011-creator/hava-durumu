package com.barslan.galeri

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val BG = Color(0xFF0D0B12)
private val CARD = Color(0xFF1A1622)
private val MUTED = Color(0xFF9A93A8)
private val ACCENT = Color(0xFF9B7BFF)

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
            MaterialTheme(colorScheme = darkColorScheme(primary = ACCENT)) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) { MusicScreen() }
            }
        }
    }
}

private val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
private fun MusicScreen() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED) }
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    var query by remember { mutableStateOf("") }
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

    if (full && Player.current != null) {
        BackHandler { full = false }
        NowPlaying { full = false }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Text("Müzik", Modifier.padding(start = 24.dp, top = 20.dp), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        if (!granted) {
            Column(Modifier.padding(24.dp)) {
                Text("Şarkılarını gösterebilmem için izin gerekiyor.", color = MUTED)
                Button(onClick = { ask.launch(arrayOf(audioPermission)) }, Modifier.padding(top = 12.dp)) { Text("İzin ver") }
            }
            return@Column
        }
        BasicTextField(
            query, { query = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(ACCENT),
            modifier = Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(22.dp)).background(CARD).padding(horizontal = 18.dp, vertical = 12.dp),
            decorationBox = { inner -> if (query.isEmpty()) Text("🔍  Şarkı ya da sanatçı ara", color = MUTED); inner() }
        )
        val all = songs
        val list = all.orEmpty().filter { query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true) }
        Text(
            if (all == null) "Yükleniyor…" else "${list.size} şarkı",
            Modifier.padding(start = 24.dp, bottom = 4.dp), color = MUTED, fontSize = 13.sp
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
            itemsIndexed(list, key = { _, s -> s.uri.toString() }) { i, s ->
                val on = Player.current?.uri == s.uri
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) CARD else Color.Transparent)
                        .clickable { Player.play(context, list, i) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF6E4BFF), Color(0xFFE0569A)))),
                        contentAlignment = Alignment.Center
                    ) { Text(if (on && Player.playing) "♫" else "♪", color = Color.White, fontSize = 20.sp) }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(s.title, color = if (on) ACCENT else Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(s.artist, s.album).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Bilinmeyen sanatçı" },
                            color = MUTED, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(mmss(s.duration.toInt()), color = MUTED, fontSize = 12.sp)
                }
            }
        }
        Player.current?.let { s ->
            Row(
                Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(20.dp)).background(CARD)
                    .clickable { full = true }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.artist.ifBlank { "Bilinmeyen sanatçı" }, color = MUTED, fontSize = 12.sp, maxLines = 1)
                }
                Controls(small = true)
            }
        }
    }
}

@Composable
private fun Controls(small: Boolean) {
    val context = LocalContext.current
    val size = if (small) 40.dp else 72.dp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (small) 2.dp else 28.dp)) {
        TextButton(onClick = { Player.send(context, MusicService.PREV) }) { Text("⏮", color = Color.White, fontSize = if (small) 18.sp else 30.sp) }
        Box(
            Modifier.size(size).clip(CircleShape).background(if (small) Color.Transparent else ACCENT)
                .clickable { Player.send(context, MusicService.TOGGLE) },
            contentAlignment = Alignment.Center
        ) { Text(if (Player.playing) "⏸" else "▶", color = Color.White, fontSize = if (small) 22.sp else 34.sp) }
        TextButton(onClick = { Player.send(context, MusicService.NEXT) }) { Text("⏭", color = Color.White, fontSize = if (small) 18.sp else 30.sp) }
    }
}

@Composable
private fun NowPlaying(onClose: () -> Unit) {
    val context = LocalContext.current
    val s = Player.current ?: return
    var dragging by remember { mutableStateOf<Float?>(null) }
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = onClose) { Text("⌄", color = Color.White, fontSize = 30.sp) }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth(0.8f).aspectRatio(1f).clip(RoundedCornerShape(32.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF6E4BFF), Color(0xFFE0569A), Color(0xFFFF9A4D)))),
            contentAlignment = Alignment.Center
        ) { Text("♫", color = Color.White.copy(alpha = 0.9f), fontSize = 110.sp) }
        Spacer(Modifier.height(32.dp))
        Text(s.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(s.artist.ifBlank { "Bilinmeyen sanatçı" }, color = MUTED, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(24.dp))
        Slider(
            value = dragging ?: Player.position.toFloat(),
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let { Player.send(context, MusicService.SEEK, it.toInt()) }; dragging = null },
            valueRange = 0f..Player.duration.coerceAtLeast(1).toFloat()
        )
        Row(Modifier.fillMaxWidth()) {
            Text(mmss((dragging ?: Player.position.toFloat()).toInt()), color = MUTED, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(mmss(Player.duration), color = MUTED, fontSize = 12.sp)
        }
        Spacer(Modifier.height(20.dp))
        Controls(small = false)
        Spacer(Modifier.weight(1f))
    }
}
