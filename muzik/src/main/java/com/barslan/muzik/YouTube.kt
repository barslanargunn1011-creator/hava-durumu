package com.barslan.muzik

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.Html
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** YouTube aramasından bir video. */
data class YtVideo(val id: String, val title: String, val channel: String, val thumb: String)

/**
 * YouTube Data API v3 ile arama. Video YouTube'un resmi gömülü oynatıcısında açılır
 * (YouTubePlayer): reklamları YouTube gösterir, arka planda çalmaz.
 * Anahtar `YOUTUBE_API_KEY` derleme zamanında alınır; boşsa arama yapılmaz.
 */
object YouTube {
    val hasKey: Boolean get() = BuildConfig.YOUTUBE_API_KEY.isNotBlank()

    fun search(query: String): Result<List<YtVideo>> = runCatching {
        check(hasKey) { "YouTube araması kapalı: depoya YOUTUBE_API_KEY sırrı eklenmeli." }
        val url = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=15" +
            "&q=" + URLEncoder.encode(query, "UTF-8") + "&key=" + BuildConfig.YOUTUBE_API_KEY
        val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 10_000; readTimeout = 10_000 }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error(JSONObject(body).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() } ?: "YouTube hata verdi ($code)")
            }
            val items = JSONObject(body).optJSONArray("items") ?: return@runCatching emptyList()
            (0 until items.length()).mapNotNull { i ->
                val o = items.getJSONObject(i)
                val id = o.optJSONObject("id")?.optString("videoId").orEmpty()
                val sn = o.optJSONObject("snippet") ?: return@mapNotNull null
                if (id.isEmpty()) return@mapNotNull null
                YtVideo(
                    id = id,
                    title = unescape(sn.optString("title")),
                    channel = unescape(sn.optString("channelTitle")),
                    thumb = sn.optJSONObject("thumbnails")?.optJSONObject("medium")?.optString("url").orEmpty(),
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Küçük resmi indirir; olmazsa null. */
    fun thumbnail(url: String): Bitmap? =
        if (url.isBlank()) null else runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) } }.getOrNull()

    /** API başlıkları HTML kaçışlarıyla gelir (örneğin &#39;). */
    private fun unescape(s: String): String = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().trim()
}
