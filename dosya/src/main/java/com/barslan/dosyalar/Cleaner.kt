package com.barslan.dosyalar

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CARD = Color(0xFF1D1D22)
private val MUTED = Color(0xFF9C9CA6)
private val BLUE = Color(0xFF3D7BFF)
private val RED = Color(0xFFFF6B6B)

/** Türleri seçip o türlerdeki dosyaları büyükten küçüğe listeler ve toplu siler. */
@Composable
fun Cleaner(root: File, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kinds by remember { mutableStateOf(setOf(Kind.VIDEO)) }
    var files by remember { mutableStateOf<List<Pair<File, Long>>>(emptyList()) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var loading by remember { mutableStateOf(true) }
    var confirm by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }

    LaunchedEffect(kinds, reload) {
        loading = true
        selected = emptySet()
        val types = kinds.flatMap { it.exts }.toSet()
        files = withContext(Dispatchers.IO) {
            findByType(root, types).map { it to it.length() }.sortedByDescending { it.second }
        }
        loading = false
    }
    val chosen = files.filter { it.first.path in selected }
    val chosenSize = chosen.sumOf { it.second }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹", fontSize = 28.sp, color = Color.White) }
            Text("Temizle", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Text("Silmek istediğin dosya türlerini seç", Modifier.padding(horizontal = 24.dp), color = MUTED, fontSize = 14.sp)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Kind.entries.filter { it != Kind.OTHER }.forEach { k ->
                val on = k in kinds
                Row(
                    Modifier.clip(RoundedCornerShape(22.dp)).background(if (on) k.color.copy(alpha = 0.25f) else CARD)
                        .border(1.5.dp, if (on) k.color else Color.Transparent, RoundedCornerShape(22.dp))
                        .clickable { kinds = if (on) kinds - k else kinds + k }
                        .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KindIcon(k, 24.dp)
                    Text(k.title, Modifier.padding(start = 6.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${files.size} dosya · ${Formatter.formatShortFileSize(context, files.sumOf { it.second })}",
                color = MUTED, fontSize = 14.sp, modifier = Modifier.weight(1f)
            )
            if (files.isNotEmpty()) {
                val all = selected.size == files.size
                Text(
                    if (all) "Seçimi kaldır" else "Tümünü seç",
                    Modifier.clip(RoundedCornerShape(20.dp)).background(CARD)
                        .clickable { selected = if (all) emptySet() else files.map { it.first.path }.toSet() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    color = Color.White, fontSize = 14.sp
                )
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
        LazyColumn(Modifier.weight(1f)) {
            if (!loading && files.isEmpty()) item {
                Text(if (kinds.isEmpty()) "Bir tür seç." else "Bu türde dosya yok.", Modifier.padding(24.dp), color = MUTED)
            }
            items(files, key = { it.first.path }) { (f, size) ->
                val on = f.path in selected
                Row(
                    Modifier.fillMaxWidth().clickable { selected = if (on) selected - f.path else selected + f.path }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KindIcon(kindOf(f), 44.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(f.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            Formatter.formatShortFileSize(context, size) + "  ·  " + (f.parentFile?.path?.removePrefix(root.path)?.trim('/')?.ifEmpty { "Dahili depolama" } ?: ""),
                            color = MUTED, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        Modifier.size(26.dp).clip(CircleShape)
                            .then(if (on) Modifier.background(BLUE) else Modifier.border(2.dp, MUTED, CircleShape)),
                        contentAlignment = Alignment.Center
                    ) { if (on) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
        Button(
            enabled = chosen.isNotEmpty(), onClick = { confirm = true },
            colors = ButtonDefaults.buttonColors(containerColor = RED),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp), shape = RoundedCornerShape(26.dp)
        ) {
            Text(
                if (chosen.isEmpty()) "Silinecek dosya seç" else "${chosen.size} dosyayı sil (${Formatter.formatShortFileSize(context, chosenSize)})",
                fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("${chosen.size} dosya kalıcı olarak silinsin mi?") },
        text = { Text("${Formatter.formatShortFileSize(context, chosenSize)} yer açılacak. Silinen dosyalar geri getirilemez.") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                val list = chosen.map { it.first }
                scope.launch {
                    withContext(Dispatchers.IO) { list.forEach { runCatching { it.delete() } } }
                    reload++
                }
            }) { Text("Sil", color = RED) }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Vazgeç") } }
    )
}
