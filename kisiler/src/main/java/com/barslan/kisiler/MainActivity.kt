@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.barslan.kisiler

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import java.util.Locale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private val BG get() = Look.bg
private val CARD get() = Look.card
private val INK get() = Look.ink
private val MUTED get() = Look.muted
private val FIELD get() = Look.field
private val ACCENT = Color(0xFF3D7BFF)
private val LINE get() = Look.line
private val RED = Color(0xFFE5484D)

data class Person(val id: Long, val name: String, val starred: Boolean, val times: Int = 0)
data class Details(val person: Person, val phones: List<Pair<String, String>>, val emails: List<String>)

private fun has(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

private fun loadPeople(c: Context): List<Person> {
    if (!has(c, Manifest.permission.READ_CONTACTS)) return emptyList()
    val list = mutableListOf<Person>()
    c.contentResolver.query(
        ContactsContract.Contacts.CONTENT_URI,
        arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.STARRED, ContactsContract.Contacts.TIMES_CONTACTED),
        null, null, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY + " COLLATE LOCALIZED ASC"
    )?.use { while (it.moveToNext()) list.add(Person(it.getLong(0), it.getString(1).orEmpty(), it.getInt(2) == 1, it.getInt(3))) }
    return list.filter { it.name.isNotBlank() }
}

private fun loadDetails(c: Context, p: Person): Details {
    val phones = mutableListOf<Pair<String, String>>()
    c.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.NUMBER, Phone.TYPE), "${Phone.CONTACT_ID}=?", arrayOf(p.id.toString()), null)?.use {
        while (it.moveToNext()) phones.add(it.getString(0).orEmpty() to when (it.getInt(1)) {
            Phone.TYPE_MOBILE -> "cep"; Phone.TYPE_HOME -> "ev"; Phone.TYPE_WORK -> "iş"; else -> "telefon"
        })
    }
    val emails = mutableListOf<String>()
    c.contentResolver.query(Email.CONTENT_URI, arrayOf(Email.ADDRESS), "${Email.CONTACT_ID}=?", arrayOf(p.id.toString()), null)?.use {
        while (it.moveToNext()) emails.add(it.getString(0).orEmpty())
    }
    return Details(p, phones.distinctBy { it.first.filter(Char::isDigit) }, emails.distinct())
}

private fun rawIdOf(c: Context, contactId: Long): Long? = c.contentResolver.query(
    ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts._ID),
    "${ContactsContract.RawContacts.CONTACT_ID}=?", arrayOf(contactId.toString()), null
)?.use { if (it.moveToFirst()) it.getLong(0) else null }

/** Yeni kişi ekler ya da var olanın adını, ilk numarasını ve e-postasını günceller. */
private fun saveContact(c: Context, existing: Details?, first: String, last: String, phone: String, email: String): Long? {
    val ops = ArrayList<ContentProviderOperation>()
    if (existing == null) {
        // Yeni kişi telefondaki Google hesabına kaydedilir (yoksa telefona)
        val google = googleAccount(c)
        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
            .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, google?.let { "com.google" })
            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, google).build())
        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
            .withValue(StructuredName.GIVEN_NAME, first).withValue(StructuredName.FAMILY_NAME, last).build())
        if (phone.isNotBlank()) ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, phone).withValue(Phone.TYPE, Phone.TYPE_MOBILE).build())
        if (email.isNotBlank()) ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, Email.CONTENT_ITEM_TYPE).withValue(Email.ADDRESS, email).withValue(Email.TYPE, Email.TYPE_HOME).build())
    } else {
        val raw = rawIdOf(c, existing.person.id) ?: return null
        fun upsert(mime: String, values: Map<String, Any?>) {
            val where = "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?"
            val args = arrayOf(raw.toString(), mime)
            val exists = c.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID), where, args, null)?.use { it.count > 0 } == true
            val b = if (exists) ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI).withSelection(where, args)
            else ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValue(ContactsContract.Data.RAW_CONTACT_ID, raw).withValue(ContactsContract.Data.MIMETYPE, mime)
            values.forEach { (k, v) -> b.withValue(k, v) }
            ops.add(b.build())
        }
        upsert(StructuredName.CONTENT_ITEM_TYPE, mapOf(StructuredName.GIVEN_NAME to first, StructuredName.FAMILY_NAME to last, StructuredName.DISPLAY_NAME to "$first $last".trim()))
        if (phone.isNotBlank()) upsert(Phone.CONTENT_ITEM_TYPE, mapOf(Phone.NUMBER to phone, Phone.TYPE to Phone.TYPE_MOBILE))
        if (email.isNotBlank()) upsert(Email.CONTENT_ITEM_TYPE, mapOf(Email.ADDRESS to email))
    }
    val results = c.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
    // Numara otomatik olarak SIM karta da yazılır
    if (phone.isNotBlank()) lastSimResult = saveToSim(c, "$first $last".trim(), phone)
    return if (existing == null) results.firstOrNull()?.uri?.let { ContentUris.parseId(it) } else rawIdOf(c, existing.person.id)
}

/** Rehberde kayıtlı ilk Google hesabının adı (ör. ad@gmail.com). */
private fun googleAccount(c: Context): String? = runCatching {
    c.contentResolver.query(ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME),
        "${ContactsContract.RawContacts.ACCOUNT_TYPE}=?", arrayOf("com.google"), null)?.use { if (it.moveToFirst()) it.getString(0) else null }
}.getOrNull()

var lastSimResult: Boolean? = null

/** Kişiyi SIM karta yazar; SIM adları kısa olduğu için ad 14 harfe kısaltılır. */
private fun saveToSim(c: Context, name: String, phone: String): Boolean = runCatching {
    val values = ContentValues().apply {
        put("tag", name.take(14)); put("number", phone.filter { it.isDigit() || it == '+' })
        put("name", name.take(14))
    }
    val subs = runCatching {
        c.getSystemService(android.telephony.SubscriptionManager::class.java).activeSubscriptionInfoList?.map { it.subscriptionId }
    }.getOrNull().orEmpty()
    val targets = subs.map { Uri.parse("content://icc/adn/subId/$it") } + Uri.parse("content://icc/adn")
    targets.firstNotNullOfOrNull { uri -> runCatching { c.contentResolver.insert(uri, values) }.getOrNull() } != null
}.getOrDefault(false)

/** Fotoğrafı kişinin büyük (tam ekran) fotoğrafı olarak kaydeder. */
private fun savePhoto(c: Context, rawId: Long, source: Uri) {
    val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, source)) { d, info, _ ->
        val side = maxOf(info.size.width, info.size.height)
        if (side > 1440) d.setTargetSize(info.size.width * 1440 / side, info.size.height * 1440 / side)
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val target = Uri.withAppendedPath(ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId),
        ContactsContract.RawContacts.DisplayPhoto.CONTENT_DIRECTORY)
    c.contentResolver.openAssetFileDescriptor(target, "rw")?.use { fd ->
        fd.createOutputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }
}

