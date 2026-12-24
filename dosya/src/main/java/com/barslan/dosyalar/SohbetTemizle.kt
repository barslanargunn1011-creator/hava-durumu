package com.barslan.dosyalar

import android.media.MediaScannerConnection
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RED = Color(0xFFFF6B6B)
private val GREY = Color(0xFF9C9CA6)
private const val DAY = 24L * 60 * 60 * 1000

class ChatFile(val app: String, val file: File, val time: Long, val size: Long)

/** Sohbet uygulamalarından inen fotoğraf, video, ses ve belgeler. Mesaj yedeklerine bakılmaz. */
fun chatFiles(root: File): List<ChatFile> = chatRoots(root).flatMap { (app, dir) ->
    dir.walkTopDown().onEnter { !it.name.startsWith(".") }.filter { it.isFile && !it.name.startsWith(".") }
        .map { ChatFile(app, it, it.lastModified(), it.length()) }.toList()
}

fun oldChatBytes(root: File, days: Int): Long {
    val limit = System.currentTimeMillis() - days * DAY
    return chatFiles(root).filter { it.time < limit }.sumOf { it.size }
}

@Composable
fun ChatCleaner(root: File, onOpen: (File) -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<ChatFile>?>(null) }
    var app by remember { mutableStateOf<String?>(null) }
    var kind by remember { mutableStateOf<Kind?>(null) }
    var days by remember { mutableIntStateOf(90) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)
    LaunchedEffect(reload) { all = withContext(Dispatchers.IO) { runCatching { chatFiles(root) }.getOrDefault(emptyList()) } }

    val list = all.orEmpty()
    val limit = remember(days) { if (days == 0) Long.MAX_VALUE else System.currentTimeMillis() - days * DAY }
    val shown = remember(list, app, kind, days) {
        list.filter { (app == null || it.app == app) && (kind == null || kindOf(it.file) == kind) && it.time < limit }.sortedByDescending { it.size }
    }
    val chosen = shown.filter { it.file.path in picked }
    val total = Formatter.formatShortFileSize(c, chosen.sumOf { it.size })

    Column(Modifier.fillMaxSize()) {
        Header("Sohbet temizliği", "WhatsApp ve Telegram'dan inen eski dosyalar. Mesajlarına dokunmaz.", onBack)
        @Composable
        fun chips(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
        val apps = list.map { it.app }.distinct()
        if (apps.size > 1) chips {
            Chip("Tümü", app == null) { app = null; picked = emptySet() }
            apps.forEach { a -> Chip(a, app == a) { app = a; picked = emptySet() } }
        }
        chips {
            listOf(0 to "Tüm zamanlar", 30 to "1 aydan eski", 90 to "3 aydan eski", 180 to "6 aydan eski", 365 to "1 yıldan eski").forEach { (d, t) ->
                Chip(t, days == d) { days = d; picked = emptySet() }
            }
        }
        chips {
            Chip("Her tür", kind == null) { kind = null; picked = emptySet() }
            listOf(Kind.IMAGE, Kind.VIDEO, Kind.MUSIC, Kind.DOC).forEach { k -> Chip(k.title, kind == k) { kind = k; picked = emptySet() } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp)) {
            Text("${shown.size} dosya · ${Formatter.formatShortFileSize(c, shown.sumOf { it.size })}", Modifier.weight(1f).padding(top = 8.dp), color = GREY, fontSize = 14.sp)
            if (shown.isNotEmpty()) Chip(if (chosen.size == shown.size) "Seçimi kaldır" else "Tümünü seç", false) {
                picked = if (chosen.size == shown.size) emptySet() else shown.map { it.file.path }.toSet()
            }
        }
        if (all == null || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f)) {
            if (all != null && shown.isEmpty()) item {
                Text(if (list.isEmpty()) "WhatsApp ya da Telegram dosyası bulunamadı." else "Bu seçime uyan dosya yok.", Modifier.padding(24.dp), color = GREY)
            }
            items(shown, key = { it.file.path }) { f ->
                val p = f.file.path
                SimpleFileRow(f.file, f.app + "  |  " + fileDetail(c, f.time, f.size), if (p in picked) "✓" else null, selectable = true,
                    trailing = { TextButton(onClick = { onOpen(f.file) }) { Text("Aç", color = GREY, fontSize = 13.sp) } }) {
                    picked = if (p in picked) picked - p else picked + p
                }
            }
        }
        Button(enabled = chosen.isNotEmpty() && !busy, onClick = { confirm = true }, colors = ButtonDefaults.buttonColors(containerColor = RED),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp), shape = RoundedCornerShape(26.dp)) {
            Text(if (chosen.isEmpty()) "Silinecek dosya seç" else "${chosen.size} dosyayı sil ($total)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("${chosen.size} dosya kalıcı olarak silinsin mi?") },
        text = { Text("$total yer açılacak. Bu dosyalar sohbetin içinde de açılmaz ve Silinenler'e gitmez; geri getirilemez.") },
        confirmButton = { TextButton(onClick = {
            confirm = false; busy = true
            val gone = chosen.map { it.file }
            scope.launch {
                val failed = withContext(Dispatchers.IO) { gone.count { !it.delete() } }
                MediaScannerConnection.scanFile(c, gone.map { it.path }.toTypedArray(), null, null)
                busy = false; picked = emptySet(); reload++
                Toast.makeText(c, if (failed == 0) "$total yer açıldı" else "$failed dosya silinemedi", Toast.LENGTH_SHORT).show()
            }
        }) { Text("Sil", color = RED) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Vazgeç") } })
}
