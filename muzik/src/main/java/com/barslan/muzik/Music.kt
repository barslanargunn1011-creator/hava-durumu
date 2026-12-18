package com.barslan.muzik

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class Song(val uri: Uri, val title: String, val artist: String, val album: String, val duration: Long, val albumId: Long = 0, val added: Long = 0)

fun loadSongs(context: Context): List<Song> {
    val list = mutableListOf<Song>()
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        arrayOf("_id", "title", "artist", "album", "duration", "_display_name", "album_id", "date_added"),
        "is_music != 0 OR _display_name LIKE '%.mp3'", null, "title COLLATE NOCASE"
    )?.use { c ->
        while (c.moveToNext()) {
            val artist = c.getString(2).orEmpty().let { if (it == "<unknown>") "" else it }
            list.add(Song(
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0)),
                c.getString(1)?.takeIf { it.isNotBlank() } ?: c.getString(5).orEmpty(),
                artist, c.getString(3).orEmpty().let { if (it == "<unknown>") "" else it }, c.getLong(4), c.getLong(6), c.getLong(7)
            ))
        }
    }
    return list
}

/** Çalma durumu; ekran ve servis aynı süreçte olduğu için ortak tutulur. */
object Player {
    var queue by mutableStateOf<List<Song>>(emptyList())
    var index by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var position by mutableIntStateOf(0)
    var duration by mutableIntStateOf(0)
    var shuffle by mutableStateOf(false)
    var repeat by mutableIntStateOf(0) // 0 kapalı, 1 tümü, 2 tek şarkı
    val current get() = queue.getOrNull(index)
    /** Oynatma hızı (0.5x-2x) ve uyku zamanlayıcısı (dakika, 0 kapalı). */
    var speed by mutableFloatStateOf(1f)
    var sleepMin by mutableIntStateOf(0)

    fun setSpeed(context: Context, s: Float) { speed = s; send(context, MusicService.SPEED, (s * 100).toInt()) }

    fun setSleep(context: Context, min: Int) { sleepMin = min; send(context, MusicService.SLEEP, min) }

    fun shufflePlay(context: Context, songs: List<Song>) {
        if (songs.isEmpty()) return
        shuffle = true; play(context, songs.shuffled(), 0)
    }

    fun play(context: Context, songs: List<Song>, start: Int) {
        queue = songs
        index = start
        send(context, MusicService.PLAY)
    }

    fun send(context: Context, action: String, value: Int = 0) {
        val i = Intent(context, MusicService::class.java).setAction(action).putExtra("v", value)
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
    }
}

class MusicService : Service() {
    companion object {
        const val PLAY = "play"; const val TOGGLE = "toggle"; const val NEXT = "next"
        const val PREV = "prev"; const val SEEK = "seek"; const val STOP = "stop"
        const val SPEED = "speed"; const val SLEEP = "sleep"; const val EQ = "eq"
    }

    private var player: MediaPlayer? = null
    private var eq: android.media.audiofx.Equalizer? = null
    private lateinit var session: MediaSession
    private val ticker = android.os.Handler(android.os.Looper.getMainLooper())
    private var beat = 0
    private val tick = object : Runnable {
        override fun run() {
            player?.let { if (it.isPlaying) { Player.position = it.currentPosition; if (++beat % 10 == 0) drawMusicWidgets(this@MusicService) } }
            ticker.postDelayed(this, 500)
        }
    }

    // Duraklatılmış oynatıcı bir süre sonra kapanır; böylece bildirim ve kilit ekranı kartı sonsuza kadar kalmaz.
    private val idleStop = Runnable { if (!Player.playing) stopAll() }

