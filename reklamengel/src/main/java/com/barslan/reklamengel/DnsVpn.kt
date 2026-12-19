package com.barslan.reklamengel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Yerel VPN: yalnızca sahte DNS adresine giden trafik buraya gelir.
 * Engelli alan adlarına 0.0.0.0 döner, diğerlerini üst DNS'e iletir.
 */
class DnsVpn : VpnService() {
    companion object {
        @Volatile var running = false
        private const val DNS = "10.111.222.2"
        fun start(c: Context) { c.startService(Intent(c, DnsVpn::class.java)) }
        fun stop(c: Context) { c.startService(Intent(c, DnsVpn::class.java).setAction("stop")) }
    }

    private var tun: ParcelFileDescriptor? = null
    private var worker: Thread? = null
    private var pool: ExecutorService? = null
    @Volatile private var stopping = false
    private val lock = Any()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        if (tun == null) launch()
        return START_STICKY
    }

    private fun launch() {
        Store.init(this)
        val b = Builder()
            .setSession("Reklam Engel")
            .addAddress("10.111.222.1", 24)
            .addDnsServer(DNS)
            .addRoute(DNS, 32)
            .setConfigureIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        try { b.addDisallowedApplication(packageName) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 29) b.setMetered(false)
        val fd = try { b.establish() } catch (_: Exception) { null }
        if (fd == null) { stopSelf(); return }
        tun = fd
        stopping = false
        running = true
        val p = Executors.newFixedThreadPool(6)
        pool = p
        worker = Thread({ loop(fd, p) }, "dns-tun").apply { isDaemon = true; start() }
    }

    private fun loop(fd: ParcelFileDescriptor, p: ExecutorService) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val pfd = StructPollfd()
        pfd.fd = fd.fileDescriptor
        pfd.events = OsConstants.POLLIN.toShort()
        val buf = ByteArray(32767)
        while (!stopping) {
            try {
                if (Os.poll(arrayOf(pfd), 1000) <= 0) continue
                val n = input.read(buf)
                if (n > 0) handle(buf.copyOf(n), output, p)
            } catch (_: Exception) {
                if (stopping) break
                try { Thread.sleep(50) } catch (_: Exception) {}
            }
        }
    }

    private fun handle(pkt: ByteArray, out: FileOutputStream, p: ExecutorService) {
        val off = Packet.dnsOffset(pkt, pkt.size)
        if (off < 0) return
        val end = minOf(pkt.size, off - 8 + Packet.u16(pkt, off - 4))
        if (end <= off + 12) return
        val dns = pkt.copyOfRange(off, end)
        val (domain, qtype, qEnd) = Packet.parseQuestion(dns) ?: return
        if (Filter.isBlocked(domain)) {
            Stats.add(domain, true)
            write(out, Packet.reply(pkt, Packet.blockedAnswer(dns, qEnd, qtype)))
        } else {
            Stats.add(domain, false)
            try { p.execute { forward(pkt, dns, out) } } catch (_: Exception) {}
        }
    }

    private fun forward(pkt: ByteArray, dns: ByteArray, out: FileOutputStream) {
        try {
            DatagramSocket().use { s ->
                protect(s)
                s.soTimeout = 5000
                s.send(DatagramPacket(dns, dns.size, InetAddress.getByName(Store.upstream), 53))
                val r = ByteArray(4096)
                val dp = DatagramPacket(r, r.size)
                s.receive(dp)
                write(out, Packet.reply(pkt, r.copyOf(dp.length)))
            }
        } catch (_: Exception) {}
    }

    private fun write(out: FileOutputStream, b: ByteArray) {
        synchronized(lock) { try { out.write(b) } catch (_: Exception) {} }
    }

    private fun shutdown() {
        stopping = true
        running = false
        worker?.let { try { it.join(1500) } catch (_: Exception) {} }
        worker = null
        pool?.shutdownNow()
        pool = null
        try { tun?.close() } catch (_: Exception) {}
        tun = null
    }

    override fun onRevoke() {
        shutdown()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }
}
