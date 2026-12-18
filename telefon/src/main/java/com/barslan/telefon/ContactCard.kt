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

    Column(Modifier.fillMaxSize().background(Look.bg)) {
        // Üst çubuk: geri, favori, düzenle
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ Kişiler", Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onBack).padding(8.dp), color = ACCENT, fontSize = 17.sp)
            Spacer(Modifier.weight(1f))
            Text(if (starred) "★" else "☆", Modifier.clip(CircleShape).clickable {
                if (has(context, Manifest.permission.WRITE_CONTACTS)) { if (setStarred(context, contact.id, !starred)) starred = !starred }
                else askWrite.launch(Manifest.permission.WRITE_CONTACTS)
            }.padding(8.dp), color = if (starred) Color(0xFFFFCC00) else ACCENT, fontSize = 24.sp)
            Text("Düzenle", Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_EDIT, android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id))) }
            }.padding(8.dp), color = ACCENT, fontSize = 17.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BigAvatar(contact, 132.dp)
            Text(contact.name, Modifier.padding(top = 14.dp), color = Look.ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)

            // Dört eylem düğmesi
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionTile("ara", true, Modifier.weight(1f), { PhoneGlyph(ACCENT, 24.dp, filled = true) }) { call(context, main) }
                ActionTile("mesaj", true, Modifier.weight(1f), { Bubble(ACCENT, 24.dp) }) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$main"))) }
                }
                ActionTile("görüntülü", true, Modifier.weight(1f), { Camera(ACCENT, 26.dp) }) {
                    if (!videoCall(context, main) && hasWa) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${waNumber(main)}"))) }
                }
                val mail = info.emails.firstOrNull()
                ActionTile("e-posta", mail != null, Modifier.weight(1f), { Mail(if (mail != null) ACCENT else Look.muted, 24.dp) }) {
                    mail?.let { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$it"))) } }
                }
            }

            // Numaralar
            Group(Modifier.padding(top = 20.dp)) {
                numbers.forEachIndexed { i, (n, label) ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = Look.line)
                    Row(Modifier.fillMaxWidth().clickable { call(context, n) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label.lowercase(Locale("tr")), color = Look.ink, fontSize = 14.sp)
                            PhoneNumber(n, ACCENT, 17.sp, Look.field)
                        }
                        Box(Modifier.size(38.dp).clip(CircleShape).background(Look.field)
                            .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$n"))) } }, contentAlignment = Alignment.Center) {
                            Bubble(ACCENT, 20.dp)
                        }
                    }
                }
            }
            if (info.emails.isNotEmpty()) Group(Modifier.padding(top = 12.dp)) {
                info.emails.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = Look.line)
                    Column(Modifier.fillMaxWidth().clickable { runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$e"))) } }
                        .padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text("e-posta", color = Look.ink, fontSize = 14.sp)
                        Text(e, color = ACCENT, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Son etkinlik
            SectionTitle("Son etkinlik")
            Group {
                if (history.isEmpty()) Text("Bu kişiyle arama geçmişi yok.", Modifier.padding(16.dp), color = Look.muted, fontSize = 15.sp)
                history.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 56.dp), color = Look.line)
                    val missed = e.type == CallLog.Calls.MISSED_TYPE || e.type == CallLog.Calls.REJECTED_TYPE
                    val out = e.type == CallLog.Calls.OUTGOING_TYPE
                    Row(Modifier.fillMaxWidth().clickable { call(context, e.number) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { PhoneGlyph(if (missed) RED else Look.muted, 20.dp) }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(when {
                                missed -> "Cevapsız arama"
                                e.duration > 0 -> "Arama süresi: ${duration(e.duration)}"
                                out -> "Cevaplanmadı"
                                else -> "Gelen arama"
                            }, color = if (missed) RED else Look.ink, fontSize = 16.sp)
                            Text((if (out) "↗ Giden" else if (missed) "↙ Cevapsız" else "↙ Gelen") + " · " +
                                (numbers.firstOrNull { it.first.filter(Char::isDigit).takeLast(10) == e.number.filter(Char::isDigit).takeLast(10) }?.second ?: "Mobil"),
                                color = Look.muted, fontSize = 13.sp)
                        }
                        Text(ago(e.date), color = Look.muted, fontSize = 14.sp)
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
                        Text("›", color = Look.muted, fontSize = 22.sp)
                    }
                }
            }

            // Alt seçenekler (iOS kartındaki gibi düz bağlantılar)
            Group(Modifier.padding(top = 20.dp)) {
                LinkRow("Kişiyi paylaş") {
                    runCatching {
                        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI,
                            ContactsContract.Contacts.getLookupUri(context.contentResolver, android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id))?.pathSegments?.getOrNull(2) ?: "")
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE).putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Kişiyi paylaş"))
                    }
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = Look.line)
                LinkRow(if (starred) "Favorilerden çıkar" else "Favorilere ekle") {
                    if (has(context, Manifest.permission.WRITE_CONTACTS)) { if (setStarred(context, contact.id, !starred)) starred = !starred }
                    else askWrite.launch(Manifest.permission.WRITE_CONTACTS)
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = Look.line)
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
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Look.card), content = content)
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
