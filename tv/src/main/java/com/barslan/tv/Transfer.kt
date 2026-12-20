package com.barslan.tv

import android.os.Bundle
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/** TV hangi uygulamadayken de olsa telefondan gelen istekleri ekranın üstünde sorar. */
class ReceiveActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inbox = Inbox.get(this)
        inbox.clearPrompt()
        setContent {
            TvTheme {
                val t by inbox.transfer.collectAsState()
                val b by inbox.browse.collectAsState()
                LaunchedEffect(t, b) {
                    if (t == null && b == null) finish()
                }
                Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.BottomEnd) {
                    Column(
                        Modifier.width(560.dp).glass(RoundedCornerShape(32.dp)).background(Color(0xE62C3048)).padding(26.dp),
                    ) {
                        val req = b
                        val tr = t
                        when {
                            req != null -> BrowsePrompt(inbox, req)
                            tr != null -> TransferPrompt(inbox, tr) { finish() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).background(Accent, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PhoneAndroid, null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 15.sp, color = Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun Buttons(vararg buttons: Pair<String, () -> Unit>) {
    val first = rememberAutoFocus()
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        buttons.forEachIndexed { i, (label, action) ->
            TvBox(shape = RoundedCornerShape(20.dp), focusRequester = if (i == 0) first else null, onClick = action) { _ ->
                Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun BrowsePrompt(inbox: Inbox, req: Inbox.BrowseRequest) {
    Header("${req.from}", "TV'deki gelen dosyaları görmek ve indirmek istiyor (30 dakika).")
    Buttons("İzin ver" to { inbox.answerBrowse(req.id, true) }, "Reddet" to { inbox.answerBrowse(req.id, false) })
}

@Composable
private fun TransferPrompt(inbox: Inbox, t: Inbox.Transfer, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val size = Formatter.formatShortFileSize(ctx, t.size)
    when (val p = t.phase) {
        Inbox.Phase.Asking -> {
            Header("${t.from} dosya gönderiyor", "${t.name} · $size")
            Buttons("Kabul et" to { inbox.accept(t.id) }, "Reddet" to { inbox.reject(t.id) })
        }
        is Inbox.Phase.Receiving -> {
            Header("Alınıyor…", t.name)
            Bar(if (t.size > 0) p.received.toFloat() / t.size else 0f, Accent, Modifier.fillMaxWidth())
            Text("${Formatter.formatShortFileSize(ctx, p.received)} / $size", fontSize = 14.sp, color = Dim, modifier = Modifier.padding(top = 8.dp))
        }
        is Inbox.Phase.Done -> {
            Header("Dosya alındı", "${t.name} · Gelen dosyalar'a kaydedildi")
            Buttons(
                "Aç" to { inbox.open(p.file); inbox.dismiss(t.id); onClose() },
                "Kapat" to { inbox.dismiss(t.id); onClose() },
            )
        }
        is Inbox.Phase.Failed -> {
            Header("Alınamadı", p.message)
            Buttons("Kapat" to { inbox.dismiss(t.id); onClose() })
        }
        Inbox.Phase.Rejected -> {
            Header("Reddedildi", t.name)
            Buttons("Kapat" to { inbox.dismiss(t.id); onClose() })
        }
    }
}

fun fileIcon(name: String): ImageVector {
    val mime = Inbox.mimeOf(name)
    return when {
        name.lowercase().endsWith(".apk") -> Icons.Rounded.Android
        mime.startsWith("image/") -> Icons.Rounded.Image
        mime.startsWith("video/") -> Icons.Rounded.VideoFile
        mime.startsWith("audio/") -> Icons.Rounded.AudioFile
        else -> Icons.Rounded.Description
    }
}

/** Launcher içindeki "Gelen dosyalar" ekranı. */
@Composable
fun FilesScreen(s: LauncherState) {
    val ctx = LocalContext.current
    val inbox = remember { Inbox.get(ctx) }
    val version by inbox.version.collectAsState()
    var files by remember { mutableStateOf(inbox.files()) }
    LaunchedEffect(version) { files = inbox.files() }
    var menu by remember { mutableStateOf<File?>(null) }
    val first = rememberAutoFocus()
    Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 32.dp)) {
        Text("Dosya aktarımı", fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text(
            "Telefonda Dosya Yöneticisi › dosyaları seç › TV'ye gönder. TV'deki dosyaları telefona almak için Dosya Yöneticisi › TV'deki dosyalar." +
                (s.net.ip?.let { "  TV adresi: $it:${inbox.port}" } ?: ""),
            fontSize = 15.sp, color = Dim, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
        )
        if (files.isEmpty()) {
            TvBox(focusRequester = first, onClick = { s.screen = Screen.Home }) { _ ->
                Text("Henüz gelen dosya yok · Geri dön", fontSize = 17.sp, modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp))
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(6.dp)) {
            items(files, key = { it.name }) { f ->
                TvBox(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), focusScale = 1.02f,
                    focusRequester = if (f == files.first()) first else null,
                    onLongClick = { menu = f },
                    onClick = { if (!inbox.open(f)) s.toast("Bu dosyayı açacak uygulama yok") },
                ) { _ ->
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(fileIcon(f.name), null, tint = Color.White, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${Formatter.formatShortFileSize(ctx, f.length())} · ${DateUtils.getRelativeTimeSpanString(f.lastModified())}",
                                fontSize = 13.sp, color = Faint,
                            )
                        }
                    }
                }
            }
        }
    }
    menu?.let { f ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { menu = null }) {
            TvTheme {
                Column(Modifier.width(380.dp).glass(RoundedCornerShape(30.dp)).background(Color(0xCC2C3048)).padding(20.dp)) {
                    Text(f.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    Buttons(
                        "Aç" to { inbox.open(f); menu = null },
                        "Sil" to { inbox.delete(f); menu = null },
                    )
                }
            }
        }
    }
}
