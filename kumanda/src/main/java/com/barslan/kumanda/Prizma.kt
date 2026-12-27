package com.barslan.kumanda

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Telefondaki Prizma TV ile konuşur: favori kanallar ondan gelir, komutları eşleşmiş TV'ye o iletir. */
object Prizma {
    const val PKG = "com.barslan.iptv"
    data class Kanal(val anahtar: String, val ad: String, val logo: String, val program: String)
    private val adres: Uri = Uri.parse("content://com.barslan.iptv.kanallar/favori")

    fun kanallar(c: Context): List<Kanal> = runCatching {
        c.contentResolver.query(adres, null, null, null, null)?.use { k -> buildList { while (k.moveToNext()) add(Kanal(k.getString(0), k.getString(1), k.getString(2), k.getString(3))) } }
    }.getOrNull().orEmpty()
    fun sor(c: Context, ne: String, arg: String? = null): Bundle? = runCatching { c.contentResolver.call(adres, ne, arg, null) }.getOrNull()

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
private fun KanalLogo(ad: String, logo: String, w: Int, h: Int) {
    val c = LocalContext.current
    val r by produceState<ImageBitmap?>(null, logo) { value = withContext(Dispatchers.IO) { Prizma.logo(c, logo) } }
    Box(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x26FFFFFF)), contentAlignment = Alignment.Center) {
        r?.let { Image(it, null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit) } ?: Text(ad.take(2).uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Kumanda sayfasındaki Prizma TV bölümü; telefonda Prizma TV yoksa ya da TV ile eşleşmemişse görünmez. */
@Composable
fun PrizmaBolumu() {
    val c = LocalContext.current; val p = LocalPal.current; val scope = rememberCoroutineScope()
    var kanal by remember { mutableStateOf<List<Prizma.Kanal>>(emptyList()) }
    var d by remember { mutableStateOf<Bundle?>(null) }
    var bekle by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            if (n++ % 10 == 0) kanal = withContext(Dispatchers.IO) { Prizma.kanallar(c) }
            d = withContext(Dispatchers.IO) { Prizma.sor(c, "durum") }
            if (d == null) return@LaunchedEffect
            delay(3000)
        }
    }
    val b = d ?: return
    if (!b.getBoolean("eslesmis")) return
    fun tus(k: String) { scope.launch { withContext(Dispatchers.IO) { Prizma.sor(c, "tus", k) }?.let { d = it } } }
    fun ac(k: Prizma.Kanal) { if (bekle.isNotEmpty()) return; scope.launch {
        bekle = k.anahtar
        var r = withContext(Dispatchers.IO) { Prizma.sor(c, "oynat", k.anahtar) }
        if (r?.getBoolean("bagli") != true) {
            // TV'de Prizma TV kapalı: önce kumandayla aç, bağlanınca kanalı söyle
            if (!Remote.launch(Prizma.PKG)) Toast.makeText(c, "TV'ye bağlı değil", Toast.LENGTH_SHORT).show()
            else { val son = System.currentTimeMillis() + 25_000; while (r?.getBoolean("bagli") != true && System.currentTimeMillis() < son) { delay(1500); r = withContext(Dispatchers.IO) { Prizma.sor(c, "oynat", k.anahtar) } }
                if (r?.getBoolean("bagli") != true) Toast.makeText(c, "TV'de Prizma TV açılamadı", Toast.LENGTH_SHORT).show() }
        }
        r?.let { d = it }; bekle = ""
    } }
    val baslik = b.getString("baslik")
    Column(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(28.dp)).padding(vertical = 14.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Prizma", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold); Text(" TV", color = p.muted, fontSize = 16.sp)
            Spacer(Modifier.weight(1f))
            Text(if (b.getBoolean("bagli")) "Bağlı" else "TV'de kapalı", color = if (b.getBoolean("bagli")) p.green else p.muted, fontSize = 12.sp)
        }
        if (b.getBoolean("bagli") && baslik != null) {
            Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                KanalLogo(baslik, b.getString("logo").orEmpty(), 54, 40)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(baslik, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.getString("grup").orEmpty(), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Kucuk("−", "Önceki") { tus("once") }; Kucuk(if (b.getBoolean("oynuyor")) "II" else "▶", "Oynat ya da duraklat") { tus("oynat") }; Kucuk("+", "Sonraki") { tus("sonra") }
            }
            val s = b.getLong("sure"); if (s > 0) LinearProgressIndicator({ (b.getLong("konum").toFloat() / s).coerceIn(0f, 1f) }, Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().height(4.dp), trackColor = p.press)
        }
        if (kanal.isEmpty()) Text("Prizma TV'de favori kanal ekleyince burada görünür.", Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = p.muted, fontSize = 13.sp)
        else LazyRow(Modifier.padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(kanal, key = { it.anahtar }) { k -> val simdi = k.anahtar == b.getString("anahtar")
                Column(Modifier.width(92.dp).clip(RoundedCornerShape(20.dp)).background(if (simdi) p.accent.copy(alpha = 0.35f) else Color(0x14FFFFFF)).clickable { ac(k) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    KanalLogo(k.ad, k.logo, 60, 42)
                    Text(if (bekle == k.anahtar) "Açılıyor…" else k.ad, Modifier.padding(top = 6.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(k.program.ifEmpty { " " }, color = p.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } }
        }
    }
}

@Composable
private fun Kucuk(t: String, ad: String, tik: () -> Unit) = Box(Modifier.padding(horizontal = 3.dp).size(42.dp).clip(RoundedCornerShape(50)).background(Color(0x22FFFFFF)).clickable(onClickLabel = ad, onClick = tik), contentAlignment = Alignment.Center) { Text(t, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
