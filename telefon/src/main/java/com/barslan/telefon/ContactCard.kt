package com.barslan.telefon

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// iOS "Kişi Kartı" düzeni: büyük fotoğraf, isim, dört eylem düğmesi ve gruplu kartlar
private val ACCENT = Color(0xFF0A84FF)
private val GREEN = Color(0xFF2FBF71)
private val RED = Color(0xFFFF453A)
// Kart rengi: koyu temada siyah yerine daha açık, yarı saydam gri; ince kenarlıkla zeminden ayrılır
private val cardBg get() = if (Look.dark) Color(0xFF3A4044) else Look.card
private val cardEdge get() = if (Look.dark) Color(0x26FFFFFF) else Color(0x14000000)
private val chipBg get() = if (Look.dark) Color(0x24FFFFFF) else Look.field
private val cardLine get() = if (Look.dark) Color(0x22FFFFFF) else Look.line

data class ContactInfo(val numbers: List<Pair<String, String>>, val emails: List<String>, val starred: Boolean)

private fun phoneLabel(type: Int, custom: String?): String = when (type) {
    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "Mobil"
    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Ev"
    ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "İş"
    ContactsContract.CommonDataKinds.Phone.TYPE_MAIN -> "Ana"
    ContactsContract.CommonDataKinds.Phone.TYPE_CUSTOM -> custom ?: "Diğer"
    else -> "Telefon"
}

fun contactInfo(context: Context, id: Long): ContactInfo {
    val numbers = mutableListOf<Pair<String, String>>()
    val emails = mutableListOf<String>()
    var starred = false
    runCatching {
        context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?", arrayOf(id.toString()), null)?.use { c ->
            while (c.moveToNext()) numbers.add(c.getString(0).orEmpty() to phoneLabel(c.getInt(1), c.getString(2)))
        }
        context.contentResolver.query(ContactsContract.CommonDataKinds.Email.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
            "${ContactsContract.CommonDataKinds.Email.CONTACT_ID}=?", arrayOf(id.toString()), null)?.use { c ->
            while (c.moveToNext()) c.getString(0)?.let { emails.add(it) }
        }
        context.contentResolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts.STARRED),
            "${ContactsContract.Contacts._ID}=?", arrayOf(id.toString()), null)?.use { c -> if (c.moveToFirst()) starred = c.getInt(0) == 1 }
    }
    return ContactInfo(numbers.distinctBy { it.first.filter(Char::isDigit).takeLast(10) }, emails.distinct(), starred)
}

private fun setStarred(context: Context, id: Long, on: Boolean) = runCatching {
    context.contentResolver.update(ContactsContract.Contacts.CONTENT_URI, ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (on) 1 else 0) },
        "${ContactsContract.Contacts._ID}=?", arrayOf(id.toString())) > 0
}.getOrDefault(false)

private fun videoCall(context: Context, number: String) = runCatching {
    val tm = context.getSystemService(TelecomManager::class.java)
    tm.placeCall(Uri.fromParts("tel", number, null), android.os.Bundle().apply {
        putInt(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL)
    })
}.isSuccess

private fun waNumber(number: String) = (normalizeNumber(number) ?: number).filter(Char::isDigit)

private fun ago(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val t = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    return when {
        t.toLocalDate() == today -> t.format(DateTimeFormatter.ofPattern("HH:mm"))
        t.toLocalDate() == today.minusDays(1) -> "Dün"
        t.toLocalDate().isAfter(today.minusDays(7)) -> t.format(DateTimeFormatter.ofPattern("EEE", Locale("tr", "TR")))
        else -> t.format(DateTimeFormatter.ofPattern("d.MM.yy"))
    }
}

private fun duration(s: Long): String = when {
    s <= 0 -> ""
    s < 60 -> "${s}sn"
    s < 3600 -> "${s / 60}dk ${s % 60}sn"
    else -> "${s / 3600}sa ${s % 3600 / 60}dk"
}

