package com.barslan.mesajlar

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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

private val BG = Color.White
private val INK = Color(0xFF15171C)
private val MUTED = Color(0xFF8A8F98)
private val ACCENT = Color(0xFF2F7BF6)
private val GRAY_BUBBLE = Color(0xFFEDEEF2)
private val LINE = Color(0xFFE6E7EB)
private val turkish = Locale("tr", "TR")

class MainActivity : ComponentActivity() {
    private var target by mutableStateOf<Pair<Long, String>?>(null)
    private var draft by mutableStateOf("")

    private fun read(i: Intent?) {
        if (i == null) return
        val thread = i.getLongExtra("thread", 0)
        val address = i.getStringExtra("address")
            ?: i.data?.takeIf { it.scheme in setOf("sms", "smsto", "mms", "mmsto") }?.schemeSpecificPart?.substringBefore('?')
        draft = i.getStringExtra("sms_body") ?: i.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (address != null) target = (if (thread > 0) thread else threadFor(this, address)) to address
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        read(intent)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = ACCENT, background = BG)) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) {
                    App(target, draft) { target = null; draft = "" }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }
}

private val PERMS = arrayOf(
    Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS,
    Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS
)

private fun shortTime(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val t = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    return when {
        t.toLocalDate() == today -> t.format(DateTimeFormatter.ofPattern("HH:mm"))
        t.toLocalDate() == today.minusDays(1) -> "Dün"
        t.toLocalDate().isAfter(today.minusDays(7)) -> t.format(DateTimeFormatter.ofPattern("EEEE", turkish))
        else -> t.format(DateTimeFormatter.ofPattern("d.MM.yy"))
    }
}

