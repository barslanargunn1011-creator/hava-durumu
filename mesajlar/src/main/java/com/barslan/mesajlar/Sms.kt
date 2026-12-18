package com.barslan.mesajlar

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color

data class Thread(val id: Long, val address: String, val snippet: String, val date: Long, val unread: Boolean)
data class Msg(val id: Long, val body: String, val date: Long, val mine: Boolean, val failed: Boolean)

/** Yeni mesaj geldiğinde ekranların yenilenmesi için sayaç. */
val changes = mutableIntStateOf(0)

fun has(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

fun isDefault(c: Context) = Telephony.Sms.getDefaultSmsPackage(c) == c.packageName

fun loadThreads(c: Context): List<Thread> {
    if (!has(c, Manifest.permission.READ_SMS)) return emptyList()
    val seen = LinkedHashMap<Long, Thread>()
    val unread = HashSet<Long>()
    c.contentResolver.query(
        Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.READ, Telephony.Sms.TYPE),
        null, null, Telephony.Sms.DATE + " DESC"
    )?.use { cur ->
        while (cur.moveToNext()) {
            val id = cur.getLong(0)
            if (cur.getInt(4) == 0 && cur.getInt(5) == Telephony.Sms.MESSAGE_TYPE_INBOX) unread.add(id)
            if (id !in seen) seen[id] = Thread(id, cur.getString(1).orEmpty(), cur.getString(2).orEmpty(), cur.getLong(3), false)
        }
    }
    return seen.values.map { it.copy(unread = it.id in unread) }
}

fun loadMessages(c: Context, threadId: Long): List<Msg> {
    val list = mutableListOf<Msg>()
    c.contentResolver.query(
        Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
        "${Telephony.Sms.THREAD_ID}=?", arrayOf(threadId.toString()), Telephony.Sms.DATE + " ASC"
    )?.use { cur ->
        while (cur.moveToNext()) {
            val type = cur.getInt(3)
            list.add(Msg(cur.getLong(0), cur.getString(1).orEmpty(), cur.getLong(2), type != Telephony.Sms.MESSAGE_TYPE_INBOX, type == Telephony.Sms.MESSAGE_TYPE_FAILED))
        }
    }
    return list
}

fun markRead(c: Context, threadId: Long) {
    if (!isDefault(c)) return
    runCatching {
        c.contentResolver.update(Telephony.Sms.CONTENT_URI, ContentValues().apply { put(Telephony.Sms.READ, 1) },
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.READ}=0", arrayOf(threadId.toString()))
    }
    c.getSystemService(NotificationManager::class.java).cancel(threadId.toInt())
}

fun threadFor(c: Context, address: String): Long = runCatching { Telephony.Threads.getOrCreateThreadId(c, address) }.getOrDefault(0L)

private val nameCache = HashMap<String, String?>()
fun nameFor(c: Context, number: String): String? {
    if (number.isBlank() || !has(c, Manifest.permission.READ_CONTACTS)) return null
    return nameCache.getOrPut(number) {
        runCatching {
            c.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }
}

/** SMS gönderir; varsayılan uygulamaysa gönderilenler kutusuna da yazar. */
fun send(c: Context, address: String, body: String) {
    val sms = c.getSystemService(SmsManager::class.java)
    val parts = sms.divideMessage(body)
    var uri: Uri? = null
    if (isDefault(c)) uri = runCatching {
        c.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address); put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis()); put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
        })
    }.getOrNull()
    val sent = PendingIntent.getBroadcast(c, (System.nanoTime() % Int.MAX_VALUE).toInt(),
        Intent(c, SentReceiver::class.java).setData(uri), PendingIntent.FLAG_IMMUTABLE)
    if (parts.size > 1) sms.sendMultipartTextMessage(address, null, parts, arrayListOf(sent).apply { repeat(parts.size - 1) { add(null) } }, null)
    else sms.sendTextMessage(address, null, body, sent, null)
    changes.intValue++
}

class SentReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val uri = intent.data ?: return
        val type = if (resultCode == android.app.Activity.RESULT_OK) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_FAILED
        runCatching { c.contentResolver.update(uri, ContentValues().apply { put(Telephony.Sms.TYPE, type) }, null, null) }
        changes.intValue++
    }
}

/** Varsayılan SMS uygulamasıyken gelen mesajları kaydeder ve bildirim gösterir. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (msgs.isEmpty()) return
        val address = msgs[0].displayOriginatingAddress.orEmpty()
        val body = msgs.joinToString("") { it.displayMessageBody.orEmpty() }
        runCatching {
            c.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address); put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, System.currentTimeMillis()); put(Telephony.Sms.DATE_SENT, msgs[0].timestampMillis)
                put(Telephony.Sms.READ, 0); put(Telephony.Sms.SEEN, 0); put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            })
        }
        changes.intValue++
        if (isJunk(c, address)) return // gereksizden gelen mesaj bildirim göstermez
        val thread = threadFor(c, address)
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("sms", "Mesajlar", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, thread.toInt(),
            Intent(c, MainActivity::class.java).putExtra("thread", thread).putExtra("address", address)
                .setData(Uri.parse("mesajlar://t/$thread")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (has(c, Manifest.permission.POST_NOTIFICATIONS)) manager.notify(thread.toInt(), Notification.Builder(c, "sms")
            .setSmallIcon(R.drawable.ic_msg)
            .setContentTitle(nameFor(c, address) ?: address)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

/** MMS bu sürümde desteklenmiyor; varsayılan uygulama olabilmek için alıcı tanımlı. */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {}
}

/** Gelen aramayı mesajla yanıtla (sistem bu servisi ister). */
class QuickReplyService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val to = intent?.data?.schemeSpecificPart?.substringBefore('?').orEmpty()
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (to.isNotBlank() && text.isNotBlank()) runCatching { send(this, to, text) }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}

fun initials(name: String) = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "#" }
private val palette = listOf(0xFF7C8CF8, 0xFF5BC0A8, 0xFFF29E4C, 0xFFE0607E, 0xFF8E7CC3, 0xFF4FA3E0, 0xFF9CB65A)
fun avatarColor(key: String) = Color(palette[(key.hashCode() and 0x7fffffff) % palette.size])

private val photoCache = HashMap<String, android.graphics.Bitmap?>()
/** Numaraya kayıtlı kişinin küçük fotoğrafı (yoksa null). */
fun photoFor(c: Context, number: String): android.graphics.Bitmap? {
    if (number.isBlank() || !has(c, Manifest.permission.READ_CONTACTS)) return null
    return photoCache.getOrPut(number) {
        runCatching {
            val id = c.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
            id?.let {
                ContactsContract.Contacts.openContactPhotoInputStream(c.contentResolver,
                    android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, it), false)
                    ?.use { s -> android.graphics.BitmapFactory.decodeStream(s) }
            }
        }.getOrNull()
    }
}

// ---- Gereksiz (spam) ve engelleme ----

private fun spamPrefs(c: Context) = c.getSharedPreferences("spam", Context.MODE_PRIVATE)
fun spamSet(c: Context): Set<String> = spamPrefs(c).getStringSet("list", emptySet()).orEmpty()
private fun key(n: String) = n.filter { it.isLetterOrDigit() }.takeLast(10)
fun isJunk(c: Context, number: String) = key(number) in spamSet(c).map(::key)

fun setJunk(c: Context, number: String, on: Boolean) {
    val set = spamSet(c).filter { key(it) != key(number) }.toMutableSet()
    if (on) set.add(number)
    spamPrefs(c).edit().putStringSet("list", set).apply()
    // Gereksize taşınan numara Android'in ortak engel listesine de eklenir (Spam Kalkanı ile aynı liste)
    runCatching {
        if (on) c.contentResolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
            ContentValues().apply { put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) })
        else android.provider.BlockedNumberContract.unblock(c, number)
    }
    changes.intValue++
}
