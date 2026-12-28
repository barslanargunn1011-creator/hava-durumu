package com.barslan.telefon

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.compose.ui.graphics.Color

data class Contact(val id: Long, val name: String, val number: String, val starred: Boolean)
data class CallEntry(val id: Long, val number: String, val name: String, val type: Int, val date: Long, val duration: Long,
    val screenedBy: String = "", val screener: String = "")

fun has(context: Context, p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

fun loadContacts(context: Context): List<Contact> = runCatching { loadContactsUnsafe(context) }.getOrDefault(emptyList())

private fun loadContactsUnsafe(context: Context): List<Contact> {
    if (!has(context, Manifest.permission.READ_CONTACTS)) return emptyList()
    val list = mutableListOf<Contact>()
    context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.STARRED
        ), null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC"
    )?.use { c ->
        while (c.moveToNext()) list.add(Contact(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(3) == 1))
    }
    return list.distinctBy { it.id }
}

fun loadCalls(context: Context): List<CallEntry> {
    if (!has(context, Manifest.permission.READ_CALL_LOG)) return emptyList()
    // Not: yeni Android sürümleri sıralamada "LIMIT" kabul etmiyor, bu yüzden sınır sonradan uygulanıyor
    val base = arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION)
    val extra = arrayOf(CallLog.Calls.CALL_SCREENING_APP_NAME, CallLog.Calls.CALL_SCREENING_COMPONENT_NAME)
    fun read(projection: Array<String>): List<CallEntry> {
        val list = mutableListOf<CallEntry>()
        context.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, null, null, CallLog.Calls.DATE + " DESC")?.use { c ->
            while (c.moveToNext() && list.size < 300) list.add(CallEntry(
                c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(3), c.getLong(4), c.getLong(5),
                if (projection.size > 6) c.getString(6).orEmpty() else "", if (projection.size > 7) c.getString(7).orEmpty() else ""
            ))
        }
        return list
    }
    return runCatching { read(base + extra) }.recoverCatching { read(base) }.getOrDefault(emptyList())
}

/** Arama kaydından verilen satırları siler; silinen satır sayısını döndürür. */
fun deleteCalls(context: Context, ids: List<Long>): Int {
    if (ids.isEmpty() || !has(context, Manifest.permission.WRITE_CALL_LOG)) return 0
    return runCatching {
        ids.chunked(200).sumOf { part ->
            context.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID} IN (${part.joinToString(",") { "?" }})", part.map { it.toString() }.toTypedArray())
        }
    }.getOrDefault(0)
}

/** Numaranın kayıtlı olduğu kişi (kayıtlı değilse null). */
fun contactFor(context: Context, number: String): Contact? {
    if (number.isBlank() || !has(context, Manifest.permission.READ_CONTACTS)) return null
    return runCatching {
        context.contentResolver.query(
            Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
            arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.STARRED), null, null, null
        )?.use { if (it.moveToFirst()) Contact(it.getLong(0), it.getString(1).orEmpty(), number, it.getInt(2) == 1) else null }
    }.getOrNull()
}