private fun removePhoto(c: Context, contactId: Long) {
    val raw = rawIdOf(c, contactId) ?: return
    c.contentResolver.delete(ContactsContract.Data.CONTENT_URI,
        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
        arrayOf(raw.toString(), ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE))
}

private fun loadPhoto(c: Context, contactId: Long): Bitmap? = runCatching {
    ContactsContract.Contacts.openContactPhotoInputStream(c.contentResolver,
        ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId), true)?.use { BitmapFactory.decodeStream(it) }
}.getOrNull()

@Composable
private fun Avatar(name: String, photo: Bitmap?, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(avatarColor(name)), contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(initials(name), color = Color.White, fontSize = (size / 2.8).sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun setStar(c: Context, id: Long, on: Boolean) {
    c.contentResolver.update(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id),
        ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (on) 1 else 0) }, null, null)
    KisiWidget.refresh(c)
}

private fun initials(name: String) = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "#" }
private val palette = listOf(0xFF7C8CF8, 0xFF5BC0A8, 0xFFF29E4C, 0xFFE0607E, 0xFF8E7CC3, 0xFF4FA3E0, 0xFF9CB65A)
private fun avatarColor(key: String) = Color(palette[(key.hashCode() and 0x7fffffff) % palette.size])

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val insertPhone = if (intent?.action == Intent.ACTION_INSERT || intent?.action == Intent.ACTION_INSERT_OR_EDIT)
            intent.getStringExtra(ContactsContract.Intents.Insert.PHONE).orEmpty().ifEmpty { " " } else null
        setContent {
            Themed(ACCENT) {
                Box(Modifier.fillMaxSize().background(BG).safeDrawingPadding()) { App(insertPhone) { finish() } }
            }
        }
    }
}

@Composable
private fun App(insertPhone: String?, onExit: () -> Unit) {
    val context = LocalContext.current
    val perms = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_PHONE_STATE, Manifest.permission.CALL_PHONE)
    var granted by remember { mutableStateOf(perms.take(2).all { has(context, it) }) }
    var people by remember { mutableStateOf<List<Person>>(emptyList()) }
    var open by remember { mutableStateOf<Person?>(null) }
    var editing by remember { mutableStateOf<Details?>(null) }
    var creating by remember { mutableStateOf(insertPhone != null) }
    var reload by remember { mutableIntStateOf(0) }
    var dupes by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = perms.take(2).all { p -> has(context, p) } }
    LaunchedEffect(Unit) { if (!granted) ask.launch(perms) }
    LaunchedEffect(granted, reload) { people = withContext(Dispatchers.IO) { loadPeople(context).also { KisiWidget.refresh(context) } } }

    if (creating || editing != null) {
        Editor(editing, insertPhone?.trim().orEmpty(), people, onDone = {
            val wasInsert = creating && insertPhone != null
            creating = false; editing = null; reload++
            if (wasInsert) onExit()
        }, onDeleted = { creating = false; editing = null; open = null; reload++ })
        return
    }
    val current = open
    if (current != null) {
        val fresh = people.firstOrNull { it.id == current.id } ?: current
        Card(fresh, onBack = { open = null }, onEdit = { editing = it }, onChanged = { reload++ }, onDeleted = { open = null; reload++ })
        return
    }
    if (!granted) {
        Column(Modifier.padding(32.dp)) {
            Text("Kişilerini gösterebilmem için izin gerekiyor.", color = INK)
            Button(onClick = { ask.launch(perms) }, Modifier.padding(top = 12.dp)) { Text("İzin ver") }
        }
        return
    }
    var quick by remember { mutableStateOf<Person?>(null) }
    if (dupes) { DuplicatesScreen(people, onBack = { dupes = false }, onMerged = { reload++ }); return }
    PeopleList(people, onOpen = { quick = it }, onAdd = { creating = true }, onDuplicates = { dupes = true }, onChanged = { reload++ })
    quick?.let { q -> QuickSheet(q, onDismiss = { quick = null }, onOpenCard = { open = q }) }
}