    // Uyku zamanlayıcısı dolunca çalmayı durdurur; oynatıcı yoksa dokunmaz (yeniden başlatmasın).
    private val sleepStop = Runnable {
        Player.sleepMin = 0
        if (player != null && Player.playing) toggle(false)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // Uygulama son kullanılanlardan kaydırılınca, çalmıyorsa her şeyi kapat.
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!Player.playing) stopAll()
        super.onTaskRemoved(rootIntent)
    }

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "muzik").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = toggle(true)
                override fun onPause() = toggle(false)
                override fun onSkipToNext() = move(1)
                override fun onSkipToPrevious() = move(-1)
                override fun onSeekTo(pos: Long) { player?.seekTo(pos.toInt()); Player.position = pos.toInt(); update() }
                override fun onStop() = stopAll()
            })
            isActive = true
        }
        ticker.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android 8+ servisin hemen ön plana geçmesini ister
        showNotification()
        // Çalınacak şarkı yoksa (ör. uygulama kapanıp yeniden açıldıysa) boş bildirim bırakma.
        if (intent?.action != PLAY && Player.current == null) { stopAll(); return START_NOT_STICKY }
        when (intent?.action) {
            PLAY -> start()
            TOGGLE -> toggle(!Player.playing)
            NEXT -> move(1)
            PREV -> move(-1)
            SEEK -> { player?.seekTo(intent.getIntExtra("v", 0)); Player.position = intent.getIntExtra("v", 0); update() }
            STOP -> stopAll()
            SPEED -> setSpeed(intent.getIntExtra("v", 100) / 100f)
            SLEEP -> setSleep(intent.getIntExtra("v", 0))
            EQ -> eq?.let { applyBands(it) }
        }
        return START_NOT_STICKY
    }

    private fun start() {
        val song = Player.current ?: return stopAll()
        player?.release()
        eq?.release(); eq = null
        Player.position = 0
        Library.played(this, song)
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            runCatching { setDataSource(this@MusicService, song.uri) }.onFailure { Player.playing = false; return }
            setOnPreparedListener {
                runCatching { it.playbackParams = android.media.PlaybackParams().setSpeed(Player.speed) }
                applyEq(it.audioSessionId)
                it.start(); Player.playing = true; Player.duration = it.duration; update()
            }
            setOnCompletionListener {
                when {
                    Player.repeat == 2 -> start()
                    Player.index < Player.queue.lastIndex || Player.repeat == 1 -> move(1)
                    else -> { Player.playing = false; update() }
                }
            }
            setOnErrorListener { _, _, _ -> Player.playing = false; update(); true }
            prepareAsync()
        }
        update()
    }

    private fun setSpeed(s: Float) {
        val p = player ?: return
        runCatching {
            val was = p.isPlaying
            p.playbackParams = android.media.PlaybackParams().setSpeed(s)
            if (!was) p.pause()
        }
    }

    private fun setSleep(min: Int) {
        ticker.removeCallbacks(sleepStop)
        Player.sleepMin = min
        if (min > 0) ticker.postDelayed(sleepStop, min * 60_000L)
    }

    // Ekolayzır: oynatıcının ses oturumuna bağlanır; bant ayarları Eq'ten okunur
    private fun applyEq(session: Int) {
        runCatching {
            eq?.release()
            eq = android.media.audiofx.Equalizer(0, session).also { it.enabled = true; applyBands(it) }
        }
    }

    private fun applyBands(e: android.media.audiofx.Equalizer) {
        val saved = Eq.load(this)
        val range = e.bandLevelRange
        for (b in 0 until minOf(e.numberOfBands.toInt(), Eq.BANDS)) {
            runCatching { e.setBandLevel(b.toShort(), saved[b].coerceIn(range[0].toInt(), range[1].toInt()).toShort()) }
        }
    }

    private fun toggle(on: Boolean) {
        val p = player ?: return start()
        if (on) p.start() else p.pause()
        Player.playing = on
        update()
    }

    private fun move(step: Int) {
        if (Player.queue.isEmpty()) return
        // Önceki: 3 saniyeden fazla çaldıysa şarkının başına döner
        if (step < 0 && (player?.currentPosition ?: 0) > 3000) { player?.seekTo(0); Player.position = 0; update(); return }
        Player.index = (Player.index + step).mod(Player.queue.size)
        start()
    }

    private fun stopAll() {
        player?.release(); player = null
        eq?.release(); eq = null
        Player.playing = false
        ticker.removeCallbacks(idleStop)
        ticker.removeCallbacks(sleepStop)
        Player.sleepMin = 0
        session.isActive = false
        drawMusicWidgets(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(7)
        stopSelf()
    }

    private fun update() {
        val song = Player.current
        session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, song?.title.orEmpty())
            .putString(MediaMetadata.METADATA_KEY_ARTIST, song?.artist.orEmpty())
            .putLong(MediaMetadata.METADATA_KEY_DURATION, Player.duration.toLong()).build())
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP)
            .setState(if (Player.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, Player.position.toLong(), 1f).build())
        showNotification()
        drawMusicWidgets(this)
        ticker.removeCallbacks(idleStop)
        if (!Player.playing) ticker.postDelayed(idleStop, 10 * 60 * 1000L)
    }

    private fun action(icon: Int, title: String, what: String) = Notification.Action.Builder(
        android.graphics.drawable.Icon.createWithResource(this, icon), title,
        PendingIntent.getService(this, what.hashCode(), Intent(this, MusicService::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE)
    ).build()

    private fun showNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("music", "Müzik", NotificationManager.IMPORTANCE_LOW))
        val song = Player.current
        val n = Notification.Builder(this, "music")
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(song?.title ?: "Müzik")
            .setContentText(song?.artist.orEmpty())
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MusicActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setDeleteIntent(PendingIntent.getService(this, 9, Intent(this, MusicService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE))
            .addAction(action(R.drawable.ic_prev, "Önceki", PREV))
            .addAction(if (Player.playing) action(R.drawable.ic_pause, "Duraklat", TOGGLE) else action(R.drawable.ic_play, "Oynat", TOGGLE))
            .addAction(action(R.drawable.ic_next, "Sonraki", NEXT))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .setOngoing(Player.playing)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(7, n)
        if (!Player.playing) stopForeground(STOP_FOREGROUND_DETACH)
    }

    override fun onDestroy() {
        ticker.removeCallbacks(tick)
        ticker.removeCallbacks(idleStop)
        player?.release()
        session.isActive = false
        session.release()
        getSystemService(NotificationManager::class.java).cancel(7)
        super.onDestroy()
    }
}

