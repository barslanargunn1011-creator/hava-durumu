package com.barslan.baslatici

import android.app.Notification
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Kilit ekranındaki bildirim kartları, simge rozetleri ve müzik kartı için. */
class NotifService : NotificationListenerService() {
    private var controller: MediaController? = null
    private var controllerPkg = ""

    private val mediaCb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = pushMedia()
        override fun onPlaybackStateChanged(state: PlaybackState?) = pushMedia()
        override fun onSessionDestroyed() {
            controller = null
            Bus.media.value = null
        }
    }

    override fun onListenerConnected() {
        Bus.listenerOn.value = true
        publish()
    }

    override fun onListenerDisconnected() {
        Bus.listenerOn.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = publish()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = publish()

    private fun publish() {
        val all = runCatching { activeNotifications }.getOrNull() ?: return
        var mediaToken: MediaSession.Token? = null
        var mediaPkg = ""
        for (sbn in all) {
            val e = sbn.notification.extras ?: continue
            val token: MediaSession.Token? = if (Build.VERSION.SDK_INT >= 33) {
                e.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            } else {
                @Suppress("DEPRECATION")
                e.getParcelable(Notification.EXTRA_MEDIA_SESSION)
            }
            if (token != null) {
                mediaToken = token
                mediaPkg = sbn.packageName
                break
            }
        }
        setMedia(mediaToken, mediaPkg)

        Bus.notifs.value = all
            .filter {
                !it.isOngoing && it.packageName != packageName &&
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
            }
            .sortedByDescending { it.postTime }
            .mapNotNull { sbn ->
                val e = sbn.notification.extras
                val title = e?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = (e?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e?.getCharSequence(Notification.EXTRA_TEXT))
                    ?.toString().orEmpty()
                if (title.isBlank() && text.isBlank()) null
                else Notif(sbn.key, sbn.packageName, Apps.labelFor(this, sbn.packageName), title, text, sbn.postTime, sbn.notification.contentIntent, sbn.notification.number.coerceAtLeast(1))
            }
    }

    private fun setMedia(token: MediaSession.Token?, pkg: String) {
        if (token == null) {
            controller?.unregisterCallback(mediaCb)
            controller = null
            Bus.media.value = null
            return
        }
        if (controller?.sessionToken == token) {
            pushMedia()
            return
        }
        controller?.unregisterCallback(mediaCb)
        controller = runCatching { MediaController(this, token) }.getOrNull()
        controllerPkg = pkg
        controller?.registerCallback(mediaCb)
        pushMedia()
    }

    private fun pushMedia() {
        val c = controller ?: run { Bus.media.value = null; return }
        val md = c.metadata
        val art: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        Bus.media.value = Media(
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            art = art,
            playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            pkg = controllerPkg,
            controller = c
        )
    }

    fun dismiss(key: String) = runCatching { cancelNotification(key) }
}
