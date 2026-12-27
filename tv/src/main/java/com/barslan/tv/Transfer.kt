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
                    if ((t == null || t?.quiet == true) && b == null) finish()
                }
                // Geri tuşu "Reddet" demektir; telefon boşuna beklemesin.
                androidx.activity.compose.BackHandler {
                    inbox.browse.value?.let { inbox.answerBrowse(it.id, false) }
                    inbox.transfer.value?.let { inbox.dismiss(it.id) }
                    finish()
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
    val armed = rememberMenuArmed()
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        buttons.forEachIndexed { i, (label, action) ->
            TvBox(shape = RoundedCornerShape(20.dp), focusRequester = if (i == 0) first else null, onClick = { if (armed) action() }) { _ ->
                Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun BrowsePrompt(inbox: Inbox, req: Inbox.BrowseRequest) {
    Header("${req.from}", if (req.apps) "TV'deki uygulamaları görmek ve açmak istiyor." else "TV'deki gelen dosyaları görmek ve indirmek istiyor (30 dakika).")
    if (req.apps) {
        Text("Bu telefon artık sormadan dosya gönderip gelen dosyalara bakabilir ve uygulama açabilir. İzni Ayarlar › Dosya aktarımı'ndan kaldırabilirsin.", fontSize = 14.sp, color = Dim, modifier = Modifier.padding(bottom = 16.dp))
        Buttons("Her zaman izin ver" to { inbox.answerBrowse(req.id, true, true) }, "Reddet" to { inbox.answerBrowse(req.id, false) })
    } else Buttons(*listOfNotNull(
        "İzin ver" to { inbox.answerBrowse(req.id, true) },
        if (req.canTrust) "Her zaman" to { inbox.answerBrowse(req.id, true, true) } else null,
        "Reddet" to { inbox.answerBrowse(req.id, false) },
    ).toTypedArray())
}

@Composable
private fun TransferPrompt(inbox: Inbox, t: Inbox.Transfer, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val size = Formatter.formatShortFileSize(ctx, t.size)
    when (val p = t.phase) {
        Inbox.Phase.Asking -> {
            if (t.count > 1) Header("${t.from} ${t.count} dosya gönderiyor", "${t.name} ve ${t.count - 1} dosya daha · ${Formatter.formatShortFileSize(ctx, t.total)}")
            else Header("${t.from} dosya gönderiyor", "${t.name} · $size")
            Buttons(*listOfNotNull(
                "Kabul et" to { inbox.accept(t.id) },
                if (t.canTrust) "Her zaman" to { inbox.accept(t.id, always = true) } else null,
                "Reddet" to { inbox.reject(t.id) },
            ).toTypedArray())
            if (t.canTrust) Text("\"Her zaman\" dersen bu telefon bir daha sormadan gönderir.", fontSize = 13.sp, color = Faint, modifier = Modifier.padding(top = 12.dp))
        }
        is Inbox.Phase.Receiving -> {
            Header(if (t.count > 1) "Alınıyor… ${t.index} / ${t.count}" else "Alınıyor…", t.name)
            Bar(if (t.size > 0) p.received.toFloat() / t.size else 0f, Accent, Modifier.fillMaxWidth())
            Text("${Formatter.formatShortFileSize(ctx, p.received)} / $size", fontSize = 14.sp, color = Dim, modifier = Modifier.padding(top = 8.dp))
        }
        is Inbox.Phase.Done -> {
            Header(if (t.index > 1) "${t.index} dosya alındı" else "Dosya alındı", "${t.name} · Gelen dosyalar'a kaydedildi")
            Buttons(
                "Aç" to { openHere(ctx, inbox, p.file); inbox.dismiss(t.id); onClose() },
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

/** Fotoğraf ve videoyu kendi ekranımızda (yanındakilerle birlikte), diğerlerini uygun uygulamada açar. */
private fun openHere(ctx: android.content.Context, inbox: Inbox, f: File, all: List<File> = listOf(f)): Boolean {
    if (!Inbox.isMedia(f.name)) return inbox.open(f)
    val list = all.filter { Inbox.isMedia(it.name) }
    Show.browse(list, list.indexOf(f).coerceAtLeast(0))
    ctx.startActivity(android.content.Intent(ctx, ViewerActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    return true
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
        Marka(modifier = Modifier.padding(bottom = 10.dp))
        Text("Gelen dosyalar", fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text(
            "Telefonda Dosya Yöneticisi › Gönder ve al. Fotoğraf ve videolar burada açılır; ◀ ▶ gez, OK gösteriyi başlatır." +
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
                    onClick = { if (!openHere(ctx, inbox, f, files)) s.toast("Bu dosyayı açacak uygulama yok") },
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
                        "Aç" to { openHere(ctx, inbox, f, files); menu = null },
                        "Sil" to { inbox.delete(f); menu = null },
                    )
                }
            }
        }
    }
}
