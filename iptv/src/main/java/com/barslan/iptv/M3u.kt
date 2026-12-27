package com.barslan.iptv

import java.io.BufferedReader
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest

/** M3U / M3U8 listesini satır satır okur; yüz binlik listede de belleği doldurmaz. */
class M3u(private val kaynak: String) {
    /** Listenin başlığındaki yayın akışı adresi. */
    var epg = ""; private set
    private val gorulen = HashMap<String, Int>()
    private val diziler = HashSet<String>()
    private val oznitelik = Regex("([A-Za-z0-9_\\-]+)=\"([^\"]*)\"")

    fun oku(r: BufferedReader, ver: (Oge) -> Unit): Int {
        var n = 0; var bilgi = ""; var extGrup = ""; var ua = ""; var ref = ""; var sira = 0
        while (true) {
            val s = (r.readLine() ?: break).trim().removePrefix("\uFEFF")
            when {
                s.isEmpty() -> {}
                s.startsWith("#EXTM3U", true) -> { val a = nitelikler(s); epg = (a["x-tvg-url"] ?: a["url-tvg"] ?: a["tvg-url"]).orEmpty().split(',').first().trim() }
                s.startsWith("#EXTINF", true) -> { bilgi = s; extGrup = ""; ua = ""; ref = "" }
                s.startsWith("#EXTGRP:", true) -> extGrup = s.substring(8).trim()
                s.startsWith("#EXTVLCOPT:http-user-agent=", true) -> ua = s.substringAfter('=').trim()
                s.startsWith("#EXTVLCOPT:http-referrer=", true) -> ref = s.substringAfter('=').trim()
                s.startsWith("#") -> {}
                else -> {
                    if ("://" in s) { sira++; n += ekle(bilgi, s, extGrup, ua, ref, sira, ver) }
                    bilgi = ""; extGrup = ""; ua = ""; ref = ""
                }
            }
        }
        return n
    }

    private fun nitelikler(s: String) = oznitelik.findAll(s).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

    private fun adi(s: String): String { // tırnak dışındaki ilk virgülden sonrası
        var t = false
        for (i in s.indices) { if (s[i] == '"') t = !t else if (s[i] == ',' && !t) return s.substring(i + 1).trim() }
        return s.substringAfterLast(',', "").trim()
    }

    private fun ekle(bilgi: String, ham: String, extGrup: String, ua0: String, ref0: String, sira: Int, ver: (Oge) -> Unit): Int {
        val a = nitelikler(bilgi)
        val url = ham.substringBefore('|'); var ua = ua0; var ref = ref0
        ham.substringAfter('|', "").split('&').forEach { p ->
            val v = runCatching { URLDecoder.decode(p.substringAfter('=', ""), "UTF-8") }.getOrDefault("")
            when (p.substringBefore('=').lowercase()) { "user-agent" -> ua = v; "referer", "referrer" -> ref = v }
        }
        if (ua.isEmpty()) ua = a["user-agent"].orEmpty()
        val ad = adi(bilgi).ifEmpty { a["tvg-name"].orEmpty() }.ifEmpty { url.substringAfterLast('/').substringBefore('?') }
        val grup = a["group-title"].orEmpty().ifEmpty { extGrup }.ifEmpty { "Diğer" }
        val logo = a["tvg-logo"].orEmpty().ifEmpty { a["logo"].orEmpty() }
        val yol = url.substringBefore('?').lowercase()
        val uz = yol.substringAfterLast('/').substringAfterLast('.', "")
        val dosya = uz in DOSYA
        val parca = if ("/series/" in yol || (dosya && "/movie/" !in yol)) Metin.bolumAyir(ad) else null
        if (parca != null) {
            val dk = "$kaynak:$DIZI:" + iz(parca.first.lowercase() + "|" + grup)
            var n = 1
            if (diziler.add(dk)) { ver(Oge(dk, kaynak, DIZI, parca.first, logo, grup, no = sira)); n++ }
            ver(Oge(anahtar(BOLUM, "$ad|$grup"), kaynak, BOLUM, ad, logo, grup, url, ust = dk, sezon = parca.second, bolum = parca.third, no = sira, uzanti = uz, ua = ua, referer = ref))
            return n
        }
        val film = "/movie/" in yol || dosya
        val gun = (a["catchup-days"] ?: a["tvg-rec"] ?: a["timeshift"])?.toIntOrNull() ?: 0
        val ct = a["catchup"] ?: a["catchup-type"] ?: ""
        ver(Oge(anahtar(if (film) FILM else CANLI, "$ad|$grup"), kaynak, if (film) FILM else CANLI, ad, logo, grup, url, a["tvg-id"].orEmpty().trim().lowercase(),
            a["tvg-chno"]?.toIntOrNull() ?: sira, arsiv = if (film) 0 else if (gun > 0) gun else if (ct.isNotEmpty()) 7 else 0, arsivTur = ct.lowercase(), arsivKalip = a["catchup-source"].orEmpty(),
            uzanti = uz, ua = ua, referer = ref))
        return 1
    }

