package com.barslan.mesajlar

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Person
import android.app.RemoteInput
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

data class Thread(val id: Long, val address: String, val snippet: String, val date: Long, val unreadCount: Int, val lastIn: String = "") {
    val unread get() = unreadCount > 0
}
data class Msg(val id: Long, val body: String, val date: Long, val mine: Boolean, val failed: Boolean, val image: Uri? = null)

/** Yeni mesaj geldiğinde ekranların yenilenmesi için sayaç. */
val changes = mutableIntStateOf(0)

fun has(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

fun isDefault(c: Context) = Telephony.Sms.getDefaultSmsPackage(c) == c.packageName

fun loadThreads(c: Context): List<Thread> {
    if (!has(c, Manifest.permission.READ_SMS)) return emptyList()
    val seen = LinkedHashMap<Long, Thread>()
    val unread = Unread.counts(c)
    val lastIn = HashMap<Long, String>()
    c.contentResolver.query(
        Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
        null, null, Telephony.Sms.DATE + " DESC"
    )?.use { cur ->
        while (cur.moveToNext()) {
            val id = cur.getLong(0)
            if (cur.getInt(4) == Telephony.Sms.MESSAGE_TYPE_INBOX && id !in lastIn) lastIn[id] = cur.getString(2).orEmpty()
            if (id !in seen) seen[id] = Thread(id, cur.getString(1).orEmpty(), cur.getString(2).orEmpty(), cur.getLong(3), 0)
        }
    }
    val sms = seen.values.map { it.copy(unreadCount = unread[it.id] ?: 0, lastIn = lastIn[it.id].orEmpty()) }
    // MMS'ler: yalnızca MMS olan sohbetler de listelensin, daha yeni MMS varsa önizleme o olsun
    val mms = Mms.latest(c)
    if (mms.isEmpty()) return sms
    val byId = sms.associateBy { it.id }.toMutableMap()
    mms.forEach { (tid, v) ->
        val (date, text) = v
        val old = byId[tid]
        byId[tid] = when {
            old == null -> Thread(tid, Mms.address(c, tid).orEmpty(), text, date, unread[tid] ?: 0)
            date > old.date -> old.copy(snippet = text, date = date)
            else -> old
        }
    }
    return byId.values.filter { it.address.isNotBlank() }.sortedByDescending { it.date }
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
    Mms.markRead(c, threadId)
    c.getSystemService(NotificationManager::class.java).cancel(threadId.toInt())
    runCatching { refreshSmsWidgets(c) }
}

fun markUnread(c: Context, threadId: Long) {
    if (!isDefault(c)) return
    runCatching {
        c.contentResolver.update(Telephony.Sms.CONTENT_URI, ContentValues().apply { put(Telephony.Sms.READ, 0) },
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}=?", arrayOf(threadId.toString(), Telephony.Sms.MESSAGE_TYPE_INBOX.toString()))
    }
    runCatching { refreshSmsWidgets(c) }
}

fun threadFor(c: Context, address: String): Long = runCatching { Telephony.Threads.getOrCreateThreadId(c, address) }.getOrDefault(0L)

/** Bulunan adlar önbellekte; bulunamayan numara da "" olarak saklanır, böylece her çizimde yeniden sorgulanmaz. */
private val nameCache = java.util.concurrent.ConcurrentHashMap<String, String>()
fun nameFor(c: Context, number: String): String? {
    if (number.isBlank() || !has(c, Manifest.permission.READ_CONTACTS)) return null
    nameCache[number]?.let { return it.ifEmpty { null } }
    val found = runCatching {
        c.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
            arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()
    nameCache[number] = found.orEmpty()
    return found
}

/** Uygulama öne gelince (rehber değişmiş olabilir) önbellekler temizlenir. */
fun clearContactCaches() {
    nameCache.clear()
    photoCache.clear()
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
        runCatching { LogoWork.now(c) }
        runCatching { refreshSmsWidgets(c) }
        if (nameFor(c, address) == null) SpamEngel.blocked(c, address, body, log = true) // engellenenler kaydı için
        runCatching { Unread.update(c) }
        if (isSpam(c, address, body)) return // spam mesaj doğrudan Spam klasörüne düşer, bildirim göstermez
        offerCode(c, address, body)
        notifyIncoming(c, address, body)
    }
}

/** Gelen mesaj bildirimi (SMS ve MMS ortak). */
fun notifyIncoming(c: Context, address: String, body: String) {
    if (isMuted(c, address)) return
    val thread = threadFor(c, address)
    val manager = c.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel("sms", "Mesajlar", NotificationManager.IMPORTANCE_HIGH))
    val open = PendingIntent.getActivity(c, thread.toInt(),
        Intent(c, MainActivity::class.java).putExtra("thread", thread).putExtra("address", address)
            .setData(Uri.parse("mesajlar://t/$thread")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    if (has(c, Manifest.permission.POST_NOTIFICATIONS)) {
        val name = nameFor(c, address) ?: address
        val sender = Person.Builder().setName(name).setKey(address).setImportant(true)
            .setIcon(senderIcon(c, address, name)).build()
        // Sohbet tarzı bildirim: gönderen avatarı, konuşma başlığı ve mesaj saati
        val style = Notification.MessagingStyle(Person.Builder().setName("Ben").build())
            .setConversationTitle(name).setGroupConversation(false)
        style.addMessage(Notification.MessagingStyle.Message(body, System.currentTimeMillis(), sender))
        // Bildirimden doğrudan yanıt (satır içi yazı) ve okundu işaretleme
        val replyIntent = PendingIntent.getBroadcast(c, thread.toInt() + 11,
            Intent(c, ReplyReceiver::class.java).putExtra("address", address).putExtra("id", thread.toInt()).putExtra("thread", thread),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // Simgeli ve anlamı belirtilmiş eylemler: HyperOS üstten açılan (heads-up) bildirimde de düğmeleri gösterir
        val reply = Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_reply), "Yanıtla", replyIntent)
            .addRemoteInput(RemoteInput.Builder(REPLY_KEY).setLabel("Mesaj yaz").build())
            .setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY).setAllowGeneratedReplies(true).build()
        val readIntent = PendingIntent.getBroadcast(c, thread.toInt() + 13,
            Intent(c, MarkReadReceiver::class.java).putExtra("thread", thread),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val read = Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_done), "Okundu", readIntent)
            .setSemanticAction(Notification.Action.SEMANTIC_ACTION_MARK_AS_READ).build()
        // Konuşma kısayolu: bildirim "sohbet" sayılır, üstten açılan pencerede yanıt düğmeleri çıkar
        val shortcutId = "t$thread"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching {
            c.getSystemService(android.content.pm.ShortcutManager::class.java).pushDynamicShortcut(
                android.content.pm.ShortcutInfo.Builder(c, shortcutId).setShortLabel(name).setLongLived(true)
                    .setPerson(sender).setIcon(senderIcon(c, address, name))
                    .setIntent(Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("thread", thread).putExtra("address", address)
                        .setData(Uri.parse("mesajlar://t/$thread")))
                    .build())
        }
        manager.notify(thread.toInt(), Notification.Builder(c, "sms")
            .setSmallIcon(R.drawable.ic_msg)
            .setColor(avatarColor(name).toArgb())
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setContentTitle(name)
            .setContentText(body)
            .setStyle(style)
            .setShowWhen(true)
            .setShortcutId(shortcutId)
            .setOnlyAlertOnce(false)
            .apply {
                addAction(reply)
                addAction(read)
                // Doğrulama kodu varsa tek dokunuşla kopyalama düğmesi
                otpOf(body)?.let { code ->
                    val copy = PendingIntent.getBroadcast(c, thread.toInt() + 7, Intent(c, CopyCodeReceiver::class.java).putExtra("code", code).putExtra("id", thread.toInt()),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    addAction(Notification.Action.Builder(null, "Kodu kopyala: $code", copy).build())
                    setSubText("Doğrulama kodu")
                }
            }
            .setContentIntent(open).setAutoCancel(true).build().badge(maxOf(1, Unread.counts(c)[thread] ?: 1)))
        Unread.refresh(c)
    }
}

