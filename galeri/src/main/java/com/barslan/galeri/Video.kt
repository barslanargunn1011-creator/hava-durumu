package com.barslan.galeri

import android.widget.FrameLayout
import android.widget.VideoView
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay

private fun time(ms: Int): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    else "%d:%02d".format(s / 60, s % 60)
}

/** Galerinin içindeki video oynatıcı. */
@Composable
fun VideoPlayer(item: Media) {
    var view by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                view?.pause()
                playing = false
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            view?.stopPlayback()
        }
    }

    LaunchedEffect(playing, view) {
        while (playing) {
            view?.let { if (it.isPlaying) position = it.currentPosition }
            delay(250)
        }
    }

    fun toggle() {
        val v = view ?: return
        if (playing) v.pause() else v.start()
        playing = !playing
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val video = VideoView(context)
                video.setOnPreparedListener {
                    duration = it.duration
                    video.seekTo(position)
                    if (playing) video.start()
                }
                video.setOnCompletionListener {
                    playing = false
                    position = duration
                }
                video.setOnErrorListener { _, _, _ ->
                    failed = true
                    true
                }
                video.setVideoURI(item.uri)
                view = video
                FrameLayout(context).apply {
                    addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
                }
            }
        )
        Box(Modifier.fillMaxSize().clickable { toggle() })
        if (failed) Text("Bu video oynatılamıyor.", Modifier.align(Alignment.Center))
        else if (!playing) Text("▶", Modifier.align(Alignment.Center), fontSize = 72.sp)
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { toggle() }) { Text(if (playing) "❚❚" else "▶", fontSize = 20.sp) }
            Text(time(position), fontSize = 12.sp)
            Slider(
                value = position.toFloat(),
                onValueChange = {
                    position = it.toInt()
                    view?.seekTo(position)
                },
                valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Text(time(duration), fontSize = 12.sp)
            TextButton(onClick = { kareYakalaVeBildir(context, item.uri, position) }) { Text("Kare", fontSize = 12.sp) }
        }
    }
}
