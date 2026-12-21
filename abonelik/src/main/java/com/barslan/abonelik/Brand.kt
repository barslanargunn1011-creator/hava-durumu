package com.barslan.abonelik

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hizmetlerin kendi logoları: ilk seferde sitesinin simgesi indirilir, sonra telefonda saklanır. */
object Brand {
    private val DOMAINS = mapOf(
        "netflix" to "netflix.com", "youtube premium" to "youtube.com", "youtube music" to "music.youtube.com", "youtube" to "youtube.com",
        "disney" to "disneyplus.com", "amazon prime" to "primevideo.com", "prime video" to "primevideo.com", "hbo" to "max.com", "max" to "max.com",
        "tod" to "tod.tv", "exxen" to "exxen.com", "gain" to "gain.tv", "tv+" to "tvplus.com.tr", "tabii" to "tabii.com",
        "spotify" to "spotify.com", "apple music" to "music.apple.com", "fizy" to "fizy.com", "deezer" to "deezer.com",
        "google one" to "one.google.com", "icloud" to "icloud.com", "microsoft 365" to "microsoft365.com", "office" to "microsoft365.com",
        "chatgpt" to "chatgpt.com", "claude" to "claude.ai", "xbox" to "xbox.com", "playstation" to "playstation.com",
        "storytel" to "storytel.com", "duolingo" to "duolingo.com", "trendyol" to "trendyol.com", "hepsiburada" to "hepsiburada.com",
        "getir" to "getir.com", "yemeksepeti" to "yemeksepeti.com", "blutv" to "blutv.com", "mubi" to "mubi.com", "apple tv" to "tv.apple.com",
        "turkcell" to "turkcell.com.tr", "vodafone" to "vodafone.com.tr", "türk telekom" to "turktelekom.com.tr", "superonline" to "superonline.net",
        "turknet" to "turk.net", "dropbox" to "dropbox.com", "canva" to "canva.com", "adobe" to "adobe.com", "github" to "github.com", "twitch" to "twitch.tv"
    )

    fun domain(name: String): String? {
        val n = name.lowercase(Locale("tr"))
        return DOMAINS.entries.firstOrNull { n.startsWith(it.key) }?.value ?: DOMAINS.entries.firstOrNull { n.contains(it.key) }?.value
    }

    private val mem = HashMap<String, Bitmap?>()

    suspend fun logo(c: Context, domain: String): Bitmap? = withContext(Dispatchers.IO) {
        mem[domain]?.let { return@withContext it }
        val dir = File(c.filesDir, "logos").apply { mkdirs() }
        val f = File(dir, "$domain.png")
        if (!f.exists() || f.length() == 0L) runCatching {
            val con = URL("https://www.google.com/s2/favicons?domain=$domain&sz=128").openConnection() as HttpURLConnection
            con.connectTimeout = 8000; con.readTimeout = 8000
            try { if (con.responseCode == 200) con.inputStream.use { inp -> f.outputStream().use { inp.copyTo(it) } } } finally { con.disconnect() }
        }
        val b = runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()?.takeIf { it.width >= 32 }
        mem[domain] = b
        b
    }
}

/** Hizmetin logosu (yoksa [fallback] gösterilir). */
@Composable
fun BrandLogo(name: String, size: Dp, fallback: @Composable () -> Unit) {
    val context = LocalContext.current
    val domain = remember(name) { Brand.domain(name) }
    val bmp by produceState<Bitmap?>(null, domain) { value = domain?.let { Brand.logo(context, it) } }
    val b = bmp
    if (b == null) fallback()
    else Box(Modifier.size(size).clip(RoundedCornerShape(size / 3.2f)).background(Color.White), contentAlignment = Alignment.Center) {
        Image(b.asImageBitmap(), name, Modifier.size(size * 0.72f).clip(RoundedCornerShape(size / 6)), contentScale = ContentScale.Fit)
    }
}
