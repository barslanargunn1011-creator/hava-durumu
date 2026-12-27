package com.barslan.tarayici

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Küçük dosya indirir; arka planda çağrılır. */
internal fun bayt(u: String, enCok: Int): ByteArray? = runCatching {
    val c = URL(u).openConnection() as HttpURLConnection; c.connectTimeout = 7000; c.readTimeout = 9000; c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Mobile")
    try { if (c.responseCode != 200) null else c.inputStream.use { s -> val o = java.io.ByteArrayOutputStream(); val t = ByteArray(16_384); while (true) { val n = s.read(t); if (n < 0) break; o.write(t, 0, n); if (o.size() > enCok) return@use null }; o.toByteArray() } } finally { c.disconnect() }
}.getOrNull()

/** Sitelerin simgeleri. Gezilen sitelerden toplanır; kısayolların simgesi doğrudan sitenin kendisinden alınır. */
object Ikonlar {
    val harita = mutableStateMapOf<String, ImageBitmap>()
    private val bakilan = Collections.synchronizedSet(HashSet<String>()); private val inilen = Collections.synchronizedSet(HashSet<String>())
    fun ad(url: String) = (Uri.parse(url).host ?: "").lowercase().removePrefix("www.")
    private fun yer(c: Context) = File(c.filesDir, "ikon").apply { mkdirs() }
    private fun dosya(c: Context, h: String) = File(yer(c), h.replace(Regex("[^a-z0-9.-]"), "_") + ".png")
    private fun yaz(c: Context, h: String, b: Bitmap) = runCatching { dosya(c, h).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    /** Açılan sayfanın bildirdiği simge; eldeki daha netse dokunulmaz. */
    fun geldi(c: Context, host: String, b: Bitmap) {
        val h = host.removePrefix("www."); if (h.isEmpty() || b.width < 24 || (harita[h]?.width ?: 0) >= b.width) return
        harita[h] = b.asImageBitmap(); kotlin.concurrent.thread { yaz(c, h, b) }
    }
    suspend fun bul(c: Context, url: String, indir: Boolean) {
        val h = ad(url); if (h.isEmpty()) return
        if (h !in harita && bakilan.add(h)) withContext(Dispatchers.IO) { runCatching { dosya(c, h).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } }.getOrNull() }?.let { harita[h] = it.asImageBitmap() }
        if (!indir || (harita[h]?.width ?: 0) >= 96 || !inilen.add(h)) return
        val b = withContext(Dispatchers.IO) {
            val kok = "https://" + (Uri.parse(url).host ?: h)
            listOf("$kok/apple-touch-icon.png", "$kok/favicon.ico").firstNotNullOfOrNull { u -> bayt(u, 600_000)?.let { x -> BitmapFactory.decodeByteArray(x, 0, x.size) }?.takeIf { it.width >= 16 } }?.also { yaz(c, h, it) }
        }
        if (b != null && b.width > (harita[h]?.width ?: 0)) harita[h] = b.asImageBitmap()
    }
    fun sil(c: Context) { harita.clear(); bakilan.clear(); inilen.clear(); runCatching { yer(c).deleteRecursively() } }
}

/** Sitenin simgesi; yoksa adının ilk harfi. */
@Composable
fun SiteIkon(ad: String, url: String, boy: Int, indir: Boolean = false) {
    val c = LocalContext.current.applicationContext
    LaunchedEffect(url, indir) { Ikonlar.bul(c, url, indir) }
    val b = Ikonlar.harita[Ikonlar.ad(url)]
    if (b == null) Harf(ad, url, boy)
    else Box(Modifier.size(boy.dp).clip(RoundedCornerShape((boy * 0.32f).dp)).background(Color.White), contentAlignment = Alignment.Center) {
        Image(b, null, Modifier.size((boy * if (b.width >= 96) 0.78f else 0.58f).dp).clip(RoundedCornerShape((boy * 0.16f).dp)), contentScale = ContentScale.Fit) }
}

private object Resimler { val bellek = object : LruCache<String, ImageBitmap>(24_000) { override fun sizeOf(k: String, v: ImageBitmap) = v.width * v.height * 2 / 1024 }; val sira = Semaphore(4) }

/** İnternetten küçük resim (haber listesi). */
@Composable
fun AgResmi(url: String, m: Modifier) {
    var b by remember(url) { mutableStateOf(Resimler.bellek.get(url)) }
    LaunchedEffect(url) {
        if (b == null && url.startsWith("https")) b = withContext(Dispatchers.IO) { Resimler.sira.withPermit { runCatching {
            bayt(url, 4_000_000)?.let { x ->
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(x, 0, x.size, o)
                var k = 1; while (o.outWidth / (k * 2) >= 420) k *= 2
                BitmapFactory.decodeByteArray(x, 0, x.size, BitmapFactory.Options().apply { inSampleSize = k; inPreferredConfig = Bitmap.Config.RGB_565 })?.asImageBitmap() }
        }.getOrNull() } }?.also { Resimler.bellek.put(url, it) }
    }
    Box(m.background(Kutu)) { b?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}