/** Tüm kişileri tek çok kişilik vCard (.vcf) olarak paylaşır. Kişi listesi sistem kişi deposundan alınır. */
private fun shareAllContacts(c: Context) {
    val keys = mutableListOf<String>()
    c.contentResolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null)?.use {
        while (it.moveToNext()) it.getString(0)?.let(keys::add)
    }
    if (keys.isEmpty()) { android.widget.Toast.makeText(c, "Paylaşılacak kişi yok", android.widget.Toast.LENGTH_SHORT).show(); return }
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI, keys.joinToString(":"))
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE)
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Tüm kişileri paylaş (${keys.size})")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Tüm kişileri seçilen bir .vcf dosyasına yazar. */
private fun exportContacts(c: Context, dest: Uri) {
    val keys = mutableListOf<String>()
    c.contentResolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null)?.use {
        while (it.moveToNext()) it.getString(0)?.let(keys::add)
    }
    if (keys.isEmpty()) { android.widget.Toast.makeText(c, "Dışa aktarılacak kişi yok", android.widget.Toast.LENGTH_SHORT).show(); return }
    val src = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI, keys.joinToString(":"))
    val ok = runCatching {
        c.contentResolver.openInputStream(src)?.use { ins -> c.contentResolver.openOutputStream(dest)?.use { ins.copyTo(it) } }
    }.isSuccess
    android.widget.Toast.makeText(c, if (ok) "${keys.size} kişi dışa aktarıldı" else "Dışa aktarılamadı", android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
private fun PeopleList(people: List<Person>, onOpen: (Person) -> Unit, onAdd: () -> Unit, onDuplicates: () -> Unit, onChanged: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler(enabled = sel.isNotEmpty()) { sel = emptySet() }
    val context = LocalContext.current
    val groups = remember(people) { Groups.load(context) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri -> uri?.let { exportContacts(context, it) } }
    // .vcf seç; sistemin kişi içe aktarıcısına (Kişiler) verilir, o da kişileri hesaba ekler
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { u ->
            val ok = runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "text/x-vcard")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (!ok) android.widget.Toast.makeText(context, "Bu dosya içe aktarılamadı", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    var group by remember { mutableStateOf<Group?>(null) }
    val shown = people.filter { query.isBlank() || it.name.contains(query, true) }
        .filter { p -> group?.let { p.id in it.members } ?: true }
    Box(Modifier.fillMaxSize()) {
    // Cam yüzeylerin arkasında yumuşak ışık lekeleri
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        fun blob(cx: Float, cy: Float, r: Float, c: Color) = drawCircle(Brush.radialGradient(listOf(c, Color.Transparent),
            androidx.compose.ui.geometry.Offset(cx, cy), r), r, androidx.compose.ui.geometry.Offset(cx, cy))
        val a = if (Look.dark) 0.2f else 0.28f
        blob(w * 0.1f, h * 0.12f, w * 0.7f, ACCENT.copy(alpha = a)); blob(w * 0.95f, h * 0.55f, w * 0.75f, Color(0xFF2FBF71).copy(alpha = a))
        blob(w * 0.3f, h * 0.95f, w * 0.8f, Color(0xFFAF52DE).copy(alpha = a * 0.8f))
    }
    Column {
        if (sel.isNotEmpty()) {
            SelectionBar(sel.size,
                onStar = { val on = !people.filter { it.id in sel }.all { it.starred }; sel.forEach { setStar(context, it, on) }; sel = emptySet(); onChanged() },
                onShare = { shareContactIds(context, sel); sel = emptySet() },
                onDelete = { confirmDelete = true },
                onClose = { sel = emptySet() })
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Kişiler", Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = INK)
            var look by remember { mutableStateOf(false) }
            Box(Modifier.padding(end = 10.dp).size(42.dp).glass(CircleShape, elevation = 6.dp).clickable { look = true }, contentAlignment = Alignment.Center) {
                LineIcon(Line.CONTRAST, ACCENT, 21.dp)
            }
            if (look) LookDialog { look = false }
            Text("Yinelenen", Modifier.padding(end = 10.dp).clip(RoundedCornerShape(18.dp)).glass(RoundedCornerShape(18.dp), elevation = 4.dp)
                .clickable { onDuplicates() }.padding(horizontal = 12.dp, vertical = 9.dp), color = ACCENT, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.padding(end = 10.dp).size(42.dp).glass(CircleShape, elevation = 6.dp).clickable { shareAllContacts(context) }, contentAlignment = Alignment.Center) {
                LineIcon(Line.SHARE, ACCENT, 21.dp)
            }
            Box(Modifier.size(42.dp).glass(CircleShape, elevation = 6.dp).clickable(onClick = onAdd), contentAlignment = Alignment.Center) {
                LineIcon(Line.PLUS, ACCENT, 21.dp)
            }
        }
        BasicTextField(
            query, { query = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(RoundedCornerShape(24.dp), elevation = 4.dp).padding(horizontal = 18.dp, vertical = 13.dp),
            decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.SEARCH, MUTED, 18.dp); Box(Modifier.padding(start = 8.dp)) { if (query.isEmpty()) Text("Kişilerde ara", color = MUTED); inner() } } }
        )
        if (groups.any { it.members.isNotEmpty() }) androidx.compose.foundation.lazy.LazyRow(Modifier.padding(top = 10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("Tümü", Modifier.clip(RoundedCornerShape(18.dp)).background(if (group == null) ACCENT else Color.Transparent).glass(RoundedCornerShape(18.dp), elevation = 2.dp)
                    .clickable { group = null }.padding(horizontal = 14.dp, vertical = 7.dp), color = if (group == null) Color.White else INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            items(groups.filter { it.members.isNotEmpty() }.size) { i ->
                val g = groups.filter { it.members.isNotEmpty() }[i]
                Text("${g.title} · ${g.members.size}", Modifier.clip(RoundedCornerShape(18.dp)).background(if (group?.id == g.id) ACCENT else Color.Transparent)
                    .glass(RoundedCornerShape(18.dp), elevation = 2.dp).clickable { group = if (group?.id == g.id) null else g }.padding(horizontal = 14.dp, vertical = 7.dp),
                    color = if (group?.id == g.id) Color.White else INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (group != null) "${shown.size} kişi · ${group!!.title}" else "${people.size} kişi", Modifier.weight(1f), color = MUTED, fontSize = 13.sp)
            Text("İçe aktar (.vcf)", Modifier.clip(RoundedCornerShape(18.dp)).clickable { importLauncher.launch(arrayOf("text/x-vcard", "text/vcard")) }.padding(horizontal = 10.dp, vertical = 6.dp),
                color = ACCENT, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Dışa aktar (.vcf)", Modifier.clip(RoundedCornerShape(18.dp)).clickable { exportLauncher.launch("kisiler.vcf") }.padding(horizontal = 10.dp, vertical = 6.dp),
                color = ACCENT, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 110.dp)) {
            val frequent = shown.filter { it.times > 0 }.sortedByDescending { it.times }.take(6)
            if (frequent.isNotEmpty() && query.isBlank() && group == null) {
                item { Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.PERSON, MUTED, 16.dp); Text("Sık kullanılanlar", Modifier.padding(start = 6.dp), color = MUTED, fontWeight = FontWeight.Bold) } }
                item {
                    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(frequent.size) { i ->
                            val p = frequent[i]
                            Text(p.name, Modifier.clip(RoundedCornerShape(18.dp)).glass(RoundedCornerShape(18.dp), elevation = 2.dp)
                                .clickable { onOpen(p) }.padding(horizontal = 14.dp, vertical = 7.dp), color = INK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            val favs = shown.filter { it.starred }
            if (favs.isNotEmpty() && query.isBlank()) {
                item { Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.STAR, MUTED, 16.dp); Text("Favoriler", Modifier.padding(start = 6.dp), color = MUTED, fontWeight = FontWeight.Bold) } }
                favs.forEach { p -> item(key = "f${p.id}") { PersonRow(p, sel.isNotEmpty(), p.id in sel, onClick = { if (sel.isNotEmpty()) sel = sel.toggle(p.id) else onOpen(p) }, onLong = { sel = sel + p.id }) } }
            }
            var last = ""
            shown.forEach { p ->
                val letter = p.name.first().uppercase()
                if (letter != last) {
                    last = letter
                    item(key = "h$letter") { Text(letter, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), color = MUTED, fontWeight = FontWeight.Bold) }
                }
                item(key = p.id) { PersonRow(p, sel.isNotEmpty(), p.id in sel, onClick = { if (sel.isNotEmpty()) sel = sel.toggle(p.id) else onOpen(p) }, onLong = { sel = sel + p.id }) }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("${sel.size} kişi silinsin mi?") },
        text = { Text("Seçilen kişiler bütün bağlı hesaplardan (Google, telefon) silinir.") },
        confirmButton = { TextButton(onClick = { val ids = sel; confirmDelete = false; sel = emptySet(); deleteContacts(context, ids); onChanged() }) { Text("Sil", color = RED) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } })
    // Altta havada süzülen kaydırmalı sekme: Son aramalar / Kişiler
    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).width(260.dp).glass(RoundedCornerShape(30.dp), elevation = 14.dp).padding(5.dp)) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).clickable {
            runCatching { context.startActivity(context.packageManager.getLaunchIntentForPackage("com.barslan.telefon")
                ?: Intent(Intent.ACTION_DIAL)) }
        }.padding(vertical = 11.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Line.CLOCK, MUTED, 18.dp); Text("Son aramalar", Modifier.padding(start = 6.dp), color = MUTED, fontSize = 14.sp, maxLines = 1)
        }
        Row(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(ACCENT.copy(alpha = 0.18f)).padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Line.PERSON, ACCENT, 18.dp); Text("Kişiler", Modifier.padding(start = 6.dp), color = ACCENT, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    }
}

