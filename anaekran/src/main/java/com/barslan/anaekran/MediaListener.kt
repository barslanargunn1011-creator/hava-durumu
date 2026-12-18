// Matinee (github.com/Jarvis322/matinee, MIT, © 2026 Yiğit Can Polat) TvNotificationListener'ından uyarlandı. Lisans: anaekran/LICENSE-Matinee.txt
package com.barslan.anaekran

import android.content.ComponentName
import android.service.notification.NotificationListenerService

/**
 * Medya oturumlarını izler ve "İzlemeye devam et" için son içerikleri kaydeder.
 * Diğer bildirimler okunmaz.
 */
class MediaListener : NotificationListenerService() {

    private var recorder: MediaHistoryRecorder? = null

    override fun onListenerConnected() {
        recorder?.stop()
        recorder = MediaHistoryRecorder(this, ComponentName(this, MediaListener::class.java)).also { it.start() }
    }

    override fun onListenerDisconnected() {
        recorder?.stop()
        recorder = null
    }

    override fun onDestroy() {
        recorder?.stop()
        recorder = null
        super.onDestroy()
    }
}
