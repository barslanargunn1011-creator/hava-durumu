package com.barslan.dosyalar

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import kotlinx.coroutines.withContext

private val USAGE_CARD = Color(0xFF1D1D22)
private val USAGE_MUTED = Color(0xFF9C9CA6)
private val USAGE_BAR = Color(0xFF3D7BFF)

/** Klasör toplam boyutu. Gizli ve sistem klasörleri, çöp kutusu atlanır. */
fun folderBytes(f: File): Long =
    if (f.isFile) f.length()
    else f.walkTopDown().onEnter { it == f || (!it.name.startsWith(".") && it.name != "Android") }
        .filter { it.isFile }.sumOf { it.length() }

/**
 * Yer analizi: her klasörün ne kadar yer kapladığını büyükten küçüğe listeler.
 * Bir klasöre dokununca içine girilir; geri tuşu bir üst klasöre döner.
 */
@Composable
fun FolderUsage(root: File, onBack: () -> Unit) {
    val context = LocalContext.current
    var at by remember(root) { mutableStateOf(root) }
    var rows by remember { mutableStateOf<List<Pair<File, Long>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    BackHandler { if (at == root) onBack() else at = at.parentFile ?: root }

    LaunchedEffect(at) {
        loading = true
        rows = withContext(Dispatchers.IO) {
            at.listFiles().orEmpty()
                .filter { !it.name.startsWith(".") && it.name != "Android" && it.name != TRASH_NAME }
                .map { it to folderBytes(it) }
                .sortedByDescending { it.second }
        }
        loading = false
    }

    val total = rows.sumOf { it.second }.coerceAtLeast(1L)
    val largest = rows.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (at == root) onBack() else at = at.parentFile ?: root }) {
                Text("‹", fontSize = 28.sp, color = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text("Yer analizi", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    if (at == root) "Ana klasör" else at.name,
                    color = USAGE_MUTED, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!loading) {
            Text(
                "Toplam " + Formatter.formatShortFileSize(context, rows.sumOf { it.second }),
                Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = USAGE_MUTED, fontSize = 14.sp
            )
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = USAGE_BAR)
            }
            rows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Bu klasörde öğe yok.", color = USAGE_MUTED)
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(rows, key = { it.first.path }) { (f, size) ->
                    val isDir = f.isDirectory
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
                            .clip(RoundedCornerShape(20.dp)).background(USAGE_CARD)
                            .clickable(enabled = isDir) { at = f }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isDir) "📁" else "📄", fontSize = 20.sp
                            )
                            Text(
                                f.name, Modifier.weight(1f).padding(start = 12.dp),
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(Formatter.formatShortFileSize(context, size), color = USAGE_MUTED, fontSize = 13.sp)
                        }
                        // Büyüklüğe göre çubuk: en büyük satır tam dolu
                        Row(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(Color(0x22FFFFFF))) {
                            val f1 = (size.toFloat() / largest).coerceIn(0.01f, 1f)
                            Box(Modifier.weight(f1).fillMaxHeight().background(USAGE_BAR))
                            Spacer(Modifier.weight((1f - f1).coerceAtLeast(0.0001f)))
                        }
                        val hint = if (isDir && size > 0) " · içine girmek için dokun" else ""
                        Text(
                            "%${size * 100 / total}$hint",
                            Modifier.padding(top = 6.dp), color = USAGE_MUTED, fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}
