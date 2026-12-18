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
data class CallEntry(val id: Long, val number: String, val name: String, val type: Int, val date: Long, val duration: Long)

fun has(context: Context, p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

fun loadContacts(context: Context): List<Contact> {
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
    val list = mutableListOf<CallEntry>()
    context.contentResolver.query(
        CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
        null, null, CallLog.Calls.DATE + " DESC LIMIT 300"
    )?.use { c ->
        while (c.moveToNext()) list.add(CallEntry(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(3), c.getLong(4), c.getLong(5)))
    }
    return list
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

fun initials(name: String) = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "#" }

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
