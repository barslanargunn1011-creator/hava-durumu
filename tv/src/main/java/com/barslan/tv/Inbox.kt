package com.barslan.tv

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Telefondaki Dosya Yöneticisi ile dosya aktarımı (aynı Wi-Fi). TV ağda "_tvbaslatici._tcp" olarak görünür.
 *
 * Telefon → TV: /offer ile teklif, TV ekranda sorar, kabul edilirse /upload. Dosyalar "Gelen dosyalar"a kaydedilir.
 * TV → Telefon: /browse ile izin istenir, TV ekranda sorar, kabul edilirse 30 dakikalık anahtarla /list ve /download.
 * Yalnızca yerel ağdaki cihazlara yanıt verilir.
 */
class Inbox private constructor(context: Context) {

    sealed interface Phase {
        data object Asking : Phase
        data class Receiving(val received: Long) : Phase
        data class Done(val file: File) : Phase
        data class Failed(val message: String) : Phase
        data object Rejected : Phase
    }

    data class Transfer(val id: String, val name: String, val size: Long, val from: String, val phase: Phase)

    /** Telefonun TV'deki dosyaları görme isteği. */
    data class BrowseRequest(val id: String, val from: String)

    private val appContext = context.applicationContext
    private val _transfer = MutableStateFlow<Transfer?>(null)
    val transfer: StateFlow<Transfer?> = _transfer.asStateFlow()
    private val _browse = MutableStateFlow<BrowseRequest?>(null)
    val browse: StateFlow<BrowseRequest?> = _browse.asStateFlow()
    /** Gelen dosyalar listesi değişince artar. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    val dir: File get() = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "Gelen").apply { mkdirs() }

    private val pool = Executors.newCachedThreadPool()
    private var server: ServerSocket? = null
    var port: Int = PORT
        private set
    @Volatile private var decision: CountDownLatch? = null
    @Volatile private var accepted = false
    @Volatile private var browseDecision: CountDownLatch? = null
    @Volatile private var browseAccepted = false
    /** İzin verilen telefonların anahtarları ve bitiş zamanları. */
    private val tokens = java.util.concurrent.ConcurrentHashMap<String, Long>()

    @Synchronized
    fun start() {
        if (server != null) return
        val socket = runCatching { ServerSocket(PORT) }.recoverCatching { ServerSocket(0) }.getOrElse {
            Log.w(TAG, "Port açılamadı", it)
            return
        }
        server = socket
        port = socket.localPort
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

    fun answerBrowse(id: String, yes: Boolean) {
        if (_browse.value?.id != id) return
        browseAccepted = yes
        browseDecision?.countDown()
    }

    fun files(): List<File> = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }?.sortedByDescending { it.lastModified() }.orEmpty()

    fun delete(file: File) {
        if (file.parentFile == dir) file.delete()
        _version.value++
    }

