package com.barslan.tv

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Arka plan seçenekleri: hazır renkler ve telefondan gönderilen fotoğraf. */
object Look {
    const val PHOTO = -1

    /** Sol üstten sağ alta renk geçişleri. İlki BuGök'ün kendi arka planı. */
    val WALLS: List<List<Color>> = listOf(
        listOf(Color(0xFF221B31), Color(0xFF443650), Color(0xFF7E6264), Color(0xFFA08074)),
        listOf(Color(0xFF07090F), Color(0xFF10141F), Color(0xFF1A2130), Color(0xFF242C3D)),
        listOf(Color(0xFF071A33), Color(0xFF0E3560), Color(0xFF1C5C8C), Color(0xFF3E87A8)),
        listOf(Color(0xFF0A1F1C), Color(0xFF12403A), Color(0xFF2A6A58), Color(0xFF6E9A78)),
        listOf(Color(0xFF1E0B2E), Color(0xFF45175C), Color(0xFF7D2C78), Color(0xFFB2557F)),
        listOf(Color(0xFF240B10), Color(0xFF541A22), Color(0xFF8C3A2F), Color(0xFFC07A4A)),
        listOf(Color(0xFF000000), Color(0xFF111111), Color(0xFF2B2B2B), Color(0xFF4A4A4A)),
    )

    fun photoFile(ctx: Context) = File(ctx.filesDir, "duvar")

    fun isPhoto(f: File) = Inbox.mimeOf(f.name).let { it.startsWith("image/") && !it.contains("svg") }

    /** Resmi en çok [maxWidth] genişliğinde açar; telefon fotoğrafının yönünü düzeltir. */
    fun decode(f: File, maxWidth: Int): ImageBitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
                if (info.size.width > maxWidth) {
                    d.setTargetSize(maxWidth, (info.size.height.toLong() * maxWidth / info.size.width).toInt().coerceAtLeast(1))
                }
            }.asImageBitmap()
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            var n = 1
            while (o.outWidth / (n * 2) >= maxWidth) n *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = n })?.asImageBitmap()
        }
    }.getOrNull()

    /** Fotoğrafın üst kısmının ortalama parlaklığı, 0..1 (maç kartı orada durur). */
    fun luma(img: ImageBitmap?): Float = runCatching {
        val b = img!!.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        var sum = 0f
        for (x in 0 until 16) for (y in 0 until 4) {
            val c = b.getPixel((b.width - 1) * x / 15, (b.height / 5) * y / 3)
            sum += (0.3f * android.graphics.Color.red(c) + 0.59f * android.graphics.Color.green(c) + 0.11f * android.graphics.Color.blue(c)) / 255f
        }
        sum / 64
    }.getOrDefault(0f)

    /** Gece aralığı gece yarısını geçebilir (22–07). */
    fun isNight(start: Int, end: Int, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) = when {
        start == end -> false
        start < end -> hour in start until end
        else -> hour >= start || hour < end
    }

    val DIM = listOf(0.3f to "Az", 0.45f to "Orta", 0.6f to "Çok")
}

@Composable
fun LookSettings(s: LauncherState, first: FocusRequester) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = remember { Inbox.get(ctx).files().filter { Look.isPhoto(it) }.take(20) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(4.dp)) {
        item { Text("Hazır arka planlar", fontSize = 15.sp, color = Faint) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(8.dp)) {
                itemsIndexed(Look.WALLS) { i, colors ->
                    Swatch(s.wall == i, if (i == 0) first else null, { s.chooseWall(i) }) {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(colors)))
                    }
                }
            }
        }
        item { Text("Fotoğrafların", fontSize = 15.sp, color = Faint) }
        if (photos.isEmpty()) {
            item { Info("Telefondaki Dosya Yöneticisi'nden TV'ye fotoğraf gönder, burada çıkar. Seçince arka plan olur.") }
        } else item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(8.dp)) {
                items(photos, key = { it.path }) { f ->
                    val thumb by produceState<ImageBitmap?>(null, f) { value = withContext(Dispatchers.IO) { Look.decode(f, 240) } }
                    Swatch(s.wall == Look.PHOTO && s.wallName == f.name, null, { scope.launch { s.choosePhoto(f) } }) {
                        thumb?.let { Image(it, f.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                }
            }
        }
        item { Text("Gece modu", fontSize = 15.sp, color = Faint, modifier = Modifier.padding(top = 6.dp)) }
        item { Action("Gece modu: " + if (s.nightOn) "Açık" else "Kapalı") { s.setNight(on = !s.nightOn) } }
        if (s.nightOn) {
            item { Action("Başlangıç: %02d:00".format(s.nightStart)) { s.setNight(start = (s.nightStart + 1) % 24) } }
            item { Action("Bitiş: %02d:00".format(s.nightEnd)) { s.setNight(end = (s.nightEnd + 1) % 24) } }
            item { Action("Karartma: ${Look.DIM[s.nightDim].second}") { s.setNight(dim = (s.nightDim + 1) % Look.DIM.size) } }
        }
        item { Text("Maç kartı", fontSize = 15.sp, color = Faint, modifier = Modifier.padding(top = 6.dp)) }
        item { Action("Beşiktaş ve milli maçlar: " + if (s.matchesOn) "Açık" else "Kapalı") { s.toggleMatches() } }
    }
}

@Composable
private fun Swatch(selected: Boolean, fr: FocusRequester?, onClick: () -> Unit, content: @Composable () -> Unit) {
    TvBox(Modifier.size(112.dp, 63.dp), shape = RoundedCornerShape(14.dp), focusScale = 1.06f, focusRequester = fr, onClick = onClick) { _ ->
        content()
        if (selected) Icon(Icons.Rounded.CheckCircle, "Seçili", tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).size(20.dp))
    }
}