@Composable
fun ContactCard(contact: Contact, calls: List<CallEntry>, onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    var info by remember(contact.id) { mutableStateOf(ContactInfo(listOf(contact.number to "Mobil"), emptyList(), contact.starred)) }
    var starred by remember(contact.id) { mutableStateOf(contact.starred) }
    LaunchedEffect(contact.id) { info = withContext(Dispatchers.IO) { contactInfo(context, contact.id) }; starred = info.starred }
    val askWrite = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok && setStarred(context, contact.id, !starred)) starred = !starred
    }
    val numbers = info.numbers.ifEmpty { listOf(contact.number to "Mobil") }
    val keys = numbers.map { it.first.filter(Char::isDigit).takeLast(10) }.toSet()
    val history = calls.filter { it.number.filter(Char::isDigit).takeLast(10) in keys }.take(12)
    val main = numbers.first().first
    val hasWa = remember { listOf("com.whatsapp", "com.whatsapp.w4b").any { context.packageManager.getLaunchIntentForPackage(it) != null } }

    var showHistory by remember { mutableStateOf(false) }
    if (showHistory) { CallHistoryScreen(contact.name, history.ifEmpty { emptyList() }, calls.filter { it.number.filter(Char::isDigit).takeLast(10) in keys }) { showHistory = false }; return }
    var showLook by remember { mutableStateOf(false) }
    if (showLook) {
        val foto by produceState<android.graphics.Bitmap?>(null, contact.id) { value = withContext(Dispatchers.IO) { photoForId(context, contact.id, true) } }
        AramaEkraniSec(contact.name, numbers.map { it.first }, foto) { showLook = false }
        return
    }
    val tint = Color(0xFF5F6E74)
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to tint, 0.55f to if (Look.dark) Color(0xFF3B4448) else tint.copy(alpha = 0.55f), 1f to if (Look.dark) Color(0xFF22272A) else Look.bg))) {
        // Üst çubuk: yuvarlak geri, favori ve Düzenle
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                LineIcon(Line.BACK, Color.White, 22.dp)
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable {
                if (has(context, Manifest.permission.WRITE_CONTACTS)) { if (setStarred(context, contact.id, !starred)) starred = !starred }
                else askWrite.launch(Manifest.permission.WRITE_CONTACTS)
            }, contentAlignment = Alignment.Center) { LineIcon(if (starred) Line.STAR_ON else Line.STAR, if (starred) Color(0xFFFFCC00) else Color.White, 22.dp) }
            Spacer(Modifier.width(8.dp))
            Text("Düzenle", Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0x33FFFFFF)).clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_EDIT, android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id))) }
            }.padding(horizontal = 16.dp, vertical = 11.dp), color = Color.White, fontSize = 16.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BigAvatar(contact, 168.dp)
            Text(contact.name, Modifier.fillMaxWidth().padding(top = 26.dp, start = 8.dp, end = 8.dp), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)

            // Dört yuvarlak eylem düğmesi: mesaj, ara, görüntülü, e-posta
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                val mail = info.emails.firstOrNull()
                CircleAction(true, { LineIcon(Line.CHAT, Color.White, 24.dp) }) { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$main"))) } }
                CircleAction(true, { LineIcon(Line.PHONE, Color.White, 24.dp) }) { call(context, main) }
                CircleAction(true, { LineIcon(Line.VIDEO, Color.White, 26.dp) }) {
                    if (!videoCall(context, main) && hasWa) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${waNumber(main)}"))) }
                }
                CircleAction(mail != null, { LineIcon(Line.MAIL, if (mail != null) Color.White else Color(0x77FFFFFF), 24.dp) }) {
                    mail?.let { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$it"))) } }
                }
            }
            Text("Ayrıntılar", Modifier.padding(top = 18.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x40FFFFFF)).padding(horizontal = 14.dp, vertical = 6.dp),
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

            // Son arama ve Arama geçmişi
            Group(Modifier.padding(top = 14.dp)) {
                val last = history.firstOrNull()
                if (last != null) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(kindText(last), color = Look.muted, fontSize = 15.sp)
                        Text(lengthText(last), color = if (isMissed(last)) RED else Look.ink, fontSize = 16.sp)
                    }
                    Text(stamp(last.date), color = Look.muted, fontSize = 15.sp)
                } else Text("Bu kişiyle arama geçmişi yok.", Modifier.padding(16.dp), color = Look.muted, fontSize = 15.sp)
                HorizontalDivider(Modifier.padding(start = 16.dp), color = cardLine)
                Row(Modifier.fillMaxWidth().clickable { showHistory = true }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Arama geçmişi", Modifier.weight(1f), color = Look.ink, fontSize = 16.sp)
                    LineIcon(Line.NEXT, Look.muted, 18.dp)
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = cardLine)
                Row(Modifier.fillMaxWidth().clickable { showLook = true }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Arama ekranı", Modifier.weight(1f), color = Look.ink, fontSize = 16.sp)
                    LineIcon(Line.NEXT, Look.muted, 18.dp)
                }
            }

            // Numaralar
            Group(Modifier.padding(top = 20.dp)) {
                numbers.forEachIndexed { i, (n, label) ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = cardLine)
                    Row(Modifier.fillMaxWidth().clickable { call(context, n) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label.lowercase(Locale("tr")), color = Look.ink, fontSize = 14.sp)
                            PhoneNumber(n, ACCENT, 17.sp, chipBg)
                        }
                        Box(Modifier.size(38.dp).clip(CircleShape).background(chipBg)
                            .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$n"))) } }, contentAlignment = Alignment.Center) {
                            Bubble(ACCENT, 20.dp)
                        }
                    }
                }
            }
            if (info.emails.isNotEmpty()) Group(Modifier.padding(top = 14.dp)) {
                info.emails.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = cardLine)
                    Column(Modifier.fillMaxWidth().clickable { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$e"))) } }
                        .padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text("e-posta", color = Look.ink, fontSize = 14.sp)
                        Text(e, color = ACCENT, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Bağlı uygulamalar
            if (hasWa) {
                SectionTitle("Bağlı uygulamalar")
                Group {
                    Row(Modifier.fillMaxWidth().clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${waNumber(main)}"))) } }
                        .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val icon = remember { runCatching {
                            val d = context.packageManager.getApplicationIcon(if (context.packageManager.getLaunchIntentForPackage("com.whatsapp") != null) "com.whatsapp" else "com.whatsapp.w4b")
                            android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888).also { b -> val c = android.graphics.Canvas(b); d.setBounds(0, 0, 96, 96); d.draw(c) }
                        }.getOrNull() }
                        if (icon != null) Image(icon.asImageBitmap(), "WhatsApp", Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("WhatsApp", color = Look.ink, fontSize = 17.sp)
                            Text("Sohbet · sesli ve görüntülü arama", color = Look.muted, fontSize = 13.sp)
                        }
                        LineIcon(Line.NEXT, Look.muted, 18.dp)
                    }
                }
            }

            // Alt seçenekler (iOS kartındaki gibi düz bağlantılar)
            Spacer(Modifier.height(28.dp))
            Group {
                LinkRow("Kişiyi paylaş") {
                    runCatching {
                        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI,
                            ContactsContract.Contacts.getLookupUri(context.contentResolver, android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id))?.pathSegments?.getOrNull(2) ?: "")
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE).putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Kişiyi paylaş"))
                    }
                }
            }
            Group(Modifier.padding(top = 10.dp)) {
                LinkRow(if (starred) "Favorilerden çıkar" else "Favorilere ekle") {
                    if (has(context, Manifest.permission.WRITE_CONTACTS)) { if (setStarred(context, contact.id, !starred)) starred = !starred }
                    else askWrite.launch(Manifest.permission.WRITE_CONTACTS)
                }
            }
            Group(Modifier.padding(top = 10.dp)) {
                LinkRow("Bu arayanı engelle", RED) { runCatching { context.startActivity(Intent(context, BlockActivity::class.java).putExtra("number", main)) } }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(t, Modifier.fillMaxWidth().padding(start = 16.dp, top = 22.dp, bottom = 6.dp), color = Look.muted, fontSize = 13.sp)
}