    /** Adres (jeton) değişse de aynı kalan anahtar; favoriler ve TV ile eşitleme buna dayanır. */
    private fun anahtar(tur: Int, s: String): String { val k = "$tur$s"; val n = (gorulen[k] ?: 0) + 1; gorulen[k] = n; return "$kaynak:$tur:" + iz(if (n == 1) s else "$s#$n") }

    companion object {
        private val DOSYA = setOf("mp4", "mkv", "avi", "mov", "m4v", "wmv", "flv", "webm", "mpg", "mpeg")
        fun iz(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

        /** get.php?username=…&password=… biçimindeki adres aslında bir Xtream hesabıdır. */
        fun xtreamMi(url: String): Triple<String, String, String>? = runCatching {
            val u = URI(url.trim()); if (!u.path.orEmpty().endsWith("get.php")) return null
            val q = u.rawQuery.orEmpty().split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
            Triple("${u.scheme}://${u.rawAuthority}", q["username"] ?: return null, q["password"] ?: return null)
        }.getOrNull()

        /** Geçmiş yayın adresi (sn cinsinden başlangıç ve bitiş). Sunucu desteklemiyorsa null. */
        fun arsivAdresi(o: Oge, bas: Long, bit: Long, simdi: Long): String? {
            if (o.arsiv <= 0) return null
            val sure = bit - bas
            fun doldur(k: String): String {
                val z = java.time.Instant.ofEpochSecond(bas).atZone(java.time.ZoneOffset.UTC)
                var t = k
                for ((ad, v) in listOf("utc" to bas, "start" to bas, "timestamp" to simdi, "lutc" to simdi, "now" to simdi, "end" to bit, "utcend" to bit, "duration" to sure, "offset" to simdi - bas))
                    t = t.replace("\${$ad}", "$v").replace("{$ad}", "$v")
                t = Regex("\\$?\\{(duration|offset):(\\d+)\\}").replace(t) { m -> ((if (m.groupValues[1] == "duration") sure else simdi - bas) / m.groupValues[2].toLong().coerceAtLeast(1)).toString() }
                for ((ad, v) in listOf("Y" to "%04d".format(z.year), "m" to "%02d".format(z.monthValue), "d" to "%02d".format(z.dayOfMonth), "H" to "%02d".format(z.hour), "M" to "%02d".format(z.minute), "S" to "%02d".format(z.second)))
                    t = t.replace("{$ad}", v)
                return t
            }
            val u = o.url
            return when {
                o.arsivTur == "append" -> u + doldur(o.arsivKalip)
                o.arsivKalip.isNotEmpty() -> doldur(o.arsivKalip)
                o.arsivTur in setOf("flussonic", "flussonic-hls", "fs") -> Regex("/(index|video|mono)\\.m3u8").replace(u) { "/${it.groupValues[1]}-$bas-$sure.m3u8" }.takeIf { it != u } ?: Regex("/mpegts").replace(u, "/timeshift_abs-$bas.ts")
                else -> u + (if ('?' in u) "&" else "?") + "utc=$bas&lutc=$simdi"
            }
        }
    }
}