fun nameFor(context: Context, number: String): String? {
    if (number.isBlank() || !has(context, Manifest.permission.READ_CONTACTS)) return null
    return runCatching {
        context.contentResolver.query(
            Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
            arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()
}

@SuppressLint("MissingPermission")
fun call(context: Context, number: String) {
    if (number.isBlank()) return
    val uri = Uri.fromParts("tel", number, null)
    if (has(context, Manifest.permission.CALL_PHONE)) {
        context.getSystemService(TelecomManager::class.java).placeCall(uri, null)
    } else {
        context.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Baş harfler; harf yoksa (numara) boş döner ve kişi simgesi gösterilir. */
fun initials(name: String) = name.split(" ").filter { it.firstOrNull()?.isLetter() == true }.take(2).joinToString("") { it.first().uppercase() }

/** Kayıttaki "isim" gerçekten isim mi? Bazen Android numarayı isim alanına yazar. */
fun realName(name: String) = name.takeIf { n -> n.any { it.isLetter() } }.orEmpty()

private val palette = listOf(0xFF7C8CF8, 0xFF5BC0A8, 0xFFF29E4C, 0xFFE0607E, 0xFF8E7CC3, 0xFF4FA3E0, 0xFF9CB65A)
fun avatarColor(key: String) = Color(palette[(key.hashCode() and 0x7fffffff) % palette.size])

/** Numaraya kayıtlı kişinin büyük fotoğrafı (yoksa null). */
fun photoFor(context: Context, number: String, large: Boolean = true): android.graphics.Bitmap? {
    if (number.isBlank() || !has(context, Manifest.permission.READ_CONTACTS)) return null
    return runCatching {
        val id = context.contentResolver.query(
            Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
            arrayOf(ContactsContract.PhoneLookup._ID), null, null, null
        )?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return null
        photoForId(context, id, large)
    }.getOrNull()
}

fun photoForId(context: Context, id: Long, large: Boolean = false): android.graphics.Bitmap? = runCatching {
    ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver,
        android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), large)
        ?.use { android.graphics.BitmapFactory.decodeStream(it) }
}.getOrNull()

// ---- Engelleme ve spam (Android'in ortak engel listesi; Spam Kalkanı gibi uygulamalar da bunu kullanır) ----

fun isBlocked(c: Context, number: String) =
    runCatching { android.provider.BlockedNumberContract.isBlocked(c, number) }.getOrDefault(false)

fun block(c: Context, number: String): Boolean = runCatching {
    c.contentResolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
        android.content.ContentValues().apply { put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) })
    true
}.getOrDefault(false)

fun unblock(c: Context, number: String): Boolean =
    runCatching { android.provider.BlockedNumberContract.unblock(c, number) > 0 }.getOrDefault(false)

fun blockedNumbers(c: Context): List<String> = runCatching {
    val list = mutableListOf<String>()
    c.contentResolver.query(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
        arrayOf(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER), null, null, null)
        ?.use { while (it.moveToNext()) list.add(it.getString(0).orEmpty()) }
    list
}.getOrDefault(emptyList())

/** Aramaları süzen uygulamayı (ör. Spam Kalkanı) arama kaydından bulup açar. */
fun openScreeningApp(c: Context, calls: List<CallEntry>): Boolean {
    val pkg = calls.firstOrNull { it.screener.isNotBlank() }?.screener?.substringBefore('/')
        ?: return false
    val launch = c.packageManager.getLaunchIntentForPackage(pkg) ?: return false
    c.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return true
}

fun isSpam(e: CallEntry) = e.type == CallLog.Calls.BLOCKED_TYPE || e.screenedBy.isNotBlank()

private const val NOTE_PREFS = "gorusme_notlari"

/** Görüşmeye yazılmış not (yoksa boş). Anahtar: çağrı günlüğü kimliği; not yalnızca bu cihazda tutulur. */
fun callNote(context: Context, id: Long): String =
    context.getSharedPreferences(NOTE_PREFS, Context.MODE_PRIVATE).getString(id.toString(), "").orEmpty()

fun saveCallNote(context: Context, id: Long, text: String) {
    val p = context.getSharedPreferences(NOTE_PREFS, Context.MODE_PRIVATE).edit()
    if (text.isBlank()) p.remove(id.toString()) else p.putString(id.toString(), text.trim())
    p.apply()
}

/** Numarayı ülke kodu ve numara olarak ayırır: "05434857069" -> ("+90", "543 485 70 69"). */
fun splitNumber(raw: String): Pair<String, String>? {
    if (raw.isBlank() || raw.any { it.isLetter() }) return null
    if (shortCode(raw) != null) return null
    val e164 = normalizeNumber(raw) ?: return null
    val pretty = android.telephony.PhoneNumberUtils.formatNumber(e164, "TR") ?: return null
    val code = pretty.substringBefore(' ')
    val rest = pretty.substringAfter(' ', "").replace("-", " ")
    return if (code.startsWith("+") && rest.isNotBlank()) code to rest else null
}

