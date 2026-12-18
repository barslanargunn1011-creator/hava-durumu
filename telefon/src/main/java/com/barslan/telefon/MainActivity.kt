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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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

private val BG get() = Look.bg
private val INK get() = Look.ink
private val MUTED get() = Look.muted
private val CARD get() = Look.card
private val GREEN = Color(0xFF2FBF71)
private val RED = Color(0xFFE5484D)
private val LINE get() = Look.line
private val turkish = Locale("tr", "TR")

class MainActivity : ComponentActivity() {
    private var dialNumber by mutableStateOf<String?>(null)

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
    Manifest.permission.CALL_PHONE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS,
    Manifest.permission.READ_PHONE_STATE, Manifest.permission.POST_NOTIFICATIONS
)

@Composable
private fun Phone(dialNumber: String?) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(if (dialNumber != null) 3 else 1) }
    var number by remember(dialNumber) { mutableStateOf(dialNumber.orEmpty()) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var calls by remember { mutableStateOf<List<CallEntry>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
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
    }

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
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> Favorites(contacts.filter { it.starred })
                1 -> Recents(calls) { reload++ }
                2 -> ContactsTab(contacts)
                else -> Dialer(number, { number = it }, contacts)
            }
        }
        HorizontalDivider(color = LINE)
        Row(Modifier.fillMaxWidth().background(CARD).padding(vertical = 8.dp)) {
            listOf("★" to "Favoriler", "🕘" to "Son aramalar", "👤" to "Kişiler", "⌗" to "Tuş takımı").forEachIndexed { i, (icon, title) ->
                Column(Modifier.weight(1f).clickable { tab = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(icon, fontSize = 22.sp, color = if (tab == i) GREEN else MUTED)
                    Text(title, fontSize = 11.sp, color = if (tab == i) GREEN else MUTED, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = INK)

@Composable
private fun Avatar(name: String, size: Int = 42, id: Long = 0) {
    val context = LocalContext.current
    val photo by produceState<android.graphics.Bitmap?>(null, id) {
        if (id > 0) value = withContext(Dispatchers.IO) { photoForId(context, id) }
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(avatarColor(name)), contentAlignment = Alignment.Center) {
        val p = photo
        if (p != null) androidx.compose.foundation.Image(p.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text(initials(name), color = Color.White, fontSize = (size / 2.6).sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Favorites(list: List<Contact>) {
    val context = LocalContext.current
    Column {
        Title("Favoriler")
        if (list.isEmpty()) Text("Kişiler uygulamasında bir kişiyi yıldızlayınca burada görünür.", Modifier.padding(20.dp), color = MUTED)
        LazyColumn {
            items(list, key = { it.id }) { c ->
                Row(Modifier.fillMaxWidth().clickable { call(context, c.number) }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(c.name, 42, c.id)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(c.name, color = INK, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text("cep", color = MUTED, fontSize = 13.sp)
                    }
                    PhoneGlyph(GREEN, 24.dp)
                }
                HorizontalDivider(Modifier.padding(start = 76.dp), color = LINE)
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

@Composable
private fun Recents(all: List<CallEntry>, onChanged: () -> Unit) {
    val context = LocalContext.current
    var filter by remember { mutableIntStateOf(0) }
    var info by remember { mutableStateOf<CallEntry?>(null) }
    var showBlocked by remember { mutableStateOf(false) }
    val list = all.filter {
        when (filter) {
            1 -> it.type == CallLog.Calls.MISSED_TYPE || it.type == CallLog.Calls.REJECTED_TYPE
            2 -> isSpam(it)
            else -> true
        }
    }
    if (showBlocked) { BlockedList { showBlocked = false; onChanged() }; return }
    Column {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Engellenenler", color = GREEN, fontSize = 14.sp, modifier = Modifier.clickable { showBlocked = true }.padding(6.dp))
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Look.field).padding(2.dp)) {
                listOf("Tümü", "Cevapsız", "Spam").forEachIndexed { i, t ->
                    Text(
                        t, Modifier.clip(RoundedCornerShape(8.dp)).background(if (filter == i) CARD else Color.Transparent)
                            .clickable { filter = i }.padding(horizontal = 14.dp, vertical = 6.dp),
                        color = if (i == 2 && filter == i) RED else INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            var look by remember { mutableStateOf(false) }
            Text("◐ Görünüm", color = GREEN, fontSize = 14.sp, modifier = Modifier.clickable { look = true }.padding(6.dp))
            if (look) LookDialog { look = false }
        }
        Title(if (filter == 2) "Spam aramalar" else "Son aramalar")
        if (filter == 2) Text(
            "Spam Kalkanı ya da engel listen tarafından durdurulan aramalar.", Modifier.padding(horizontal = 20.dp), color = MUTED, fontSize = 13.sp
        )
        if (list.isEmpty()) Text("Arama yok.", Modifier.padding(20.dp), color = MUTED)
        LazyColumn {
            items(list, key = { it.id }) { e ->
                val missed = e.type == CallLog.Calls.MISSED_TYPE || e.type == CallLog.Calls.REJECTED_TYPE
                val spam = isSpam(e)
                val kind = when (e.type) {
                    CallLog.Calls.OUTGOING_TYPE -> "↗ Giden"
                    CallLog.Calls.INCOMING_TYPE -> "↙ Gelen"
                    CallLog.Calls.REJECTED_TYPE -> "Reddedildi"
                    CallLog.Calls.BLOCKED_TYPE -> "⛔ Engellendi"
                    else -> "Cevapsız"
                } + if (e.screenedBy.isNotBlank()) " · ${e.screenedBy}" else ""
                Row(Modifier.fillMaxWidth().clickable { info = e }.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(e.name.ifBlank { e.number }, 44)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text((if (spam) "⚠ " else "") + e.name.ifBlank { e.number.ifBlank { "Bilinmeyen" } }, color = if (missed || spam) RED else INK, fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(kind + if (e.duration > 0) " · %d:%02d".format(e.duration / 60, e.duration % 60) else "", color = MUTED, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(whenText(e.date), color = MUTED, fontSize = 13.sp, maxLines = 1, softWrap = false)
                    // Sağdaki arama düğmesi: dokununca doğrudan arar
                    Box(Modifier.padding(start = 6.dp).size(44.dp).clip(CircleShape).clickable { call(context, e.number) }, contentAlignment = Alignment.Center) {
                        PhoneGlyph(if (spam) MUTED else INK, 24.dp)
                    }
                }
                HorizontalDivider(Modifier.padding(start = 72.dp), color = LINE)
            }
        }
    }
    info?.let { e ->
        val blocked = remember(e) { isBlocked(context, e.number) }
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text(e.name.ifBlank { e.number }) },
            text = {
                Column {
                    if (isSpam(e)) Text("Bu arama spam olarak durduruldu" + if (e.screenedBy.isNotBlank()) " (${e.screenedBy})." else ".", color = RED, fontSize = 14.sp)
                    listOf(
                        "✆  Ara" to { call(context, e.number) },
                        "＋  Kişilere ekle" to {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                                    .putExtra(ContactsContract.Intents.Insert.PHONE, e.number))
                            }; Unit
                        },
                        (if (blocked) "✓  Engeli kaldır" else "⛔  Numarayı engelle") to {
                            val ok = if (blocked) unblock(context, e.number) else block(context, e.number)
                            android.widget.Toast.makeText(context,
                                if (ok) (if (blocked) "Engel kaldırıldı" else "Numara engellendi") else "Önce Telefon'u varsayılan arama uygulaması yap",
                                android.widget.Toast.LENGTH_SHORT).show()
                            onChanged()
                        },
                        "⚠  Spam olarak bildir" to {
                            block(context, e.number)
                            if (!openScreeningApp(context, all)) android.widget.Toast.makeText(context,
                                "Numara engellendi. Spam Kalkanı'nda da bildirmek için o uygulamayı aç.", android.widget.Toast.LENGTH_LONG).show()
                            onChanged()
                        }
                    ).forEach { (label, action) ->
                        Text(label, Modifier.fillMaxWidth().clickable { info = null; action() }.padding(vertical = 12.dp), fontSize = 16.sp,
                            color = if (label.contains("engelle") || label.contains("Spam")) RED else INK)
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
                    Text(nameFor(context, n) ?: n, Modifier.weight(1f), color = INK, fontSize = 17.sp)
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
private fun ContactsTab(list: List<Contact>) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val shown = list.filter { query.isBlank() || it.name.contains(query, true) || it.number.filter(Char::isDigit).contains(query.filter(Char::isDigit).ifEmpty { "\u0000" }) }
    Column {
        Title("Kişiler")
        BasicTextField(
            query, { query = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(GREEN),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp)).background(Look.field).padding(12.dp),
            decorationBox = { inner -> if (query.isEmpty()) Text("🔍 Ara", color = MUTED); inner() }
        )
        LazyColumn(Modifier.padding(top = 8.dp)) {
            var last = ""
            shown.forEach { c ->
                val letter = c.name.firstOrNull()?.uppercase() ?: "#"
                if (letter != last) {
                    last = letter
                    item(key = "h$letter") { Text(letter, Modifier.fillMaxWidth().background(BG).padding(horizontal = 20.dp, vertical = 4.dp), color = MUTED, fontWeight = FontWeight.Bold) }
                }
                item(key = c.id) {
                    Row(Modifier.fillMaxWidth().clickable { call(context, c.number) }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, Modifier.weight(1f), color = INK, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.number, color = MUTED, fontSize = 13.sp)
                    }
                    HorizontalDivider(Modifier.padding(start = 20.dp), color = LINE)
                }
            }
        }
    }
}

@Composable
private fun Dialer(number: String, onChange: (String) -> Unit, contacts: List<Contact>) {
    val context = LocalContext.current
    val digits = number.filter { it.isDigit() }
    val match = if (digits.length >= 3) contacts.firstOrNull { it.number.filter(Char::isDigit).endsWith(digits.takeLast(10)) } else null
    Column(Modifier.fillMaxSize().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text(number, color = INK, fontSize = if (number.length > 12) 28.sp else 36.sp, maxLines = 1)
        Text(match?.name ?: if (number.isNotEmpty() && digits.length >= 3) "Kişi ekle" else " ", color = GREEN, fontSize = 15.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 22.dp).clickable(enabled = match == null && number.isNotEmpty()) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                        .putExtra(ContactsContract.Intents.Insert.PHONE, number))
                }
            })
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
                if (number.isNotEmpty()) Text("⌫", fontSize = 26.sp, color = MUTED, modifier = Modifier.clickable { onChange(number.dropLast(1)) }.padding(12.dp))
            }
        }
    }
}

/** Çizgi ahize ikonu (arama düğmeleri için). */
@Composable
fun PhoneGlyph(color: Color, size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val k = this.size.width / 24f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(6.6f * k, 10.8f * k); cubicTo(8f * k, 13.6f * k, 10.4f * k, 15.9f * k, 13.2f * k, 17.4f * k)
            lineTo(15.4f * k, 15.2f * k); cubicTo(15.7f * k, 14.9f * k, 16.1f * k, 14.8f * k, 16.4f * k, 15f * k)
            cubicTo(17.5f * k, 15.4f * k, 18.7f * k, 15.6f * k, 20f * k, 15.6f * k); lineTo(20f * k, 20f * k)
            cubicTo(11f * k, 20f * k, 4f * k, 13f * k, 4f * k, 4f * k); lineTo(8.4f * k, 4f * k)
            cubicTo(8.4f * k, 5.3f * k, 8.6f * k, 6.5f * k, 9f * k, 7.6f * k); cubicTo(9.1f * k, 7.9f * k, 9f * k, 8.3f * k, 8.8f * k, 8.6f * k); close()
        }
        drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(1.8f * k, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}
