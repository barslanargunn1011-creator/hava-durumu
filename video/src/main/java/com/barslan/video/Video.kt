package com.barslan.video

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.core.content.ContextCompat
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val SOFT = Color(0xFFB9BCC8)
private val TNUM = TextStyle(fontFeatureSettings = "tnum")
private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
/** Uyku zamanlayıcısı seçenekleri: etiket ve dakika (-1 = video bitince, 0 = kapalı). */
private val SLEEP_OPTIONS = listOf("Kapalı" to 0, "15 dakika" to 15, "30 dakika" to 30, "45 dakika" to 45, "60 dakika" to 60, "Video bitince" to -1)

/** Medya öğesi; srt verilirse SubRip altyazı olarak eklenir (Türkçe etiketli, varsayılan). */
@UnstableApi
private fun mediaItem(uri: Uri, srt: Uri?, title: String? = null): MediaItem {
    val b = MediaItem.Builder().setUri(uri)
    if (title != null) b.setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
    if (srt != null) b.setSubtitleConfigurations(listOf(
        MediaItem.SubtitleConfiguration.Builder(srt)
            .setMimeType(MimeTypes.APPLICATION_SUBRIP)
            .setLanguage("tr")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    ))
    return b.build()
}

private fun time(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private fun speedText(f: Float) = (if (f % 1f == 0f) f.toInt().toString() else f.toString().replace('.', ',')) + "x"

/** Kayan pencere (resim içinde resim) durumu; etkinlik ile oynatıcı arasında paylaşılır. */
object Pip {
    var active by mutableStateOf(false)
    var playing = false
    var aspect = Rational(16, 9)

    private fun params(): PictureInPictureParams {
        val v = aspect.toFloat()
        val r = when { v > 2.39f -> Rational(239, 100); v < 1f / 2.39f -> Rational(100, 239); else -> aspect }
        return PictureInPictureParams.Builder().setAspectRatio(r).apply {
            if (android.os.Build.VERSION.SDK_INT >= 31) { setAutoEnterEnabled(playing); setSeamlessResizeEnabled(true) }
        }.build()
    }

    fun update(a: Activity?) { runCatching { a?.setPictureInPictureParams(params()) } }
    fun enter(a: Activity?) { runCatching { a?.enterPictureInPictureMode(params()) } }
}

/** Video bitince sıradakine geç (ayar). */
fun autoNext(c: Context) = c.getSharedPreferences("ayar", Context.MODE_PRIVATE).getBoolean("autoNext", true)
fun setAutoNext(c: Context, v: Boolean) = c.getSharedPreferences("ayar", Context.MODE_PRIVATE).edit().putBoolean("autoNext", v).apply()
/** Uygulamadan çıkınca ses çalmaya devam etsin mi (bildirimden kontrol edilir). */
fun bgPlay(c: Context) = c.getSharedPreferences("ayar", Context.MODE_PRIVATE).getBoolean("bgPlay", true)
fun setBgPlay(c: Context, v: Boolean) = c.getSharedPreferences("ayar", Context.MODE_PRIVATE).edit().putBoolean("bgPlay", v).apply()

/** Etkin oynatıcının medya oturumu; VideoService bildirimi bu oturumdan gösterir. */
object VideoHolder {
    @Volatile var session: MediaSession? = null
}

// Kaldığın yerden devam: her videonun son konumu
fun positions(c: Context) = c.getSharedPreferences("konum", Context.MODE_PRIVATE)
private fun savePosition(c: Context, uri: Uri, pos: Long, dur: Long) {
    // Canlı yayın ya da süresi bilinmeyen akışta konum kaydedilmez
    if (dur <= 0L) return
    val e = positions(c).edit()
    if (pos < 5_000 || (dur > 0 && pos > dur - 5_000)) e.remove(uri.toString()) else e.putLong(uri.toString(), pos)
    e.apply()
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(item: Clip, onNext: (() -> Unit)? = null, nextName: String? = null, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val player = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(mediaItem(item.uri, null, item.name))
            val saved = positions(context).getLong(item.uri.toString(), 0L)
            if (saved > 0) seekTo(saved)
            prepare()
            playWhenReady = true
        }
    }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var failed by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var speed by remember { mutableIntStateOf(2) }
    var resize by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf<String?>(null) }
    var flash by remember { mutableStateOf<String?>(null) }
    var touch by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var landscape by remember { mutableStateOf(false) }

    // Uyku zamanlayıcısı: süre dolunca duraklatır; "video bitince" seçeneğinde ise son karede durur
    var sleepUntil by remember { mutableLongStateOf(0L) }
    var sleepAtEnd by remember { mutableStateOf(false) }
    // Ekolayzır: oynatıcının ses oturumuna bağlanır, cihaz desteklemezse null kalır
    val eqFx = remember(player) {
        runCatching { android.media.audiofx.Equalizer(0, player.audioSessionId).apply { setEnabled(true) } }.getOrNull()
    }
    DisposableEffect(eqFx) { onDispose { runCatching { eqFx?.release() } } }
    LaunchedEffect(sleepUntil) {
        if (sleepUntil > 0L) {
            while (System.currentTimeMillis() < sleepUntil) delay(1000)
            sleepUntil = 0L
            player.pause()
            flash = "Uyku zamanlayıcısı durdurdu"
            touch++
        }
    }

    // Harici altyazı (SubRip .srt). Seçilince medya, konumu koruyarak yeniden hazırlanır.
    var subtitle by remember(item.uri) { mutableStateOf<Uri?>(null) }
    var subtitleApplied by remember(item.uri) { mutableStateOf<Uri?>(null) }
    val pickSubtitle = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { subtitle = uri; flash = "Altyazı yüklendi"; touch++ }
    }
    LaunchedEffect(subtitle) {
        if (subtitle == subtitleApplied) return@LaunchedEffect
        val pos = player.currentPosition
        val wasPlaying = player.playWhenReady
        player.setMediaItem(mediaItem(item.uri, subtitle, item.name), false)
        player.seekTo(pos)
        player.prepare()
        player.playWhenReady = wasPlaying
        subtitleApplied = subtitle
    }

    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol) }
    var bright by remember {
        mutableFloatStateOf(activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f }
            ?: runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f).coerceIn(0.05f, 1f))
    }
    fun setVolume(f: Float) { volume = f.coerceIn(0f, 1f); runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * maxVol).roundToInt(), 0) } }
    fun setBright(f: Float) { bright = f.coerceIn(0.02f, 1f); activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = bright } } }
    fun toggle() {
        if (player.isPlaying) player.pause() else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0); player.play() }
        touch++
    }
    fun seek(delta: Long) {
        val d = player.duration
        val target = (player.currentPosition + delta).coerceAtLeast(0L).let { if (d > 0) it.coerceAtMost(d) else it }
        player.seekTo(target); position = target
        flash = if (delta > 0) "+${delta / 1000} sn" else "−${-delta / 1000} sn"; touch++
    }

    fun applySleep(minutes: Int) {
        sleepAtEnd = minutes < 0
        sleepUntil = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
        flash = when {
            minutes < 0 -> "Video bitince duracak"
            minutes > 0 -> "$minutes dk sonra duraklatılacak"
            else -> "Uyku zamanlayıcısı kapandı"
        }
        panel = null
        touch++
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying; Pip.playing = isPlaying; Pip.update(activity)
                // Ön plandayken (oynatma başlarken) bildirim servisini başlat; arka planda kalınca ses sürer
                if (isPlaying && bgPlay(context) && VideoHolder.session != null) {
                    runCatching { ContextCompat.startForegroundService(context, Intent(context, VideoService::class.java)) }
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (player.duration > 0) duration = player.duration
                if (state == Player.STATE_ENDED) {
                    controls = true
                    // Oynatma listesi: bitince aynı listedeki sıradaki video
                    if (sleepAtEnd) {
                        sleepAtEnd = false
                        flash = "Uyku zamanlayıcısı: video bitti"
                        touch++
                        return
                    }
                    if (onNext != null && autoNext(context)) { flash = "Sıradaki: ${nextName.orEmpty()}"; onNext() }
                }
            }
            override fun onPlayerError(error: PlaybackException) { failed = true }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) { Pip.aspect = Rational(videoSize.width, videoSize.height); Pip.update(activity) }
            }
        }
        player.addListener(listener)
        // Medya oturumu: kayan pencerede ve sistem medya kontrollerinde oynat/duraklat görünür
        val session = runCatching { MediaSession.Builder(context, player).setId("oynatici-" + System.nanoTime()).build() }.getOrNull()
        session?.let { VideoHolder.session = it }
        onDispose {
            savePosition(context, item.uri, player.currentPosition, player.duration)
            player.removeListener(listener)
            if (VideoHolder.session === session) VideoHolder.session = null
            runCatching { context.stopService(Intent(context, VideoService::class.java)) }
            session?.release()
            player.release()
            Pip.playing = false
            Pip.update(activity)
        }
    }

    // Uygulamadan çıkınca (kayan pencere değilse) duraklat ve konumu kaydet
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                // Arka plan çalma açıksa ses sürer (bildirimden durdurulur); değilse duraklat
                if (!(bgPlay(context) && player.isPlaying && VideoHolder.session != null)) player.pause()
                savePosition(context, item.uri, player.currentPosition, player.duration)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    // Tam ekran: sistem çubukları gizli, ekran kapanmaz
    DisposableEffect(Unit) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(player) {
        while (true) {
            if (!dragging) position = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0) duration = player.duration
            delay(200)
        }
    }
    // Kontroller oynatırken 3,5 sn sonra kendiliğinden gizlenir
    LaunchedEffect(controls, touch, playing, panel, dragging) {
        if (controls && playing && panel == null && !dragging) { delay(3500); controls = false }
    }
    LaunchedEffect(flash) { if (flash != null) { delay(900); flash = null } }

    BackHandler {
        if (locked) { controls = true; flash = "Önce kilidi aç"; touch++ } else onBack()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).also { v ->
                    v.useController = false
                    v.player = player
                    v.setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = {
                it.resizeMode = when (resize) {
                    1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        // Dokunma: tek dokunuş kontrolleri açar/kapatır, çift dokunuş 10 sn ileri/geri sarar
        Box(Modifier.fillMaxSize().pointerInput(locked) {
            detectTapGestures(
                onTap = { controls = !controls; panel = null; touch++ },
                onDoubleTap = { o -> if (!locked) seek(if (o.x > size.width / 2f) 10_000L else -10_000L) }
            )
        })

        if (!Pip.active) Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
            if (failed) Text("Bu video oynatılamıyor.", Modifier.align(Alignment.Center).glass().padding(horizontal = 20.dp, vertical = 12.dp), color = Color.White)
            flash?.let {
                Text(it, Modifier.align(Alignment.TopCenter).padding(top = 64.dp).glass(RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 8.dp),
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            if (locked) {
                AnimatedVisibility(controls, Modifier.align(Alignment.CenterStart), enter = fadeIn(), exit = fadeOut()) {
                    Round(54.dp, { locked = false; flash = "Kilit açıldı"; touch++ }) { LockIcon(Color.White, 24.dp, open = false) }
                }
            } else AnimatedVisibility(controls, Modifier.fillMaxSize(), enter = fadeIn(tween(160)), exit = fadeOut(tween(260))) {
                Box(Modifier.fillMaxSize()) {
                    // Üst: geri düğmesi ve başlık kapsülü
                    Row(Modifier.align(Alignment.TopStart).fillMaxWidth(0.8f), verticalAlignment = Alignment.CenterVertically) {
                        Round(46.dp, onBack) { BackIcon(Color.White, 22.dp) }
                        Column(Modifier.padding(start = 10.dp).glass(RoundedCornerShape(23.dp)).padding(horizontal = 16.dp, vertical = 6.dp)) {
                            Text(item.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (item.folder.isNotEmpty()) Text(item.folder, color = SOFT, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // Sağ kenar: tek elle ulaşılan sade hızlı ayarlar
                    Column(Modifier.align(Alignment.CenterEnd).verticalScroll(rememberScrollState()).glass(RoundedCornerShape(30.dp)).padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Side({ locked = true; controls = false; panel = null; flash = "Ekran kilitlendi" }) { LockIcon(it, 22.dp, open = true) }
                        Side({ resize = (resize + 1) % 3; flash = listOf("Sığdır", "Doldur", "Uzat")[resize]; touch++ }) { AspectIcon(it, 22.dp) }
                        Side({ speed = (speed + 1) % SPEEDS.size; player.setPlaybackSpeed(SPEEDS[speed]); flash = "Hız " + speedText(SPEEDS[speed]); touch++ }) {
                            Text(speedText(SPEEDS[speed]), color = it, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Side({ panel = if (panel == "ses") null else "ses"; touch++ }, panel == "ses") { VolumeIcon(it, 22.dp, volume == 0f) }
                        Side({ panel = if (panel == "isik") null else "isik"; touch++ }, panel == "isik") { SunIcon(it, 22.dp) }
                        Side({
                            landscape = !landscape
                            activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            touch++
                        }) { RotateIcon(it, 22.dp) }
                        // Altyazı: kapalıyken dokununca .srt seçilir, açıkken dokununca kapanır (değiştirmek için iki kez dokun)
                        Side({
                            if (subtitle == null) pickSubtitle.launch(arrayOf("*/*"))
                            else { subtitle = null; flash = "Altyazı kapatıldı" }
                            touch++
                        }, subtitle != null) { Text("CC", color = it, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Side({ Pip.enter(activity) }) { PipIcon(it, 22.dp) }
                        Side({ panel = if (panel == "daha") null else "daha"; touch++ }, panel == "daha" || sleepUntil > 0L || sleepAtEnd) {
                            Text("•••", color = it, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    when (panel) {
                        "ses" -> Level(volume, ::setVolume, Modifier.align(Alignment.CenterEnd).padding(end = 62.dp)) { VolumeIcon(Color.White, 20.dp, volume == 0f) }
                        "isik" -> Level(bright, ::setBright, Modifier.align(Alignment.CenterEnd).padding(end = 62.dp)) { SunIcon(Color.White, 20.dp) }
                        "daha" -> Column(Modifier.align(Alignment.CenterEnd).padding(end = 62.dp).glass(RoundedCornerShape(26.dp)).padding(8.dp)) {
                            MenuItem("Ekolayzır") { panel = "eq"; touch++ }
                            MenuItem("Uyku zamanlayıcısı") { panel = "uyku"; touch++ }
                        }
                        "eq" -> EqPanel(eqFx, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
                        "uyku" -> Column(Modifier.align(Alignment.CenterEnd).padding(end = 62.dp).glass(RoundedCornerShape(26.dp)).padding(8.dp)) {
                            val left = ((sleepUntil - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
                            Text(
                                when {
                                    sleepUntil > 0L -> "Açık: yaklaşık $left dk kaldı"
                                    sleepAtEnd -> "Video bitince duracak"
                                    else -> "Uyku zamanlayıcısı"
                                },
                                Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                            )
                            SLEEP_OPTIONS.forEach { (label, minutes) -> MenuItem(label) { applySleep(minutes) } }
                        }
                    }

                    // Orta: geri sar · oynat/duraklat · ileri sar
                    Row(Modifier.align(Alignment.Center).glass(RoundedCornerShape(46.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SeekButton(forward = false) { seek(-10_000L) }
                        Box(Modifier.size(68.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)).clickable { toggle() },
                            contentAlignment = Alignment.Center) {
                            if (playing) PauseIcon(Color.White, 30.dp) else PlayIcon(Color.White, 30.dp)
                        }
                        SeekButton(forward = true) { seek(10_000L) }
                    }

                    // Alt: süre ve ilerleme çubuğu kapsülü
                    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().glass(RoundedCornerShape(30.dp)).padding(horizontal = 18.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(time(position), color = Color.White, fontSize = 13.sp, style = TNUM)
                        Slider(
                            value = position.toFloat().coerceIn(0f, duration.coerceAtLeast(1L).toFloat()),
                            onValueChange = { dragging = true; position = it.toLong(); touch++ },
                            onValueChangeFinished = { player.seekTo(position); dragging = false },
                            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f))
                        )
                        Text("−" + time(duration - position), color = SOFT, fontSize = 13.sp, style = TNUM)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(label: String, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun Round(size: Dp, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.size(size).glass(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { icon() }
}

@Composable
private fun Side(onClick: () -> Unit, active: Boolean = false, icon: @Composable (Color) -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(if (active) Color.White.copy(alpha = 0.9f) else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { icon(if (active) Color(0xFF181A20) else Color.White) }
}

@Composable
private fun SeekButton(forward: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { scaleX = if (forward) 1f else -1f }) { SeekArc(Color.White, 34.dp) }
        Text("10", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/** Dikey cam seviye çubuğu (ses ya da parlaklık): sürükle ya da dokun. */
@Composable
private fun Level(value: Float, onChange: (Float) -> Unit, modifier: Modifier, icon: @Composable () -> Unit) {
    Column(modifier.glass(RoundedCornerShape(26.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${(value * 100).roundToInt()}", color = Color.White, fontSize = 12.sp, style = TNUM)
        Box(
            Modifier.padding(vertical = 8.dp).width(38.dp).height(170.dp).clip(RoundedCornerShape(19.dp)).background(Color.White.copy(alpha = 0.14f))
                .pointerInput(Unit) { detectTapGestures { o -> onChange(1f - o.y / size.height) } }
                .pointerInput(Unit) { detectVerticalDragGestures { change, _ -> change.consume(); onChange(1f - change.position.y / size.height) } }
        ) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(value.coerceIn(0f, 1f)).background(Color.White.copy(alpha = 0.88f)))
        }
        icon()
    }
}
