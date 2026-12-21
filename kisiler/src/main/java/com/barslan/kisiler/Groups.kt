package com.barslan.kisiler

import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.GroupMembership

/** Kişi grupları (Aile, İş, Arkadaşlar…): telefonun kendi rehber gruplarıyla aynıdır. */
data class Group(val id: Long, val title: String, val members: Set<Long>)

object Groups {
    fun load(c: Context): List<Group> = runCatching {
        val titles = LinkedHashMap<Long, String>()
        c.contentResolver.query(ContactsContract.Groups.CONTENT_URI, arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.TITLE),
            "${ContactsContract.Groups.DELETED}=0", null, null)?.use { while (it.moveToNext()) titles[it.getLong(0)] = it.getString(1).orEmpty() }
        val members = HashMap<Long, MutableSet<Long>>()
        c.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.CONTACT_ID, GroupMembership.GROUP_ROW_ID),
            "${ContactsContract.Data.MIMETYPE}=?", arrayOf(GroupMembership.CONTENT_ITEM_TYPE), null)?.use {
            while (it.moveToNext()) members.getOrPut(it.getLong(1)) { mutableSetOf() }.add(it.getLong(0))
        }
        // Aynı adlı sistem grupları (her hesap için bir tane) tek grupta birleşir
        titles.entries.filter { it.value.isNotBlank() && !it.value.equals("My Contacts", true) && !it.value.equals("Starred in Android", true) }
            .groupBy { it.value.trim() }
            .map { (title, list) -> Group(list.first().key, title, list.flatMap { members[it.key].orEmpty() }.toSet()) }
            .sortedBy { it.title.lowercase() }
    }.getOrDefault(emptyList())

    fun create(c: Context, title: String): Long? = runCatching {
        c.contentResolver.insert(ContactsContract.Groups.CONTENT_URI, ContentValues().apply { put(ContactsContract.Groups.TITLE, title) })
            ?.lastPathSegment?.toLong()
    }.getOrNull()

    private fun rawId(c: Context, contactId: Long): Long? = c.contentResolver.query(
        ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts._ID),
        "${ContactsContract.RawContacts.CONTACT_ID}=?", arrayOf(contactId.toString()), null
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    fun setMember(c: Context, contactId: Long, groupId: Long, on: Boolean): Boolean = runCatching {
        val raw = rawId(c, contactId) ?: return false
        if (on) c.contentResolver.insert(ContactsContract.Data.CONTENT_URI, ContentValues().apply {
            put(ContactsContract.Data.RAW_CONTACT_ID, raw); put(ContactsContract.Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE)
            put(GroupMembership.GROUP_ROW_ID, groupId)
        }) != null
        else c.contentResolver.delete(ContactsContract.Data.CONTENT_URI,
            "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=? AND ${GroupMembership.GROUP_ROW_ID}=?",
            arrayOf(contactId.toString(), GroupMembership.CONTENT_ITEM_TYPE, groupId.toString())) > 0
    }.getOrDefault(false)
}
