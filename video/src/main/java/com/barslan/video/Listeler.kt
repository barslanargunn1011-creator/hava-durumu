package com.barslan.video

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val MUTED_L = Color(0xFF9C9CA6)

/** Kullanıcının oluşturduğu çalma listesi: adı ve içindeki videolar. */
data class Playlist(val name: String, val items: List<Clip>)

/** Listeleri kalıcı olarak saklar (JSON, uygulama verisinde). */
fun loadPlaylists(c: Context): List<Playlist> = runCatching {
    val arr = JSONArray(c.getSharedPreferences("listeler", Context.MODE_PRIVATE).getString("liste", "[]"))
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val ia = o.getJSONArray("ogeler")
        Playlist(o.getString("ad"), (0 until ia.length()).map { j ->
            val e = ia.getJSONObject(j)
            Clip(Uri.parse(e.getString("uri")), e.optString("ad"), 0L, e.optLong("sure"), e.optString("klasor"))
        })
    }
}.getOrDefault(emptyList())

fun savePlaylists(c: Context, lists: List<Playlist>) {
    val arr = JSONArray()
    lists.forEach { p ->
        val ia = JSONArray()
        p.items.forEach { k ->
            ia.put(JSONObject().put("uri", k.uri.toString()).put("ad", k.name).put("sure", k.duration).put("klasor", k.folder))
        }
        arr.put(JSONObject().put("ad", p.name).put("ogeler", ia))
    }
    c.getSharedPreferences("listeler", Context.MODE_PRIVATE).edit().putString("liste", arr.toString()).apply()
}

/** Adresteki metni okur; en fazla 4 MB. */
suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 15_000
    try {
        conn.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (out.size() < 4_000_000) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
            }
            out.toString("UTF-8")
        }
    } finally {
        conn.disconnect()
    }
}

/** Kanal listesi mi? HLS medya ya da ana listesi (STREAM-INF / TARGETDURATION) değilse M3U kanal listesidir. */
fun isChannelList(text: String): Boolean =
    (text.contains("#EXTM3U") || text.contains("#EXTINF")) &&
        !text.contains("#EXT-X-TARGETDURATION") && !text.contains("#EXT-X-STREAM-INF")

/** M3U metnini kanal listesine çevirir: #EXTINF adı ve group-title, ardından gelen adres. */
fun parseM3u(text: String): List<Clip> {
    val out = mutableListOf<Clip>()
    var name: String? = null
    var group = ""
    val groupRe = Regex("group-title=\"([^\"]*)\"")
    for (raw in text.lineSequence()) {
        val line = raw.trim()
        when {
            line.startsWith("#EXTINF") -> {
                name = line.substringAfterLast(',', "").trim().ifEmpty { null }
                group = groupRe.find(line)?.groupValues?.get(1).orEmpty()
            }
            line.isNotEmpty() && !line.startsWith("#") -> {
                if (line.startsWith("http://") || line.startsWith("https://")) {
                    out.add(Clip(Uri.parse(line), name ?: line.substringAfterLast('/'), 0L, 0L, group))
                }
                name = null
                group = ""
            }
        }
    }
    return out
}

@Composable
private fun ScreenHeader(title: String, sub: String, onBack: () -> Unit) {
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).glass(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            BackIcon(Color.White, 22.dp)
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = MUTED_L, fontSize = 13.sp)
        }
    }
}

/** Video ya da kanal listesi ekranı: satıra dokununca oynatılır; isteğe bağlı kaldırma ve üst eylemler. */
@Composable
fun ClipListScreen(
    title: String,
    clips: List<Clip>,
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
    onRemove: ((Int) -> Unit)? = null,
    headerExtra: @Composable () -> Unit = {}
) {
    Box(Modifier.fillMaxSize()) {
        Aurora()
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
            ScreenHeader(title, "${clips.size} öğe", onBack)
            headerExtra()
            if (clips.isEmpty()) Text("Henüz öğe yok.", color = MUTED_L, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
                itemsIndexed(clips) { i, c ->
                    Row(
                        Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).clickable { onPlay(i) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (c.folder.isNotEmpty()) Text(c.folder, color = MUTED_L, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (onRemove != null) Text(
                            "Kaldır",
                            Modifier.clip(RoundedCornerShape(14.dp)).clickable { onRemove(i) }.padding(horizontal = 10.dp, vertical = 6.dp),
                            color = MUTED_L, fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

/** Çalma listeleri ekranı: yeni liste oluşturma ve listeleri açma. */
@Composable
fun PlaylistsScreen(lists: List<Playlist>, onBack: () -> Unit, onOpen: (Playlist) -> Unit, onNew: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize()) {
        Aurora()
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
            ScreenHeader("Listeler", "${lists.size} liste", onBack)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).glass(RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    name, { name = it }, singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner -> if (name.isEmpty()) Text("Yeni liste adı", color = MUTED_L, fontSize = 15.sp); inner() }
                )
                Text(
                    "Oluştur",
                    Modifier.clip(RoundedCornerShape(14.dp)).clickable { if (name.isNotBlank()) { onNew(name.trim()); name = "" } }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                )
            }
            if (lists.isEmpty()) Text(
                "Henüz liste yok. Videolarda uzun basıp seçince listeye ekleyebilirsin.",
                color = MUTED_L, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp)
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(lists, key = { it.name }) { p ->
                    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).clickable { onOpen(p) }.padding(14.dp)) {
                        Text(p.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("${p.items.size} öğe", color = MUTED_L, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
