package com.barslan.mesajlar

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import java.util.concurrent.Executors

/**
 * Okunmamış mesaj sayısı: uygulama simgesinin üstünde kırmızı rozet (iOS gibi 1, 2, 3…).
 * Android rozeti ancak bir bildirim varken gösterir. Bu yüzden en düşük önemde, sessiz bir bildirim taşıyıcı olarak durur:
 * durum çubuğunda simgesi çıkmaz, panelin en altında kalır. Yeni mesajda artar, okundukça azalır, hepsi okununca kalkar.
 */
object Unread {
    private const val ID = -77 // sohbet bildirimleri artı sayı kullanır
    private const val CHANNEL = "rozet"
    private const val OLD_CHANNEL = "okunmayan" // durum çubuğunda görünen eski sabit bildirim
    private val worker = Executors.newSingleThreadExecutor()

    private class Row(val thread: Long, val address: String, val body: String, val date: Long)

    private fun rows(c: Context): List<Row> {
        if (!has(c, Manifest.permission.READ_SMS)) return emptyList()
        val out = mutableListOf<Row>()
        val trashed = Folders.trashedMessages(c)
        c.contentResolver.query(Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.READ}=0 AND ${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_INBOX}", null, Telephony.Sms.DATE + " DESC"
        )?.use { cur ->
            while (cur.moveToNext()) if (cur.getLong(0).toString() !in trashed)
                out += Row(cur.getLong(1), cur.getString(2).orEmpty(), cur.getString(3).orEmpty(), cur.getLong(4))
        }
        // m_type 130: henüz indirilmemiş MMS duyurusu, mesaj sayılmaz
        runCatching {
            c.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf("_id", "thread_id", "date"),
                "read=0 AND msg_box=${Telephony.Mms.MESSAGE_BOX_INBOX} AND m_type!=130", null, "date DESC")?.use { cur ->
                while (cur.moveToNext()) if ((-cur.getLong(0)).toString() !in trashed)
                    out += Row(cur.getLong(1), "", "", cur.getLong(2) * 1000)
            }
        }
        return out
    }

    /** Sohbet başına okunmamış mesaj sayısı. */
    fun counts(c: Context): Map<Long, Int> = rows(c).groupingBy { it.thread }.eachCount()

    /** Bildirimi arka planda günceller (ana iş parçacığından çağrılabilir). */
    fun refresh(c: Context) {
        val app = c.applicationContext
        worker.execute { runCatching { update(app) } }
    }

    /** "Okunmayanlar" sekmesiyle aynı mesajları sayar: spam, silinen ve arşivlenen sohbetler hariç. */
    @Synchronized
    fun update(c: Context) {
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(OLD_CHANNEL)
        // Varsayılan SMS uygulaması değilken okundu bilgisi yazılamaz; sayı takılı kalmasın
        if (!isDefault(c) || !has(c, Manifest.permission.POST_NOTIFICATIONS) && android.os.Build.VERSION.SDK_INT >= 33) { manager.cancel(ID); return }
        val trash = Folders.trashedThreads(c)
        val archive = Folders.archived(c)
        val threads = rows(c).groupBy { it.thread }.mapNotNull { (id, list) ->
            val newest = list.maxBy { it.date }
            val address = list.firstOrNull { it.address.isNotBlank() }?.address ?: Mms.address(c, id).orEmpty()
            val body = list.firstOrNull { it.body.isNotBlank() }?.body.orEmpty()
            when {
                address.isBlank() || archive.containsKey(id.toString()) -> null
                (trash[id.toString()] ?: -1L) >= newest.date -> null
                isSpam(c, address, body) -> null
                else -> Triple(nameFor(c, address) ?: address, list.size, newest.date)
            }
        }.sortedByDescending { it.third }
        val total = threads.sumOf { it.second }
        if (total == 0) { manager.cancel(ID); return }

        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Simge üstündeki sayı", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(true) })
        val open = PendingIntent.getActivity(c, 5, Intent(c, MainActivity::class.java).putExtra("unread", true)
            .setData(Uri.parse("mesajlar://unread")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // Bildirim silinirse rozet de gider; yeniden konur
        val again = PendingIntent.getBroadcast(c, 6, Intent(c, UnreadReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val who = threads.take(4).joinToString(", ") { (name, n) -> if (n > 1) "$name ($n)" else name } +
            if (threads.size > 4) " ve ${threads.size - 4} kişi daha" else ""
        manager.notify(ID, Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_msg)
            .setColor(0xFF2F7BF6.toInt())
            .setContentTitle("$total okunmamış mesaj")
            .setContentText(who)
            .setStyle(Notification.BigTextStyle().bigText(who))
            .setGroup("okunmayan") // gelen mesaj bildirimleriyle tek grupta toplanmasın
            // setOngoing yok: Xiaomi silinemeyen bildirimleri rozette saymaz
            .setOnlyAlertOnce(true).setShowWhen(false)
            .setContentIntent(open).setDeleteIntent(again)
            .setNumber(total).setBadgeIconType(Notification.BADGE_ICON_SMALL)
            .build().badge(total))
    }
}

/**
 * Bildirimin simge rozetine kattığı sayı. Xiaomi (MIUI/HyperOS) normalde her bildirimi 1 sayar; kendi alanıyla değiştirilir.
 * Sayıyı yalnızca [Unread] verir, öteki bildirimler 0 katar; yoksa aynı mesaj iki kez sayılırdı.
 */
fun Notification.badge(count: Int): Notification = apply {
    runCatching {
        val extra = javaClass.getDeclaredField("extraNotification").apply { isAccessible = true }.get(this)
        extra?.javaClass?.getDeclaredMethod("setMessageCount", Int::class.javaPrimitiveType)?.apply { isAccessible = true }?.invoke(extra, count)
    }
}

/** Telefon açılınca, uygulama güncellenince ya da bildirim silinince simgedeki sayıyı yeniden koyar. */
class UnreadReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val pending = goAsync()
        Thread { try { runCatching { Unread.update(c.applicationContext) } } finally { pending.finish() } }.start()
    }
}
