package com.barslan.mesajlar

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import java.util.concurrent.Executors

/**
 * Okunmamış mesaj sayısı: uygulama simgesinin üstünde rozet (iOS gibi 1, 2, 3…).
 * Bunun için ayrı ve kalıcı bir bildirim YOK: kullanıcı panelde istemiyor. Sayı gelen mesajların kendi bildirimlerinden çıkar
 * (her biri sohbetindeki okunmamış sayısını taşır); kaydırılan bildirim bir daha konmaz.
 * Ayrıca toplam sayı ana ekrana doğrudan da bildirilir; bunu dinlemeyen ana ekranlarda etkisizdir.
 */
object Unread {
    private val OLD_CHANNELS = listOf("okunmayan", "rozet") // eski kalıcı bildirimler; kanal silinince bildirim de kalkar
    private fun prefs(c: Context) = c.getSharedPreferences("rozet", Context.MODE_PRIVATE)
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

    /** Simgedeki sayıyı arka planda günceller (ana iş parçacığından çağrılabilir). */
    fun refresh(c: Context) {
        val app = c.applicationContext
        worker.execute { runCatching { update(app) } }
    }

    /** Uygulamadan çıkınca: Xiaomi simgeye dokununca sayıyı gizler; panelde duran mesaj bildirimlerinin sayısı tazelenir. */
    fun leave(c: Context) {
        val app = c.applicationContext
        worker.execute { runCatching { java.lang.Thread.sleep(500); renew(app); update(app) } }
    }

    /** Yalnızca hâlâ panelde duran mesaj bildirimlerine dokunur, sessizce; silinmiş olanı geri getirmez. */
    private fun renew(c: Context) {
        val manager = c.getSystemService(NotificationManager::class.java)
        val counts = counts(c)
        // Gizlenen rozet ancak sayı değişince geri gelir: önce 0, sonra gerçek sayı
        for (zero in listOf(true, false)) {
            manager.activeNotifications.filter { it.notification.channelId == "sms" }.forEach { sbn ->
                val n = counts.entries.firstOrNull { it.key.toInt() == sbn.id }?.value ?: return@forEach
                sbn.notification.flags = sbn.notification.flags or Notification.FLAG_ONLY_ALERT_ONCE
                manager.notify(sbn.id, sbn.notification.badge(if (zero) 0 else n))
            }
            if (zero) java.lang.Thread.sleep(300)
        }
    }

