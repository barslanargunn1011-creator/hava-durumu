package com.barslan.kulaklik

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Huawei / Honor FreeBuds: AI Life uygulamasının kullandığı SPP (RFCOMM) protokolüyle
 * sol, sağ ve kutu pilini doğrudan kulaklıktan okur.
 * Paket: 'Z' | uzunluk (2 bayt, gövde+1) | 0x00 | komut (2 bayt) | TLV'ler | CRC16-XMODEM (2 bayt).
 * Komut 0x0108 = pil bilgisi, 0x0127 = pil değişti. TLV 2 = [sol, sağ, kutu], TLV 3 = şarj durumu.
 */
class HuaweiBuds(
    private val d: BluetoothDevice,
    private val onPods: (ApplePods.Pods) -> Unit,
    private val log: (String) -> Unit = {},
) {
    @Volatile private var sock: BluetoothSocket? = null
    @Volatile private var stopped = false

    fun start() { thread(name = "huawei-spp", isDaemon = true) { run() } }

    fun stop() {
        stopped = true
        try { sock?.close() } catch (_: Exception) {}
    }

    /** Önce standart SPP, sonra kulaklığın bildirdiği ses dışı diğer kanallar. */
    @SuppressLint("MissingPermission")
    private fun candidates(): List<UUID> {
        val extra = try {
            d.uuids?.map { it.uuid }.orEmpty().filter { u ->
                val s = u.toString().lowercase()
                u != SPP && !(s.endsWith(BASE) && s.substring(4, 8).toInt(16) in AUDIO)
            }
        } catch (_: Exception) { emptyList() }
        return (listOf(SPP) + extra).distinct()
    }

    @SuppressLint("MissingPermission")
    private fun run() {
        val list = candidates()
        log("Denenecek kanal sayısı: ${list.size}")
        for (round in 0 until 2) {
            for (u in list) for (secure in listOf(true, false)) {
                if (stopped) return
                try {
                    val s = if (secure) d.createRfcommSocketToServiceRecord(u) else d.createInsecureRfcommSocketToServiceRecord(u)
                    sock = s
                    log("Bağlanıyor: $u" + if (secure) "" else " (güvensiz)")
                    s.connect()
                    log("Bağlandı. Pil isteniyor…")
                    val out = s.outputStream
                    out.write(packet(byteArrayOf(0x01, 0x08), listOf(1, 2, 3)))
                    out.flush()
                    val inp = s.inputStream
                    val end = SystemClock.elapsedRealtime() + 30_000
                    var frames = 0
                    while (!stopped && SystemClock.elapsedRealtime() < end) {
                        val f = readFrame(inp) ?: break
                        if (f.size <= 4) continue
                        val body = f.copyOfRange(0, f.size - 2)
                        if (frames++ < 12) log("Gelen: " + hex(body))
                        if (handle(body)) log("Pil okundu ✓")
                    }
                    try { s.close() } catch (_: Exception) {}
                    if (frames == 0) { log("Bağlandı ama cevap gelmedi"); continue }
                    return
                } catch (e: Exception) {
                    log("Olmadı: " + (e.message ?: e.javaClass.simpleName))
                    try { sock?.close() } catch (_: Exception) {}
                }
            }
            if (stopped) return
            try { Thread.sleep(1500) } catch (_: InterruptedException) { return }
        }
        log("Kulaklığa bağlanılamadı. AI Life açıksa kapatıp tekrar dene.")
    }

    private fun handle(body: ByteArray): Boolean {
        val c1 = body[0].toInt() and 0xFF
        val c2 = body[1].toInt() and 0xFF
        if (c1 != 0x01 || (c2 != 0x08 && c2 != 0x27)) return false
        var levels: ByteArray? = null
        var charging: ByteArray? = null
        var i = 2
        while (i + 1 < body.size) {
            val type = body[i].toInt() and 0xFF
            val len = body[i + 1].toInt() and 0xFF
            if (i + 2 + len > body.size) break
            val v = body.copyOfRange(i + 2, i + 2 + len)
            when (type) { 2 -> levels = v; 3 -> charging = v }
            i += 2 + len
        }
        val l = levels ?: return false
        if (l.size < 3) return false
        fun lv(k: Int) = (l[k].toInt() and 0xFF).let { if (it in 0..100) it else -1 }
        fun ch(k: Int) = charging?.let { k < it.size && it[k].toInt() != 0 } ?: false
        onPods(ApplePods.Pods(lv(0), lv(1), lv(2), ch(0), ch(1), ch(2)))
        return true
    }

    companion object {
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
        private const val BASE = "-0000-1000-8000-00805f9b34fb"
        private val AUDIO = setOf(0x1108, 0x110A, 0x110B, 0x110C, 0x110D, 0x110E, 0x111E, 0x111F, 0x1112, 0x1200, 0x1203)

        fun hex(b: ByteArray) = b.take(40).joinToString(" ") { "%02X".format(it) } + if (b.size > 40) " …" else ""

        fun packet(cmd: ByteArray, types: List<Int>): ByteArray {
            val body = ByteArrayOutputStream()
            body.write(cmd)
            types.forEach { body.write(it); body.write(0) }
            val b = body.toByteArray()
            val len = b.size + 1
            val all = byteArrayOf(0x5A, (len shr 8).toByte(), len.toByte(), 0) + b
            val crc = crc16(all)
            return all + byteArrayOf((crc shr 8).toByte(), crc.toByte())
        }

        fun crc16(data: ByteArray): Int {
            var crc = 0
            for (x in data) {
                crc = crc xor ((x.toInt() and 0xFF) shl 8)
                repeat(8) { crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1 }
                crc = crc and 0xFFFF
            }
            return crc
        }

        private fun readFully(i: InputStream, n: Int): ByteArray? {
            val b = ByteArray(n)
            var o = 0
            while (o < n) {
                val r = i.read(b, o, n - o)
                if (r < 0) return null
                o += r
            }
            return b
        }

        /** Gövde + CRC döner; bozuk çerçevede boş dizi, akış bitince null. */
        private fun readFrame(i: InputStream): ByteArray? {
            while (true) {
                val x = i.read()
                if (x < 0) return null
                if (x == 0x5A) break
            }
            val h = readFully(i, 3) ?: return null
            val len = ((h[0].toInt() and 0xFF) shl 8) or (h[1].toInt() and 0xFF)
            if (h[2].toInt() != 0 || len < 3 || len > 2048) return ByteArray(0)
            return readFully(i, len - 1 + 2)
        }
    }
}
