package com.barslan.ankara

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/** Harita uygulamalarından paylaşılan metni ya da bağlantıyı yere çevirir. */
object Paylas {
    private const val S = "(-?\\d{1,3}\\.\\d{3,})"
    private val KALIP = listOf(Regex("!3d$S!4d$S"), Regex("[?&](?:q|ll|query|destination|daddr|loc)=(?:loc:)?$S\\s*,\\s*$S"), Regex("[@/]$S,\\+?$S"), Regex("$S\\s*,\\s*$S"))
    private val IZINLI = listOf("goo.gl", "google.com", "google.com.tr", "app.goo.gl", "maps.apple.com", "apple.com", "openstreetmap.org", "osm.org", "g.co")

    fun nokta(t: String): Nokta? {
        val d = coz(t)
        for (k in KALIP) k.find(d)?.let { m ->
            val n = Nokta(m.groupValues[1].toDouble(), m.groupValues[2].toDouble())
            if (n.lat in 35.0..43.0 && n.lng in 25.0..46.0) return n
        }
        return null
    }

    /** Bağlantıdaki yer adı: /place/Ad/ ya da q=Ad */
    fun ad(t: String): String? = (Regex("/place/([^/@?]+)").find(t) ?: Regex("[?&]q=([^&]+)").find(t))?.groupValues?.get(1)?.let(::coz)?.takeIf { a -> a.any { it.isLetter() } }

    private fun coz(t: String) = runCatching { URLDecoder.decode(t, "UTF-8") }.getOrDefault(t)
    private fun izinli(h: String) = IZINLI.any { h == it || h.endsWith(".$it") }

    suspend fun yer(c: Context, metin: String): Yer? {
        val url = Regex("https?://\\S+").find(metin)?.value
        val ilk = metin.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("http") }
        val zincir = listOf(metin) + (url?.let { izle(it) } ?: emptyList())
        for (t in zincir) nokta(t)?.let { return Yer(ilk?.takeIf { x -> nokta(x) == null } ?: zincir.firstNotNullOfOrNull(::ad) ?: Konum.adi(c, it), it) }
        val aranan = zincir.asReversed().firstNotNullOfOrNull(::ad) ?: ilk ?: return null
        return Konum.adresAra(c, aranan).firstOrNull()
    }

    /** Kısa bağlantıyı yalnızca bilinen harita adreslerinde izler. */
    private suspend fun izle(ilk: String): List<String> = withContext(Dispatchers.IO) {
        val l = ArrayList<String>(); var u = ilk
        runCatching {
            repeat(5) {
                val x = URL(u); if (!izinli(x.host)) return@runCatching
                val b = (URL("https", x.host, x.file).openConnection() as HttpURLConnection).apply { instanceFollowRedirects = false; connectTimeout = 8000; readTimeout = 8000 }
                val y = try { if (b.responseCode in 300..399) b.getHeaderField("Location") else null } finally { b.disconnect() }
                if (y == null) return@runCatching
                u = URL(x, y).toString(); l += u
                if (nokta(u) != null) return@runCatching
            }
        }
        l
    }
}