    /** Bildirim ayarları: Xiaomi'de "simge rozetini göster" anahtarı burada ve çoğu uygulamada kapalı gelir. */
    fun openSettings(c: Context) {
        runCatching {
            c.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Simgedeki sayı neden çıkmıyor: telefonun bu uygulama için bildirdiği durum (ekran görüntüsüyle paylaşılır). */
    fun report(c: Context): String {
        val m = c.getSystemService(NotificationManager::class.java)
        fun yes(b: Boolean?) = when (b) { true -> "açık"; false -> "KAPALI"; null -> "bilinmiyor" }
        val home = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        // Xiaomi'nin uygulamaya özel rozet anahtarı
        val xiaomi = runCatching {
            val r = c.contentResolver.call(android.net.Uri.parse("content://statusbar.notification"), "canShowBadge", null,
                android.os.Bundle().apply { putString("package", c.packageName) })
            if (r != null && r.containsKey("canShowBadge")) yes(r.getBoolean("canShowBadge")) else "bilinmiyor"
        }.getOrElse { "okunamadı (${it.javaClass.simpleName})" }
        val count = runCatching {
            val n = Notification.Builder(c, "sms").setSmallIcon(R.drawable.ic_msg).build()
            val extra = n.javaClass.getDeclaredField("extraNotification").apply { isAccessible = true }.get(n)
            extra!!.javaClass.getDeclaredMethod("setMessageCount", Int::class.javaPrimitiveType).invoke(extra, 3)
            "çalışıyor"
        }.getOrElse { "çalışmıyor (${it.javaClass.simpleName})" }
        val dots = runCatching { android.provider.Settings.Secure.getInt(c.contentResolver, "notification_badging") == 1 }.getOrNull()
        return listOf(
            "Bildirim izni: ${yes(m.areNotificationsEnabled())}",
            "Mesajlar rozet anahtarı: $xiaomi",
            "Mesaj kanalı rozeti: ${yes(m.getNotificationChannel("sms")?.canShowBadge())}",
            "Telefonun genel rozeti: ${yes(dots)}",
            "Xiaomi sayı yöntemi: $count",
            "Paneldeki mesaj bildirimi: ${m.activeNotifications.size}",
            "Okunmamış mesaj: ${runCatching { counts(c).values.sum() }.getOrDefault(-1)}",
            "Varsayılan SMS uygulaması: ${if (isDefault(c)) "evet" else "HAYIR"}",
            "Ana ekran: $home",
            "Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.VERSION.INCREMENTAL}"
        ).joinToString("\n")
    }

    /** 5 saniye sonra 3 sayılı bir deneme bildirimi; bir dakika sonra kendiliğinden kalkar. */
    fun test(c: Context) {
        val app = c.applicationContext
        worker.execute { runCatching {
            java.lang.Thread.sleep(5000)
            val m = app.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(android.app.NotificationChannel("sms", "Mesajlar", NotificationManager.IMPORTANCE_HIGH))
            m.notify(-5, Notification.Builder(app, "sms").setSmallIcon(R.drawable.ic_msg)
                .setContentTitle("Deneme").setContentText("Mesajlar simgesinde 3 görünmeli")
                .setNumber(3).setAutoCancel(true).setTimeoutAfter(60_000).build().badge(3))
        } }
    }

    /** Rozet izni hatırlatması Xiaomi telefonlarda bir kez çıkar. */
    fun shouldAsk(c: Context) = android.os.Build.MANUFACTURER.equals("Xiaomi", true) && !prefs(c).getBoolean("soruldu", false)
    fun asked(c: Context) = prefs(c).edit().putBoolean("soruldu", true).apply()

    /** "Okunmayanlar" sekmesiyle aynı mesajları sayar: spam, silinen ve arşivlenen sohbetler hariç. */
    @Synchronized
    fun update(c: Context) {
        val manager = c.getSystemService(NotificationManager::class.java)
        OLD_CHANNELS.forEach { manager.deleteNotificationChannel(it) }
        // Varsayılan SMS uygulaması değilken okundu bilgisi yazılamaz; sayı takılı kalmasın
        if (!isDefault(c)) { tellHome(c, 0); return }
        val trash = Folders.trashedThreads(c)
        val archive = Folders.archived(c)
        tellHome(c, rows(c).groupBy { it.thread }.entries.sumOf { (id, list) ->
            val address = list.firstOrNull { it.address.isNotBlank() }?.address ?: Mms.address(c, id).orEmpty()
            val body = list.firstOrNull { it.body.isNotBlank() }?.body.orEmpty()
            val hidden = address.isBlank() || archive.containsKey(id.toString()) ||
                (trash[id.toString()] ?: -1L) >= list.maxOf { it.date } || isSpam(c, address, body)
            if (hidden) 0 else list.size
        })
    }

    /** Xiaomi ana ekranının rozet yayını: bildirim gerektirmez. Yeni sürümlerde dinlenmeyebilir. */
    private fun tellHome(c: Context, total: Int) {
        runCatching {
            c.sendBroadcast(Intent("android.intent.action.APPLICATION_MESSAGE_UPDATE")
                .putExtra("android.intent.extra.update_application_component_name", c.packageName + "/" + MainActivity::class.java.name)
                .putExtra("android.intent.extra.update_application_message_text", if (total == 0) "" else total.toString()))
        }
    }
}

/**
 * Bildirimin simge rozetine kattığı sayı. Xiaomi (MIUI/HyperOS) normalde her bildirimi 1 sayar; kendi alanıyla değiştirilir.
 * Mesaj bildirimi sohbetindeki okunmamış sayısını, hatırlatıcı 0 verir.
 */
fun Notification.badge(count: Int): Notification = apply {
    runCatching {
        val extra = javaClass.getDeclaredField("extraNotification").apply { isAccessible = true }.get(this)
        extra?.javaClass?.getDeclaredMethod("setMessageCount", Int::class.javaPrimitiveType)?.apply { isAccessible = true }?.invoke(extra, count)
    }
}

/** Telefon açılınca ve uygulama güncellenince simgedeki sayıyı günceller, eski kalıcı bildirimi kaldırır. */
class UnreadReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val pending = goAsync()
        Thread { try { runCatching { Unread.update(c.applicationContext) } } finally { pending.finish() } }.start()
    }
}