private const val REPLY_KEY = "mesaj_yanit"

/** Bildirimdeki "Yanıtla" düğmesi: yazılan metni aynı numaraya gönderir ve bildirimi kapatır. */
class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY_KEY)?.toString()?.trim().orEmpty()
        val address = intent.getStringExtra("address").orEmpty()
        val id = intent.getIntExtra("id", 0)
        if (text.isEmpty() || address.isEmpty()) return
        runCatching { send(c, address, text) }.onSuccess {
            android.widget.Toast.makeText(c, "Yanıt gönderildi", android.widget.Toast.LENGTH_SHORT).show()
            // Yanıtlanan sohbet okunmuş sayılır, okunmayan sayısı da düşer
            markRead(c, intent.getLongExtra("thread", id.toLong()))
            runCatching { Unread.update(c) }
            c.getSystemService(NotificationManager::class.java).cancel(id)
        }
    }
}

/** Bildirimdeki "Okundu" düğmesi: konuşmayı okundu işaretler ve bildirimi kapatır. */
class MarkReadReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val thread = intent.getLongExtra("thread", 0L)
        markRead(c, thread)
        runCatching { Unread.update(c) }
        c.getSystemService(NotificationManager::class.java).cancel(thread.toInt())
    }
}

/** Gelen MMS bildirimi: mesaj operatörden indirilir (Mms.kt). */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val data = intent.getByteArrayExtra("data") ?: return
        Mms.download(c, data)
    }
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

