package com.barslan.tv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Ekranda gösterilen fotoğraf ve videolar. */
object Show {
    val files = MutableStateFlow<List<File>>(emptyList())
    /** Her yeni gösterimde artar; ekran [start]'tan başlar. */
    val round = MutableStateFlow(0)
    @Volatile var start = 0
    @Volatile var playing = true
    @Volatile private var group = ""

    /** Gelen dosyayı ekler. Yeni bir gönderimse true döner: ekran açılmalı. Kullanıcı kapattıysa aynı gönderim yeniden açmaz. */
    @Synchronized
    fun add(file: File, id: String): Boolean {
        if (id == group) { files.value += file; return false }
        group = id
        files.value = listOf(file)
        start = 0
        playing = true
        round.value++
        return true
    }

    @Synchronized
    fun browse(list: List<File>, at: Int) {
        group = ""
        files.value = list
        start = at
        playing = false
        round.value++
    }
}

/** Tam ekran fotoğraf/video: ◀ ▶ gez (videoda 10 sn sar), OK durdur/başlat, Geri kapat. */
class ViewerActivity : ComponentActivity() {
    private var index by mutableIntStateOf(0)
    private var playing by mutableStateOf(true)
    private var hintAt by mutableLongStateOf(0L)
    private var video: VideoView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Inbox.get(this).clearPrompt()
        if (Show.files.value.isEmpty()) return finish()
        setContent {
            val list by Show.files.collectAsState()
            val round by Show.round.collectAsState()
            LaunchedEffect(round) { index = Show.start; playing = Show.playing; hintAt = System.currentTimeMillis() }
            val file = list.getOrNull(index.coerceIn(0, (list.size - 1).coerceAtLeast(0)))
            TvTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Crossfade(file, animationSpec = tween(600), label = "foto") { f ->
                        if (f != null) {
                            if (Inbox.mimeOf(f.name).startsWith("video/")) Video(f, f == file) else Photo(f)
                        }
                    }
                    if (file != null) Caption(file, list.size)
                }
                // Sırada bekleyen yoksa ekran kapanabilsin.
                LaunchedEffect(list.size, playing, file) {
                    val moving = list.size > 1 && playing || file != null && Inbox.mimeOf(file.name).startsWith("video/")
                    if (moving) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    if (playing && list.size > 1 && file != null && !Inbox.mimeOf(file.name).startsWith("video/")) { delay(6000); move(1) }
                }
            }
        }
    }

    private fun move(by: Int) {
        val n = Show.files.value.size
        if (n > 0) index = Math.floorMod(index + by, n)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val ours = code in intArrayOf(
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        )
        if (!ours) return super.dispatchKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN) return true
        hintAt = System.currentTimeMillis()
        val v = video
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (v != null) v.seekTo((v.currentPosition - 10_000).coerceAtLeast(0)) else move(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (v != null) v.seekTo((v.currentPosition + 10_000).coerceAtMost(v.duration.coerceAtLeast(0))) else move(1)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> move(-1)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT -> move(1)
            else -> if (event.repeatCount == 0) {
                if (v != null) { if (v.isPlaying) v.pause() else v.start() } else playing = !playing
            }
        }
        return true
    }

    @Composable
    private fun Photo(f: File) {
        val bmp by produceState<Result<Bitmap>?>(null, f) { value = withContext(Dispatchers.IO) { runCatching { decode(f) } } }
        val b = bmp
        if (b?.isFailure == true) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("${f.name} açılamadı", fontSize = 20.sp, color = Dim) }
        b?.getOrNull()?.let { Image(it.asImageBitmap(), f.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }

    @Composable
    private fun Video(f: File, current: Boolean) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        isFocusable = false
                        setVideoPath(f.path)
                        setOnPreparedListener { start() }
                        setOnCompletionListener { if (Show.files.value.size > 1) move(1) else finish() }
                        // TV'nin çözemediği biçimde başka oynatıcı denenir.
                        setOnErrorListener { _, _, _ -> video = null; Inbox.get(ctx).open(f); finish(); true }
                    }
                },
                update = { if (current) video = it },
                onRelease = { if (video === it) video = null; it.stopPlayback() },
            )
        }
    }

    @Composable
    private fun Caption(f: File, count: Int) {
        var visible by androidx.compose.runtime.remember { mutableStateOf(true) }
        LaunchedEffect(hintAt) { visible = true; delay(HINT_MS); visible = false }
        if (!visible) return
        Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.BottomStart) {
            val isVideo = Inbox.mimeOf(f.name).startsWith("video/")
            Text(
                (if (count > 1) "${index + 1} / $count   ·   " else "") +
                    (if (isVideo) "OK durdur/başlat   ◀ ▶ 10 sn sar" + (if (count > 1) "   ▲ ▼ geç" else "")
                    else if (count > 1) (if (playing) "OK durdur" else "OK gösteriyi başlat") + "   ◀ ▶ gez" else f.name) + "   ·   Geri kapat",
                fontSize = 16.sp, color = Color.White,
                modifier = Modifier.background(Color(0x99000000), RoundedCornerShape(16.dp)).padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }

    /** Ekrana yetecek boyutta açar (büyük fotoğraf TV'nin belleğini doldurmasın), yönünü düzeltir. */
    private fun decode(f: File): Bitmap {
        fun sample(w: Int, h: Int): Int { var s = 1; while (w / (s * 2) >= 1920 || h / (s * 2) >= 1920) s *= 2; return s }
        if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
            d.setTargetSampleSize(sample(info.size.width, info.size.height))
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight) }) ?: error("açılamadı")
        val deg = when (runCatching { ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
        return if (deg == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg) }, true)
    }
}
