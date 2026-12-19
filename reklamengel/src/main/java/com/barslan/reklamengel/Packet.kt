package com.barslan.reklamengel

/** IPv4/UDP DNS paketlerini okuma ve yanıt paketi kurma. */
object Packet {
    fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
    private fun put16(b: ByteArray, i: Int, v: Int) { b[i] = (v shr 8).toByte(); b[i + 1] = v.toByte() }

    /** Paket IPv4 + UDP hedef port 53 ise DNS yükünün başladığı konum, değilse -1. */
    fun dnsOffset(p: ByteArray, len: Int): Int {
        if (len < 40) return -1
        if ((p[0].toInt() and 0xFF) shr 4 != 4) return -1
        if ((p[9].toInt() and 0xFF) != 17) return -1
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (len < ihl + 8 + 12) return -1
        if (u16(p, ihl + 2) != 53) return -1
        return ihl + 8
    }

    /** İlk sorunun alan adı, türü ve sorunun bittiği konum. */
    fun parseQuestion(d: ByteArray): Triple<String, Int, Int>? {
        if (d.size < 12 || u16(d, 4) < 1) return null
        var i = 12
        val sb = StringBuilder()
        while (true) {
            if (i >= d.size) return null
            val l = d[i].toInt() and 0xFF
            if (l == 0) { i++; break }
            if (l and 0xC0 != 0 || i + 1 + l > d.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 1..l) sb.append((d[i + k].toInt() and 0xFF).toChar())
            i += 1 + l
        }
        if (i + 4 > d.size) return null
        return Triple(sb.toString().lowercase(), u16(d, i), i + 4)
    }

    /** Engellenen sorgu için yanıt: A → 0.0.0.0, AAAA → ::, diğerleri boş yanıt. */
    fun blockedAnswer(d: ByteArray, qEnd: Int, qtype: Int): ByteArray {
        val rdLen = when (qtype) { 1 -> 4; 28 -> 16; else -> 0 }
        val out = ByteArray(qEnd + if (rdLen > 0) 12 + rdLen else 0)
        System.arraycopy(d, 0, out, 0, qEnd)
        out[2] = ((d[2].toInt() and 0x79) or 0x80).toByte()
        out[3] = 0x80.toByte()
        put16(out, 4, 1)
        put16(out, 6, if (rdLen > 0) 1 else 0)
        put16(out, 8, 0)
        put16(out, 10, 0)
        if (rdLen > 0) {
            var i = qEnd
            put16(out, i, 0xC00C); i += 2
            put16(out, i, qtype); i += 2
            put16(out, i, 1); i += 2
            put16(out, i, 0); put16(out, i + 2, 60); i += 4
            put16(out, i, rdLen)
        }
        return out
    }

    /** İstek paketinin tersine giden IPv4/UDP yanıt paketi. */
    fun reply(req: ByteArray, payload: ByteArray): ByteArray {
        val ihl = (req[0].toInt() and 0x0F) * 4
        val total = 28 + payload.size
        val o = ByteArray(total)
        o[0] = 0x45.toByte()
        put16(o, 2, total)
        o[6] = 0x40.toByte()
        o[8] = 64.toByte()
        o[9] = 17.toByte()
        System.arraycopy(req, 16, o, 12, 4)
        System.arraycopy(req, 12, o, 16, 4)
        put16(o, 10, checksum(o, 20))
        put16(o, 20, u16(req, ihl + 2))
        put16(o, 22, u16(req, ihl))
        put16(o, 24, 8 + payload.size)
        System.arraycopy(payload, 0, o, 28, payload.size)
        return o
    }

    private fun checksum(b: ByteArray, len: Int): Int {
        var s = 0L
        var i = 0
        while (i < len) { s += u16(b, i); i += 2 }
        while (s shr 16 != 0L) s = (s and 0xFFFF) + (s shr 16)
        return (s.inv() and 0xFFFF).toInt()
    }
}
