package com.barslan.ada

import android.app.Notification
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Tüm bildirimleri ve oynayan medyayı dinler, sonucu çentikteki hapta gösterir.
 * Öncelik: arama (bitene kadar) > bildirim (4,5 sn) > oynayan müzik/video.
 */
class IslandListener : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private val island by lazy { IslandOverlay(this) }
    private var msm: MediaSessionManager? = null
    private val sessions = mutableListOf<Pair<MediaController, MediaController.Callback>>()
    private val calls = LinkedHashMap<String, Show>()
    private var transient: Show? = null
    private var media: Show? = null

    private val expire = Runnable {
        transient = null
        render()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bindSessions(list.orEmpty())
    }

    override fun onListenerConnected() {
        val m = getSystemService(MediaSessionManager::class.java)
        msm = m
        val who = ComponentName(this, IslandListener::class.java)
        runCatching {
            m.addOnActiveSessionsChangedListener(sessionsListener, who)
            bindSessions(m.getActiveSessions(who))
        }
    }

    override fun onListenerDisconnected() {
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessionsListener) }
        handler.removeCallbacks(expire)
        calls.clear()
        transient = null
        bindSessions(emptyList())
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!AdaPrefs.on(this) || sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        if (n.category == Notification.CATEGORY_CALL) {
            if (AdaPrefs.calls(this)) {
                calls[sbn.key] = Show(
                    sbn.packageName,
                    title.ifBlank { appName(sbn.packageName) },
                    text.ifBlank { "Arama" },
                    call = true
                )
                render()
            }
            return
        }
        // Müzik bildirimlerini medya oturumu zaten gösteriyor; burada tekrar etmesin.
        if (n.category == Notification.CATEGORY_TRANSPORT) return
        if (!AdaPrefs.notifications(this)) return

        transient = Show(sbn.packageName, title.ifBlank { appName(sbn.packageName) }, text)
        handler.removeCallbacks(expire)
        handler.postDelayed(expire, 4500L)
        render()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (calls.remove(sbn.key) != null) render()
    }

    private fun bindSessions(list: List<MediaController>) {
        sessions.forEach { (controller, cb) -> runCatching { controller.unregisterCallback(cb) } }
        sessions.clear()
        list.filter { it.packageName != packageName }.forEach { controller ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = refreshMedia()
                override fun onMetadataChanged(metadata: MediaMetadata?) = refreshMedia()
                override fun onSessionDestroyed() = refreshMedia()
            }
            runCatching { controller.registerCallback(cb, handler) }
            sessions.add(controller to cb)
        }
        refreshMedia()
    }

    /** Oynayan ilk medya oturumunu seçer; duraklatılmış ya da kapalıysa hap gizlenir. */
    private fun refreshMedia() {
        val playing = sessions.map { it.first }.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        media = if (playing == null || !AdaPrefs.music(this)) {
            null
        } else {
            val m = playing.metadata
            val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            val artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            Show(playing.packageName, title.ifBlank { appName(playing.packageName) }, artist)
        }
        render()
    }

    private fun render() {
        if (!AdaPrefs.on(this)) {
            island.hide()
            return
        }
        val top = calls.values.firstOrNull() ?: transient ?: media
        if (top == null) island.hide() else island.show(top)
    }

    private fun appName(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)
}