/** Sevilen şarkılar ve son çalınanlar (telefonda saklanır). */
object Library {
    private fun prefs(c: Context) = c.getSharedPreferences("kitaplik", Context.MODE_PRIVATE)
    var version by mutableIntStateOf(0)
    fun liked(c: Context): Set<String> = prefs(c).getStringSet("liked", emptySet()).orEmpty()
    fun isLiked(c: Context, s: Song) = s.uri.toString() in liked(c)
    fun toggleLike(c: Context, s: Song) {
        val set = liked(c).toMutableSet(); val k = s.uri.toString()
        if (!set.remove(k)) set.add(k)
        prefs(c).edit().putStringSet("liked", set).apply(); version++
    }
    fun recent(c: Context): List<String> = prefs(c).getString("recent", "").orEmpty().split("\n").filter { it.isNotBlank() }
    fun played(c: Context, s: Song) {
        val list = (listOf(s.uri.toString()) + recent(c).filter { it != s.uri.toString() }).take(40)
        prefs(c).edit().putString("recent", list.joinToString("\n")).apply(); version++
    }
}

private val art = android.util.LruCache<String, android.graphics.Bitmap>(120)
private val noArt = HashSet<String>()

/** Şarkının ya da albümün kapak resmi (dosyanın içinden). */
fun cover(c: Context, s: Song, px: Int = 360): android.graphics.Bitmap? {
    val k = s.uri.toString() + px
    art.get(k)?.let { return it }
    if (k in noArt) return null
    val b = runCatching {
        if (Build.VERSION.SDK_INT >= 29) c.contentResolver.loadThumbnail(s.uri, android.util.Size(px, px), null)
        else android.media.MediaMetadataRetriever().run {
            setDataSource(c, s.uri); val bytes = embeddedPicture; release()
            bytes?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
        }
    }.getOrNull()
    if (b != null) art.put(k, b) else noArt.add(k)
    return b
}