@Composable
private fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cardBg)
        .border(0.8.dp, cardEdge, RoundedCornerShape(16.dp)), content = content)
}

@Composable
private fun LinkRow(text: String, color: Color = ACCENT, onClick: () -> Unit) {
    Text(text, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), color = color, fontSize = 17.sp)
}

@Composable
private fun ActionTile(label: String, enabled: Boolean, modifier: Modifier, icon: @Composable () -> Unit, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Look.card).clickable(enabled = enabled, onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { icon() }
        Text(label, Modifier.padding(top = 4.dp), color = if (enabled) ACCENT else Look.muted, fontSize = 12.sp, maxLines = 1)
    }
}

/** iOS'taki gibi: fotoğraf varsa fotoğraf, yoksa gri degrade üstünde baş harfler. */
@Composable
private fun BigAvatar(c: Contact, size: Dp) {
    val context = LocalContext.current
    val photo by produceState<android.graphics.Bitmap?>(null, c.id) { value = withContext(Dispatchers.IO) { photoForId(context, c.id) } }
    Box(Modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFA8ADB8), Color(0xFF858B96)))), contentAlignment = Alignment.Center) {
        val p = photo
        if (p != null) Image(p.asImageBitmap(), c.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (initials(c.name).isNotEmpty()) Text(initials(c.name), color = Color.White, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.Medium)
        else PersonGlyph(Color.White, size * 0.55f)
    }
}