/**
 * Her biçimi tek standarda çevirir: "0543…", "543…", "90543…", "0090543…", "+90 543…" -> "+90543…".
 * Böylece aynı numara her ekranda aynı görünür.
 */
fun normalizeNumber(raw: String): String? {
    var s = raw.filter { it.isDigit() || it == '+' }
    if (s.count { it.isDigit() } < 7) return null
    if (s.startsWith("00")) s = "+" + s.drop(2)
    if (!s.startsWith("+")) {
        s = when {
            s.length == 12 && s.startsWith("90") -> "+$s"
            s.length == 11 && s.startsWith("0") -> "+90" + s.drop(1)
            s.length == 10 && s.startsWith("5") -> "+90$s"
            else -> android.telephony.PhoneNumberUtils.formatNumberToE164(s, "TR") ?: return null
        }
    }
    return s
}

/** Düz metin gereken yerler için: "+90 543 485 70 69". */
fun prettyNumber(raw: String): String = shortCode(raw) ?: splitNumber(raw)?.let { "${it.first} ${it.second}" } ?: raw

/**
 * Banka ve kampanya gibi kısa numaralar (ülke kodu olmayan 6–8 hane, ör. 444 25 25): +90 eklenmeden gruplanır.
 * Kısa numara değilse null.
 */
fun shortCode(raw: String): String? {
    if (raw.isBlank() || raw.any { it.isLetter() }) return null
    var d = raw.filter { it.isDigit() }
    val intl = raw.trim().startsWith("+") || d.startsWith("00")
    if (d.startsWith("00")) d = d.drop(2)
    if (intl && d.startsWith("90")) d = d.drop(2)
    if (d.length !in 6..8 || d.startsWith("0")) return null
    return if (d.length == 7) "${d.take(3)} ${d.substring(3, 5)} ${d.substring(5)}" else d.chunked(3).joinToString(" ")
}

/** Eşleştirme için ulusal kısım: "+90 506 175 12 00", "0506…", "90506…" -> "5061751200". */
fun nationalDigits(raw: String): String {
    var d = raw.filter { it.isDigit() }
    if (d.startsWith("00")) d = d.drop(2)
    if (d.startsWith("90") && d.length > 10) d = d.drop(2)
    else if (d.startsWith("0")) d = d.drop(1)
    return d
}

/** Türkiye numarasını [ülke kodu, alan kodu, numara] olarak böler. Tanınmazsa null. */
fun trParts(raw: String): List<String>? {
    val n = nationalDigits(raw)
    if (n.length != 10 || !n.startsWith("5")) return null
    val rest = n.drop(3)
    return listOf("+90", n.take(3), "${rest.take(3)} ${rest.drop(3).take(2)} ${rest.drop(5)}".trim())
}

/** Numarayı panoya kopyalar ve kısa bir bildirim gösterir. */
fun copyNumber(context: Context, number: String) {
    val cm = context.getSystemService(android.content.ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(android.content.ClipData.newPlainText("Numara", number))
    android.widget.Toast.makeText(context, "Numara kopyalandı", android.widget.Toast.LENGTH_SHORT).show()
}

/** Panodaki metin telefon numarasına benziyorsa onu döner (rakam, +, boşluk, tire, parantez). */
fun clipNumber(context: Context): String? {
    val cm = context.getSystemService(android.content.ClipboardManager::class.java) ?: return null
    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim() ?: return null
    if (!Regex("^\\+?[0-9 ()\\-.]{3,25}$").matches(text)) return null
    return if (text.count { it.isDigit() } in 3..15) text else null
}