@Composable
private fun PersonRow(p: Person, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val context = LocalContext.current
    val photo by produceState<Bitmap?>(null, p.id) { value = withContext(Dispatchers.IO) { loadPhoto(context, p.id) } }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).glass(RoundedCornerShape(18.dp), elevation = 2.dp)
        .background(if (selected) ACCENT.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(18.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLong)
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (selecting) Box(Modifier.padding(end = 10.dp).size(22.dp).clip(CircleShape).background(if (selected) ACCENT else MUTED.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            if (selected) LineIcon(Line.CHECK, Color.White, 14.dp)
        }
        Avatar(p.name, photo, 40)
        Text(p.name, Modifier.padding(start = 12.dp), fontSize = 17.sp, color = INK, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Card(p: Person, onBack: () -> Unit, onEdit: (Details) -> Unit, onChanged: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    var details by remember(p) { mutableStateOf<Details?>(null) }
    var star by remember(p) { mutableStateOf(p.starred) }
    var confirm by remember { mutableStateOf(false) }
    var photo by remember(p) { mutableStateOf<Bitmap?>(null) }
    var photoMenu by remember { mutableStateOf(false) }
    var photoTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(p) { details = withContext(Dispatchers.IO) { loadDetails(context, p) } }
    LaunchedEffect(p, photoTick) { photo = withContext(Dispatchers.IO) { loadPhoto(context, p.id) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runCatching { rawIdOf(context, p.id)?.let { savePhoto(context, it, uri) } }
            .onFailure { Toast.makeText(context, "Fotoğraf kaydedilemedi", Toast.LENGTH_SHORT).show() }
        photoTick++
    }
    if (photoMenu) AlertDialog(
        onDismissRequest = { photoMenu = false },
        title = { Text("Kişi fotoğrafı") },
        text = { Text("Bu fotoğraf o kişi aradığında arama ekranında tam ekran görünür.") },
        confirmButton = { TextButton(onClick = {
            photoMenu = false
            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) { Text("Galeri'den seç") } },
        dismissButton = { if (photo != null) TextButton(onClick = {
            photoMenu = false; runCatching { removePhoto(context, p.id) }; photoTick++
        }) { Text("Kaldır", color = RED) } }
    )
    BackHandler(onBack = onBack)
    val d = details
    val first = d?.phones?.firstOrNull()?.first
    fun go(i: Intent) { runCatching { context.startActivity(i) }.onFailure { Toast.makeText(context, "Açılamadı", Toast.LENGTH_SHORT).show() } }
    val note by produceState("", p) {
        value = withContext(Dispatchers.IO) { runCatching {
            context.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Note.NOTE),
                "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?", arrayOf(p.id.toString(), ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE), null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0).orEmpty() else "" }.orEmpty()
        }.getOrDefault("") }
    }
    @Composable fun Box12(content: @Composable ColumnScope.() -> Unit) =
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(CARD), content = content)
    @Composable fun Link(text: String, color: Color = ACCENT, onClick: () -> Unit) {
        val icon = when {
            text.startsWith("Arama ekranı") -> Line.PHOTO; text.startsWith("Mesaj") -> Line.CHAT; text.startsWith("Kişiyi paylaş") -> Line.SHARE
            text.startsWith("Favorilerden") -> Line.STAR_ON; text.startsWith("Favorilere") -> Line.STAR
            text == "Gruplar" -> Line.PERSON_ADD; text.contains("engel") -> Line.BLOCK; text.contains("sil") -> Line.TRASH; else -> null
        }
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) LineIcon(icon, color, 22.dp, Modifier.padding(end = 14.dp))
            Text(text, color = color, fontSize = 17.sp)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // iOS kişi kartı başlığı: gri zemin, fotoğraf, isim ve beş eylem kutusu
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF9AA3AD), Color(0xFF7C858F)))).padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x40FFFFFF)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    LineIcon(Line.BACK, Color.White, 22.dp)
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.padding(end = 10.dp).size(40.dp).clip(CircleShape).background(Color(0x40FFFFFF))
                    .clickable { star = !star; setStar(context, p.id, star); onChanged() }, contentAlignment = Alignment.Center) {
                    Icon(if (star) Glyph.STAR_ON else Glyph.STAR, if (star) Color(0xFFFFCC00) else Color.White, 22.dp)
                }
                if (d != null) Text("Düzenle", Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x40FFFFFF)).clickable { onEdit(d) }
                    .padding(horizontal = 16.dp, vertical = 9.dp), color = Color.White, fontSize = 16.sp)
            }
            Box(Modifier.clickable { photoMenu = true }) { Avatar(p.name, photo, 110) }
            Text(p.name, Modifier.padding(top = 10.dp, start = 16.dp, end = 16.dp), fontSize = 32.sp, color = Color.White, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(
                    Triple(Glyph.CHAT, "mesaj", first?.let { { go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$it"))) } }),
                    Triple(Glyph.PHONE, d?.phones?.firstOrNull()?.second?.lowercase(Locale("tr")) ?: "ara", first?.let { { go(Intent(if (has(context, android.Manifest.permission.CALL_PHONE)) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$it"))) } }),
                    Triple(Glyph.VIDEO, "görüntülü", first?.let { { go(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + it.filter(Char::isDigit).let { n -> if (n.startsWith("0")) "9$n" else n }))) } }),
                    Triple(Glyph.MAIL, "e-posta", d?.emails?.firstOrNull()?.let { { go(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$it"))) } })
                ).forEach { (glyph, label, action) ->
                    // Telefon'daki kişi kartı gibi: buzlu yarı saydam daire, beyaz ikon
                    FrostedAction(glyph, label, action, Color(0x40FFFFFF))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Kişi fotoğrafı satırı
        Box12 {
            Row(Modifier.fillMaxWidth().clickable { photoMenu = true }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.name, photo, 40)
                Text(if (photo == null) "Kişi fotoğrafı ekle" else "Kişi fotoğrafı", Modifier.padding(start = 12.dp), color = INK, fontSize = 17.sp)
            }
        }
        d?.phones?.forEach { (num, type) ->
            Box12 {
                Column(Modifier.fillMaxWidth().combinedClickable(onClick = { go(Intent(if (has(context, android.Manifest.permission.CALL_PHONE)) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$num"))) }, onLongClick = { copyToClip(context, num) }).padding(horizontal = 16.dp, vertical = 11.dp)) {
                    Text(type.lowercase(Locale("tr")), fontSize = 14.sp, color = INK)
                    Text(trParts(num)?.joinToString(" ") ?: num, fontSize = 17.sp, color = ACCENT)
                }
            }
        }
        d?.emails?.forEach { e ->
            Box12 {
                Column(Modifier.fillMaxWidth().combinedClickable(onClick = { go(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$e"))) }, onLongClick = { copyToClip(context, e) }).padding(horizontal = 16.dp, vertical = 11.dp)) {
                    Text("e-posta", fontSize = 14.sp, color = INK)
                    Text(e, fontSize = 17.sp, color = ACCENT)
                }
            }
        }
        Box12 {
            Column(Modifier.fillMaxWidth().heightIn(min = 84.dp).clickable { d?.let(onEdit) }.padding(horizontal = 16.dp, vertical = 11.dp)) {
                Text("Notlar", fontSize = 14.sp, color = INK)
                if (note.isNotBlank()) Text(note, fontSize = 16.sp, color = INK, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Box12 {
            if (first != null) { Link("Mesaj gönder") { go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$first"))) }; HorizontalDivider(Modifier.padding(start = 16.dp), color = LINE) }
            if (first != null) {
                // Seçimi varsayılan arama uygulaması olan Telefon tutar
                Link("Arama ekranı") {
                    val ok = runCatching { context.startActivity(Intent("com.barslan.telefon.ARAMA_EKRANI").setPackage("com.barslan.telefon").putExtra("number", first)) }.isSuccess
                    if (!ok) android.widget.Toast.makeText(context, "Önce Telefon'u Prizma Store'dan güncelle", android.widget.Toast.LENGTH_LONG).show()
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = LINE)
            }
            Link("Kişiyi paylaş") {
                runCatching {
                    val lookup = ContactsContract.Contacts.getLookupUri(context.contentResolver, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, p.id))
                    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookup?.pathSegments?.getOrNull(2) ?: "")
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE)
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Kişiyi paylaş"))
                }
            }
            HorizontalDivider(Modifier.padding(start = 16.dp), color = LINE)
            Link(if (star) "Favorilerden çıkar" else "Favorilere ekle") { star = !star; setStar(context, p.id, star); onChanged() }
            HorizontalDivider(Modifier.padding(start = 16.dp), color = LINE)
            var groupsOpen by remember { mutableStateOf(false) }
            Link("Gruplar") { groupsOpen = true }
            if (groupsOpen) GroupDialog(p.id) { groupsOpen = false; onChanged() }
        }
        Spacer(Modifier.height(10.dp))
        Box12 {
            if (first != null) {
                Link("Bu arayanı engelle", RED) {
                    // Engelleme işini varsayılan arama uygulaması olan Telefon yapar
                    val ok = runCatching {
                        context.startActivity(Intent("com.barslan.telefon.BLOCK").setPackage("com.barslan.telefon").putExtra("number", first))
                    }.isSuccess
                    if (!ok) runCatching { context.startActivity(context.getSystemService(android.telecom.TelecomManager::class.java).createManageBlockedNumbersIntent()) }
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = LINE)
            }
            Link("Kişiyi sil", RED) { confirm = true }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("${p.name} silinsin mi?") },
        confirmButton = { TextButton(onClick = {
            confirm = false
            context.contentResolver.delete(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, p.id), null, null)
            onDeleted()
        }) { Text("Sil", color = RED) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Vazgeç") } }
    )
}

@Composable
private fun Editor(existing: Details?, phone0: String, people: List<Person>, onDone: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val parts = existing?.person?.name?.split(" ").orEmpty()
    var first by remember { mutableStateOf(parts.dropLast(1).joinToString(" ").ifEmpty { parts.firstOrNull().orEmpty() }) }
    var last by remember { mutableStateOf(if (parts.size > 1) parts.last() else "") }
    var phone by remember { mutableStateOf(existing?.phones?.firstOrNull()?.first ?: phone0) }
    var email by remember { mutableStateOf(existing?.emails?.firstOrNull().orEmpty()) }
    var note by remember { mutableStateOf(existing?.let { readNote(context, it.person.id) }.orEmpty()) }
    var linkTick by remember { mutableIntStateOf(0) }
    val linked = remember(existing, linkTick) { existing?.let { linkedOf(context, it.person.id) }.orEmpty() }
    var unlink by remember { mutableStateOf<Linked?>(null) }
    var picking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(existing) { if (existing != null) preview = withContext(Dispatchers.IO) { loadPhoto(context, existing.person.id) } }
    LaunchedEffect(picked) {
        picked?.let { u -> preview = withContext(Dispatchers.IO) { runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, u)) { d, info, _ ->
                val side = maxOf(info.size.width, info.size.height)
                if (side > 400) d.setTargetSize(info.size.width * 400 / side, info.size.height * 400 / side)
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            } }.getOrNull() } }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) picked = it }
    BackHandler(onBack = onDone)
    Column(Modifier.fillMaxSize().background(BG).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Vazgeç", color = ACCENT, fontSize = 17.sp, modifier = Modifier.clickable(onClick = onDone).padding(8.dp))
            Text(if (existing == null) "Yeni kişi" else "Düzenle", Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = INK, fontSize = 17.sp)
            Text("Bitti", color = if (first.isNotBlank() || last.isNotBlank()) ACCENT else MUTED, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(enabled = first.isNotBlank() || last.isNotBlank()) {
                    lastSimResult = null
                    runCatching {
                        val raw = saveContact(context, existing, first.trim(), last.trim(), phone.trim(), email.trim())
                        val u = picked
                        if (raw != null && u != null) savePhoto(context, raw, u)
                        if (raw != null) saveNote(context, raw, note.trim())
                    }
                        .onSuccess {
                            val where = googleAccount(context)?.let { "Google hesabına ($it)" } ?: "telefona"
                            val sim = when (lastSimResult) { true -> " ve SIM karta"; false -> " (SIM karta yazılamadı)"; null -> "" }
                            Toast.makeText(context, "Kaydedildi: $where$sim", Toast.LENGTH_LONG).show()
                        }
                        .onFailure { Toast.makeText(context, "Kaydedilemedi", Toast.LENGTH_SHORT).show() }
                    onDone()
                }.padding(8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Avatar("$first $last", preview, 104)
                Text(if (preview == null) "Fotoğraf ekle" else "Değiştir", Modifier.padding(top = 6.dp), color = ACCENT, fontSize = 14.sp)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(CARD)) {
            Field("Ad", first) { first = it }
            HorizontalDivider(Modifier.padding(start = 14.dp), color = LINE)
            Field("Soyad", last) { last = it }
        }
        Column(Modifier.padding(16.dp).clip(RoundedCornerShape(14.dp)).background(CARD)) {
            Field("Telefon", phone, KeyboardType.Phone) { phone = it }
            PasteNumber(phone) { phone = it }
            HorizontalDivider(Modifier.padding(start = 14.dp), color = LINE)
            Field("E-posta", email, KeyboardType.Email) { email = it }
        }
        // Notlar
        Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(CARD).padding(14.dp)) {
            Text("Notlar", color = INK, fontSize = 15.sp)
            BasicTextField(note, { note = it }, textStyle = TextStyle(fontSize = 16.sp, color = INK), cursorBrush = SolidColor(ACCENT),
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(top = 6.dp))
        }
        if (existing != null) {
            // Bağlı kişiler: bu kişiyi oluşturan hesap kayıtları (Gmail, SIM, telefon...)
            Text("BAĞLI KİŞİLER", Modifier.padding(start = 32.dp, top = 22.dp, bottom = 6.dp), color = MUTED, fontSize = 13.sp)
            Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(CARD)) {
                linked.forEach { l ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(if (linked.size > 1) RED else MUTED.copy(alpha = 0.4f))
                            .clickable(enabled = linked.size > 1) { unlink = l }, contentAlignment = Alignment.Center) {
                            Box(Modifier.width(10.dp).height(2.dp).background(Color.White))
                        }
                        Text(l.account, Modifier.padding(start = 12.dp).width(92.dp), color = INK, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(l.name, Modifier.weight(1f), color = ACCENT, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("›", color = MUTED, fontSize = 20.sp)
                    }
                    HorizontalDivider(Modifier.padding(start = 48.dp), color = LINE)
                }
                Row(Modifier.fillMaxWidth().clickable { picking = true }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFF34C759)), contentAlignment = Alignment.Center) {
                        Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("kişi bağla…", Modifier.padding(start = 12.dp), color = INK, fontSize = 16.sp)
                }
            }
            Text("Kişiyi sil", Modifier.fillMaxWidth().padding(16.dp).padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(CARD)
                .clickable { deleting = true }.padding(14.dp), color = RED, fontSize = 17.sp)
        }
        Spacer(Modifier.height(30.dp))
    }
    unlink?.let { l ->
        AlertDialog(onDismissRequest = { unlink = null },
            title = { Text("Bağlantı kaldırılsın mı?") },
            text = { Text("${l.account} hesabındaki \"${l.name}\" kaydı bu kişiden ayrılır ve ayrı bir kişi olarak görünür. Hiçbir bilgi silinmez.") },
            confirmButton = { TextButton(onClick = {
                existing?.let { e -> linkedOf(context, e.person.id).filter { it.rawId != l.rawId }.forEach { o -> aggregate(context, l.rawId, o.rawId, together = false) } }
                unlink = null; linkTick++
            }) { Text("Ayır", color = RED) } },
            dismissButton = { TextButton(onClick = { unlink = null }) { Text("Vazgeç") } })
    }
    if (picking && existing != null) {
        var q by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { picking = false },
            title = { Text("Bağlanacak kişiyi seç") },
            text = {
                Column {
                    Field("Ara", q) { q = it }
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(people.filter { it.id != existing.person.id && (q.isBlank() || it.name.contains(q, true)) }.take(80), key = { it.id }) { p ->
                            Text(p.name, Modifier.fillMaxWidth().clickable {
                                val mine = linkedOf(context, existing.person.id).firstOrNull()
                                if (mine != null) linkedOf(context, p.id).forEach { o -> aggregate(context, mine.rawId, o.rawId, together = true) }
                                picking = false; linkTick++
                                Toast.makeText(context, "${p.name} bu kişiye bağlandı", Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 12.dp), color = INK, fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Kapat") } })
    }
    if (deleting && existing != null) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text("${existing.person.name} silinsin mi?") },
        text = { Text("Kişi bütün bağlı hesaplardan (Google, telefon) silinir.") },
        confirmButton = { TextButton(onClick = {
            deleting = false
            runCatching { context.contentResolver.delete(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, existing.person.id), null, null) }
            onDeleted()
        }) { Text("Sil", color = RED) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Vazgeç") } })
}

data class Linked(val rawId: Long, val account: String, val name: String)

/** Kişiyi oluşturan hesap kayıtları. */
private fun linkedOf(c: Context, contactId: Long): List<Linked> = runCatching {
    c.contentResolver.query(ContactsContract.RawContacts.CONTENT_URI,
        arrayOf(ContactsContract.RawContacts._ID, ContactsContract.RawContacts.ACCOUNT_TYPE, ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.DISPLAY_NAME_PRIMARY),
        "${ContactsContract.RawContacts.CONTACT_ID}=? AND ${ContactsContract.RawContacts.DELETED}=0", arrayOf(contactId.toString()), null)?.use { cur ->
        val out = mutableListOf<Linked>()
        while (cur.moveToNext()) {
            val type = cur.getString(1).orEmpty(); val acc = cur.getString(2).orEmpty()
            val label = when {
                type == "com.google" -> "Gmail"
                type.contains("sim", true) || acc.contains("sim", true) -> "SIM"
                type.contains("whatsapp") -> "WhatsApp"
                type.contains("telegram") -> "Telegram"
                type.contains("xiaomi") || type.contains("miui") -> "Xiaomi"
                type.contains("exchange") || type.contains("outlook") -> "Outlook"
                type.isBlank() || type.contains("local", true) || type.contains("phone", true) -> "Telefon"
                else -> type.substringAfterLast('.').replaceFirstChar(Char::uppercase)
            }
            out.add(Linked(cur.getLong(0), label, cur.getString(3).orEmpty()))
        }
        out
    }.orEmpty()
}.getOrDefault(emptyList())

/** İki hesap kaydını tek kişide birleştirir ya da ayırır. */
private fun aggregate(c: Context, a: Long, b: Long, together: Boolean) = runCatching {
    val ops = arrayListOf(ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
        .withValue(ContactsContract.AggregationExceptions.TYPE, if (together) ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER else ContactsContract.AggregationExceptions.TYPE_KEEP_SEPARATE)
        .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, a).withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, b).build())
    c.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
}

private fun readNote(c: Context, contactId: Long): String = runCatching {
    c.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Note.NOTE),
        "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?", arrayOf(contactId.toString(), ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE), null)
        ?.use { if (it.moveToFirst()) it.getString(0).orEmpty() else "" }.orEmpty()
}.getOrDefault("")

private fun saveNote(c: Context, rawId: Long, note: String) = runCatching {
    val where = "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?"
    val args = arrayOf(rawId.toString(), ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
    val exists = c.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID), where, args, null)?.use { it.count > 0 } == true
    if (exists) c.contentResolver.update(ContactsContract.Data.CONTENT_URI, android.content.ContentValues().apply { put(ContactsContract.CommonDataKinds.Note.NOTE, note) }, where, args)
    else if (note.isNotBlank()) c.contentResolver.insert(ContactsContract.Data.CONTENT_URI, android.content.ContentValues().apply {
        put(ContactsContract.Data.RAW_CONTACT_ID, rawId); put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
        put(ContactsContract.CommonDataKinds.Note.NOTE, note)
    })
}

@Composable
private fun Field(hint: String, value: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    BasicTextField(
        value, onChange, singleLine = true, textStyle = TextStyle(fontSize = 17.sp, color = INK), cursorBrush = SolidColor(ACCENT),
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        decorationBox = { inner -> if (value.isEmpty()) Text(hint, color = MUTED, fontSize = 17.sp); inner() }
    )
}

/** Kart ve açılır pencerede kullanılan aynı ölçüdeki işlem düğmesi. */
@Composable
fun ActionTile(glyph: Glyph, label: String, modifier: Modifier, action: (() -> Unit)?) {
    Box(modifier, contentAlignment = Alignment.Center) { FrostedAction(glyph, label, action, Color(0x2EFFFFFF)) }
}

/** Tek stil eylem düğmesi: büyük buzlu daire içinde beyaz çizgi ikon (yazı yok, erişilebilirlik için açıklama var). */
@Composable
fun FrostedAction(glyph: Glyph, label: String, action: (() -> Unit)?, bg: Color) {
    Box(Modifier.size(64.dp).clip(CircleShape).background(bg).clickable(enabled = action != null) { action?.invoke() }
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(glyph, if (action != null) Color.White else Color(0x66FFFFFF), 26.dp)
    }
}

/** Eylem renkleri (iOS gibi). */
fun glyphColor(g: Glyph) = when (g) {
    Glyph.PHONE -> Color(0xFF34C759); Glyph.CHAT -> Color(0xFF0A84FF); Glyph.VIDEO -> Color(0xFF8E5CF6)
    Glyph.MAIL -> Color(0xFFFF9F0A); Glyph.STAR, Glyph.STAR_ON -> Color(0xFFFFCC00); Glyph.CARD -> Color(0xFF5E5CE6); Glyph.BLOCK -> Color(0xFFFF453A)
}

/** "+905061751200" / "05061751200" -> "+90 506 175 12 00". */
fun prettyNumber(raw: String): String {
    val d = raw.filter(Char::isDigit)
    val n = when { d.length == 12 && d.startsWith("90") -> d.drop(2); d.length == 11 && d.startsWith("0") -> d.drop(1); d.length == 10 && d.startsWith("5") -> d; else -> return raw }
    return "+90 ${n.take(3)} ${n.substring(3, 6)} ${n.substring(6, 8)} ${n.substring(8)}"
}

/** Listede kişiye dokununca alttan açılan hızlı işlem penceresi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSheet(p: Person, onDismiss: () -> Unit, onOpenCard: () -> Unit) {
    val context = LocalContext.current
    var details by remember(p) { mutableStateOf<Details?>(null) }
    var photo by remember(p) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(p) {
        details = withContext(Dispatchers.IO) { loadDetails(context, p) }
        photo = withContext(Dispatchers.IO) { loadPhoto(context, p.id) }
    }
    val number = details?.phones?.firstOrNull()?.first
    fun go(i: Intent) { runCatching { context.startActivity(i) }; onDismiss() }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = BG) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(p.name, photo, 72)
            Text(p.name, Modifier.padding(top = 10.dp), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = INK, textAlign = TextAlign.Center)
            Text(number?.let(::prettyNumber) ?: " ", color = MUTED, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp, bottom = 16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile(Glyph.CHAT, "mesaj", Modifier.weight(1f), number?.let { { go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$it"))) } })
                ActionTile(Glyph.PHONE, "ara", Modifier.weight(1f), number?.let { { go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$it"))) } })
                ActionTile(Glyph.MAIL, "e-posta", Modifier.weight(1f), details?.emails?.firstOrNull()?.let { { go(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$it"))) } })
                ActionTile(Glyph.CARD, "kart", Modifier.weight(1f)) { onDismiss(); onOpenCard() }
            }
        }
    }
}

/** Türkiye numarasını ülke kodu, alan kodu ve numara olarak böler: "+905061751200" -> [+90, 506, 175 12 00]. Tanınmazsa null. */
fun trParts(raw: String): List<String>? {
    var d = raw.filter { it.isDigit() }
    if (d.startsWith("00")) d = d.drop(2)
    val n = when {
        d.length == 12 && d.startsWith("90") -> d.drop(2)
        d.length == 11 && d.startsWith("0") -> d.drop(1)
        d.length == 10 && d.startsWith("5") -> d
        else -> return null
    }
    val rest = n.drop(3)
    return listOf("+90", n.take(3), "${rest.take(3)} ${rest.drop(3).take(2)} ${rest.drop(5)}".trim())
}


/** Kişinin hangi gruplarda olduğunu seçme; yeni grup da buradan oluşturulur. */
@Composable
private fun GroupDialog(contactId: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val groups = remember(tick) { Groups.load(context) }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Gruplar") },
        text = {
            Column {
                if (groups.isEmpty()) Text("Henüz grup yok. Aşağıdan oluştur (ör. Aile, İş).", color = MUTED, fontSize = 14.sp)
                groups.forEach { g ->
                    val on = contactId in g.members
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { Groups.setMember(context, contactId, g.id, !on); tick++ }
                        .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, { Groups.setMember(context, contactId, g.id, it); tick++ })
                        Text(g.title, fontSize = 16.sp)
                    }
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(name, { name = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Yeni grup adı") })
                    TextButton(onClick = {
                        val t = name.trim()
                        if (t.isNotEmpty()) { Groups.create(context, t)?.let { Groups.setMember(context, contactId, it, true) }; name = ""; tick++ }
                    }) { Text("Ekle") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Bitti") } }
    )
}

/** Metni panoya kopyalar ve kısa bir bildirim gösterir. */
private fun copyToClip(c: Context, text: String) {
    val cm = c.getSystemService(android.content.ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(android.content.ClipData.newPlainText("Kişi", text))
    android.widget.Toast.makeText(c, "Kopyalandı", android.widget.Toast.LENGTH_SHORT).show()
}

/** Panodaki metin telefon numarasına benziyorsa, dokununca alana yapıştıran çip. */
@Composable
private fun PasteNumber(current: String, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
    val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
    if (!Regex("^\\+?[0-9 ()\\-.]{3,25}$").matches(text) || text.count { it.isDigit() } !in 3..15) return
    val clean = text.filter { it.isDigit() || it == '+' }
    if (clean == current.filter { it.isDigit() || it == '+' }) return
    Text("Yapıştır: $text", color = ACCENT, fontSize = 15.sp, modifier = Modifier.clickable { onPick(clean) }.padding(top = 4.dp))
}

private fun Set<Long>.toggle(id: Long): Set<Long> = if (id in this) this - id else this + id

/** Seçili kişiler için üst çubuk: yıldızla, paylaş, sil. */
@Composable
private fun SelectionBar(count: Int, onStar: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).glass(RoundedCornerShape(22.dp), elevation = 6.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clip(CircleShape).clickable(onClick = onClose).padding(8.dp)) { LineIcon(Line.CLOSE, INK, 20.dp) }
        Text("$count seçildi", Modifier.weight(1f).padding(start = 8.dp), color = INK, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.clip(CircleShape).clickable(onClick = onStar).padding(8.dp)) { LineIcon(Line.STAR, ACCENT, 22.dp) }
        Box(Modifier.clip(CircleShape).clickable(onClick = onShare).padding(8.dp)) { LineIcon(Line.SHARE, ACCENT, 22.dp) }
        Box(Modifier.clip(CircleShape).clickable(onClick = onDelete).padding(8.dp)) { LineIcon(Line.TRASH, RED, 22.dp) }
    }
}

/** Seçili kişileri tek çok kişilik vCard olarak paylaşır. */
private fun shareContactIds(c: Context, ids: Collection<Long>) {
    val keys = ids.mapNotNull { id ->
        c.contentResolver.query(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }
    if (keys.isEmpty()) return
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI, keys.joinToString(":"))
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE)
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Seçilen kişileri paylaş (${keys.size})")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun deleteContacts(c: Context, ids: Collection<Long>) {
    ids.forEach { runCatching { c.contentResolver.delete(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, it), null, null) } }
}

/** Yinelenen grup: aynı numarayı ya da aynı adı paylaşan kişiler. */
private data class DupGroup(val members: List<Person>, val numbers: Map<Long, String>)

private fun groupKey(members: List<Person>) = members.map { it.id }.sorted().joinToString("-")
private fun dupPrefs(c: Context) = c.getSharedPreferences("kisiler_dup", Context.MODE_PRIVATE)
private fun skippedGroups(c: Context): Set<String> = dupPrefs(c).getStringSet("skip", emptySet()).orEmpty()
private fun skipGroup(c: Context, key: String) { dupPrefs(c).edit().putStringSet("skip", skippedGroups(c) + key).apply() }

/** Numarayı karşılaştırmak için son 10 rakam; kısa kodlar (444 25 25 gibi) eşleşmeye girmez. */
private fun phoneKey(raw: String): String? = raw.filter(Char::isDigit).takeIf { it.length >= 10 }?.takeLast(10)

/** Aynı numarayı ya da aynı adı paylaşan kişileri gruplar. Atlanmış gruplar dahil edilmez. */
private fun findDuplicates(c: Context, people: List<Person>): List<DupGroup> {
    val ids = people.map { it.id }.toHashSet()
    val parent = HashMap<Long, Long>().apply { ids.forEach { put(it, it) } }
    fun find(x: Long): Long { var r = x; while (parent[r] != r) r = parent[r]!!; return r }
    fun union(a: Long, b: Long) { val ra = find(a); val rb = find(b); if (ra != rb) parent[rb] = ra }
    val firstNumber = HashMap<Long, String>()
    val byNumber = HashMap<String, Long>()
    c.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER), null, null, null)?.use { cur ->
        while (cur.moveToNext()) {
            val id = cur.getLong(0)
            if (id !in ids) continue
            val num = cur.getString(1).orEmpty()
            firstNumber.putIfAbsent(id, num)
            val key = phoneKey(num) ?: continue
            val other = byNumber[key]
            if (other == null) byNumber[key] = id else union(other, id)
        }
    }
    val byName = HashMap<String, Long>()
    people.forEach { p ->
        val key = p.name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.getDefault())
        val other = byName[key]
        if (other == null) byName[key] = p.id else union(other, p.id)
    }
    val skip = skippedGroups(c)
    return people.groupBy { find(it.id) }.values.filter { it.size > 1 && groupKey(it) !in skip }
        .map { g -> DupGroup(g, g.associate { it.id to firstNumber[it.id].orEmpty() }) }
        .sortedBy { it.members.first().name }
}

/** Grubun kişilerini tek kişide toplar (aynı hesap kayıtları bağlanır). Birleşen kayıt sayısını döndürür. */
private fun mergeGroup(c: Context, members: List<Person>): Int {
    val raws = members.mapNotNull { rawIdOf(c, it.id) }
    if (raws.size < 2) return 0
    val ops = raws.drop(1).map { other ->
        ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
            .withValue(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
            .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, raws.first())
            .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, other).build()
    }
    runCatching { c.contentResolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(ops)) }
    return raws.size
}

/** Yinelenen kişiler: her grubu göster, birleştir ya da ayrı tut. */
@Composable
private fun DuplicatesScreen(people: List<Person>, onBack: () -> Unit, onMerged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onBack)
    var groups by remember { mutableStateOf<List<DupGroup>?>(null) }
    LaunchedEffect(people) { groups = withContext(Dispatchers.IO) { findDuplicates(context, people) } }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(CircleShape).clickable(onClick = onBack).padding(8.dp)) { LineIcon(Line.BACK, ACCENT, 22.dp) }
            Text("Yinelenen kişiler", Modifier.padding(start = 6.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = INK)
        }
        val list = groups
        when {
            list == null -> Text("Taranıyor…", color = MUTED, modifier = Modifier.padding(top = 12.dp))
            list.isEmpty() -> Text("Yinelenen kişi bulunmadı.", color = MUTED, modifier = Modifier.padding(top = 12.dp))
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                items(list, key = { groupKey(it.members) }) { g ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).glass(RoundedCornerShape(18.dp), elevation = 2.dp).padding(14.dp)) {
                        g.members.forEach { p ->
                            Text(p.name, color = INK, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(g.numbers[p.id].orEmpty().ifBlank { "Numara yok" }, color = MUTED, fontSize = 14.sp)
                            Spacer(Modifier.height(6.dp))
                        }
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            Text("Ayrı tut", Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                                val key = groupKey(g.members)
                                skipGroup(context, key)
                                groups = list.filter { groupKey(it.members) != key }
                            }.padding(horizontal = 12.dp, vertical = 8.dp), color = MUTED, fontSize = 15.sp)
                            Text("Birleştir", Modifier.clip(RoundedCornerShape(12.dp)).background(ACCENT).clickable {
                                scope.launch(Dispatchers.IO) {
                                    val n = mergeGroup(context, g.members)
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, if (n > 0) "$n kayıt birleştirildi" else "Birleştirilemedi", Toast.LENGTH_SHORT).show()
                                        onMerged()
                                    }
                                }
                            }.padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