/** Bildirimdeki gönderen avatarı: kişi fotoğrafı varsa o, yoksa kişiye özel renkte baş harfler. */
fun senderIcon(c: Context, address: String, name: String): android.graphics.drawable.Icon =
    android.graphics.drawable.Icon.createWithBitmap(photoFor(c, address) ?: initialsBitmap(name))

private fun initialsBitmap(name: String): android.graphics.Bitmap {
    val s = 192
    val bmp = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawCircle(s / 2f, s / 2f, s / 2f,
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = avatarColor(name).toArgb() })
    val text = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = s * 0.42f
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    val label = if (name.any { it.isLetter() }) initials(name) else "#"
    canvas.drawText(label, s / 2f, s / 2f - (text.ascent() + text.descent()) / 2f, text)
    return bmp
}

private val photoCache = java.util.concurrent.ConcurrentHashMap<String, Any>()
private val NO_PHOTO = Any()
/** Numaraya kayıtlı kişinin küçük fotoğrafı (yoksa null). Yoksa da önbellekte tutulur. */
fun photoFor(c: Context, number: String): android.graphics.Bitmap? {
    if (number.isBlank() || !has(c, Manifest.permission.READ_CONTACTS)) return null
    photoCache[number]?.let { return it as? android.graphics.Bitmap }
    val bmp = runCatching {
        val id = c.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
            arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
        id?.let {
            ContactsContract.Contacts.openContactPhotoInputStream(c.contentResolver,
                android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, it), false)
                ?.use { s -> android.graphics.BitmapFactory.decodeStream(s) }
        }
    }.getOrNull()
    photoCache[number] = bmp ?: NO_PHOTO
    return bmp
}

// ---- Gereksiz (spam) ve engelleme ----

private fun spamPrefs(c: Context) = c.getSharedPreferences("spam", Context.MODE_PRIVATE)
fun spamSet(c: Context): Set<String> = spamPrefs(c).getStringSet("list", emptySet()).orEmpty()
private fun key(n: String) = n.filter { it.isLetterOrDigit() }.takeLast(10)
fun isJunk(c: Context, number: String) = key(number) in spamSet(c).map(::key)

