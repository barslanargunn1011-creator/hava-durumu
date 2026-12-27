package com.barslan.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Prizma TV'deki favori kanallar; kurulu değilse ya da kanal yoksa satır hiç görünmez. */
object Kanallar {
    const val PKG = "com.barslan.iptv"
    data class Kanal(val anahtar: String, val ad: String, val logo: String, val program: String, val bas: Long, val bit: Long)
    private val adres: Uri = Uri.parse("content://com.barslan.iptv.kanallar/favori")

    fun oku(c: Context): List<Kanal> = runCatching {
        c.contentResolver.query(adres, null, null, null, null)?.use { k -> buildList { while (k.moveToNext()) add(Kanal(k.getString(0), k.getString(1), k.getString(2), k.getString(3), k.getLong(4), k.getLong(5))) } }
    }.getOrNull().orEmpty()

    fun intent(k: Kanal): Intent = Intent().setComponent(ComponentName(PKG, "$PKG.MainActivity")).putExtra("ac", k.anahtar)

    fun logo(c: Context, u: String): ImageBitmap? = runCatching {
        if (!u.startsWith("http")) return null
        val f = File(File(c.cacheDir, "kanal").apply { mkdirs() }, u.hashCode().toString() + ".img")
        if (!f.exists()) {
            val b = (URL(u).openConnection() as HttpURLConnection).run { connectTimeout = 8000; readTimeout = 8000; try { inputStream.use { it.readBytes() } } finally { disconnect() } }
            if (b.size > 3_000_000) return null
            f.writeBytes(b)
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        var n = 1; while (o.outWidth / (n * 2) >= 200) n *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = n })?.asImageBitmap()
    }.getOrNull()
}

@Composable
fun KanalSection(s: LauncherState) {
    val ctx = LocalContext.current
    val list by produceState<List<Kanallar.Kanal>>(emptyList(), s.homeTick, s.apps.size) {
        while (true) { value = withContext(Dispatchers.IO) { Kanallar.oku(ctx) }; delay(60_000) }
    }
    if (list.isEmpty()) return
    Column {
        SectionTitle("Kanallarım")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)) {
            items(list, key = { it.anahtar }) { k ->
                val logo by produceState<ImageBitmap?>(null, k.logo) { value = withContext(Dispatchers.IO) { Kanallar.logo(ctx, k.logo) } }
                TvBox(Modifier.size(156.dp, 88.dp), shape = RoundedCornerShape(14.dp), onClick = { s.start(Kanallar.intent(k)) }) { _ ->
                    Column(Modifier.fillMaxSize().padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp, 28.dp).clip(RoundedCornerShape(7.dp)).background(Color(0x26FFFFFF)), contentAlignment = Alignment.Center) {
                                logo?.let { Image(it, null, Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit) } ?: Text(k.ad.take(2), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(k.ad, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(k.program.ifEmpty { "Canlı" }, fontSize = 11.sp, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (k.bit > k.bas) Bar(((System.currentTimeMillis() - k.bas).toFloat() / (k.bit - k.bas)).coerceIn(0f, 1f), Accent, Modifier.padding(top = 5.dp).width(134.dp))
                    }
                }
            }
        }
    }
}
