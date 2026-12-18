package com.barslan.muzik

import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val MUTED_X = Color(0xFFAAAAAA)

/** Sayfa kaydırılınca üst barın alt çizgisi belirir. */
val LocalScrolled: ProvidableCompositionLocal<MutableState<Boolean>> = compositionLocalOf { mutableStateOf(false) }

/** Uzun basılan şarkı için alt menüyü açar. */
val LocalSongMenu: ProvidableCompositionLocal<(Song) -> Unit> = compositionLocalOf { {} }

/** Ses bilgisi penceresini açar. */
val LocalShowInfo: ProvidableCompositionLocal<(Song) -> Unit> = compositionLocalOf { {} }

val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
val SLEEPS = listOf(0, 15, 30, 60)

/** Şarkı sözü satırı; ms -1 ise zamanlanmamış (düz metin) satırdır. */
data class LyricLine(val ms: Long, val text: String)

/** LRC ([dk:sn.salise]) ya da düz metin sözlerini ayrıştırır. */
fun parseLyrics(raw: String): List<LyricLine> {
    if (raw.isBlank()) return emptyList()
    val stamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    val timed = mutableListOf<LyricLine>()
    for (line in raw.lines()) {
        val stamps = stamp.findAll(line).toList()
        if (stamps.isEmpty()) continue
        val text = line.replace(stamp, "").trim()
        for (m in stamps) {
            val frac = m.groupValues[3]
            val fracMs = if (frac.isEmpty()) 0L else frac.padEnd(3, '0').toLong()
            val ms = m.groupValues[1].toLong() * 60_000L + m.groupValues[2].toLong() * 1_000L + fracMs
            timed.add(LyricLine(ms, text))
        }
    }
    if (timed.isNotEmpty()) return timed.sortedBy { it.ms }
    return raw.lines().map { LyricLine(-1L, it.trim()) }.dropLastWhile { it.text.isEmpty() }
}

/** Şarkı başına kaydedilen sözler (telefonda saklanır). */
object Lyrics {
    private fun prefs(c: Context) = c.getSharedPreferences("sozler", Context.MODE_PRIVATE)

    fun get(c: Context, s: Song): String? = prefs(c).getString(s.uri.toString(), null)

    fun set(c: Context, s: Song, text: String?) {
        val e = prefs(c).edit()
        if (text.isNullOrBlank()) e.remove(s.uri.toString()) else e.putString(s.uri.toString(), text.take(200_000))
        e.apply()
    }
}

data class AudioInfo(val codec: String, val sampleRate: Int, val channels: Int, val bitrate: Int, val bits: Int)

/** Dosyanın ses bilgisi: codec, örnekleme hızı, kanal, bit hızı ve bit derinliği. */
fun audioInfo(c: Context, uri: Uri): AudioInfo? {
    val ex = MediaExtractor()
    return try {
        ex.setDataSource(c, uri, null)
        var found: AudioInfo? = null
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (!mime.startsWith("audio/")) continue
            val bits = when (f.intOr(MediaFormat.KEY_PCM_ENCODING)) {
                AudioFormat.ENCODING_PCM_8BIT -> 8
                AudioFormat.ENCODING_PCM_16BIT -> 16
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
                else -> 0
            }
            found = AudioInfo(
                codec = codecName(mime),
                sampleRate = f.intOr(MediaFormat.KEY_SAMPLE_RATE),
                channels = f.intOr(MediaFormat.KEY_CHANNEL_COUNT),
                bitrate = f.intOr(MediaFormat.KEY_BIT_RATE),
                bits = bits
            )
            break
        }
        found
    } catch (e: Exception) {
        null
    } finally {
        ex.release()
    }
}

private fun MediaFormat.intOr(key: String): Int = if (containsKey(key)) getInteger(key) else 0

private fun codecName(mime: String): String = when {
    "mp4a" in mime -> "AAC"
    mime == "audio/mpeg" -> "MP3"
    mime == "audio/flac" -> "FLAC"
    mime == "audio/opus" -> "Opus"
    mime == "audio/vorbis" -> "Vorbis"
    mime == "audio/raw" -> "PCM"
    mime == "audio/ac3" -> "AC-3"
    mime == "audio/eac3" -> "E-AC-3"
    mime == "audio/alac" -> "ALAC"
    else -> mime.removePrefix("audio/")
}