fun setJunk(c: Context, number: String, on: Boolean) {
    val set = spamSet(c).filter { key(it) != key(number) }.toMutableSet()
    if (on) set.add(number)
    // "Spam değil" denen numara bir daha otomatik spam'e düşmez
    val ok = okSet(c).filter { key(it) != key(number) }.toMutableSet()
    if (!on) ok.add(number)
    spamPrefs(c).edit().putStringSet("list", set).putStringSet("ok", ok).apply()
    autoCache.clear()
    // Gereksize taşınan numara Android'in ortak engel listesine de eklenir (Spam Kalkanı ile aynı liste)
    runCatching {
        if (on) c.contentResolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
            ContentValues().apply { put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) })
        else android.provider.BlockedNumberContract.unblock(c, number)
    }
    changes.intValue++
}

// ---- Otomatik spam algılama ----
// Rehberde kayıtlı olmayan gönderenlerden gelen bahis, sahte ödül, kredi dolandırıcılığı,
// sahte kargo / e-Devlet bağlantısı gibi mesajlar otomatik Spam klasörüne taşınır.

private fun okSet(c: Context): Set<String> = spamPrefs(c).getStringSet("ok", emptySet()).orEmpty()
fun autoSpamOn(c: Context) = spamPrefs(c).getBoolean("auto", true)
fun setAutoSpam(c: Context, on: Boolean) { spamPrefs(c).edit().putBoolean("auto", on).apply(); autoCache.clear(); changes.intValue++ }

// Sessize alınan sohbetler: yeni mesaj gelir, bildirim çıkmaz (Google Mesajlar'daki gibi)
private fun mutePrefs(c: Context) = c.getSharedPreferences("mute", Context.MODE_PRIVATE)
fun isMuted(c: Context, address: String) = key(address) in mutePrefs(c).getStringSet("list", emptySet()).orEmpty()
fun setMuted(c: Context, address: String, on: Boolean) {
    val s = mutePrefs(c).getStringSet("list", emptySet()).orEmpty().toMutableSet()
    if (on) s.add(key(address)) else s.remove(key(address))
    mutePrefs(c).edit().putStringSet("list", s).apply(); changes.intValue++
}

// Yıldızlı mesajlar (Google Mesajlar gibi): mesaj kimliği -> "sohbetId\tadres"
private fun starPrefs(c: Context) = c.getSharedPreferences("star", Context.MODE_PRIVATE)
fun isStarred(c: Context, msgId: Long) = starPrefs(c).contains(msgId.toString())
fun setStarred(c: Context, msgId: Long, threadId: Long, address: String, on: Boolean) {
    val e = starPrefs(c).edit()
    if (on) e.putString(msgId.toString(), "$threadId\t$address") else e.remove(msgId.toString())
    e.apply(); changes.intValue++
}
data class Starred(val msg: Msg, val threadId: Long, val address: String)
fun loadStarred(c: Context): List<Starred> {
    val out = mutableListOf<Starred>()
    for ((k, v) in starPrefs(c).all) {
        val id = k.toLongOrNull() ?: continue
        val parts = (v as? String)?.split('\t') ?: continue
        val tid = parts.getOrNull(0)?.toLongOrNull() ?: continue
        val addr = parts.getOrNull(1).orEmpty()
        c.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
            "${Telephony.Sms._ID}=?", arrayOf(id.toString()), null)?.use { cur ->
            if (cur.moveToFirst()) {
                val type = cur.getInt(2)
                out.add(Starred(Msg(id, cur.getString(0).orEmpty(), cur.getLong(1), type != Telephony.Sms.MESSAGE_TYPE_INBOX, type == Telephony.Sms.MESSAGE_TYPE_FAILED), tid, addr))
            }
        }
    }
    return out.sortedByDescending { it.msg.date }
}

