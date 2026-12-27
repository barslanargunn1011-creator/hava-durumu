package com.barslan.kumanda

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** TV'deki Prizma Home ana ekranıyla konuşur: kurulu uygulamalar, simgeleri ve açma. Anahtar TV'de izin verilince gelir. */
object Bugok {
    private const val PORT = 8788
    private fun prefs(c: Context) = c.getSharedPreferences("bugok", Context.MODE_PRIVATE)
    fun token(c: Context, tv: Tv): String? = prefs(c).getString(tv.name, null)

    private fun open(tv: Tv, path: String, token: String? = null, post: Boolean = false, wait: Int = 15_000): HttpURLConnection {
        val host = if (tv.host.contains(':')) "[${tv.host}]" else tv.host
        return (URL("http://$host:$PORT$path").openConnection() as HttpURLConnection).apply {
            connectTimeout = 2500; readTimeout = wait
            if (token != null) setRequestProperty("X-Guven", token)
            if (post) { requestMethod = "POST"; doOutput = true; setFixedLengthStreamingMode(0); outputStream.close() }
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** TV ekranında izin ister (en çok 90 sn bekler). */
    fun ask(c: Context, tv: Tv): String {
        val from = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        val h = try { open(tv, "/trust?from=${enc(from)}", post = true, wait = 100_000) } catch (e: IOException) { throw IOException("TV'de Prizma Home bulunamadı. Kurulu ve açık olmalı.") }
        try {
            when (h.responseCode) {
                200 -> return h.inputStream.bufferedReader().readText().trim().also { prefs(c).edit().putString(tv.name, it).apply() }
                403 -> throw IOException("TV'de izin verilmedi")
                404 -> throw IOException("TV'deki Prizma Home'u güncelle")
                else -> throw IOException("TV yanıt vermedi (${h.responseCode})")
            }
        } finally { h.disconnect() }
    }

    /** İzin kaldırıldıysa null. */
    fun apps(c: Context, tv: Tv, token: String): List<TvApp>? {
        val h = open(tv, "/apps", token)
        try {
            if (h.responseCode == 403) { prefs(c).edit().remove(tv.name).apply(); return null }
            if (h.responseCode != 200) throw IOException("Liste alınamadı (${h.responseCode})")
            val a = JSONArray(h.inputStream.bufferedReader().readText())
            return (0 until a.length()).map { a.getJSONObject(it) }.map { TvApp(it.getString("pkg"), it.getString("name")) }
        } finally { h.disconnect() }
    }

    fun file(c: Context, pkg: String) = java.io.File(java.io.File(c.filesDir, "simge").apply { mkdirs() }, pkg.replace('/', '_') + ".png")
    fun saved(c: Context, pkg: String): ImageBitmap? = runCatching { BitmapFactory.decodeFile(file(c, pkg).path)?.asImageBitmap() }.getOrNull()

    fun icon(c: Context, tv: Tv, token: String, pkg: String): ImageBitmap? = runCatching {
        val h = open(tv, "/icon?pkg=${enc(pkg)}", token)
        try { if (h.responseCode == 200) h.inputStream.use { it.readBytes() }.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()?.also { file(c, pkg).writeBytes(b) } } else null } finally { h.disconnect() }
    }.getOrNull()

    /** 423 (ebeveyn kilidi) de "tamam" sayılır: kilit kumandayla aşılmasın. */
    fun launch(tv: Tv, token: String, pkg: String): Boolean = runCatching {
        val h = open(tv, "/launch?pkg=${enc(pkg)}", token, post = true)
        try { h.responseCode == 200 || h.responseCode == 423 } finally { h.disconnect() }
    }.getOrDefault(false)
}
