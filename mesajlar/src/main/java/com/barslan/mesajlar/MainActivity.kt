@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.barslan.mesajlar

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val ACCENT = Color(0xFF2F7BF6)
private val RED = Color(0xFFE5484D)
private val BG get() = Look.bg
private val SURFACE get() = Look.surface
private val INK get() = Look.ink
private val MUTED get() = Look.muted
private val LINE get() = Look.line
private val FIELD get() = Look.field
private val BUBBLE get() = if (Look.dark) Color(0xFF26262A) else Color(0xFFE9E9EB)
private val turkish = Locale("tr", "TR")

class MainActivity : ComponentActivity() {
    override fun onResume() { super.onResume(); clearContactCaches() }
    /** Xiaomi uygulama açılınca simgedeki sayıyı siler; çıkarken okunmamış kaldıysa yeniden konur. */
    override fun onStop() { super.onStop(); Unread.leave(this) }
    private var target by mutableStateOf<Pair<Long, String>?>(null)
    private var draft by mutableStateOf("")

    private fun read(i: Intent?) {
        if (i == null) return
        val thread = i.getLongExtra("thread", 0)
        val address = i.getStringExtra("address")
            ?: i.data?.takeIf { it.scheme in setOf("sms", "smsto", "mms", "mmsto") }?.schemeSpecificPart?.substringBefore('?')
        draft = i.getStringExtra("sms_body") ?: i.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (i.getBooleanExtra("compose", false)) composeRequest.intValue++
        if (i.getBooleanExtra("unread", false)) { i.removeExtra("unread"); unreadRequest.intValue++ }
        if (address != null) target = (if (thread > 0) thread else threadFor(this, address)) to address
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LogoWork.schedule(this); LogoWork.now(this)
        enableEdgeToEdge()
        read(intent)
        Folders.purge(applicationContext)
        setContent {
            Themed(ACCENT) {
                Box(Modifier.fillMaxSize()) {
                    Aurora()
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { App(target, draft) { target = null; draft = "" } }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }
}

/** Widget'taki "+" düğmesi: yeni mesaj ekranını açar. */
val composeRequest = androidx.compose.runtime.mutableIntStateOf(0)

/** Okunmamış sayısı bildirimine dokununca "Okunmayanlar" sekmesini açar. */
private val unreadRequest = mutableIntStateOf(0)
private val badgeDialog = mutableStateOf(false)

/** Ana listedeki sekme: 0 tümü, 1 okunmayanlar. Sohbetten dönünce aynı sekmede kalınır. */
private val listTab = mutableIntStateOf(0)

private val PERMS = arrayOf(
    Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS,
    Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS
)

fun shortTime(millis: Long): String {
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

private enum class Screen { MAIN, ARCHIVE, TRASH, SPAM }

private fun toast(c: android.content.Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

/** Seçilen mesajların metnini panoya koyar. */
private fun copyText(c: android.content.Context, text: String) {
    c.getSystemService(android.content.ClipboardManager::class.java)
        .setPrimaryClip(android.content.ClipData.newPlainText("Mesaj", text))
}

@Composable
private fun App(target: Pair<Long, String>?, draft: String, onClear: () -> Unit) {
    val context = LocalContext.current
    var threads by remember { mutableStateOf<List<Thread>>(emptyList()) }
    var open by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var composing by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf(Screen.MAIN) }
    var starredOpen by remember { mutableStateOf(false) }
    var isDef by remember { mutableStateOf(isDefault(context)) }
    val roles = context.getSystemService(RoleManager::class.java)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { changes.intValue++ }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDef = isDefault(context); Folders.purge(context); changes.intValue++
    }
    LaunchedEffect(Unit) { if (PERMS.any { !has(context, it) }) ask.launch(PERMS) }
    LaunchedEffect(target) { if (target != null) { open = target; composing = false } }
    LaunchedEffect(composeRequest.intValue) { if (composeRequest.intValue > 0) { open = null; composing = true } }
    LaunchedEffect(unreadRequest.intValue) {
        if (unreadRequest.intValue > 0) {
            open = null; composing = false; starredOpen = false; screen = Screen.MAIN; listTab.intValue = 1
            onClear(); unreadRequest.intValue = 0
        }
    }
    var spamIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    LaunchedEffect(changes.intValue) {
        // Spam kontrolü (Spam Engel'e binder çağrısı dahil) arka planda, toplu yapılır; ana iş parçacığı beklemez
        val loaded = withContext(Dispatchers.IO) { loadThreads(context) }
        spamIds = withContext(Dispatchers.IO) { loaded.filter { isSpamThread(context, it) }.map { it.id }.toSet() }
        threads = loaded
        withContext(Dispatchers.IO) { runCatching { refreshSmsWidgets(context) } }
    }

    val current = open
    if (current != null) {
        Conversation(current.first, current.second, if (current == target) draft else "") { open = null; onClear(); changes.intValue++ }
        return
    }
    if (composing) {
        NewMessage(onCancel = { composing = false }) { address -> composing = false; open = threadFor(context, address) to address }
        return
    }

    val trash = remember(changes.intValue) { Folders.trashedThreads(context) }
    val archive = remember(changes.intValue) { Folders.archived(context) }
    fun deleted(t: Thread) = (trash[t.id.toString()] ?: -1) >= t.date
    val visible = threads.filter { !deleted(it) }
    val list = when (screen) {
        Screen.MAIN -> remember(changes.intValue) { Folders.pinned(context) }.let { pins ->
            visible.filter { archive[it.id.toString()] == null && it.id !in spamIds }.sortedByDescending { pins[it.id.toString()] ?: 0L } }
        Screen.ARCHIVE -> visible.filter { archive[it.id.toString()] != null }
        Screen.SPAM -> visible.filter { it.id in spamIds }
        Screen.TRASH -> threads.filter { deleted(it) }
    }
    if (screen != Screen.MAIN) BackHandler { screen = Screen.MAIN }

    LaunchedEffect(Unit) { if (isDef && Unread.shouldAsk(context)) badgeDialog.value = true }
    if (badgeDialog.value) {
        val close = { badgeDialog.value = false; Unread.asked(context) }
        val report by androidx.compose.runtime.produceState("Bakılıyor…") { value = withContext(Dispatchers.IO) { Unread.report(context) } }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = close,
            title = { Text("Simgede mesaj sayısı") },
            text = { Text("$report\n\nDene'ye basınca ana ekrana dönülür; 5 saniye sonra simgede 3 görünmeli.", fontSize = 14.sp) },
            confirmButton = { androidx.compose.material3.TextButton({
                close(); Unread.test(context)
                context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Dene", color = ACCENT) } },
            dismissButton = { androidx.compose.material3.TextButton({ close(); Unread.openSettings(context) }) { Text("Ayarı aç", color = ACCENT) } },
            containerColor = SURFACE, titleContentColor = INK, textContentColor = INK
        )
    }

    if (starredOpen) { StarredList(onBack = { starredOpen = false }, onOpen = { s -> starredOpen = false; open = s.threadId to s.address }); return }

    ThreadList(
        title = when (screen) { Screen.MAIN -> "Mesajlar"; Screen.ARCHIVE -> "Arşivlenenler"; Screen.TRASH -> "Silinenler"; Screen.SPAM -> "Spam ve engellenenler" },
        note = when (screen) {
            Screen.TRASH -> "Silinen sohbetler ${Folders.KEEP_DAYS} gün burada kalır, sonra kalıcı olarak silinir." +
                if (!isDef) " (Kalıcı silme için varsayılan SMS uygulaması olmalı.)" else ""
            Screen.SPAM -> "Şüpheli mesajlar (bahis, sahte ödül, sahte kargo bağlantısı vb.) buraya otomatik taşınır ve bildirim göstermez."
            Screen.ARCHIVE -> "Arşivlenen sohbetler ana listede görünmez."
            else -> null
        },
        screen = screen,
        threads = list,
        trash = trash,
        showDefaultBanner = !isDef && screen == Screen.MAIN,
        onDefault = { role.launch(roles.createRequestRoleIntent(RoleManager.ROLE_SMS)) },
        onBack = if (screen == Screen.MAIN) null else ({ screen = Screen.MAIN }),
        onOpen = { t -> if (screen == Screen.TRASH) Unit else open = t.id to t.address },
        onCompose = { composing = true },
        onMenu = { screen = it },
        onStarred = { starredOpen = true }
    )
}

/** Tüm sohbetlerdeki yıldızlı mesajlar. Dokununca mesajın sohbeti açılır; yıldızı buradan kaldırılabilir. */
@Composable
private fun StarredList(onBack: () -> Unit, onOpen: (Starred) -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val list = remember(tick) { loadStarred(context) }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(CircleShape).clickable(onClick = onBack).padding(8.dp)) { LineIcon(Line.BACK, ACCENT, 22.dp) }
            Text("Yıldızlı mesajlar", Modifier.padding(start = 8.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = INK)
        }
        if (list.isEmpty()) Text("Yıldızlı mesaj yok. Bir mesajı uzun basıp Yıldızla diyerek buraya ekleyebilirsin.",
            Modifier.padding(20.dp), color = MUTED, fontSize = 14.sp)
        LazyColumn(contentPadding = PaddingValues(12.dp)) {
            items(list.size) { i ->
                val s = list[i]
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp)).clickable { onOpen(s) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.address, color = INK, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                        Text(s.msg.body, color = MUTED, fontSize = 14.sp, maxLines = 2)
                    }
                    Box(Modifier.clip(CircleShape).clickable { setStarred(context, s.msg.id, s.threadId, s.address, false); tick++ }.padding(8.dp)) {
                        LineIcon(Line.STAR_ON, ACCENT, 22.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadList(
    title: String, note: String?, screen: Screen, threads: List<Thread>, trash: Map<String, Long>,
    showDefaultBanner: Boolean, onDefault: () -> Unit, onBack: (() -> Unit)?, onOpen: (Thread) -> Unit,
    onCompose: () -> Unit, onMenu: (Screen) -> Unit, onStarred: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selected by remember(screen) { mutableStateOf(setOf<Long>()) }
    var menu by remember { mutableStateOf(false) }
    var look by remember { mutableStateOf(false) }
    var trashChoice by remember { mutableStateOf<Thread?>(null) }
    var askDelete by remember { mutableStateOf<Thread?>(null) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }
    // Adlar arka planda, tek seferde hesaplanır (çizim sırasında rehber sorgusu yok)
    val names by produceState<Map<Long, String>>(emptyMap(), threads) {
        value = withContext(Dispatchers.IO) { threads.associate { it.id to (nameFor(context, it.address) ?: it.address) } }
    }
    val onlyUnread = screen == Screen.MAIN && listTab.intValue == 1
    val shown = threads.filter { query.isBlank() || names[it.id].orEmpty().contains(query, true) || it.snippet.contains(query, true) }
        .filter { !onlyUnread || it.unread }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        // Üst çubuk
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                selecting -> Text("Vazgeç", color = ACCENT, fontSize = 17.sp, modifier = Modifier.clickable { selected = emptySet() }.padding(10.dp))
                onBack != null -> Row(Modifier.clickable(onClick = onBack).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).glass(CircleShape, elevation = 4.dp), contentAlignment = Alignment.Center) {
                        LineIcon(Line.BACK, ACCENT, 20.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("Mesajlar", color = INK, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                // Ana ekranda büyük başlık simgelerle aynı satırda: liste ekranın en üstünden başlar
                screen == Screen.MAIN -> Text(title, Modifier.padding(start = 12.dp), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = INK,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.weight(1f))
            if (selecting) {
                val all = selected.size == shown.size
                Text(if (all) "Hiçbiri" else "Tümü", color = ACCENT, fontSize = 17.sp,
                    modifier = Modifier.clickable { selected = if (all) emptySet() else shown.map { it.id }.toSet() }.padding(10.dp))
            } else if (screen == Screen.MAIN) {
                Box(Modifier.size(42.dp).glass(CircleShape, elevation = 4.dp).clickable(onClick = onCompose), contentAlignment = Alignment.Center) {
                    LineIcon(Line.HDR_COMPOSE, ACCENT, 22.dp)
                }
                Spacer(Modifier.width(8.dp))
                Box {
                    Box(Modifier.size(42.dp).glass(CircleShape, elevation = 4.dp).clickable { menu = true }, contentAlignment = Alignment.Center) {
                        LineIcon(Line.HDR_MORE, ACCENT, 22.dp)
                    }
                    DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(26.dp), containerColor = menuGlass(),
                        tonalElevation = 0.dp, shadowElevation = 18.dp, border = BorderStroke(0.8.dp, menuEdge())) {
                        listOf(
                            "Arşivlenenler" to { onMenu(Screen.ARCHIVE) },
                            "Silinenler" to { onMenu(Screen.TRASH) },
                            "Spam ve engellenenler" to { onMenu(Screen.SPAM) },
                            "Yıldızlı mesajlar" to { onStarred() },
                            "Tümünü okundu olarak işaretle" to { markAllRead(context); toast(context, "Tümü okundu") },
                            (if (autoSpamOn(context)) "Otomatik spam filtresi: Açık" else "Otomatik spam filtresi: Kapalı") to {
                                val on = !autoSpamOn(context); setAutoSpam(context, on)
                                toast(context, if (on) "Spam mesajlar otomatik ayrılacak" else "Otomatik spam filtresi kapatıldı")
                            },
                            (if (autoCodeOn(context)) "Onay kodu klavyede: Açık" else "Onay kodu klavyede: Kapalı") to {
                                val on = !autoCodeOn(context); setAutoCode(context, on)
                                toast(context, if (on) "Gelen onay kodu klavyede önerilecek" else "Onay kodu önerisi kapatıldı")
                            },
                            "Simgede mesaj sayısı" to { badgeDialog.value = true },
                            "Görünüm" to { look = true }
                        ).forEachIndexed { i, (label, action) ->
                            if (i > 0) HorizontalDivider(color = LINE)
                            val ic = when { label == "Arşivlenenler" -> Line.M_ARCHIVE; label == "Silinenler" -> Line.M_TRASH; label.startsWith("Tümünü") -> Line.M_DONE_ALL
                                label.startsWith("Yıldız") -> Line.STAR; label.startsWith("Onay") || label.startsWith("Simgede") -> Line.CHECK; label == "Görünüm" -> Line.M_CONTRAST; label.startsWith("Otomatik") -> Line.M_SHIELD_CHECK; else -> Line.M_REPORT }
                            DropdownMenuItem(text = { Text(label, fontSize = 16.sp, modifier = Modifier.padding(vertical = 6.dp)) }, onClick = { menu = false; action() },
                                leadingIcon = { LineIcon(ic, ACCENT, 22.dp) })
                        }
                    }
                }
            }
        }
        if (selecting || screen != Screen.MAIN) Text(if (selecting) "${selected.size} seçildi" else title, Modifier.padding(start = 20.dp), fontSize = 34.sp,
            fontWeight = FontWeight.Bold, color = INK, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (note != null) Text(note, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = MUTED, fontSize = 13.sp)
        BasicTextField(
            query, { query = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).glass(RoundedCornerShape(24.dp), elevation = 4.dp)
                .padding(horizontal = 18.dp, vertical = 13.dp),
            decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.SEARCH, MUTED, 18.dp); Box(Modifier.padding(start = 8.dp)) { if (query.isEmpty()) Text("Mesajlarda ara", color = MUTED); inner() } } }
        )
        if (screen == Screen.MAIN && !selecting) {
            // İki sekme: tüm sohbetler ve yalnızca okunmayanlar (yanında okunmamış mesaj sayısı)
            val unreadTotal = threads.sumOf { it.unreadCount }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(RoundedCornerShape(24.dp), elevation = 4.dp).padding(4.dp)) {
                listOf("Tümü", "Okunmayanlar" + if (unreadTotal > 0) "  $unreadTotal" else "").forEachIndexed { i, t ->
                    Text(t, Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (listTab.intValue == i) ACCENT else Color.Transparent)
                        .clickable { listTab.intValue = i }.padding(horizontal = 12.dp, vertical = 8.dp),
                        color = if (listTab.intValue == i) Color.White else INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
        if (showDefaultBanner) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(ACCENT.copy(alpha = 0.12f))
                .clickable(onClick = onDefault).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Mesaj alıp silebilmek için varsayılan SMS uygulaması yap", Modifier.weight(1f), color = INK, fontSize = 14.sp)
            Text("Ayarla ›", color = ACCENT, fontWeight = FontWeight.Bold)
        }
        if (screen == Screen.SPAM) BlockedNumbers()
        val threadList = rememberLazyListState()
        LazyColumn(Modifier.weight(1f), state = threadList, contentPadding = PaddingValues(bottom = 100.dp)) {
            if (shown.isEmpty()) item {
                Text(if (has(context, Manifest.permission.READ_SMS)) (if (onlyUnread) "Okunmamış mesaj yok." else "Burada mesaj yok.") else "İzin gerekiyor.", Modifier.padding(20.dp), color = MUTED)
            }
            items(shown, key = { it.id }) { t ->
                val on = t.id in selected
                val row: @Composable () -> Unit = {
                    ThreadRow(t, names[t.id].orEmpty(), selecting, on,
                        sub = if (screen == Screen.TRASH) trash[t.id.toString()]?.let { "${Folders.daysLeft(it)} gün sonra silinecek" } else null,
                        onClick = {
                            when {
                                selecting -> selected = if (on) selected - t.id else selected + t.id
                                screen == Screen.TRASH -> trashChoice = t
                                else -> onOpen(t)
                            }
                        },
                        onLong = { selected = selected + t.id })
                }
                if (screen == Screen.MAIN && !selecting) {
                    // Sağa kaydır: sorarak sil. Sola kaydır: arşive at. Satırın %80'i çekilmeden işlem yapılmaz (bkz. SwipeRow).
                    SwipeRow(
                        listMoving = { threadList.isScrollInProgress },
                        onRight = { askDelete = t },
                        onLeft = { Folders.archive(context, listOf(t.id), true); toast(context, "Arşive eklendi") },
                        background = { right ->
                            Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(26.dp)).background(if (right) RED else ACCENT)
                                .padding(horizontal = 24.dp), contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LineIcon(if (right) Line.TRASH else Line.ARCHIVE, Color.White, 22.dp)
                                    Text(if (right) "Sil" else "Arşivle", Modifier.padding(start = 8.dp), color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    ) { row() }
                } else row()
            }
        }
    }
        // Çoklu seçim işlemleri: alttaki cam çubukta
        if (selecting) {
            Row(Modifier.align(Alignment.BottomCenter).padding(14.dp).fillMaxWidth().glass(strong = true).padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                val ids = selected.toList()
                val picked = shown.filter { it.id in selected }
                val allMuted = picked.isNotEmpty() && picked.all { isMuted(context, it.address) }
                val actions = when (screen) {
                    Screen.TRASH -> listOf(
                        "Geri yükle" to { ids.forEach { Folders.restoreThread(context, it) } },
                        "Kalıcı sil" to { permanentDelete(context, ids) }
                    )
                    Screen.ARCHIVE -> listOf(
                        "Arşivden çıkar" to { Folders.archive(context, ids, false) },
                        "Sil" to { Folders.trashThreads(context, ids) }
                    )
                    else -> listOf(
                        "Sil" to { Folders.trashThreads(context, ids) },
                        "Arşivle" to { Folders.archive(context, ids, true) },
                        (if (shown.any { it.id in ids && it.unread }) "Okundu" else "Okunmadı") to {
                            if (shown.any { it.id in ids && it.unread }) ids.forEach { markRead(context, it) } else ids.forEach { markUnread(context, it) }
                            changes.intValue++
                        },
                        (if (ids.all { Folders.pinned(context).containsKey(it.toString()) }) "Sabiti kaldır" else "Sabitle") to {
                            Folders.pin(context, ids, !ids.all { Folders.pinned(context).containsKey(it.toString()) })
                        },
                        (if (allMuted) "Sesi aç" else "Sessize al") to {
                            picked.forEach { setMuted(context, it.address, !allMuted) }
                            changes.intValue++
                        },
                        (if (screen == Screen.SPAM) "Spam değil" else "Spam") to {
                            shown.filter { it.id in ids }.forEach { setJunk(context, it.address, screen != Screen.SPAM) }
                        }
                    )
                }
                actions.forEach { (label, action) ->
                    val c = if (label.contains("Sil") || label.contains("sil")) RED else ACCENT
                    val ic = when (label) { "Geri yükle", "Arşivden çıkar" -> Line.UNDO; "Kalıcı sil", "Sil" -> Line.TRASH; "Arşivle" -> Line.ARCHIVE
                        "Okundu", "Okunmadı", "Spam değil" -> Line.CHECK; "Sabitle", "Sabiti kaldır" -> Line.PIN
                        "Sessize al", "Sesi aç" -> Line.MUTE; else -> Line.SHIELD }
                    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { action(); selected = emptySet() }.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        LineIcon(ic, c, 22.dp)
                        Text(label, Modifier.padding(top = 4.dp), color = c, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        if (!selecting && screen == Screen.MAIN) Row(Modifier.align(Alignment.BottomEnd).padding(18.dp)
            .shadow(14.dp, RoundedCornerShape(28.dp), ambientColor = ACCENT, spotColor = ACCENT).clip(RoundedCornerShape(28.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(ACCENT, ACCENT.copy(alpha = 0.78f))))
            .clickable(onClick = onCompose).padding(start = 18.dp, end = 22.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Line.CHAT_PLUS, Color.White, 22.dp)
            Text("Yeni mesaj", Modifier.padding(start = 10.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    trashChoice?.let { t ->
        AlertDialog(
            onDismissRequest = { trashChoice = null },
            title = { Text(nameFor(context, t.address) ?: t.address) },
            text = { Text("Bu sohbeti geri yüklemek mi, kalıcı olarak silmek mi istiyorsun?") },
            confirmButton = { TextButton(onClick = { trashChoice = null; Folders.restoreThread(context, t.id) }) { Text("Geri yükle") } },
            dismissButton = { TextButton(onClick = { trashChoice = null; permanentDelete(context, listOf(t.id)) }) { Text("Kalıcı sil", color = RED) } }
        )
    }
    askDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { askDelete = null },
            title = { Text("Sohbet silinsin mi?") },
            text = { Text("${names[t.id].orEmpty()} ile sohbet Silinenler'e taşınacak, ${Folders.KEEP_DAYS} gün içinde geri yükleyebilirsin.") },
            confirmButton = { TextButton(onClick = { askDelete = null; Folders.trashThreads(context, listOf(t.id)); toast(context, "Silinenler'e taşındı") }) { Text("Sil", color = RED) } },
            dismissButton = { TextButton(onClick = { askDelete = null }) { Text("Vazgeç") } }
        )
    }
    if (look) LookDialog { look = false }
}

private fun permanentDelete(c: android.content.Context, ids: List<Long>) {
    if (!isDefault(c)) { toast(c, "Kalıcı silme için önce varsayılan SMS uygulaması yap"); return }
    ids.forEach { id ->
        runCatching { c.contentResolver.delete(android.provider.Telephony.Sms.CONTENT_URI, "${android.provider.Telephony.Sms.THREAD_ID}=?", arrayOf(id.toString())) }
        Folders.restoreThread(c, id)
    }
    changes.intValue++
}

@Composable
private fun BlockedNumbers() {
    val context = LocalContext.current
    var list by remember { mutableStateOf(blockedList(context)) }
    if (list.isEmpty()) return
    Text("Engellenen numaralar", Modifier.padding(start = 20.dp, top = 8.dp), color = MUTED, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    list.forEach { n ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(nameFor(context, n) ?: n, Modifier.weight(1f), color = INK, fontSize = 16.sp)
            Text("Engeli kaldır", color = RED, fontSize = 14.sp, modifier = Modifier.clickable { setJunk(context, n, false); list = blockedList(context) })
        }
    }
    HorizontalDivider(color = LINE)
}

private fun blockedList(c: android.content.Context): List<String> = runCatching {
    val out = mutableListOf<String>()
    c.contentResolver.query(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
        arrayOf(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER), null, null, null)
        ?.use { while (it.moveToNext()) out.add(it.getString(0).orEmpty()) }
    out
}.getOrDefault(emptyList())

@Composable
private fun ThreadRow(t: Thread, name: String, selecting: Boolean, on: Boolean, sub: String?, onClick: () -> Unit, onLong: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).glass(RoundedCornerShape(26.dp), elevation = 3.dp)
        .background(if (on) ACCENT.copy(alpha = 0.14f) else Color.Transparent).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Row(Modifier.padding(start = 6.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                if (selecting) Box(
                    Modifier.size(20.dp).clip(CircleShape).then(if (on) Modifier.background(ACCENT) else Modifier.border(1.5.dp, MUTED, CircleShape)),
                    contentAlignment = Alignment.Center
                ) { if (on) Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                else if (t.unread) Box(Modifier.size(10.dp).clip(CircleShape).background(ACCENT))
            }
            Avatar(t.address, name, 52, t.snippet)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row {
                    Text(name, Modifier.weight(1f), color = INK, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val ctx = LocalContext.current
                    if (remember(changes.intValue) { Folders.pinned(ctx).containsKey(t.id.toString()) }) LineIcon(Line.PIN, ACCENT, 15.dp, Modifier.padding(end = 4.dp))
                    Text(shortTime(t.date) + " ›", color = MUTED, fontSize = 13.sp)
                }
                Text(sub ?: t.snippet, color = if (sub != null) RED else MUTED, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val code = if (System.currentTimeMillis() - t.date < 30 * 60_000L) otpOf(t.snippet) else null
                if (code != null && !selecting) {
                    val context = LocalContext.current
                    Row(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(18.dp)).background(ACCENT.copy(alpha = 0.14f)).border(1.dp, ACCENT.copy(alpha = 0.3f), RoundedCornerShape(18.dp)).clickable { copyCode(context, code) }
                        .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(Line.LOCK, ACCENT, 16.dp)
                        Text(" $code", color = INK, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("  Kopyala", color = ACCENT, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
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
    var marking by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<Long>()) }
    var confirmThread by remember { mutableStateOf(false) }
    var linksOn by remember(threadId) { mutableStateOf(false) }
    var searching by remember(threadId) { mutableStateOf(false) }
    var q by remember(threadId) { mutableStateOf("") }
    var menuFor by remember(threadId) { mutableStateOf<Long?>(null) }
    var pickId by remember(threadId) { mutableStateOf<Long?>(null) }
    var remindId by remember(threadId) { mutableStateOf<Long?>(null) }
    val visible = remember(msgs, q) { if (q.isBlank()) msgs else msgs.filter { it.body.contains(q, true) } }
    val list = rememberLazyListState()
    BackHandler { if (searching) { searching = false; q = "" } else if (marking) { marking = false; picked = emptySet() } else onBack() }
    LaunchedEffect(changes.intValue, threadId) {
        val hidden = Folders.trashedMessages(context)
        val cut = Folders.trashedThreads(context)[threadId.toString()] ?: -1
        msgs = withContext(Dispatchers.IO) { (loadMessages(context, threadId) + Mms.messages(context, threadId)).sortedBy { it.date } }
            .filter { hidden[it.id.toString()] == null && it.date > cut }
        markRead(context, threadId)
        if (msgs.isNotEmpty()) list.scrollToItem(msgs.lastIndex)
        // Spam olmayan sohbetlerde bağlantılar tıklanabilir (kontrol Spam Engel binder'ı içerebilir → arka planda)
        val lastIn = msgs.lastOrNull { !it.mine }?.body.orEmpty()
        linksOn = withContext(Dispatchers.IO) { !isSpam(context, address, lastIn) }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (marking) Text("Vazgeç", color = ACCENT, fontSize = 17.sp,
                modifier = Modifier.clickable { marking = false; picked = emptySet() }.padding(horizontal = 12.dp))
            else Box(Modifier.padding(horizontal = 8.dp).size(38.dp).glass(CircleShape, elevation = 4.dp).clickable { onBack() },
                contentAlignment = Alignment.Center) { LineIcon(Line.BACK, ACCENT, 20.dp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(address, name ?: address, 40, msgs.lastOrNull { !it.mine }?.body)
                Text(name ?: address, color = INK, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            }
            if (marking) {
                val all = picked.size == msgs.size && msgs.isNotEmpty()
                Text(if (all) "Hiçbiri" else "Tümü", color = ACCENT, fontSize = 16.sp,
                    modifier = Modifier.clickable { picked = if (all) emptySet() else msgs.map { it.id }.toSet() }.padding(horizontal = 12.dp))
            } else {
                Box(Modifier.clip(CircleShape).clickable { searching = true }.padding(horizontal = 8.dp, vertical = 8.dp)) { LineIcon(Line.SEARCH, ACCENT, 20.dp) }
                Text("İşaretle", color = ACCENT, fontSize = 15.sp, modifier = Modifier.clickable { marking = true }.padding(horizontal = 8.dp))
                Text("Sil", color = RED, fontSize = 15.sp, modifier = Modifier.clickable { confirmThread = true }.padding(horizontal = 8.dp))
                var more by remember { mutableStateOf(false) }
                Box {
                    Box(Modifier.clip(CircleShape).clickable { more = true }.padding(horizontal = 10.dp, vertical = 8.dp)) { LineIcon(Line.DOTS, ACCENT, 22.dp) }
                    DropdownMenu(more, { more = false }, shape = RoundedCornerShape(26.dp), containerColor = menuGlass(),
                        tonalElevation = 0.dp, shadowElevation = 18.dp, border = BorderStroke(0.8.dp, menuEdge())) {
                        if (address.any(Char::isDigit) && address.none(Char::isLetter)) DropdownMenuItem(text = { Text("Ara") }, leadingIcon = { LineIcon(Line.PHONE, ACCENT, 22.dp) }, onClick = {
                            more = false; runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$address"))) }
                        })
                        val junk = isSpam(context, address, msgs.lastOrNull { !it.mine }?.body.orEmpty())
                        DropdownMenuItem(text = { Text(if (junk) "Spam değil" else "Spam olarak işaretle ve engelle") }, leadingIcon = { LineIcon(if (junk) Line.CHECK else Line.SHIELD, ACCENT, 22.dp) }, onClick = {
                            more = false; setJunk(context, address, !junk); toast(context, if (junk) "Spam'den çıkarıldı" else "Spam'e taşındı ve engellendi")
                        })
                        DropdownMenuItem(text = { Text("Arşivle") }, leadingIcon = { LineIcon(Line.ARCHIVE, ACCENT, 22.dp) }, onClick = { more = false; Folders.archive(context, listOf(threadId), true); onBack() })
                        val muted = isMuted(context, address)
                        DropdownMenuItem(text = { Text(if (muted) "Sesi aç" else "Sessize al") }, leadingIcon = { LineIcon(Line.MUTE, ACCENT, 22.dp) }, onClick = {
                            more = false; setMuted(context, address, !muted); toast(context, if (muted) "Bildirimler açıldı" else "Sohbet sessize alındı")
                        })
                    }
                }
            }
        }
        if (searching) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(LINE.copy(alpha = 0.5f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    if (q.isEmpty()) Text("Bu sohbette ara", color = MUTED, fontSize = 16.sp)
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT))
                }
                Text("Kapat", color = ACCENT, fontSize = 15.sp, modifier = Modifier.clickable { searching = false; q = "" }.padding(horizontal = 10.dp))
            }
            if (q.isNotBlank()) Text("${visible.size} sonuç", color = MUTED, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
        }
        HorizontalDivider(color = LINE)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 10.dp), state = list) {
            var lastDay = ""
            visible.forEach { m ->
                val day = Instant.ofEpochMilli(m.date).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM EEEE HH:mm", turkish))
                val key = day.substringBeforeLast(' ')
                if (key != lastDay) {
                    lastDay = key
                    item(key = "d${m.id}") { Text(day, Modifier.fillMaxWidth().padding(vertical = 10.dp), color = MUTED, fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
                item(key = m.id) {
                    val on = m.id in picked
                    // Yeni gelen/giden mesaj yaylanarak belirir
                    val pop = remember(m.id) { Animatable(if (System.currentTimeMillis() - m.date < 15_000L) 0.4f else 1f) }
                    LaunchedEffect(m.id) { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
                    if (pickId == m.id) AlertDialog(
                        onDismissRequest = { pickId = null },
                        title = { Text("Metni seç") },
                        text = { SelectionContainer { Text(m.body, color = INK, fontSize = 16.sp) } },
                        confirmButton = { TextButton(onClick = { copyText(context, m.body); toast(context, "Mesaj kopyalandı"); pickId = null }) { Text("Tümünü kopyala") } },
                        dismissButton = { TextButton(onClick = { pickId = null }) { Text("Kapat") } }
                    )
                    if (remindId == m.id) AlertDialog(
                        onDismissRequest = { remindId = null },
                        title = { Text("Ne zaman hatırlatılsın?") },
                        text = {
                            Column {
                                TextButton(onClick = {
                                    Remind.add(context, m.body, address, System.currentTimeMillis() + 60 * 60 * 1000L)
                                    remindId = null; toast(context, "1 saat sonra hatırlatılacak")
                                }) { Text("1 saat sonra") }
                                TextButton(onClick = {
                                    Remind.add(context, m.body, address, Remind.tomorrowAt(9))
                                    remindId = null; toast(context, "Yarın sabah 09:00'da hatırlatılacak")
                                }) { Text("Yarın sabah 09:00") }
                            }
                        },
                        confirmButton = {},
                        dismissButton = { TextButton(onClick = { remindId = null }) { Text("Vazgeç") } }
                    )
                    DropdownMenu(expanded = menuFor == m.id, onDismissRequest = { menuFor = null }) {
                        DropdownMenuItem(text = { Text("Kopyala") }, onClick = {
                            menuFor = null
                            if (m.body.isBlank()) toast(context, "Bu mesajda kopyalanacak metin yok")
                            else { copyText(context, m.body); toast(context, "Mesaj kopyalandı") }
                        })
                        if (m.body.isNotBlank()) DropdownMenuItem(text = { Text("Metni seç") }, onClick = { menuFor = null; pickId = m.id })
                        if (m.body.isNotBlank()) DropdownMenuItem(text = { Text("Hatırlat") }, leadingIcon = { LineIcon(Line.TIMER, ACCENT, 22.dp) }, onClick = { menuFor = null; remindId = m.id })
                        if (m.body.isNotBlank()) DropdownMenuItem(text = { Text("İlet") }, leadingIcon = { LineIcon(Line.SHARE, ACCENT, 22.dp) }, onClick = {
                            menuFor = null
                            runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, m.body), "Mesajı ilet").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        })
                        DropdownMenuItem(text = { Text("Seç") }, onClick = { menuFor = null; marking = true; picked = picked + m.id })
                        DropdownMenuItem(text = { Text(if (isStarred(context, m.id)) "Yıldızı kaldır" else "Yıldızla") }, leadingIcon = { LineIcon(Line.STAR, ACCENT, 22.dp) }, onClick = {
                            menuFor = null
                            setStarred(context, m.id, threadId, address, !isStarred(context, m.id))
                            toast(context, if (isStarred(context, m.id)) "Mesaj yıldızlandı" else "Yıldız kaldırıldı")
                        })
                    }
                    Row(
                        Modifier.animateItem(placementSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
                            .graphicsLayer {
                                scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(if (m.mine) 1f else 0f, 1f)
                            }
                            .fillMaxWidth().padding(vertical = 2.dp).combinedClickable(
                            onClick = { if (marking) picked = if (on) picked - m.id else picked + m.id },
                            onLongClick = { menuFor = m.id }
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (marking) Box(
                            Modifier.padding(end = 8.dp).size(22.dp).clip(CircleShape)
                                .then(if (on) Modifier.background(ACCENT) else Modifier.border(1.5.dp, MUTED, CircleShape)),
                            contentAlignment = Alignment.Center
                        ) { if (on) Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Row(Modifier.weight(1f), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                            Column(horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                                val code = if (!m.mine) otpOf(m.body) else null
                                Column(Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(20.dp))
                                    .background(if (m.failed) RED else if (m.mine) ACCENT else BUBBLE).padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    val white = m.mine || m.failed
                                    m.image?.let { MmsImage(it) }
                                    val base = if (code != null) highlightCode(m.body, code) else AnnotatedString(m.body)
                                    if (m.body.isNotEmpty() || m.image == null) Text(if (linksOn && !marking) linkify(base, if (white) Color.White else ACCENT) else base,
                                        color = if (white) Color.White else INK, fontSize = 16.sp)
                                }
                                // Doğrulama kodu: balonun hemen altında tek dokunuşla kopyala
                                if (code != null) {
                                    val show = remember(m.id) { Animatable(0f) }
                                    LaunchedEffect(m.id) { show.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) }
                                    Row(Modifier.padding(top = 6.dp).graphicsLayer { scaleX = show.value; scaleY = show.value; alpha = show.value.coerceIn(0f, 1f); transformOrigin = TransformOrigin(0f, 0f) }
                                        .glass(RoundedCornerShape(22.dp), elevation = 6.dp).clickable { copyCode(context, code) }
                                        .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Row(Modifier.clip(RoundedCornerShape(16.dp)).background(ACCENT).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            LineIcon(Line.COPY, Color.White, 16.dp)
                                            Text("Kopyala", Modifier.padding(start = 6.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Text("  " + code.chunked(if (code.length > 4) 3 else 2).joinToString(" "), color = INK, fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                                    }
                                }
                                if (m.failed) Text("Gönderilemedi", color = RED, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        val planned = remember(changes.intValue) { Schedule.forAddress(context, address) }
        planned.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).glass(RoundedCornerShape(18.dp), elevation = 2.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(Line.TIMER, ACCENT, 18.dp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("Zamanlandı · " + java.text.SimpleDateFormat("d MMM HH:mm", turkish).format(java.util.Date(p.at)), color = ACCENT, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(p.body, color = INK, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text("İptal", Modifier.clip(RoundedCornerShape(12.dp)).clickable { Schedule.cancel(context, p.id) }.padding(8.dp), color = RED, fontSize = 14.sp)
            }
        }
        if (marking) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${picked.size} mesaj seçildi", color = MUTED)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        enabled = picked.isNotEmpty(),
                        onClick = {
                            // Seçilen mesajların metni, ekrandaki sıraya göre (resimli MMS'lerde metin olmayabilir)
                            val text = msgs.filter { it.id in picked }.joinToString("\n") { it.body }.trim()
                            if (text.isEmpty()) toast(context, "Seçilen mesajlarda kopyalanacak metin yok")
                            else {
                                copyText(context, text)
                                toast(context, "${picked.size} mesaj kopyalandı")
                                picked = emptySet(); marking = false
                            }
                        }
                    ) { Text("Kopyala") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = picked.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = RED),
                        onClick = { Folders.trashMessages(context, picked); toast(context, "${picked.size} mesaj Silinenler'e taşındı"); picked = emptySet(); marking = false }
                    ) { Text("Sil") }
                }
            }
        } else Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Fotoğraf ekle (MMS): seçilen fotoğraf yazılan metinle birlikte gönderilir
            var sendingMms by remember { mutableStateOf(false) }
            val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null && !sendingMms) {
                    sendingMms = true
                    val t = text.trim(); text = ""
                    Thread {
                        val ok = Mms.send(context.applicationContext, address, t, uri)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            sendingMms = false
                            toast(context, if (ok) "Fotoğraf gönderiliyor…" else "Fotoğraf gönderilemedi")
                        }
                    }.start()
                }
            }
            Box(Modifier.padding(end = 6.dp).size(36.dp).clip(CircleShape).clickable(enabled = !sendingMms) {
                pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, contentAlignment = Alignment.Center) { if (sendingMms) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else LineIcon(Line.PLUS, ACCENT, 24.dp) }
            BasicTextField(
                text, { text = it }, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT), maxLines = 5,
                modifier = Modifier.weight(1f).glass(RoundedCornerShape(24.dp), elevation = 4.dp).padding(horizontal = 16.dp, vertical = 11.dp),
                decorationBox = { inner -> if (text.isEmpty()) Text("Kısa Mesaj", color = MUTED); inner() }
            )
            var plan by remember { mutableStateOf(false) }
            if (text.isNotBlank()) Box(Modifier.padding(start = 6.dp).size(36.dp).clip(CircleShape).clickable { plan = true }, contentAlignment = Alignment.Center) {
                LineIcon(Line.TIMER, ACCENT, 22.dp)
            }
            Box(
                Modifier.padding(start = 8.dp).size(36.dp).clip(CircleShape).background(if (text.isNotBlank()) ACCENT else LINE)
                    .clickable(enabled = text.isNotBlank()) { runCatching { send(context, address, text.trim()) }; text = "" },
                contentAlignment = Alignment.Center
            ) { LineIcon(Line.SEND, Color.White, 20.dp) }
            if (plan) ScheduleDialog(onDismiss = { plan = false }) { at ->
                plan = false; Schedule.add(context, address, text.trim(), at); text = ""
                toast(context, "Mesaj " + java.text.SimpleDateFormat("d MMM HH:mm", turkish).format(java.util.Date(at)) + " için zamanlandı")
            }
        }
    }
    if (confirmThread) AlertDialog(
        onDismissRequest = { confirmThread = false },
        title = { Text("Sohbet silinsin mi?") },
        text = { Text("Sohbet Silinenler'e taşınır, ${Folders.KEEP_DAYS} gün içinde geri yükleyebilirsin.") },
        confirmButton = { TextButton(onClick = { confirmThread = false; Folders.trashThreads(context, listOf(threadId)); onBack() }) { Text("Sil", color = RED) } },
        dismissButton = { TextButton(onClick = { confirmThread = false }) { Text("Vazgeç") } }
    )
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

/** Kişi fotoğrafı > kurum logosu > baş harfler. */
@Composable
private fun Avatar(number: String, name: String, size: Int, hint: String? = null) {
    val context = LocalContext.current
    val photo by produceState<Bitmap?>(null, number, hint) {
        // Logo bulunamazsa bir dakika sonra kendiliğinden yeniden denenir; ekrandan çıkınca durur
        while (true) {
            value = withContext(Dispatchers.IO) { photoFor(context, number) }
                ?: if (withContext(Dispatchers.IO) { nameFor(context, number) } != null) null // kayıtlı kişiye logo konmaz
                else brandLogo(context, number, hint)
            if (value != null || withContext(Dispatchers.IO) { nameFor(context, number) } != null) break
            delay(60_000L)
        }
    }
    val logo by produceState(false, number, photo) {
        value = photo != null && withContext(Dispatchers.IO) { nameFor(context, number) == null && photoFor(context, number) == null }
    }
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(if (logo) Color.White else avatarColor(name))
            .then(if (logo) Modifier.border(1.dp, LINE, CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val p = photo
        if (p != null) Image(p.asImageBitmap(), name, if (logo && !fillsAvatar(p)) Modifier.fillMaxSize(0.62f) else Modifier.fillMaxSize(),
            contentScale = if (logo) ContentScale.Fit else ContentScale.Crop)
        else Text(if (name.firstOrNull()?.isLetter() == true) initials(name) else "#", color = Color.White, fontSize = (size / 3).sp, fontWeight = FontWeight.SemiBold)
    }
}


/** Açılır menüler için buzlu cam rengi ve ince parlak kenar. */
private fun menuGlass() = if (Look.dark) Color(0xEB1E1E23) else Color(0xF2FFFFFF)
private fun menuEdge() = if (Look.dark) Color(0x33FFFFFF) else Color(0x1A000000)

/** Mesaj metnindeki doğrulama kodunu kalın ve renkli vurgular. */
private fun highlightCode(body: String, code: String): AnnotatedString = buildAnnotatedString {
    val i = body.indexOf(code)
    if (i < 0) { append(body); return@buildAnnotatedString }
    append(body.substring(0, i))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ACCENT, background = ACCENT.copy(alpha = 0.14f))) { append(code) }
    append(body.substring(i + code.length))
}

// Mesajdaki web adreslerini tıklanabilir bağlantıya çevirir (dokununca tarayıcıda açılır)
private fun linkify(base: AnnotatedString, color: Color): AnnotatedString {
    val m = android.util.Patterns.WEB_URL.matcher(base.text)
    var found = false
    val b = AnnotatedString.Builder(base)
    val style = TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline))
    while (m.find()) {
        val start = m.start(); var end = m.end()
        // e-posta adresinin alan adı kısmını bağlantı sayma
        if (start > 0 && base.text[start - 1] == '@') continue
        while (end > start && base.text[end - 1] in ".,;:!?)]}'\"") end--
        val raw = base.text.substring(start, end)
        if (raw.length < 4 || !raw.contains('.')) continue
        val url = if (raw.contains("://")) raw else "https://$raw"
        b.addLink(LinkAnnotation.Url(url, style), start, end)
        found = true
    }
    return if (found) b.toAnnotatedString() else base
}



/** "Zamanla" seçenekleri: hızlı süreler ya da tarih + saat seçimi. */
@Composable
private fun ScheduleDialog(onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val context = LocalContext.current
    fun at(h: Int, m: Int, plusDays: Int) = java.util.Calendar.getInstance().apply {
        add(java.util.Calendar.DAY_OF_YEAR, plusDays); set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m); set(java.util.Calendar.SECOND, 0)
    }.timeInMillis
    val now = System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ne zaman gönderilsin?") },
        text = {
            Column {
                listOf(
                    "30 dakika sonra" to now + 30 * 60_000L,
                    "1 saat sonra" to now + 60 * 60_000L,
                    "Bu akşam 20:00" to at(20, 0, 0).let { if (it < now) at(20, 0, 1) else it },
                    "Yarın sabah 09:00" to at(9, 0, 1)
                ).forEach { (label, t) ->
                    Text(label, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(t) }.padding(vertical = 12.dp), fontSize = 16.sp, color = INK)
                }
                Text("Tarih ve saat seç…", Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    val cal = java.util.Calendar.getInstance()
                    android.app.DatePickerDialog(context, { _, y, mo, d ->
                        android.app.TimePickerDialog(context, { _, h, mi ->
                            val t = java.util.Calendar.getInstance().apply { set(y, mo, d, h, mi, 0) }.timeInMillis
                            if (t > System.currentTimeMillis()) onPick(t) else toast(context, "Geçmiş bir zaman seçildi")
                        }, cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), true).show()
                    }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
                }.padding(vertical = 12.dp), fontSize = 16.sp, color = ACCENT, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}


/** MMS fotoğrafı (sohbet balonunda). */
@Composable
private fun MmsImage(uri: android.net.Uri) {
    val context = LocalContext.current
    val bmp by produceState<android.graphics.Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
            }.getOrNull()
        }
    }
    bmp?.let {
        androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.padding(vertical = 4.dp).widthIn(max = 260.dp).heightIn(max = 320.dp)
            .clip(RoundedCornerShape(14.dp)).clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
            }, contentScale = androidx.compose.ui.layout.ContentScale.Fit)
    }
}
