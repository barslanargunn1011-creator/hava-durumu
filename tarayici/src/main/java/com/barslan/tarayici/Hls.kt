package com.barslan.tarayici

import java.net.URI

/** Parça parça yayınlanan (HLS) videoların listesini okur. */
object Hls {
    class Kalite(val ad: String, val url: String, val ses: String?, val hiz: Long)
    class Parca(val url: String, val bas: Long = -1, val boy: Long = -1)
    class Liste(val parcalar: List<Parca>, val sure: Double, val korumali: Boolean, val canli: Boolean)

    fun birlestir(taban: String, u: String): String = runCatching { URI(taban).resolve(u.trim().replace(" ", "%20")).toString() }.getOrDefault(u)
    private fun ozellik(s: String): Map<String, String> = Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)").findAll(s.substringAfter(':')).associate { it.groupValues[1] to it.groupValues[2].trim('"') }
    fun anaMi(m: String) = m.contains("#EXT-X-STREAM-INF")

    fun kaliteler(m: String, taban: String): List<Kalite> {
        val l = m.lines().map { it.trim() }
        val sesler = l.filter { it.startsWith("#EXT-X-MEDIA:") }.map { ozellik(it) }.filter { it["TYPE"] == "AUDIO" && !it["URI"].isNullOrEmpty() }.groupBy { it["GROUP-ID"] }
        val out = ArrayList<Kalite>()
        l.forEachIndexed { i, s -> if (s.startsWith("#EXT-X-STREAM-INF")) {
            val o = ozellik(s); val u = l.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return@forEachIndexed
            val hiz = o["BANDWIDTH"]?.toLongOrNull() ?: 0; val y = o["RESOLUTION"]?.substringAfter('x')
            val ses = o["AUDIO"]?.let { g -> sesler[g]?.let { x -> x.firstOrNull { it["LANGUAGE"]?.startsWith("tr") == true } ?: x.firstOrNull { it["DEFAULT"] == "YES" } ?: x.first() } }?.get("URI")
            out += Kalite(if (y != null) "${y}p" else "${hiz / 1000} kb/sn", birlestir(taban, u), ses?.let { birlestir(taban, it) }, hiz)
        } }
        return out.sortedByDescending { it.hiz }.distinctBy { it.ad }
    }

    fun liste(m: String, taban: String): Liste {
        val out = ArrayList<Parca>(); var sure = 0.0; val sonBayt = HashMap<String, Long>(); var koru = false; var harita = ""
        fun parca(u: String, a: String?): Parca { if (a == null) return Parca(u); val boy = a.substringBefore('@').toLong(); val bas = a.substringAfter('@', "").toLongOrNull() ?: sonBayt[u] ?: 0; sonBayt[u] = bas + boy; return Parca(u, bas, boy) }
        var br: String? = null
        m.lines().map { it.trim() }.forEach { s ->
            when {
                s.startsWith("#EXT-X-KEY") -> if (ozellik(s)["METHOD"].let { it != null && it != "NONE" }) koru = true
                s.startsWith("#EXTINF:") -> sure += s.substringAfter(':').substringBefore(',').toDoubleOrNull() ?: 0.0
                s.startsWith("#EXT-X-BYTERANGE:") -> br = s.substringAfter(':')
                s.startsWith("#EXT-X-MAP:") -> if (s != harita) { harita = s; val o = ozellik(s); out += parca(birlestir(taban, o["URI"] ?: ""), o["BYTERANGE"]) }
                s.isNotEmpty() && !s.startsWith("#") -> { out += parca(birlestir(taban, s), br); br = null }
            }
        }
        return Liste(out, sure, koru, !m.contains("#EXT-X-ENDLIST"))
    }
}
