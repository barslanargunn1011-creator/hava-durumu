package com.barslan.tv

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class TvNotification(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val clearable: Boolean,
    val intent: PendingIntent?,
)

/**
 * Bildirim erişimi verilince: bildirimler paneli için aktif bildirimleri tutar ve
 * "İzlemeye devam et" için medya oturumlarını kaydeder.
 */
class TvListener : NotificationListenerService() {

    private var recorder: MediaHistoryRecorder? = null

    override fun onListenerConnected() {
        instance = this
        recorder?.stop()
        recorder = MediaHistoryRecorder(this, ComponentName(this, TvListener::class.java)).also { it.start() }
        refresh()
    }

    override fun onListenerDisconnected() {
        recorder?.stop()
        recorder = null
        instance = null
        _items.value = emptyList()
    }

    override fun onDestroy() {
        recorder?.stop()
        recorder = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val list = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val pm = packageManager
        _items.value = list.filter { it.packageName != packageName && it.packageName != "android" && !it.notification.isGroupSummary() }
            .mapNotNull { sbn ->
                val e = sbn.notification.extras
                val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                if (title.isBlank() && text.isBlank()) return@mapNotNull null
                val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }
                    .getOrDefault(sbn.packageName)
                TvNotification(sbn.key, sbn.packageName, app, title, text, sbn.postTime, sbn.isClearable, sbn.notification.contentIntent)
            }
            .sortedByDescending { it.time }
    }

    private fun Notification.isGroupSummary() = (flags and Notification.FLAG_GROUP_SUMMARY) != 0

    companion object {
        @Volatile
        var instance: TvListener? = null
            private set

        private val _items = MutableStateFlow<List<TvNotification>>(emptyList())
        val items: StateFlow<List<TvNotification>> = _items

        fun enabled(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        fun dismiss(n: TvNotification) {
            runCatching { instance?.cancelNotification(n.key) }
        }

        fun dismissAll() {
            runCatching { instance?.cancelAllNotifications() }
        }

        /** TV'de bildirim erişimi ekranı yoksa bilgisayardan verilecek komut. */
        fun adbCommand(ctx: Context) =
            "adb shell cmd notification allow_listener ${ctx.packageName}/${TvListener::class.java.name}"
    }
}
