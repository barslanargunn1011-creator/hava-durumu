package com.barslan.takvim

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import java.time.LocalDate
import java.time.MonthDay

/** Rehberdeki doğum günleri: kişilerde kayıtlı "Doğum günü" tarihleri her yıl takvimde görünür. */
object Birthdays {
    data class Bday(val name: String, val day: MonthDay, val year: Int?)
    @Volatile private var cache: List<Bday>? = null
    @Volatile private var at = 0L

    fun enabled(c: Context) = Store.flag(c, "show_birthdays") &&
        c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun reset() { cache = null }

    fun all(c: Context): List<Bday> {
        if (!enabled(c)) return emptyList()
        cache?.let { if (System.currentTimeMillis() - at < 10 * 60_000) return it }
        val out = mutableListOf<Bday>()
        runCatching {
            c.contentResolver.query(ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE),
                "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.CommonDataKinds.Event.TYPE}=?",
                arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
                null)?.use { cur ->
                while (cur.moveToNext()) parse(cur.getString(1).orEmpty())?.let { (md, y) -> out += Bday(cur.getString(0).orEmpty(), md, y) }
            }
        }
        return out.distinctBy { it.name to it.day }.also { cache = it; at = System.currentTimeMillis() }
    }

    /** "1990-05-17", "--05-17" ya da "17.05.1990" biçimleri. */
    private fun parse(s: String): Pair<MonthDay, Int?>? = runCatching {
        when {
            s.startsWith("--") -> MonthDay.of(s.substring(2, 4).toInt(), s.substring(5, 7).toInt()) to null
            Regex("""\d{4}-\d{2}-\d{2}.*""").matches(s) -> MonthDay.of(s.substring(5, 7).toInt(), s.substring(8, 10).toInt()) to s.substring(0, 4).toInt()
            Regex("""\d{1,2}\.\d{1,2}\.\d{4}""").matches(s) -> s.split('.').let { MonthDay.of(it[1].toInt(), it[0].toInt()) to it[2].toInt() }
            else -> null
        }
    }.getOrNull()

    fun on(c: Context, day: LocalDate) = all(c).filter { it.day.month == day.month && it.day.dayOfMonth == day.dayOfMonth }
}