@Composable
private fun App(target: Pair<Long, String>?, draft: String, onClear: () -> Unit) {
    val context = LocalContext.current
    var threads by remember { mutableStateOf<List<Thread>>(emptyList()) }
    var open by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var composing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var folder by remember { mutableIntStateOf(0) }
    var isDef by remember { mutableStateOf(isDefault(context)) }
    val roles = context.getSystemService(RoleManager::class.java)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { changes.intValue++ }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isDef = isDefault(context); changes.intValue++ }
    LaunchedEffect(Unit) { if (PERMS.any { !has(context, it) }) ask.launch(PERMS) }
    LaunchedEffect(target) { if (target != null) { open = target; composing = false } }
    LaunchedEffect(changes.intValue) { threads = withContext(Dispatchers.IO) { loadThreads(context) } }

    val current = open
    if (current != null) {
        Conversation(current.first, current.second, if (current == target) draft else "") { open = null; onClear(); changes.intValue++ }
        return
    }
    if (composing) {
        NewMessage(onCancel = { composing = false }) { address -> composing = false; open = threadFor(context, address) to address }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Text("✎", color = ACCENT, fontSize = 26.sp, modifier = Modifier.clickable { composing = true }.padding(8.dp))
        }
        Text("Mesajlar", Modifier.padding(start = 20.dp), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = INK)
        BasicTextField(
            query, { query = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT),
            modifier = Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(12.dp)).background(GRAY_BUBBLE).padding(12.dp),
            decorationBox = { inner -> if (query.isEmpty()) Text("🔍 Ara", color = MUTED); inner() }
        )
        if (!isDef) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFEAF2FF))
                    .clickable { role.launch(roles.createRequestRoleIntent(RoleManager.ROLE_SMS)) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mesaj alıp silebilmek için varsayılan SMS uygulaması yap", Modifier.weight(1f), color = INK, fontSize = 14.sp)
                Text("Ayarla ›", color = ACCENT, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Tümü", "Bilinen", "Bilinmeyen", "Gereksiz").forEachIndexed { i, t ->
                Text(
                    t, Modifier.clip(RoundedCornerShape(16.dp)).background(if (folder == i) INK else GRAY_BUBBLE)
                        .clickable { folder = i }.padding(horizontal = 12.dp, vertical = 6.dp),
                    color = if (folder == i) Color.White else INK, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
        val junk = remember(changes.intValue) { spamSet(context) }
        val shown = threads.map { it to (nameFor(context, it.address) ?: it.address) }
            .filter { (t, _) ->
                val isJunkThread = isJunk(context, t.address)
                when (folder) {
                    1 -> !isJunkThread && nameFor(context, t.address) != null
                    2 -> !isJunkThread && nameFor(context, t.address) == null
                    3 -> isJunkThread
                    else -> !isJunkThread
                }
            }
            .filter { (t, name) -> query.isBlank() || name.contains(query, true) || t.snippet.contains(query, true) }
        if (folder == 3) Text("Gereksiz olarak işaretlenen numaralar engellenir ve bildirim göstermez.",
            Modifier.padding(horizontal = 20.dp), color = MUTED, fontSize = 12.sp)
        if (junk.isEmpty() && folder == 3) Unit
        LazyColumn {
            if (shown.isEmpty()) item { Text(if (has(context, Manifest.permission.READ_SMS)) "Mesaj yok." else "İzin gerekiyor.", Modifier.padding(20.dp), color = MUTED) }
            items(shown, key = { it.first.id }) { (t, name) ->
                Row(Modifier.fillMaxWidth().clickable { open = t.id to t.address }.padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(14.dp), contentAlignment = Alignment.Center) {
                        if (t.unread) Box(Modifier.size(10.dp).clip(CircleShape).background(ACCENT))
                    }
                    Avatar(t.address, name, 46)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Row {
                            Text(name, Modifier.weight(1f), color = INK, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(shortTime(t.date) + " ›", color = MUTED, fontSize = 13.sp)
                        }
                        Text(t.snippet, color = MUTED, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider(Modifier.padding(start = 80.dp), color = LINE)
            }
        }
    }
}

@Composable
private fun Conversation(threadId: Long, address: String, draft: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val name = remember(address) { nameFor(context, address) }
    var msgs by remember { mutableStateOf<List<Msg>>(emptyList()) }
    var text by remember(draft) { mutableStateOf(draft) }
    val list = rememberLazyListState()
    BackHandler(onBack = onBack)
    LaunchedEffect(changes.intValue, threadId) {
        msgs = withContext(Dispatchers.IO) { loadMessages(context, threadId) }
        markRead(context, threadId)
        if (msgs.isNotEmpty()) list.scrollToItem(msgs.lastIndex)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = ACCENT, fontSize = 34.sp, modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 10.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(address, name ?: address, 40)
                Text((name ?: address) + " ›", color = INK, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            }
            var junk by remember(changes.intValue) { mutableStateOf(isJunk(context, address)) }
            Text(if (junk) "✓" else "⚠", color = if (junk) ACCENT else Color(0xFFE5484D), fontSize = 20.sp, modifier = Modifier.clickable {
                setJunk(context, address, !junk)
                android.widget.Toast.makeText(context, if (junk) "Gereksizden çıkarıldı, engel kaldırıldı" else "Gereksize taşındı ve engellendi",
                    android.widget.Toast.LENGTH_SHORT).show()
                junk = !junk
            }.padding(horizontal = 8.dp))
            Text("✆", color = ACCENT, fontSize = 22.sp, modifier = Modifier.clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$address"))) }
            }.padding(horizontal = 12.dp))
        }
        HorizontalDivider(color = LINE)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 10.dp), state = list) {
            var lastDay = ""
            msgs.forEach { m ->
                val day = Instant.ofEpochMilli(m.date).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("d MMMM EEEE HH:mm", turkish))
                val key = day.substringBeforeLast(' ')
                if (key != lastDay) {
                    lastDay = key
                    item(key = "d${m.id}") { Text(day, Modifier.fillMaxWidth().padding(vertical = 10.dp), color = MUTED, fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
                item(key = m.id) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                        Column(horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                            Text(
                                m.body,
                                Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(18.dp))
                                    .background(if (m.failed) Color(0xFFE5484D) else if (m.mine) ACCENT else GRAY_BUBBLE)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                color = if (m.mine || m.failed) Color.White else INK, fontSize = 16.sp
                            )
                            if (m.failed) Text("Gönderilemedi", color = Color(0xFFE5484D), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                text, { text = it }, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT), maxLines = 5,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color.White)
                    .then(Modifier.background(GRAY_BUBBLE.copy(alpha = 0.6f))).padding(horizontal = 16.dp, vertical = 10.dp),
                decorationBox = { inner -> if (text.isEmpty()) Text("Kısa Mesaj", color = MUTED); inner() }
            )
            Box(
                Modifier.padding(start = 8.dp).size(36.dp).clip(CircleShape).background(if (text.isNotBlank()) ACCENT else LINE)
                    .clickable(enabled = text.isNotBlank()) {
                        runCatching { send(context, address, text.trim()) }
                        text = ""
                    },
                contentAlignment = Alignment.Center
            ) { Text("↑", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun NewMessage(onCancel: () -> Unit, onPick: (String) -> Unit) {
    var to by remember { mutableStateOf("") }
    BackHandler(onBack = onCancel)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Yeni Mesaj", Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = INK)
            Text("Vazgeç", color = ACCENT, fontSize = 17.sp, modifier = Modifier.clickable(onClick = onCancel))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Kime: ", color = MUTED, fontSize = 16.sp)
            BasicTextField(
                to, { to = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.weight(1f).padding(vertical = 12.dp)
            )
            Text("Devam", color = if (to.isNotBlank()) ACCENT else MUTED, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(enabled = to.isNotBlank()) { onPick(to.trim()) })
        }
        HorizontalDivider(color = LINE)
    }
}

@Composable
private fun Avatar(number: String, name: String, size: Int) {
    val context = LocalContext.current
    val photo by produceState<android.graphics.Bitmap?>(null, number) { value = withContext(Dispatchers.IO) { photoFor(context, number) } }
    Box(Modifier.size(size.dp).clip(CircleShape).background(avatarColor(name)), contentAlignment = Alignment.Center) {
        val p = photo
        if (p != null) androidx.compose.foundation.Image(p.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text(if (name.firstOrNull()?.isLetter() == true) initials(name) else "#", color = Color.White, fontSize = (size / 3).sp, fontWeight = FontWeight.SemiBold)
    }
}