/** Sayfa kaydırmasını izler ve üst barın çizgisini bu duruma göre açar. */
@Composable
fun rememberTrackedList(): LazyListState {
    val list = rememberLazyListState()
    val flag = LocalScrolled.current
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 }
            .collect { flag.value = it }
    }
    return list
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongSheet(s: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val showInfo = LocalShowInfo.current
    val liked = Library.version >= 0 && Library.isLiked(context, s)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF15151B), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(s.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist.ifBlank { "Bilinmeyen sanatçı" }, color = MUTED_X, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            SheetRow("Çal") {
                Player.play(context, listOf(s), 0)
                onDismiss()
            }
            SheetRow("Sıraya ekle") {
                if (Player.queue.isEmpty()) {
                    Player.play(context, listOf(s), 0)
                } else {
                    Player.queue = Player.queue + s
                }
                onDismiss()
            }
            SheetRow(if (liked) "Sevilenlerden çıkar" else "Sevilenlere ekle") {
                Library.toggleLike(context, s)
                onDismiss()
            }
            SheetRow("Ses bilgisi") {
                onDismiss()
                showInfo(s)
            }
        }
    }
}

@Composable
private fun SheetRow(label: String, onClick: () -> Unit) {
    Text(label, color = Color.White, fontSize = 16.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 4.dp))
}

@Composable
fun AudioInfoDialog(s: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val info by produceState<AudioInfo?>(null, s.uri) {
        value = withContext(Dispatchers.IO) { audioInfo(context, s.uri) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat", color = Color.White) } },
        title = { Text("Ses bilgisi", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            val i = info
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (i == null) {
                    Text("Okunamadı", color = MUTED_X, fontSize = 14.sp)
                } else {
                    InfoRow("Codec", i.codec)
                    InfoRow("Örnekleme", if (i.sampleRate > 0) "%.1f kHz".format(i.sampleRate / 1000f) else "—")
                    InfoRow("Kanal", when (i.channels) {
                        0 -> "—"
                        1 -> "Mono"
                        2 -> "Stereo"
                        else -> "${i.channels} kanal"
                    })
                    InfoRow("Bit hızı", if (i.bitrate > 0) "${i.bitrate / 1000} kbps" else "—")
                    InfoRow("Bit derinliği", if (i.bits > 0) "${i.bits} bit" else "—")
                }
            }
        },
        containerColor = Color(0xFF1A1A1F)
    )
}

@Composable
private fun InfoRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, color = MUTED_X, fontSize = 14.sp)
        Text(v, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** Sözler: zamanlıysa çalan satır vurgulanır ve satıra dokununca o noktaya gidilir. */
@Composable
fun LyricsView(modifier: Modifier, lines: List<LyricLine>, pos: Long, onImport: () -> Unit) {
    val context = LocalContext.current
    if (lines.isEmpty()) {
        Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Bu şarkının sözü yok", color = MUTED_X, fontSize = 15.sp)
            Text("Söz dosyası ekle (.lrc ya da düz metin)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 14.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x33FFFFFF))
                    .clickable(onClick = onImport).padding(horizontal = 16.dp, vertical = 10.dp))
        }
        return
    }
    val synced = lines.any { it.ms >= 0 }
    val cur = if (synced) lines.indexOfLast { it.ms in 0L..pos } else -1
    val list = rememberLazyListState()
    LaunchedEffect(cur) { if (cur >= 0) list.animateScrollToItem(maxOf(0, cur - 2)) }
    LazyColumn(modifier, state = list, contentPadding = PaddingValues(vertical = 40.dp)) {
        itemsIndexed(lines) { i, line ->
            val on = i == cur
            Text(
                line.text.ifBlank { "♪" },
                color = if (on || !synced) Color.White else Color.White.copy(alpha = 0.42f),
                fontSize = if (on) 24.sp else 20.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
                    .clickable(enabled = line.ms >= 0) { Player.send(context, MusicService.SEEK, line.ms.toInt()) }
                    .padding(vertical = 10.dp, horizontal = 8.dp)
            )
        }
    }
}

/** Oynatıcıdaki küçük ayar düğmesi (hız, uyku, ses bilgisi). */
@Composable
fun ToolChip(label: String, onClick: () -> Unit) {
    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x22FFFFFF)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp))
}
