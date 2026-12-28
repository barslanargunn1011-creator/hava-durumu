@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.barslan.telefon

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.withStyle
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BG get() = Look.bg
private val INK get() = Look.ink
private val MUTED get() = Look.muted
private val CARD get() = Look.card
private val GREEN = Color(0xFF2FBF71)
private val IOS_BLUE = Color(0xFF0A84FF)
private val RED = Color(0xFFE5484D)
private val LINE get() = Look.line
private val turkish = Locale("tr", "TR")

class MainActivity : ComponentActivity() {
    private var dialNumber by mutableStateOf<String?>(null)

    override fun onResume() { super.onResume(); clearMissed(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(applicationContext)
        val crash = CrashLog.take(this)
        enableEdgeToEdge()
        dialNumber = intent?.data?.schemeSpecificPart
        setContent {
            Themed(GREEN) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) {
                    Phone(dialNumber)
                    var shown by remember { mutableStateOf(crash) }
                    shown?.let { text ->
                        AlertDialog(
                            onDismissRequest = { shown = null },
                            title = { Text("Uygulama son açılışta kapandı") },
                            text = { Text("Bu ekranın görüntüsünü gönderirsen düzeltebilirim:\n\n" + text.take(900), fontSize = 11.sp) },
                            confirmButton = { TextButton(onClick = { shown = null }) { Text("Tamam") } }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        dialNumber = intent.data?.schemeSpecificPart
    }
}

private val PERMS = arrayOf(
    Manifest.permission.CALL_PHONE, Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG, Manifest.permission.READ_CONTACTS,
    Manifest.permission.READ_PHONE_STATE, Manifest.permission.POST_NOTIFICATIONS
)

@Composable
private fun Phone(dialNumber: String?) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(if (dialNumber != null) 2 else 1) }
    var number by remember(dialNumber) { mutableStateOf(dialNumber.orEmpty()) }
    LaunchedEffect(dialNumber) { if (dialNumber != null) tab = 2 }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var calls by remember { mutableStateOf<List<CallEntry>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var card by remember { mutableStateOf<Contact?>(null) }
    val roles = context.getSystemService(RoleManager::class.java)
    var isDefault by remember { mutableStateOf(roles.isRoleHeld(RoleManager.ROLE_DIALER)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { reload++ }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roles.isRoleHeld(RoleManager.ROLE_DIALER); reload++
    }
    LaunchedEffect(Unit) { if (PERMS.any { !has(context, it) }) ask.launch(PERMS) }
    LaunchedEffect(reload, tab) {
        contacts = withContext(Dispatchers.IO) { loadContacts(context) }
        calls = withContext(Dispatchers.IO) { loadCalls(context) }
        withContext(Dispatchers.IO) { runCatching { refreshPhoneWidgets(context) } }
    }

    var aramaEkrani by remember { mutableStateOf(false) }
    if (aramaEkrani) { AramaEkraniListe(contacts) { aramaEkrani = false }; return }
    card?.let { c -> ContactCard(c, calls) { card = null; reload++ }; return }
    Box(Modifier.fillMaxSize()) {
    Aurora()
    Column(Modifier.fillMaxSize()) {
        if (!isDefault) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(16.dp)).background(GREEN.copy(alpha = 0.14f))
                    .clickable { role.launch(roles.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Varsayılan arama uygulaması yap", Modifier.weight(1f), color = INK, fontWeight = FontWeight.SemiBold)
                Text("Ayarla ›", color = GREEN, fontWeight = FontWeight.Bold)
            }
        }
        Box(Modifier.weight(1f).padding(bottom = 84.dp)) {
            when (tab) {
                0 -> Favorites(contacts.filter { it.starred }) { card = it }
                1 -> Recents(calls, { aramaEkrani = true }) { reload++ }
                else -> Dialer(number, { number = it }, contacts)
            }
        }
    }
        // Havada süzülen cam kapsül sekme çubuğu
        Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 12.dp).fillMaxWidth()
            .glass(RoundedCornerShape(34.dp), elevation = 14.dp).padding(5.dp)) {
            listOf(Line.STAR to "Favoriler", Line.CLOCK to "Son aramalar", Line.KEYPAD to "Tuş takımı").forEachIndexed { i, (icon, title) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).background(if (tab == i) GREEN.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { tab = i }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LineIcon(if (icon == Line.STAR && tab == i) Line.STAR_ON else icon, if (tab == i) GREEN else MUTED, 24.dp)
                    Text(title, fontSize = 11.sp, color = if (tab == i) GREEN else MUTED, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, Modifier.padding(start = 20.dp, top = 12.dp, bottom = 12.dp), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = INK)

/** Kişi fotoğrafı > firma logosu > baş harfler. */
@Composable
private fun Avatar(name: String, size: Int = 42, id: Long = 0, number: String = "") {
    val context = LocalContext.current
    var isLogo by remember(name, number, id) { mutableStateOf(false) }
    val photo by produceState<android.graphics.Bitmap?>(null, id, number, name) {
        value = withContext(Dispatchers.IO) {
            when {
                id > 0 -> photoForId(context, id)
                number.isNotBlank() -> photoFor(context, number, large = false)
                else -> null
            }
        } ?: run {
            // Rehberde kayıtlı kişiye asla firma logosu konmaz
            val saved = id > 0 || (number.isNotBlank() && withContext(Dispatchers.IO) { nameFor(context, number) } != null)
            if (saved) null else brandLogo(context, name)?.also { isLogo = true }
        }
    }
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(if (isLogo) Color.White else avatarColor(name))
            .then(if (isLogo) Modifier.border(1.dp, LINE, CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val p = photo
        if (p != null) androidx.compose.foundation.Image(p.asImageBitmap(), name,
            if (isLogo && !fillsAvatar(p)) Modifier.fillMaxSize(0.62f) else Modifier.fillMaxSize(),
            contentScale = if (isLogo) androidx.compose.ui.layout.ContentScale.Fit else androidx.compose.ui.layout.ContentScale.Crop)
        else if (initials(name).isNotEmpty()) Text(initials(name), color = Color.White, fontSize = (size / 2.6).sp, fontWeight = FontWeight.SemiBold)
        else PersonGlyph(Color.White, (size * 0.5f).dp)
    }
}

@Composable
private fun Favorites(list: List<Contact>, onOpen: (Contact) -> Unit) {
    val context = LocalContext.current
    Column {
        Title("Favoriler")
        if (list.isEmpty()) Text("Bir kişinin kartında yıldıza dokununca burada görünür.", Modifier.padding(20.dp), color = MUTED)
        // iOS gibi dört sütunlu kutucuklar: dokun ara, basılı tut kişi kartı
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(list.size, key = { list[it].id }) { i ->
                val c = list[i]
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(22.dp)).background(CARD)
                        .combinedClickable(onClick = { call(context, c.number) }, onLongClick = { onOpen(c) }), contentAlignment = Alignment.Center) {
                        Avatar(c.name, 58, c.id)
                    }
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        PhoneGlyph(MUTED, 12.dp, filled = true)
                        Text(c.name.substringBefore(' '), Modifier.padding(start = 3.dp), color = MUTED, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun whenText(millis: Long): String {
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

/** Aynı gün, aynı numara ve aynı yöndeki (giden / gelen / cevapsız) aramaların ortak anahtarı; listede tek satır olurlar. Gizli numaralar birleşmez. */
private fun repeatKey(e: CallEntry): String {
    val n = e.number.filter(Char::isDigit).takeLast(10)
    if (n.isEmpty()) return "id${e.id}"
    val type = if (e.type == CallLog.Calls.REJECTED_TYPE) CallLog.Calls.MISSED_TYPE else e.type
    return "$n|$type|${isSpam(e)}|${Instant.ofEpochMilli(e.date).atZone(ZoneId.systemDefault()).toLocalDate()}"
}

@Composable
private fun Recents(all: List<CallEntry>, onLook: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    var filter by remember { mutableIntStateOf(0) }
    var info by remember { mutableStateOf<CallEntry?>(null) }
    var expanded by remember { mutableStateOf<Long?>(null) }
    var history by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<CallEntry?>(null) }
    var noteFor by remember { mutableStateOf<CallEntry?>(null) }
    var noteTick by remember { mutableIntStateOf(0) }
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var showBlocked by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    // Arama: ada ya da numaraya göre (numarada yalnızca rakamlar karşılaştırılır)
    val found = all.filter {
        when (filter) {
            1 -> it.type == CallLog.Calls.MISSED_TYPE || it.type == CallLog.Calls.REJECTED_TYPE
            2 -> isSpam(it)
            else -> true
        }
    }.filter {
        query.isBlank() || it.name.contains(query, true) ||
            (query.any(Char::isDigit) && it.number.filter(Char::isDigit).contains(query.filter(Char::isDigit)))
    }
    // Aynı günkü tekrarlar tek satır: en yenisi görünür, sayısı adın yanında yazar
    val groups = found.groupBy(::repeatKey)
    val list = groups.values.map { it.first() }
    fun groupOf(e: CallEntry) = groups[repeatKey(e)] ?: listOf(e)
    if (showBlocked) { BlockedList { showBlocked = false; onChanged() }; return }
    Column {
        BasicTextField(
            query, { query = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(GREEN),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).clip(RoundedCornerShape(12.dp)).background(Look.field).padding(12.dp),
            decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.SEARCH, MUTED, 18.dp); Box(Modifier.padding(start = 8.dp)) { if (query.isEmpty()) Text("Ara", color = MUTED); inner() } } }
        )
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).clip(RoundedCornerShape(10.dp)).background(Look.field).padding(2.dp)) {
            listOf("Tümü", "Cevapsız", "Spam").forEachIndexed { i, t ->
                Text(
                    t, Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (filter == i) CARD else Color.Transparent)
                        .clickable { filter = i }.padding(vertical = 7.dp),
                    color = if (i == 2 && filter == i) RED else INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable { showBlocked = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(Line.BLOCK, GREEN, 18.dp); Text("Engellenenler", Modifier.padding(start = 6.dp), color = GREEN, fontSize = 15.sp, maxLines = 1)
            }
            var look by remember { mutableStateOf(false) }
            Row(Modifier.clickable { look = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(Line.CONTRAST, GREEN, 18.dp); Text("Görünüm", Modifier.padding(start = 6.dp), color = GREEN, fontSize = 15.sp, maxLines = 1)
            }
            Text(if (selecting) "Bitti" else "Seç", Modifier.padding(start = 14.dp).clickable { selecting = !selecting; picked = emptySet(); expanded = null }.padding(vertical = 8.dp),
                color = GREEN, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (look) LookDialog { look = false }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(GREEN.copy(alpha = 0.14f)).clickable(onClick = onLook)
            .padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Line.PHOTO, GREEN, 24.dp)
            Text("Arama ekranı: fotoğraf ve tema seç", Modifier.weight(1f).padding(start = 12.dp), color = INK, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LineIcon(Line.NEXT, MUTED, 18.dp)
        }
        Title(if (filter == 2) "Spam aramalar" else "Son aramalar")
        if (filter == 2) Text(
            "Spam Kalkanı ya da engel listen tarafından durdurulan aramalar.", Modifier.padding(horizontal = 20.dp), color = MUTED, fontSize = 13.sp
        )
        if (list.isEmpty()) Text("Arama yok.", Modifier.padding(20.dp), color = MUTED)
        if (selecting) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val allIds = list.map { it.id }.toSet()
            Text(if (picked.size == allIds.size && allIds.isNotEmpty()) "Hiçbiri" else "Tümünü seç", Modifier.weight(1f)
                .clickable { picked = if (picked.size == allIds.size) emptySet() else allIds }.padding(vertical = 8.dp), color = GREEN, fontSize = 15.sp)
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(if (picked.isEmpty()) Look.field else RED)
                .clickable(enabled = picked.isNotEmpty()) {
                    val ids = list.filter { it.id in picked }.flatMap { c -> groupOf(c).map { it.id } }; picked = emptySet(); selecting = false
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { deleteCalls(context, ids) }
                        if (n == 0) android.widget.Toast.makeText(context, "Silinemedi. Telefon varsayılan uygulama olmalı.", android.widget.Toast.LENGTH_LONG).show()
                        onChanged()
                    }
                }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(Line.TRASH, if (picked.isEmpty()) MUTED else Color.White, 18.dp)
                Text("Sil (${picked.size})", Modifier.padding(start = 6.dp), color = if (picked.isEmpty()) MUTED else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        LazyColumn {
            var lastDay = ""
            list.map { it.copy(name = realName(it.name)) }.forEach { e0 ->
            val day = dayTitle(e0.date)
            if (day != lastDay) {
                lastDay = day
                item(key = "day-$day") {
                    Text(day, Modifier.fillMaxWidth().background(BG).padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
                        color = GREEN, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            item(key = e0.id) { val e = e0
                val missed = e.type == CallLog.Calls.MISSED_TYPE || e.type == CallLog.Calls.REJECTED_TYPE
                val spam = isSpam(e)
                val kind = when (e.type) {
                    CallLog.Calls.OUTGOING_TYPE -> "↗ Giden"
                    CallLog.Calls.INCOMING_TYPE -> "↙ Gelen"
                    CallLog.Calls.REJECTED_TYPE -> "Reddedildi"
                    CallLog.Calls.BLOCKED_TYPE -> "Engellendi"
                    else -> "Cevapsız"
                } + if (e.screenedBy.isNotBlank()) " · ${e.screenedBy}" else ""
                // Sağa kaydır: ara · sola kaydır: mesaj (satır yerine geri döner).
                // Yalnızca satır neredeyse sonuna kadar çekilince çalışır; hafif dokunma / hızlı fiske aramaz.
                var rowW by remember { mutableIntStateOf(0) }
                val holder = remember { arrayOfNulls<SwipeToDismissBoxState>(1) }
                val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                    val dx = runCatching { holder[0]!!.requireOffset() }.getOrDefault(0f)
                    if (rowW > 0 && kotlin.math.abs(dx) >= rowW * 0.8f) when (v) {
                        SwipeToDismissBoxValue.StartToEnd -> call(context, e.number)
                        SwipeToDismissBoxValue.EndToStart -> runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:${e.number}"))) }
                        else -> {}
                    }
                    false
                }, positionalThreshold = { it * 0.8f })
                holder[0] = swipe
                SwipeToDismissBox(swipe, modifier = Modifier.onSizeChanged { rowW = it.width }.combinedClickable(onClick = {}, onLongClick = { copyNumber(context, e.number) }), backgroundContent = {
                    val toCall = swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                    val toSms = swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart
                    Row(Modifier.fillMaxSize().background(if (toCall) GREEN else if (toSms) IOS_BLUE else Color.Transparent).padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (toCall) Arrangement.Start else Arrangement.End) {
                        if (toCall) { PhoneGlyph(Color.White, 26.dp, filled = true); Text("  Ara", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                        if (toSms) { Text("Mesaj  ", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold); OptGlyph(Glyph.CHAT, Color.White) }
                    }
                }) {
                Row(Modifier.fillMaxWidth().background(BG).heightIn(min = 72.dp).clickable {
                    if (selecting) picked = if (e.id in picked) picked - e.id else picked + e.id
                    else expanded = if (expanded == e.id) null else e.id
                }.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) Box(Modifier.padding(end = 10.dp).size(24.dp).clip(CircleShape)
                        .background(if (e.id in picked) GREEN else Color.Transparent).border(1.5.dp, if (e.id in picked) GREEN else MUTED, CircleShape),
                        contentAlignment = Alignment.Center) { if (e.id in picked) LineIcon(Line.CHECK, Color.White, 16.dp) }
                    Avatar(e.name.ifBlank { companyName(e.number) ?: e.number }, 48, number = e.number)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        // Aynı gün birden çok arama: adın yanında "(2)"; uzun ad kısalır, sayı hep görünür
                        val times = groupOf(e).size
                        Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f, fill = false)) {
                        if (e.name.isBlank() && companyName(e.number) == null && splitNumber(e.number) != null)
                            PhoneNumber(e.number, if (missed || spam) RED else INK, 17.sp, Look.field)
                        else Text(e.name.ifBlank { companyName(e.number) ?: e.number.ifBlank { "Bilinmeyen" } }, color = if (missed || spam) RED else INK, fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (times > 1) Text("($times)", Modifier.padding(start = 5.dp), color = if (missed || spam) RED else INK, fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                        Text(kind + if (e.duration > 0) " · %d:%02d".format(e.duration / 60, e.duration % 60) else "", color = MUTED, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(java.text.SimpleDateFormat("HH:mm", turkish).format(java.util.Date(e.date)), color = MUTED, fontSize = 13.sp, maxLines = 1, softWrap = false)
                    // Sağdaki arama düğmesi: dokununca doğrudan arar
                    Box(Modifier.padding(start = 6.dp).size(44.dp).clip(CircleShape).clickable { call(context, e.number) }, contentAlignment = Alignment.Center) {
                        PhoneGlyph(if (spam) MUTED else INK, 24.dp)
                    }
                }
                }
                if (expanded == e.id) {
                    val saved = e.name.isNotBlank()
                    // Not, birleşen eski bir aramaya yazılmış olabilir
                    val noted = remember(groupOf(e), noteTick) { groupOf(e).firstOrNull { callNote(context, it.id).isNotBlank() } ?: e }
                    val note = remember(noted.id, noteTick) { callNote(context, noted.id) }
                    if (note.isNotBlank()) Text("Not: $note", Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp), color = INK, fontSize = 14.sp)
                    Options(buildList {
                        add(Opt(Glyph.PHONE, "Ara") { call(context, e.number) })
                        add(Opt(Glyph.COPY, "Numarayı kopyala") { copyNumber(context, e.number) })
                        add(Opt(Glyph.CHAT, "Mesaj gönder") {
                            runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:${e.number}"))) }
                        })
                        add(Opt(Glyph.HISTORY, "Geçmiş") { history = e.number })
                        add(Opt(Glyph.NOTE, if (note.isBlank()) "Not ekle" else "Notu düzenle") { noteFor = noted })
                        if (!saved) add(Opt(Glyph.ADD, "Kişilere ekle") {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                                    .putExtra(ContactsContract.Intents.Insert.PHONE, e.number))
                            }
                        })
                        add(Opt(Glyph.TRASH, "Aramayı sil", RED) { toDelete = e })
                        add(Opt(Glyph.BLOCK, "Engelle veya spam bildir", RED) { info = e })
                    })
                }
                HorizontalDivider(Modifier.padding(start = 76.dp), color = LINE)
            }
            }
        }
    }
    noteFor?.let { e ->
        CallNoteDialog(e, onDismiss = { noteFor = null }) { text ->
            saveCallNote(context, e.id, text)
            noteFor = null
            noteTick += 1
        }
    }
    toDelete?.let { e ->
        val sameNumber = all.filter { e.number.isNotBlank() && it.number.filter(Char::isDigit).takeLast(10) == e.number.filter(Char::isDigit).takeLast(10) }
        fun remove(ids: List<Long>) {
            toDelete = null; expanded = null
            scope.launch {
                val n = withContext(Dispatchers.IO) { deleteCalls(context, ids) }
                if (n == 0) android.widget.Toast.makeText(context, "Silinemedi. Telefon uygulamasının varsayılan ve arama kaydı izinli olduğundan emin ol.", android.widget.Toast.LENGTH_LONG).show()
                onChanged()
            }
        }
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Arama silinsin mi?") },
            text = {
                Column {
                    Text(e.name.ifBlank { prettyNumber(e.number) } + " · " + java.text.SimpleDateFormat("d MMM HH:mm", turkish).format(java.util.Date(e.date)),
                        color = MUTED, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sameNumber.size > 1) Text("Tüm geçmişi sil (${sameNumber.size} arama)",
                        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(12.dp)).clickable { remove(sameNumber.map { it.id }) }.padding(vertical = 10.dp),
                        color = RED, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = { TextButton(onClick = { remove(groupOf(e).map { it.id }) }) { Text(if (groupOf(e).size > 1) "Sil (${groupOf(e).size})" else "Sil", color = RED) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Vazgeç") } }
        )
    }
    history?.let { n ->
        val rows = all.filter { it.number.filter(Char::isDigit).takeLast(10) == n.filter(Char::isDigit).takeLast(10) }
        AlertDialog(
            onDismissRequest = { history = null },
            title = { Text("Geçmiş · ${rows.firstOrNull()?.name?.ifBlank { null } ?: prettyNumber(n)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(rows, key = { it.id }) { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(when (r.type) {
                                CallLog.Calls.OUTGOING_TYPE -> "↗ Giden"; CallLog.Calls.INCOMING_TYPE -> "↙ Gelen"
                                CallLog.Calls.BLOCKED_TYPE -> "Engellendi"; else -> "Cevapsız"
                            }, Modifier.weight(1f), maxLines = 1)
                            Text(java.text.SimpleDateFormat("d MMM HH:mm", turkish).format(java.util.Date(r.date)) +
                                if (r.duration > 0) " · %d:%02d".format(r.duration / 60, r.duration % 60) else "", color = MUTED, maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { history = null }) { Text("Kapat") } }
        )
    }
    info?.let { e ->
        val blocked = remember(e) { isBlocked(context, e.number) }
        AlertDialog(
            onDismissRequest = { info = null },
            title = {
                Column {
                    Text(e.name.ifBlank { prettyNumber(e.number) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (e.name.isNotBlank()) Box(Modifier.padding(top = 8.dp)) { PhoneChips(e.number, INK, Look.field) }
                }
            },
            text = {
                Column {
                    if (isSpam(e)) Text("Bu arama spam olarak durduruldu" + if (e.screenedBy.isNotBlank()) " (${e.screenedBy})." else ".", color = RED, fontSize = 14.sp)
                    listOf(
                        "Ara" to { call(context, e.number) },
                        "Kişilere ekle" to {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                                    .putExtra(ContactsContract.Intents.Insert.PHONE, e.number))
                            }; Unit
                        },
                        (if (blocked) "Engeli kaldır" else "Numarayı engelle") to {
                            val ok = if (blocked) unblock(context, e.number) else block(context, e.number)
                            android.widget.Toast.makeText(context,
                                if (ok) (if (blocked) "Engel kaldırıldı" else "Numara engellendi") else "Önce Telefon'u varsayılan arama uygulaması yap",
                                android.widget.Toast.LENGTH_SHORT).show()
                            onChanged()
                        },
                        "Spam olarak bildir" to {
                            block(context, e.number)
                            if (!openScreeningApp(context, all)) android.widget.Toast.makeText(context,
                                "Numara engellendi. Spam Kalkanı'nda da bildirmek için o uygulamayı aç.", android.widget.Toast.LENGTH_LONG).show()
                            onChanged()
                        }
                    ).forEach { (label, action) ->
                        val red = label.contains("engelle") || label.contains("Spam")
                        val ic = when (label) { "Ara" -> Line.PHONE; "Kişilere ekle" -> Line.PERSON_ADD; "Engeli kaldır" -> Line.CHECK; "Numarayı engelle" -> Line.BLOCK; else -> Line.WARNING }
                        Row(Modifier.fillMaxWidth().clickable { info = null; action() }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            LineIcon(ic, if (red) RED else INK, 22.dp)
                            Text(label, Modifier.padding(start = 14.dp), fontSize = 16.sp, color = if (red) RED else INK)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { info = null }) { Text("Kapat") } }
        )
    }
}

@Composable
private fun BlockedList(onBack: () -> Unit) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(blockedNumbers(context)) }
    androidx.activity.compose.BackHandler(onBack = onBack)
    Column {
        Text("‹ Geri", color = GREEN, fontSize = 17.sp, modifier = Modifier.clickable(onClick = onBack).padding(16.dp))
        Title("Engellenenler")
        Text("Bu numaralar seni arayamaz ve SMS gönderemez.", Modifier.padding(horizontal = 20.dp), color = MUTED, fontSize = 13.sp)
        if (list.isEmpty()) Text("Engellenen numara yok.", Modifier.padding(20.dp), color = MUTED)
        LazyColumn {
            items(list) { n ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        nameFor(context, n)?.let { Text(it, color = INK, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        PhoneNumber(n, if (nameFor(context, n) == null) INK else MUTED, if (nameFor(context, n) == null) 17.sp else 13.sp, Look.field)
                    }
                    Text("Engeli kaldır", color = RED, fontSize = 14.sp, modifier = Modifier.clickable {
                        unblock(context, n); list = blockedNumbers(context)
                    })
                }
                HorizontalDivider(Modifier.padding(start = 20.dp), color = LINE)
            }
        }
    }
}

@Composable
private fun Dialer(number: String, onChange: (String) -> Unit, contacts: List<Contact>) {
    val context = LocalContext.current
    val digits = number.filter { it.isDigit() }
    // Yazılan parçayla (önek olarak da olsa) eşleşen kayıtlı kişi; tam eşleşme öncelikli
    val typed = nationalDigits(number)
    val match = if (typed.length >= 3) contacts.sortedBy { nationalDigits(it.number) != typed }
        .firstOrNull { nationalDigits(it.number).startsWith(typed) } else null
    // Yazmaya başlayınca rehberden eşleşenler (numarada geçen rakamlar ya da tuşlardaki harflerle isim)
    val raw = number.filter { it.isDigit() }
    val suggestions = remember(number, contacts) {
        if (raw.isEmpty()) emptyList() else contacts.filter { c ->
            val d = c.number.filter(Char::isDigit)
            d.contains(raw) || (typed.isNotEmpty() && nationalDigits(c.number).contains(typed)) || (raw.length >= 2 && t9(c.name).any { it.startsWith(raw) })
        }.sortedWith(compareBy({ !nationalDigits(it.number).startsWith(typed) || typed.isEmpty() }, { it.name.lowercase(turkish) })).distinctBy { it.id to it.number }.take(60)
    }
    if (suggestions.isNotEmpty()) {
        Column(Modifier.fillMaxSize().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Tüm kişiler", Modifier.fillMaxWidth().padding(start = 20.dp, top = 10.dp, bottom = 6.dp), color = GREEN, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
                items(suggestions, key = { "${it.id}-${it.number}" }) { c ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(CARD)
                        .clickable { onChange(c.number.filter { it.isDigit() || it == '+' }) }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Avatar(c.name, 46, c.id)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(c.name, color = INK, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(highlight(prettyNumber(c.number), raw, typed), color = MUTED, fontSize = 14.sp, maxLines = 1)
                        }
                        Box(Modifier.size(44.dp).clip(CircleShape).clickable { call(context, c.number) }, contentAlignment = Alignment.Center) { PhoneGlyph(INK, 22.dp) }
                    }
                }
            }
            val big = when { number.length > 12 -> 28.sp; number.length > 9 -> 34.sp; else -> 40.sp }
            PasteChip(number, onChange)
            Text(number, color = INK, fontSize = big, maxLines = 1, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
                .combinedClickable(onClick = {}, onLongClick = { if (number.isNotEmpty()) copyNumber(context, number) }))
            Keys(dark = Look.dark, onLong0 = { onChange(number + "+") }) { onChange(number + it) }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(80.dp))
                Box(Modifier.padding(horizontal = 26.dp)) { RoundButton("", GREEN, "✆") { if (number.isNotBlank()) call(context, number) } }
                Box(Modifier.width(80.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.clip(CircleShape).clickable { onChange(number.dropLast(1)) }.padding(12.dp)) { LineIcon(Line.BACKSPACE, MUTED, 28.dp) }
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Üst satır: yeni numarada sol üstte kişi ekleme simgesi
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 8.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            if (match == null && number.isNotEmpty() && digits.length >= 3) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                            .putExtra(ContactsContract.Intents.Insert.PHONE, number))
                    }
                }, contentAlignment = Alignment.Center) { PersonGlyph(IOS_BLUE, 28.dp) }
            }
        }
        Spacer(Modifier.weight(1f))
        // Numara: büyük ve ortada
        PasteChip(number, onChange)
        val big = when { number.length > 12 -> 32.sp; number.length > 9 -> 40.sp; else -> 50.sp }
        Text(
            if (splitNumber(number) != null) prettyNumber(number) else number.ifEmpty { " " },
            color = INK, fontSize = big, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp).combinedClickable(onClick = {}, onLongClick = { if (number.isNotEmpty()) copyNumber(context, number) })
        )
        // Kişi satırı: kayıtlıysa ad ve numara, değilse "Kişi ekle"
        Row(Modifier.padding(horizontal = 24.dp, vertical = 6.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center) {
            if (match != null) {
                PersonGlyph(MUTED, 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(match.name, color = INK, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(", " + prettyNumber(match.number), color = MUTED, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else if (number.isNotEmpty() && digits.length >= 3) {
                Text("Kişi ekle", color = IOS_BLUE, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                                .putExtra(ContactsContract.Intents.Insert.PHONE, number))
                        }
                    }.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(22.dp))
        Keys(dark = Look.dark, onLong0 = { onChange(number + "+") }) { onChange(number + it) }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(80.dp))
            Box(Modifier.padding(horizontal = 26.dp)) {
                RoundButton("", GREEN, "✆") {
                    if (number.isNotBlank()) call(context, number)
                    else loadCalls(context).firstOrNull { it.type == CallLog.Calls.OUTGOING_TYPE }?.let { onChange(it.number) }
                }
            }
            Box(Modifier.width(80.dp), contentAlignment = Alignment.Center) {
                if (number.isNotEmpty()) Box(Modifier.clip(CircleShape).clickable { onChange(number.dropLast(1)) }.padding(12.dp)) { LineIcon(Line.BACKSPACE, MUTED, 28.dp) }
            }
        }
    }
}

/** Çizgi ahize ikonu (arama düğmeleri için). */
@Composable
fun PhoneGlyph(color: Color, size: androidx.compose.ui.unit.Dp, filled: Boolean = false) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val k = this.size.width / 24f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(6.6f * k, 10.8f * k); cubicTo(8f * k, 13.6f * k, 10.4f * k, 15.9f * k, 13.2f * k, 17.4f * k)
            lineTo(15.4f * k, 15.2f * k); cubicTo(15.7f * k, 14.9f * k, 16.1f * k, 14.8f * k, 16.4f * k, 15f * k)
            cubicTo(17.5f * k, 15.4f * k, 18.7f * k, 15.6f * k, 20f * k, 15.6f * k); lineTo(20f * k, 20f * k)
            cubicTo(11f * k, 20f * k, 4f * k, 13f * k, 4f * k, 4f * k); lineTo(8.4f * k, 4f * k)
            cubicTo(8.4f * k, 5.3f * k, 8.6f * k, 6.5f * k, 9f * k, 7.6f * k); cubicTo(9.1f * k, 7.9f * k, 9f * k, 8.3f * k, 8.8f * k, 8.6f * k); close()
        }
        if (filled) drawPath(path, color)
        else drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(1.8f * k, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

enum class Glyph { PHONE, CHAT, HISTORY, ADD, BLOCK, TRASH, COPY, NOTE }

/** Görüşme notu düzenleme penceresi (not yalnızca bu cihazda tutulur). */
@Composable
private fun CallNoteDialog(e: CallEntry, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(callNote(context, e.id)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Görüşme notu") },
        text = {
            TextField(
                value = text, onValueChange = { text = it }, minLines = 3,
                placeholder = { Text("Bu görüşmeyle ilgili not…") }
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

data class Opt(val glyph: Glyph, val label: String, val color: Color? = null, val action: () -> Unit)

/** Satırın altında açılan seçenek düğmeleri (tam genişlik, ikonlu). */
@Composable
private fun Options(list: List<Opt>) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
        list.forEach { o ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(Look.field)
                    .clickable(onClick = o.action).padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OptGlyph(o.glyph, o.color ?: INK)
                Text(o.label, Modifier.padding(start = 14.dp), color = o.color ?: INK, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ContactOptions(number: String) {
    val context = LocalContext.current
    Options(listOf(
        Opt(Glyph.PHONE, "Ara") { call(context, number) },
        Opt(Glyph.COPY, "Numarayı kopyala") { copyNumber(context, number) },
        Opt(Glyph.CHAT, "Mesaj gönder") { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:$number"))) } }
    ))
}

@Composable
private fun OptGlyph(g: Glyph, color: Color) = LineIcon(when (g) {
    Glyph.PHONE -> Line.PHONE; Glyph.CHAT -> Line.CHAT; Glyph.HISTORY -> Line.CLOCK; Glyph.ADD -> Line.PERSON_ADD
    Glyph.BLOCK -> Line.BLOCK; Glyph.TRASH -> Line.TRASH; Glyph.COPY -> Line.COPY; Glyph.NOTE -> Line.FILE
}, color, 22.dp)

/** Numarası kayıtlı olmayanlar için sade kişi simgesi. */
@Composable
fun PersonGlyph(color: Color, size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, w * 0.2f, androidx.compose.ui.geometry.Offset(w / 2, w * 0.32f))
        drawArc(color, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * 0.14f, w * 0.6f), androidx.compose.ui.geometry.Size(w * 0.72f, w * 0.7f))
    }
}

/** "Bugün", "Dün", bu yılsa "15 Aralık Pazartesi", eskiyse "15 Aralık 2025". */
private fun dayTitle(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val d = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (d) {
        today -> "Bugün"
        today.minusDays(1) -> "Dün"
        else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "d MMMM EEEE" else "d MMMM yyyy", turkish))
    }
}

/** İsimdeki kelimelerin tuş takımı karşılığı (ABC=2 ... WXYZ=9, Türkçe harfler dahil). */
private fun t9(name: String): List<String> {
    val map = mapOf('a' to '2', 'b' to '2', 'c' to '2', 'ç' to '2', 'd' to '3', 'e' to '3', 'f' to '3', 'g' to '4', 'ğ' to '4', 'h' to '4', 'ı' to '4', 'i' to '4',
        'j' to '5', 'k' to '5', 'l' to '5', 'm' to '6', 'n' to '6', 'o' to '6', 'ö' to '6', 'p' to '7', 'q' to '7', 'r' to '7', 's' to '7', 'ş' to '7',
        't' to '8', 'u' to '8', 'ü' to '8', 'v' to '8', 'w' to '9', 'x' to '9', 'y' to '9', 'z' to '9')
    return name.lowercase(Locale("tr", "TR")).split(' ', '-', '.').filter { it.isNotBlank() }.map { w -> w.mapNotNull { map[it] ?: it.takeIf(Char::isDigit) }.joinToString("") }
}

/** Numarada yazılan rakamları vurgular. */
private fun highlight(shown: String, raw: String, typed: String): androidx.compose.ui.text.AnnotatedString {
    val digits = shown.filter { it.isDigit() }
    var start = if (typed.isNotEmpty()) digits.indexOf(typed) else -1
    var len = typed.length
    if (start < 0) { start = digits.indexOf(raw); len = raw.length }
    return androidx.compose.ui.text.buildAnnotatedString {
        var di = 0
        shown.forEach { ch ->
            val on = ch.isDigit() && start >= 0 && di in start until start + len
            if (on) withStyle(androidx.compose.ui.text.SpanStyle(color = GREEN, fontWeight = FontWeight.Bold)) { append(ch) } else append(ch)
            if (ch.isDigit()) di++
        }
    }
}

/** Cam yüzeylerin arkasında hafif renkli, yumuşak ışık lekeleri (duvar kâğıdı hissi). */
@Composable
fun Aurora() {
    val dark = Look.dark
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().background(BG)) {
        val w = size.width; val h = size.height
        fun blob(cx: Float, cy: Float, r: Float, c: Color) = drawCircle(
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(c, Color.Transparent), androidx.compose.ui.geometry.Offset(cx, cy), r), r,
            androidx.compose.ui.geometry.Offset(cx, cy))
        val a = if (dark) 0.22f else 0.30f
        blob(w * 0.15f, h * 0.18f, w * 0.75f, Color(0xFF2FBF71).copy(alpha = a))
        blob(w * 0.95f, h * 0.45f, w * 0.8f, Color(0xFF0A84FF).copy(alpha = a))
        blob(w * 0.25f, h * 0.85f, w * 0.85f, Color(0xFFAF52DE).copy(alpha = a * 0.8f))
    }
}

/** Panoda numara varsa "Yapıştır" çipi: dokununca numara tuş takımına gelir. */
@Composable
private fun PasteChip(number: String, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val cn = clipNumber(context) ?: return
    val clean = cn.filter { it.isDigit() || it == '+' }
    if (clean.isEmpty() || clean == number) return
    Row(
        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(18.dp)).background(GREEN.copy(alpha = 0.16f))
            .clickable { onChange(clean) }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Yapıştır  ", color = GREEN, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(prettyNumber(cn), color = INK, fontSize = 15.sp, maxLines = 1)
    }
}
