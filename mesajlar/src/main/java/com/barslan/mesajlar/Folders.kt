package com.barslan.mesajlar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.Telephony
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Arşiv ve silinenler uygulamanın kendi kaydında tutulur.
 * Silinen sohbet ve mesajlar 15 gün "Silinenler"de bekler, sonra kalıcı silinir.
 */
object Folders {
    const val KEEP_DAYS = 15
    private fun prefs(c: Context) = c.getSharedPreferences("folders", Context.MODE_PRIVATE)
    private fun map(c: Context, key: String): MutableMap<String, Long> = runCatching {
        val o = JSONObject(prefs(c).getString(key, "{}")!!)
        o.keys().asSequence().associateWith { o.getLong(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())
    private fun save(c: Context, key: String, m: Map<String, Long>) {
        val o = JSONObject(); m.forEach { (k, v) -> o.put(k, v) }
        prefs(c).edit().putString(key, o.toString()).apply()
        changes.intValue++
    }

    // Sohbet düzeyinde: threadId -> silinme/arşivlenme zamanı
    fun trashedThreads(c: Context) = map(c, "trash_threads")
    fun archived(c: Context) = map(c, "archive")
    fun trashedMessages(c: Context) = map(c, "trash_msgs")
    // Sabitlenen sohbetler: listenin en üstünde durur
    fun pinned(c: Context) = map(c, "pinned")
    fun pin(c: Context, ids: Collection<Long>, on: Boolean) =
        save(c, "pinned", pinned(c).apply { ids.forEach { if (on) put(it.toString(), System.currentTimeMillis()) else remove(it.toString()) } })

    fun trashThreads(c: Context, ids: Collection<Long>) {
        val now = System.currentTimeMillis()
        save(c, "trash_threads", trashedThreads(c).apply { ids.forEach { put(it.toString(), now) } })
        save(c, "archive", archived(c).apply { ids.forEach { remove(it.toString()) } })
    }
    fun restoreThread(c: Context, id: Long) = save(c, "trash_threads", trashedThreads(c).apply { remove(id.toString()) })
    fun archive(c: Context, ids: Collection<Long>, on: Boolean) =
        save(c, "archive", archived(c).apply { ids.forEach { if (on) put(it.toString(), System.currentTimeMillis()) else remove(it.toString()) } })
    fun trashMessages(c: Context, ids: Collection<Long>) {
        val now = System.currentTimeMillis()
        save(c, "trash_msgs", trashedMessages(c).apply { ids.forEach { put(it.toString(), now) } })
    }
    fun restoreMessages(c: Context, ids: Collection<Long>) = save(c, "trash_msgs", trashedMessages(c).apply { ids.forEach { remove(it.toString()) } })

    /** 15 günü dolanları kalıcı siler (yalnızca varsayılan SMS uygulamasıyken mümkün). */
    fun purge(c: Context) {
        if (!isDefault(c)) return
        val limit = System.currentTimeMillis() - KEEP_DAYS * 86_400_000L
        val threads = trashedThreads(c)
        threads.filter { it.value < limit }.forEach { (id, at) ->
            runCatching {
                c.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.DATE}<=?", arrayOf(id, at.toString()))
            }
            threads.remove(id)
        }
        save(c, "trash_threads", threads)
        val msgs = trashedMessages(c)
        msgs.filter { it.value < limit }.forEach { (id, _) ->
            runCatching { c.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms._ID}=?", arrayOf(id)) }
            msgs.remove(id)
        }
        save(c, "trash_msgs", msgs)
    }

    fun daysLeft(at: Long) = (KEEP_DAYS - ((System.currentTimeMillis() - at) / 86_400_000L)).coerceAtLeast(0)
}

fun markAllRead(c: Context) {
    if (!isDefault(c)) return
    runCatching {
        c.contentResolver.update(Telephony.Sms.CONTENT_URI, android.content.ContentValues().apply { put(Telephony.Sms.READ, 1) },
            "${Telephony.Sms.READ}=0", null)
    }
    runCatching {
        c.contentResolver.update(Telephony.Mms.CONTENT_URI, android.content.ContentValues().apply { put("read", 1) }, "read=0", null)
    }
    changes.intValue++
}

