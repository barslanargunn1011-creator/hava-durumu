package com.barslan.spamengel

import android.app.Notification
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * iOS'taki "SMS filtre uzantısı"nın karşılığı.
 * Mesajlar uygulaması (varsayılan SMS uygulaması) her gelen mesajı buraya sorar:
 *   contentResolver.call("content://com.barslan.spamengel.filter", "classify", null, {sender, body, log})
 * Dönen paket: cat = NORMAL/SPAM/ISLEM/PROMOSYON, blocked = true/false, reason = açıklama
 */
class FilterProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val c = context ?: return null
        if (method != "classify") return null
        val sender = extras?.getString("sender").orEmpty()
        val body = extras?.getString("body").orEmpty()
        // Mesajlar rehberi kendisi kontrol eder; yine de burada da bakılır
        val v = Engine.classify(c, sender, body)
        val blocked = v.blocked(c)
        if (extras?.getBoolean("log") == true && blocked) {
            Store.addLog(c, LogEntry(System.currentTimeMillis(), sender, body, v.cat, v.reason, "Mesajlar"))
        }
        return Bundle().apply { putString("cat", v.cat.name); putBoolean("blocked", blocked); putString("reason", v.reason) }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}

/**
 * Başka bir SMS uygulaması (Xiaomi Mesajlar, Google Mesajlar, Samsung...) kullanılıyorsa:
 * gelen SMS bildirimini okur, spam ise bildirimi anında kaldırır ve Engellenenler'e yazar.
 * (Android, varsayılan olmayan uygulamanın SMS'i silmesine izin vermez; mesaj o uygulamada kalır ama sizi rahatsız etmez.)
 */
class SmsNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val c = applicationContext
        if (!Store.silenceOthers(c) || sbn.packageName !in SMS_APPS) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras ?: return
        var sender = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        var body = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        // Sohbet tarzı bildirimlerde son mesajı al
        @Suppress("DEPRECATION")
        val msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (!msgs.isNullOrEmpty()) {
            (msgs.last() as? Bundle)?.let { b ->
                b.getCharSequence("text")?.toString()?.let { body = it }
                b.getCharSequence("sender")?.toString()?.takeIf { it.isNotBlank() }?.let { sender = it }
            }
        }
        if (body.isBlank()) return
        val v = Engine.classify(c, sender, body)
        if (!v.blocked(c)) return
        runCatching { cancelNotification(sbn.key) }
        Store.addLog(c, LogEntry(System.currentTimeMillis(), sender, body, v.cat, v.reason, appName(sbn.packageName)))
    }

    private fun appName(pkg: String) = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    companion object {
        val SMS_APPS = setOf(
            "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging", "com.samsung.android.messaging",
            "com.oneplus.mms", "com.coloros.mms", "com.oplus.message", "com.huawei.message", "com.hihonor.mms", "com.motorola.messaging",
            "com.sonyericsson.conversations", "com.asus.message", "com.textra", "xyz.klinker.messenger", "org.fossify.messages",
            "com.simplemobiletools.smsmessenger", "com.truecaller", "com.moez.QKSMS", "dev.octoshrimpy.quik"
        )
    }
}
