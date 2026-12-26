package com.barslan.ada

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Tüm bildirimleri ve oynayan medyayı dinler, sonucu kameradaki sıvı cam adada gösterir.
 * Öncelik: arama (bitene kadar) > bildirim (5,5 sn) > sürmekte olan işlem (ilerleme çubuklu) > oynayan müzik/video.
 * Kısa sürede gelen bildirimler "+N" ile gruplanır. Ayarlarda kapatılan uygulamalar hiç gösterilmez.
 */
class IslandListener : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private val island by lazy { 
        IslandOverlay(this).also {
            it.onControl = { a -> control(a) }
            it.onSeek = { ms -> runCatching { mediaController?.transportControls?.seekTo(ms) } }
            it.onDismiss = {
                handler.removeCallbacks(expire)
                expire.run()
            }
        }
    }
    private var msm: MediaSessionManager? = null
    private val sessions = mutableListOf<Pair<MediaController, MediaController.Callback>>()
    private var mediaController: MediaController? = null
    private val calls = LinkedHashMap<String, Show>()
    private val ongoing = LinkedHashMap<String, Show>()
    private var transient: Show? = null
    private var transientN = 0
    private var transientLoud = false
    private var media: Show? = null
    /** Bildirimlerin son gösterilen içeriği: aynısı ya da sessiz güncellemesi kartı yeniden açmasın. */
    private val shown = HashMap<String, String>()
    private var openId: String? = null
    private var pausedAt = 0L
    private var art: Pair<String, Bitmap?> = "" to null

    private val expire = Runnable {
        transient = null
        transientN = 0
        render()
    }
    private val dropPaused = Runnable { refreshMedia() }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bindSessions(list.orEmpty())
    }

    override fun onListenerConnected() {
        live = this
        val m = getSystemService(MediaSessionManager::class.java)
        msm = m
        val who = ComponentName(this, IslandListener::class.java)
        runCatching {
            m.addOnActiveSessionsChangedListener(sessionsListener, who)
            bindSessions(m.getActiveSessions(who))
        }
    }

    override fun onListenerDisconnected() {
        live = null
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessionsListener) }
        handler.removeCallbacks(expire)
        calls.clear()
        ongoing.clear()
        transient = null
        transientN = 0
        shown.clear()
        bindSessions(emptyList())
    }

    /** Yatayda (video, oyun) ada gizlenir, dikeye dönünce geri gelir. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        render()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!AdaPrefs.on(this) || sbn.packageName == packageName) return
        // Android'in "Ada diğer uygulamaların üzerinde gösteriliyor" uyarısı adada görünmesin
        if (sbn.packageName == "android" && sbn.notification?.channelId.orEmpty().contains("AlertWindow")) return
        // Uygulama listesi ayarlarda görünsün diye her bildirim gönderen uygulama kaydedilir
        AdaPrefs.markSeen(this, sbn.packageName)
        if (!AdaPrefs.allowed(this, sbn.packageName)) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val name = title.ifBlank { appName(sbn.packageName) }
        val tap = { open(n.contentIntent, sbn) }
        val timer = if (ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) && n.`when` > 0) n.`when` else null
        val down = ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)

        if (n.category == Notification.CATEGORY_CALL) {
            if (AdaPrefs.calls(this)) {
                val first = sbn.key !in calls
                calls[sbn.key] = Show(
                    sbn.key, sbn.packageName, name, text.ifBlank { "Arama" }, call = true,
                    image = largeIcon(n), timer = timer, acts = callActs(n, ex), tap = tap
                )
                if (first) openId = sbn.key
                render()
            }
            return
        }

        // İlerlemeli bildirim (indirme, yükleme): hapta ilerleme çubuğu olarak kalır, her güncellemede bildirim patlamaz.
        val max = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val cur = ex.getInt(Notification.EXTRA_PROGRESS, 0)
        val indet = ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        if (max > 0 || indet) {
            val frac: Float = if (indet) -1f else (cur.toFloat() / max).coerceIn(0f, 1f)
            if (frac >= 1f) {
                ongoing.remove(sbn.key)
            } else if (AdaPrefs.notifications(this)) {
                ongoing[sbn.key] = Show(sbn.key, sbn.packageName, name, text, progress = frac, acts = acts(n), tap = tap)
            }
            render()
            return
        }
        // Sayaçlı bildirim (zamanlayıcı, kronometre): hapta canlı süre olarak kalır.
        if (timer != null) {
            if (AdaPrefs.notifications(this)) {
                ongoing[sbn.key] = Show(
                    sbn.key, sbn.packageName, name, text, timer = timer, countDown = down, acts = acts(n), tap = tap
                )
            }
            render()
            return
        }
        // Bitti ya da ilerleme bilgisi kalktı: işlem adasından çıkar, normal bildirim olarak devam eder.
        if (ongoing.remove(sbn.key) != null) render()

        // Müzik bildirimlerini medya oturumu zaten gösteriyor; burada tekrar etmesin.
        if (n.category == Notification.CATEGORY_TRANSPORT) return
        if (!AdaPrefs.notifications(this)) return

        val quiet = Notification.FLAG_ONLY_ALERT_ONCE or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE
        val before = shown.put(sbn.key, "$title|$text")
        if (before == "$title|$text" || (before != null && (n.flags and quiet) != 0)) return

        // Sessiz bildirim kart açmaz, yalnızca hapta görünür; Rahatsız Etme'nin susturduğu hiç gösterilmez.
        val rank = Ranking()
        val ranked = runCatching { currentRanking.getRanking(sbn.key, rank) }.getOrDefault(false)
        if (ranked && !rank.matchesInterruptionFilter()) return
        val loud = !ranked || rank.importance >= NotificationManager.IMPORTANCE_DEFAULT

        // Açık duran bir mesaj kartının yerine sessiz bildirim geçmesin
        if (!loud && transient != null && transientLoud) return
        transientLoud = loud

        // Kısa sürede gelenler gruplanır: "+N" ile gösterilir.
        transientN = if (transient != null) transientN + 1 else 1
        transient = Show(
            sbn.key, sbn.packageName, name, text, more = transientN - 1, image = largeIcon(n),
            brief = true, acts = acts(n), tap = tap
        )
        if (loud) openId = sbn.key
        handler.removeCallbacks(expire)
        handler.postDelayed(expire, 5500L)
        render()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        shown.remove(sbn.key)
        // Başka yerden okundu ya da silindi: kart da kapansın
        if (transient?.id == sbn.key) {
            handler.removeCallbacks(expire)
            expire.run()
        }
        val removed = calls.remove(sbn.key) != null || ongoing.remove(sbn.key) != null
        if (removed) render()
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

    private fun state(m: MediaController) = m.playbackState?.state ?: PlaybackState.STATE_NONE

    private fun active(m: MediaController) = state(m) in ACTIVE

    /** Oynayan ilk medya oturumunu seçer; duraklatılan 15 saniye daha kalır ki adadan devam ettirilebilsin. */
    private fun refreshMedia() {
        handler.removeCallbacks(dropPaused)
        val list = sessions.map { it.first }.filter { AdaPrefs.allowed(this, it.packageName) }
        var pick = list.firstOrNull { active(it) }
        val playing = pick != null
        if (playing) {
            pausedAt = 0L
        } else {
            val last = list.firstOrNull { it.sessionToken == mediaController?.sessionToken && state(it) == PlaybackState.STATE_PAUSED }
            if (last != null) {
                if (pausedAt == 0L) pausedAt = SystemClock.elapsedRealtime()
                val left = 15000L - (SystemClock.elapsedRealtime() - pausedAt)
                if (left > 0) {
                    pick = last
                    handler.postDelayed(dropPaused, left)
                }
            }
        }
        if (pick != null) mediaController = pick
        val now = pick
        media = if (now == null || !AdaPrefs.music(this)) {
            null
        } else {
            val m = now.metadata
            val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            val artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            Show(
                "media:" + now.packageName, now.packageName, title.ifBlank { appName(now.packageName) }, artist,
                media = true, playing = playing, image = cover(m, title + artist),
                duration = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
                position = { position(now) },
                tap = {
                    val go = now.sessionActivity
                    if (go != null) go.fire(this)
                    else packageManager.getLaunchIntentForPackage(now.packageName)?.let { i -> runCatching { startActivity(i) } }
                }
            )
        }
        render()
    }

    private fun position(m: MediaController): Long {
        val s = m.playbackState ?: return 0L
        if (s.state != PlaybackState.STATE_PLAYING || s.lastPositionUpdateTime <= 0) return s.position
        return s.position + ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong()
    }

    /** Albüm kapağı; şarkı değişmedikçe yeniden hazırlanmaz. */
    private fun cover(m: MediaMetadata?, key: String): Bitmap? {
        if (art.first == key && art.second != null) return art.second
        val b = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        art = key to b?.let { runCatching { Glass.square(it, 256) }.getOrNull() }
        return art.second
    }

    /** Kişi fotoğrafı ya da bildirimin kendi büyük görseli. */
    private fun largeIcon(n: Notification): Bitmap? = runCatching {
        n.getLargeIcon()?.loadDrawable(this)?.let { Glass.bitmap(it, 192) }
    }.getOrNull()

    /** Bildirimin düğmeleri (en çok iki); yazı isteyenler (yanıtla) adada açılamadığı için atlanır. */
    private fun acts(n: Notification): List<Act> = n.actions.orEmpty()
        .filter { it.actionIntent != null && it.remoteInputs.isNullOrEmpty() && !it.title.isNullOrBlank() }
        .take(2)
        .map { a -> Act(a.title.toString()) { a.actionIntent.fire(this) } }

    /** Arama düğmeleri: Android 12+ bildirimlerinde yanıtla/reddet/kapat, eskilerde bildirimin kendi düğmeleri. */
    private fun callActs(n: Notification, ex: Bundle): List<Act> {
        fun act(key: String, label: String, color: Int): Act? {
            @Suppress("DEPRECATION")
            val p = ex.getParcelable<PendingIntent>(key) ?: return null
            return Act(label, color) { p.fire(this) }
        }
        val own = listOfNotNull(
            act("android.declineIntent", "Reddet", IslandOverlay.RED),
            act("android.hangUpIntent", "Kapat", IslandOverlay.RED),
            act("android.answerIntent", "Yanıtla", IslandOverlay.GREEN),
        )
        return own.ifEmpty { acts(n) }
    }

    private fun open(p: PendingIntent?, sbn: StatusBarNotification) {
        p?.fire(this)
        if ((sbn.notification.flags and Notification.FLAG_AUTO_CANCEL) != 0) runCatching { cancelNotification(sbn.key) }
    }

    /** Kartın düğmeleri: önceki, oynat/duraklat, sonraki. */
    private fun control(action: String) {
        val m = mediaController ?: return
        val tc = m.transportControls ?: return
        runCatching {
            when (action) {
                "prev" -> tc.skipToPrevious()
                "next" -> tc.skipToNext()
                else -> if (active(m)) tc.pause() else tc.play()
            }
        }
    }

    fun render() {
        if (!AdaPrefs.on(this) || Demo.running) {
            island.hide()
            return
        }
        val top = calls.values.firstOrNull() ?: transient ?: ongoing.values.lastOrNull() ?: media
        if (top == null) {
            island.hide()
            return
        }
        val open = openId == top.id
        if (open) openId = null
        island.show(top, open)
    }

    private fun appName(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    companion object {
        /** Çalışan dinleyici: "Dene" sırasında gerçek ada gizlensin diye. */
        var live: IslandListener? = null
        private val ACTIVE = setOf(
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS
        )
    }
}