    /** Dosyayı uygun uygulamayla açar; APK ise kurulumu başlatır. */
    fun open(file: File): Boolean {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(file.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { appContext.startActivity(intent) }.isSuccess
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
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) { Log.w(TAG, "NSD kaydı başarısız: $code") }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
        }
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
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
                    parts[0] == "POST" && uri.path == "/browse" -> browse(uri, out)
                    parts[0] == "GET" && uri.path == "/list" -> list(uri, out)
                    parts[0] == "GET" && uri.path == "/download" -> download(uri, out)
                    parts[0] == "GET" && uri.path == "/ping" -> respond(out, 200, "TV Başlatıcı")
                    else -> respond(out, 404, "")
                }
            } catch (e: Exception) {
                Log.w(TAG, "İstek başarısız", e)
            }
        }
    }

    /**
     * Telefon isteği gelince TV'de ekran açmak için. Android arka plandaki uygulamanın ekran açmasını
     * engelleyebildiği için (TV'de başka bir uygulama açıkken) bir tam ekran bildirimi de gönderilir.
     */
    private fun showPrompt() {
        val target = Intent(appContext, ReceiveActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { appContext.startActivity(target) }
        runCatching {
            val nm = appContext.getSystemService(NotificationManager::class.java) ?: return@runCatching
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(NotificationChannel(PROMPT_CHANNEL, "Dosya aktarımı", NotificationManager.IMPORTANCE_HIGH))
            }
            val pi = PendingIntent.getActivity(
                appContext, 0, target, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(appContext, PROMPT_CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Telefondan dosya geliyor")
                .setContentText("Kabul etmek için aç")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .build()
            NotificationManagerCompat.from(appContext).notify(PROMPT_ID, n)
        }
    }

    /** Kullanıcı isteğe bakınca bildirimi kaldırır. */
    fun clearPrompt() {
        runCatching { NotificationManagerCompat.from(appContext).cancel(PROMPT_ID) }
    }

    private fun offer(uri: Uri, out: OutputStream) {
        val name = File(uri.getQueryParameter("name").orEmpty()).name.ifBlank { "dosya" }
        val size = uri.getQueryParameter("size")?.toLongOrNull() ?: -1
        val from = uri.getQueryParameter("from").orEmpty().take(60).ifBlank { "Telefon" }
        if (size !in 0..MAX_SIZE) return respond(out, 400, "size")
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
        showPrompt()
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
        val target = uniqueFile(t.name)
        val part = File(dir, target.name + ".part")
        try {
            part.outputStream().use { fileOut ->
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
            part.renameTo(target)
            _transfer.value = t.copy(phase = Phase.Done(target))
            _version.value++
            respond(out, 200, "ok")
            // APK'lerde kurulum hemen açılır (eski davranış); Android yine onay sorar.
            if (target.name.lowercase().endsWith(".apk")) open(target)
        } catch (e: IOException) {
            part.delete()
            _transfer.value = t.copy(phase = Phase.Failed("Aktarım yarıda kesildi"))
            throw e
        }
    }

    private fun browse(uri: Uri, out: OutputStream) {
        val from = uri.getQueryParameter("from").orEmpty().take(60).ifBlank { "Telefon" }
        val latch: CountDownLatch
        val id: String
        synchronized(this) {
            if (_browse.value != null) return respond(out, 409, "busy")
            id = UUID.randomUUID().toString()
            latch = CountDownLatch(1)
            browseDecision = latch
            browseAccepted = false
            _browse.value = BrowseRequest(id, from)
        }
        showPrompt()
        val answered = latch.await(ASK_TIMEOUT_S, TimeUnit.SECONDS)
        val yes = answered && browseAccepted
        _browse.value = null
        if (yes) {
            val token = UUID.randomUUID().toString()
            tokens[token] = System.currentTimeMillis() + TOKEN_TTL_MS
            respond(out, 200, token)
        } else {
            respond(out, 403, "rejected")
        }
    }

    private fun authorized(uri: Uri): Boolean {
        val exp = tokens[uri.getQueryParameter("token") ?: return false] ?: return false
        return exp > System.currentTimeMillis()
    }

    private fun list(uri: Uri, out: OutputStream) {
        if (!authorized(uri)) return respond(out, 403, "")
        val arr = JSONArray()
        files().forEach { arr.put(JSONObject().put("name", it.name).put("size", it.length()).put("time", it.lastModified())) }
        respond(out, 200, arr.toString(), "application/json")
    }

    private fun download(uri: Uri, out: OutputStream) {
        if (!authorized(uri)) return respond(out, 403, "")
        val name = File(URLDecoder.decode(uri.getQueryParameter("name").orEmpty(), "UTF-8")).name
        val file = File(dir, name)
        if (name.isBlank() || !file.isFile) return respond(out, 404, "")
        out.write(
            ("HTTP/1.1 200 OK\r\nContent-Type: ${mimeOf(name)}\r\nContent-Length: ${file.length()}\r\nConnection: close\r\n\r\n").toByteArray(),
        )
        file.inputStream().use { it.copyTo(out, 64 * 1024) }
        out.flush()
    }

    private fun uniqueFile(name: String): File {
        var f = File(dir, name)
        var i = 1
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        while (f.exists()) f = File(dir, "$base ($i)$ext").also { i++ }
        return f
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

    private fun respond(out: OutputStream, status: Int, body: String, type: String = "text/plain") {
        val data = body.toByteArray()
        val reason = when (status) { 200 -> "OK"; 400 -> "Bad Request"; 403 -> "Forbidden"; 404 -> "Not Found"; 409 -> "Conflict"; else -> "Error" }
        out.write("HTTP/1.1 $status $reason\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n".toByteArray())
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
        private const val PROMPT_CHANNEL = "dosya_aktarim"
        private const val PROMPT_ID = 441
        const val SERVICE_TYPE = "_tvbaslatici._tcp."
        private const val TAG = "Inbox"
        private const val MAX_SIZE = 8L * 1024 * 1024 * 1024
        private const val ASK_TIMEOUT_S = 90L
        private const val TOKEN_TTL_MS = 30 * 60_000L
        private val V4_MAPPED = ByteArray(12).also { it[10] = -1; it[11] = -1 }

        fun mimeOf(name: String): String {
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext == "apk") return "application/vnd.android.package-archive"
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }

        @Volatile private var instance: Inbox? = null

        fun get(context: Context): Inbox =
            instance ?: synchronized(this) { instance ?: Inbox(context).also { instance = it } }
    }
}