// ---- Sade çizgi simgeler ----

@Composable
private fun Bubble(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val k = this.size.width / 24f
    drawPath(androidx.compose.ui.graphics.Path().apply {
        moveTo(12f * k, 4f * k); cubicTo(6.9f * k, 4f * k, 3f * k, 7.4f * k, 3f * k, 11.5f * k)
        cubicTo(3f * k, 13.8f * k, 4.2f * k, 15.8f * k, 6.2f * k, 17.2f * k); lineTo(5.6f * k, 20.5f * k); lineTo(9.2f * k, 18.6f * k)
        cubicTo(10.1f * k, 18.9f * k, 11f * k, 19f * k, 12f * k, 19f * k); cubicTo(17.1f * k, 19f * k, 21f * k, 15.6f * k, 21f * k, 11.5f * k)
        cubicTo(21f * k, 7.4f * k, 17.1f * k, 4f * k, 12f * k, 4f * k); close()
    }, color)
}

@Composable
private fun Camera(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val k = this.size.width / 24f
    drawRoundRect(color, Offset(2f * k, 6f * k), Size(14f * k, 12f * k), androidx.compose.ui.geometry.CornerRadius(3f * k))
    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(17f * k, 10.5f * k); lineTo(22f * k, 7.5f * k); lineTo(22f * k, 16.5f * k); lineTo(17f * k, 13.5f * k); close() }, color)
}

@Composable
private fun Mail(color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val k = this.size.width / 24f
    drawRoundRect(color, Offset(3f * k, 5.5f * k), Size(18f * k, 13f * k), androidx.compose.ui.geometry.CornerRadius(2.5f * k))
    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(4f * k, 7f * k); lineTo(12f * k, 13f * k); lineTo(20f * k, 7f * k) },
        Color.Black.copy(alpha = 0.35f), style = Stroke(1.6f * k, cap = StrokeCap.Round))
}

private fun isMissed(e: CallEntry) = e.type == CallLog.Calls.MISSED_TYPE || e.type == CallLog.Calls.REJECTED_TYPE
private fun kindText(e: CallEntry) = when (e.type) {
    CallLog.Calls.OUTGOING_TYPE -> "Giden arama"; CallLog.Calls.INCOMING_TYPE -> "Gelen arama"
    CallLog.Calls.REJECTED_TYPE -> "Reddedilen arama"; CallLog.Calls.BLOCKED_TYPE -> "Engellenen arama"; else -> "Cevapsız arama"
}
private fun lengthText(e: CallEntry): String = when {
    isMissed(e) -> "Cevapsız"
    e.duration <= 0 -> if (e.type == CallLog.Calls.OUTGOING_TYPE) "İptal edildi" else "-"
    e.duration < 60 -> "${e.duration} saniye"
    e.duration < 3600 -> "${e.duration / 60} dakika"
    else -> "${e.duration / 3600} saat ${e.duration % 3600 / 60} dakika"
}
private fun stamp(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val t = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val day = when (t.toLocalDate()) { today -> "Bugün"; today.minusDays(1) -> "Dün"; else -> t.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) }
    return day + " · " + t.format(DateTimeFormatter.ofPattern("HH:mm"))
}

@Composable
private fun CircleAction(enabled: Boolean, icon: @Composable () -> Unit, onClick: () -> Unit) {
    Box(Modifier.size(60.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) { icon() }
}

/** Kişinin bütün arama geçmişi (iOS "Arama Geçmişi" sayfası gibi). */
@Composable
private fun CallHistoryScreen(name: String, unused: List<CallEntry>, all: List<CallEntry>, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Look.bg)) {
        Box(Modifier.fillMaxWidth().padding(14.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Look.card).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                LineIcon(Line.CLOSE, Look.ink, 20.dp)
            }
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name, color = Look.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Arama geçmişi", color = Look.muted, fontSize = 14.sp)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Group {
                if (all.isEmpty()) Text("Arama geçmişi yok.", Modifier.padding(16.dp), color = Look.muted)
                all.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp, end = 16.dp), color = Look.line)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(kindText(e), color = Look.muted, fontSize = 15.sp)
                            Text(lengthText(e), color = if (isMissed(e)) RED else Look.ink, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        Text(stamp(e.date), color = Look.muted, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}