private val autoCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
private val blockedCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

private val STRONG = listOf(
    "bahis", "casino", "kumar", "freespin", "free spin", "bedava spin", "deneme bonus", "yatırım bonus", "kayıp bonus", "çevrimsiz",
    "slot", "jackpot", "rulet", "poker", "canlı casino", "iddaa", "kupon", "bet ", "betting", "giriş adresi", "güncel giriş", "yeni adresimiz",
    "güncel adres", "üye ol", "hoşgeldin bonus", "hoş geldin bonus", "kazandınız", "kazandiniz", "ödül kazandınız", "hediye çeki kazandınız",
    "tebrikler", "kredi onay", "acil kredi", "kredi notu", "borç kapat", "sorgusuz kredi", "kefilsiz", "faizsiz kredi", "kripto",
    "forex", "garantili kazanç", "günlük kazanç", "evden çalış", "telegram", "takipçi", "escort", "sohbet hattı", "+18", "vip grup"
)
private val PHISH = listOf(
    "kargo", "paketiniz", "teslim edilemedi", "adres bilgi", "gümrük", "e-devlet", "edevlet", "ceza", "icra", "hesabınız askıya",
    "hesabınız bloke", "kartınız bloke", "şifrenizi", "doğrula", "onaylayın", "puan", "iade", "aidat", "tıkla", "tikla"
)
private val SHORT = Regex("""(bit\.ly|tinyurl|t\.ly|cutt\.ly|is\.gd|shorturl|rebrand\.ly|s\.id|t\.me|wa\.me|rb\.gy|tiny\.cc|ow\.ly)""", RegexOption.IGNORE_CASE)
private val LINK = Regex("""(https?://|www\.|\b[a-z0-9-]+\.(com|net|org|xyz|vip|io|link|top|site|online|club|bet|live|info|me|co|cc|app|win|shop|icu|click)\b)""", RegexOption.IGNORE_CASE)
private val BET_DOMAIN = Regex("""[a-z]*(bet|bahis|casino|slot|spin|bonus|kumar)[a-z]*\d*\.[a-z]{2,}""", RegexOption.IGNORE_CASE)

/** Mesaj içeriği spam gibi görünüyor mu? */
fun looksSpam(address: String, body: String): Boolean {
    val t = body.lowercase(java.util.Locale("tr"))
    if (t.isBlank()) return false
    if (BET_DOMAIN.containsMatchIn(t)) return true
    val personal = address.none(Char::isLetter) // kurum değil, sıradan numaradan gelmiş
    val hasLink = LINK.containsMatchIn(t)
    val strong = STRONG.count { it in t }
    if (strong >= 2 || (strong >= 1 && hasLink)) return true
    if (personal && hasLink && (SHORT.containsMatchIn(t) || PHISH.any { it in t })) return true
    if (personal && strong >= 1) return true
    return false
}

private fun systemBlocked(c: Context, number: String): Boolean = blockedCache.getOrPut(key(number)) {
    runCatching { android.provider.BlockedNumberContract.isBlocked(c, number) }.getOrDefault(false)
}

/** Elle işaretlenmiş, sistemde engellenmiş ya da içeriği spam olan mesaj (rehberdekiler hariç). */
fun isSpam(c: Context, address: String, body: String = ""): Boolean {
    if (isJunk(c, address)) return true
    if (key(address) in okSet(c).map(::key)) return false
    if (nameFor(c, address) != null) return false
    if (systemBlocked(c, address)) return true
    SpamEngel.blocked(c, address, body)?.let { return it } // Spam Engel kuruluysa karar onun
    if (!autoSpamOn(c)) return false
    return autoCache.getOrPut(key(address) + "|" + body.hashCode()) { looksSpam(address, body) }
}

fun isSpamThread(c: Context, t: Thread) = isSpam(c, t.address, t.lastIn)
