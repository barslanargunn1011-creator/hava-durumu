package com.barslan.video

import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Arka planda ses çalarken bildirim ve kilit ekranı kontrolleri (oynat, duraklat, ileri, geri).
 * Oturum, oynatıcı ekranında oluşturulup VideoHolder'a konur.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class VideoService : MediaSessionService() {
    private var added: MediaSession? = null

    override fun onGetSession(info: MediaSession.ControllerInfo): MediaSession? = VideoHolder.session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = VideoHolder.session
        if (s != null && s !== added) {
            added?.let { runCatching { removeSession(it) } }
            runCatching { addSession(s) }
            added = s
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        added?.let { runCatching { removeSession(it) } }
        added = null
        super.onDestroy()
    }
}
