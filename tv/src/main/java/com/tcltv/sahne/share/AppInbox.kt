package com.tcltv.sahne.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Receives apps (APK files) sent from the phone's Dosya Yöneticisi over the local network. The TV is announced as
 * "_tvbaslatici._tcp"; a phone first offers a file (/offer), the TV asks on screen, and only an accepted offer may be
 * uploaded (/upload). Only devices on the local network are answered, and Android still confirms every install.
 */
class AppInbox private constructor(context: Context) {

    sealed interface Phase {
        data object Asking : Phase
        data class Receiving(val received: Long) : Phase
        data class Done(val file: File) : Phase
        data class Failed(val message: String) : Phase
        data object Rejected : Phase
    }

    data class Transfer(val id: String, val name: String, val size: Long, val from: String, val phase: Phase)

    private val appContext = context.applicationContext
    private val _transfer = MutableStateFlow<Transfer?>(null)
    val transfer: StateFlow<Transfer?> = _transfer.asStateFlow()

    private val pool = Executors.newCachedThreadPool()
    private var server: ServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    @Volatile private var decision: CountDownLatch? = null
    @Volatile private var accepted = false

    @Synchronized
    fun start() {
        if (server != null) return
        val socket = runCatching { ServerSocket(PORT) }.recoverCatching { ServerSocket(0) }.getOrElse {
            Log.w(TAG, "Inbox could not open a port", it)
            return
        }
        server = socket
        pool.execute {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (e: IOException) { break }
                pool.execute { serve(client) }
            }
        }
        announce(socket.localPort)
    }

    fun accept(id: String) = decide(id, true)
    fun reject(id: String) = decide(id, false)

    /** Clears a finished transfer once its screen is closed. */
    fun dismiss(id: String) {
        val t = _transfer.value ?: return
        if (t.id != id) return
        if (t.phase == Phase.Asking) decide(id, false)
        if (t.phase !is Phase.Receiving) _transfer.value = null
    }

    private fun decide(id: String, yes: Boolean) {
        if (_transfer.value?.id != id) return
        accepted = yes
        decision?.countDown()
    }

    private fun announce(port: Int) {
        val nsd = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        val info = NsdServiceInfo().apply {
            serviceName = "TV Başlatıcı (${Build.MODEL})"
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) { Log.w(TAG, "NSD registration failed: $code") }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
        }
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }.onSuccess { registration = listener }
    }

    private fun serve(socket: Socket) {
        socket.use { s ->
            try {
                s.soTimeout = 60_000
                if (!isLocal(s.inetAddress)) return
                val input = s.getInputStream()
                val out = s.getOutputStream()
                val head = readHead(input) ?: return
                val lines = head.split("\r\n")
                val parts = lines.first().split(" ")
                if (parts.size < 2) return respond(out, 400, "")
                val uri = Uri.parse("http://tv" + parts[1])
                val length = lines.drop(1).firstOrNull { it.lowercase().startsWith("content-length:") }
                    ?.substringAfter(':')?.trim()?.toLongOrNull() ?: 0L
                when {
                    parts[0] == "POST" && uri.path == "/offer" -> offer(uri, out)
                    parts[0] == "POST" && uri.path == "/upload" -> upload(uri, length, input, out)
                    parts[0] == "GET" && uri.path == "/ping" -> respond(out, 200, "TV Başlatıcı")
                    else -> respond(out, 404, "")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Inbox request failed", e)
            }
        }
    }

    private fun offer(uri: Uri, out: OutputStream) {
        val name = File(uri.getQueryParameter("name").orEmpty()).name
        val size = uri.getQueryParameter("size")?.toLongOrNull() ?: -1
        val from = uri.getQueryParameter("from").orEmpty().take(60).ifBlank { "Telefon" }
        if (!name.lowercase().endsWith(".apk") || size !in 1..MAX_SIZE) return respond(out, 400, "only apk")
        val latch: CountDownLatch
        val id: String
        synchronized(this) {
            val current = _transfer.value
            if (current != null && (current.phase == Phase.Asking || current.phase is Phase.Receiving)) return respond(out, 409, "busy")
            id = UUID.randomUUID().toString()
            latch = CountDownLatch(1)
            decision = latch
            accepted = false
            _transfer.value = Transfer(id, name, size, from, Phase.Asking)
        }
        appContext.startActivity(
            Intent(appContext, ReceiveActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        val answered = latch.await(ASK_TIMEOUT_S, TimeUnit.SECONDS)
        val t = _transfer.value
        if (answered && accepted && t?.id == id) {
            _transfer.value = t.copy(phase = Phase.Receiving(0))
            respond(out, 200, id)
        } else {
            if (t?.id == id) _transfer.value = t.copy(phase = Phase.Rejected)
            respond(out, 403, "rejected")
        }
    }

    private fun upload(uri: Uri, length: Long, input: InputStream, out: OutputStream) {
        val t = _transfer.value
        if (t == null || t.id != uri.getQueryParameter("id") || t.phase !is Phase.Receiving) return respond(out, 403, "")
        if (length != t.size) return respond(out, 400, "size")
        val dir = File(appContext.cacheDir, "inbox").apply { deleteRecursively(); mkdirs() }
        val file = File(dir, t.name)
        try {
            file.outputStream().use { fileOut ->
                val buf = ByteArray(64 * 1024)
                var got = 0L
                var shown = 0L
                while (got < length) {
                    val n = input.read(buf, 0, minOf(buf.size.toLong(), length - got).toInt())
                    if (n < 0) throw IOException("closed")
                    fileOut.write(buf, 0, n)
                    got += n
                    if (got - shown > 256 * 1024 || got == length) {
                        shown = got
                        _transfer.value = t.copy(phase = Phase.Receiving(got))
                    }
                }
            }
            _transfer.value = t.copy(phase = Phase.Done(file))
            respond(out, 200, "ok")
        } catch (e: IOException) {
            file.delete()
            _transfer.value = t.copy(phase = Phase.Failed("Aktarım yarıda kesildi"))
            throw e
        }
    }

    private fun readHead(input: InputStream): String? {
        val bytes = java.io.ByteArrayOutputStream()
        var matched = 0
        val end = byteArrayOf(13, 10, 13, 10)
        while (matched < 4) {
            val b = input.read()
            if (b < 0) return null
            bytes.write(b)
            matched = if (b.toByte() == end[matched]) matched + 1 else if (b == 13) 1 else 0
            if (bytes.size() > 16 * 1024) return null
        }
        return bytes.toString(Charsets.UTF_8.name())
    }

    private fun respond(out: OutputStream, status: Int, body: String) {
        val data = body.toByteArray()
        val reason = when (status) { 200 -> "OK"; 400 -> "Bad Request"; 403 -> "Forbidden"; 404 -> "Not Found"; 409 -> "Conflict"; else -> "Error" }
        out.write("HTTP/1.1 $status $reason\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(data)
        out.flush()
    }

    private fun isLocal(address: InetAddress): Boolean {
        val raw = address.address
        val v4 = if (raw.size == 16 && raw.copyOfRange(0, 12).contentEquals(V4_MAPPED)) InetAddress.getByAddress(raw.copyOfRange(12, 16)) else address
        return v4.isSiteLocalAddress || v4.isLinkLocalAddress || v4.isLoopbackAddress
    }

    companion object {
        const val PORT = 8788
        const val SERVICE_TYPE = "_tvbaslatici._tcp."
        private const val TAG = "AppInbox"
        private const val MAX_SIZE = 4L * 1024 * 1024 * 1024
        private const val ASK_TIMEOUT_S = 90L
        private val V4_MAPPED = ByteArray(12).also { it[10] = -1; it[11] = -1 }

        @Volatile private var instance: AppInbox? = null

        fun get(context: Context): AppInbox =
            instance ?: synchronized(this) { instance ?: AppInbox(context).also { instance = it } }
    }
}
