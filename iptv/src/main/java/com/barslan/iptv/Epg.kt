package com.barslan.iptv

import java.io.BufferedInputStream
import java.io.InputStream
import java.io.StringReader
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/** XMLTV yayın akışını akış hâlinde okur (gz de olabilir). */
object Xmltv {
    fun ac(i: InputStream): InputStream {
        val b = BufferedInputStream(i, 65536); b.mark(4); val x = b.read(); val y = b.read(); b.reset()
        return if (x == 0x1f && y == 0x8b) GZIPInputStream(b, 65536) else b
    }

    /** [kanal]: kimlik ve görünen adlar; [program]: her yayın. Zamanlar ms. */
    fun oku(i: InputStream, kanal: (String, List<String>) -> Unit, program: (Program) -> Unit) {
        val h = object : DefaultHandler() {
            val b = StringBuilder(); var yaz = false; var id = ""; var adlar = ArrayList<String>()
            var bas = 0L; var bit = 0L; var ad = ""; var acik = ""; var kid = ""
            override fun resolveEntity(p: String?, s: String?) = InputSource(StringReader(""))
            override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                b.setLength(0)
                when (q) {
                    "channel" -> { id = a.getValue("id").orEmpty().trim().lowercase(); adlar = ArrayList() }
                    "programme" -> { kid = a.getValue("channel").orEmpty().trim().lowercase(); bas = zaman(a.getValue("start")); bit = zaman(a.getValue("stop")); ad = ""; acik = "" }
                    "display-name", "title", "desc" -> yaz = true
                }
            }
            override fun characters(c: CharArray, s: Int, n: Int) { if (yaz) b.append(c, s, n) }
            override fun endElement(u: String?, l: String?, q: String) {
                when (q) {
                    "display-name" -> { adlar.add(b.toString().trim()); yaz = false }
                    "title" -> { if (ad.isEmpty()) ad = b.toString().trim(); yaz = false }
                    "desc" -> { if (acik.isEmpty()) acik = b.toString().trim(); yaz = false }
                    "channel" -> kanal(id, adlar)
                    "programme" -> if (bas > 0) program(Program(kid, bas, if (bit > bas) bit else bas + 1_800_000, ad, acik))
                }
            }
        }
        SAXParserFactory.newInstance().newSAXParser().parse(InputSource(i), h)
    }

    /** "20261227203000 +0300" → ms */
    fun zaman(s: String?): Long {
        val t = s?.trim().orEmpty(); val r = t.takeWhile { it.isDigit() }.padEnd(14, '0'); if (t.length < 8) return 0
        return runCatching {
            val d = LocalDateTime.of(r.substring(0, 4).toInt(), r.substring(4, 6).toInt(), r.substring(6, 8).toInt(), r.substring(8, 10).toInt(), r.substring(10, 12).toInt(), r.substring(12, 14).toInt())
            val o = t.dropWhile { it.isDigit() }.trim()
            val fark = if (o.length >= 5 && (o[0] == '+' || o[0] == '-')) (if (o[0] == '-') -1 else 1) * (o.substring(1, 3).toInt() * 60 + o.takeLast(2).toInt()) else 0
            d.toEpochSecond(ZoneOffset.UTC) * 1000 - fark * 60_000L
        }.getOrDefault(0)
    }
}

/** Dışarıdan yüklenen altyazı: SRT, VTT ve basit ASS/SSA. */
data class Satir(val bas: Long, val bit: Long, val yazi: String)
object Altyazi {
    private val ZAMAN = Regex("(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})\\s*-->\\s*(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})")
    private fun ms(h: String, m: String, s: String, k: String) = ((h.toLongOrNull() ?: 0) * 3600 + m.toLong() * 60 + s.toLong()) * 1000 + k.padEnd(3, '0').toLong()
    private fun sade(s: String) = s.replace(Regex("<[^>]*>|\\{[^}]*\\}"), "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").trim()

    fun coz(t0: String): List<Satir> {
        val t = t0.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val l = ArrayList<Satir>()
        if ("[Events]" in t) {
            t.lineSequence().filter { it.startsWith("Dialogue:") }.forEach { s ->
                val p = s.substringAfter(':').split(",", limit = 10); if (p.size < 10) return@forEach
                fun z(x: String): Long { val q = x.trim().split(':', '.'); return if (q.size < 4) 0 else (q[0].toLong() * 3600 + q[1].toLong() * 60 + q[2].toLong()) * 1000 + q[3].toLong() * 10 }
                runCatching { l.add(Satir(z(p[1]), z(p[2]), sade(p[9].replace("\\N", "\n").replace("\\n", "\n")))) }
            }
        } else {
            val s = t.split('\n'); var i = 0
            while (i < s.size) {
                val m = ZAMAN.find(s[i]); i++
                if (m == null) continue
                val g = m.groupValues; val y = StringBuilder()
                while (i < s.size && s[i].isNotBlank()) { if (y.isNotEmpty()) y.append('\n'); y.append(s[i]); i++ }
                l.add(Satir(ms(g[1], g[2], g[3], g[4]), ms(g[5], g[6], g[7], g[8]), sade(y.toString())))
            }
        }
        return l.filter { it.yazi.isNotEmpty() && it.bit > it.bas }.sortedBy { it.bas }
    }
    /** Eski Türkçe altyazılar çoğu zaman Windows-1254'tür. */
    fun yaziya(b: ByteArray): String {
        if (b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, Charsets.UTF_16LE)
        if (b.size > 1 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, Charsets.UTF_16BE)
        return runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString() }.getOrElse { String(b, java.nio.charset.Charset.forName("windows-1254")) }
    }
    fun simdi(l: List<Satir>, ms: Long): String {
        var a = 0; var b = l.size
        while (a < b) { val o = (a + b) / 2; if (l[o].bas <= ms) a = o + 1 else b = o }
        return (maxOf(0, a - 4) until a).map { l[it] }.filter { ms < it.bit }.joinToString("\n") { it.yazi }
    }
}
