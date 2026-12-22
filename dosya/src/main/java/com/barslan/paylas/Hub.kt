package com.barslan.paylas

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Gönderilecek dosya. [path] doluysa telefondaki bir dosya (uygulama APK'sı), değilse içerik adresi. */
data class Item(val name: String, val size: Long, val mime: String, val uri: Uri? = null, val path: String? = null) {
    fun open(c: Context): InputStream = if (path != null) File(path).inputStream() else c.contentResolver.openInputStream(uri!!) ?: throw IOException("$name açılamadı")
}
data class Peer(val id: String, val name: String, val host: String, val port: Int)
data class Offer(val id: String, val from: String, val names: List<String>, val sizes: List<Long>) { val total = sizes.sum() }
data class Got(val name: String, val size: Long, val uri: String, val mime: String, val from: String, val time: Long)

enum class Phase { WAITING, RUNNING, DONE, FAILED }
/** Süren ya da biten aktarım. */
data class Job(val out: Boolean, val peer: String, val count: Int, val total: Long, val sent: Long = 0, val file: String = "", val phase: Phase = Phase.WAITING, val note: String = "", val speed: Long = 0)

/** Telefonu ağda görünür yapan sunucu ve aktarımlar. Uygulama kapansa da HubService çalıştıkça yaşar. */
@SuppressLint("StaticFieldLeak")
object Hub {
    const val TYPE = "_barslanpaylas._tcp."
    private const val MAX = 64L * 1024 * 1024 * 1024
    lateinit var ctx: Context; private set
    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newCachedThreadPool()

    val peers = mutableStateListOf<Peer>()
    val history = mutableStateListOf<Got>()
    var offer by mutableStateOf<Offer?>(null); private set
    var job by mutableStateOf<Job?>(null); private set
    var visible by mutableStateOf(false); private set
    var port = 0; private set

    /** Tarayıcı paylaşımı: yalnızca QR ekranı açıkken çalışır, anahtar her seferinde değişir. */
    @Volatile var webToken: String? = null; private set
    @Volatile private var webItems: List<Item> = emptyList()

    private var server: ServerSocket? = null
    private var latch: CountDownLatch? = null
    @Volatile private var yes = false
    /** Kabul edilen teklifler: anahtar -> (teklif, alınan sıra numaraları). */
    private class Session(val offer: Offer) { val done = HashSet<Int>(); var received = 0L; val start = System.currentTimeMillis(); @Volatile var last = System.currentTimeMillis() }
    private val sessions = ConcurrentHashMap<String, Session>()
    @Volatile private var cancel = false
    @Volatile private var active: HttpURLConnection? = null
    private var lastPost = 0L

    fun init(c: Context) {
        if (::ctx.isInitialized) return
        ctx = c.applicationContext
        runCatching { JSONArray(prefs().getString("gecmis", "[]")).let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { history += Got(it.getString("n"), it.getLong("s"), it.getString("u"), it.getString("m"), it.getString("f"), it.getLong("t")) } } }
    }
    private fun prefs() = ctx.getSharedPreferences("paylas", Context.MODE_PRIVATE)
    private val myId: String get() = prefs().getString("id", null) ?: UUID.randomUUID().toString().take(8).also { prefs().edit().putString("id", it).apply() }
    var name: String
        get() = prefs().getString("ad", null) ?: runCatching { android.provider.Settings.Global.getString(ctx.contentResolver, "device_name") }.getOrNull()?.ifBlank { null } ?: Build.MODEL
        set(v) { prefs().edit().putString("ad", v.trim().take(30)).apply(); if (visible) { unannounce(); announce() } }

    // ---------- Sunucu ----------
    @Synchronized fun start() {
        if (server != null) return
        val s = runCatching { ServerSocket(8799) }.recoverCatching { ServerSocket(0) }.getOrNull() ?: return
        server = s; port = s.localPort
        pool.execute { while (!s.isClosed) { val k = try { s.accept() } catch (e: IOException) { break }; pool.execute { serve(k) } } }
        announce(); browse(); main.post { visible = true }
    }
    @Synchronized fun stop() {
        unannounce(); unbrowse(); runCatching { server?.close() }; server = null; webToken = null
        answer(false); sessions.clear()
        main.post { visible = false; peers.clear() }
    }
    val busy get() = job?.phase == Phase.WAITING || job?.phase == Phase.RUNNING

    private val nsd get() = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var reg: NsdManager.RegistrationListener? = null
    private var disc: NsdManager.DiscoveryListener? = null
    private var lock: WifiManager.MulticastLock? = null

    private fun announce() {
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, c: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, c: Int) {}
        }
        // Ad, kimlikle birlikte hizmet adında taşınır: "Ad~kimlik" (hizmet adı en çok 63 bayt)
        var n = name; while (n.toByteArray().size > 50) n = n.dropLast(1)
        reg = l
        runCatching { nsd.registerService(NsdServiceInfo().apply { serviceName = "$n~$myId"; serviceType = TYPE; setPort(this@Hub.port) }, NsdManager.PROTOCOL_DNS_SD, l) }
    }
    private fun unannounce() { reg?.let { runCatching { nsd.unregisterService(it) } }; reg = null }

    /** Ağ değişince (erişim noktasına bağlanınca) aramayı tazeler. */
    @Synchronized fun rescan() { if (server == null) return; unbrowse(); unannounce(); main.post { peers.clear() }; announce(); browse() }

    private fun browse() {
        lock = (ctx.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("paylas").also { runCatching { it.acquire() } }
        val queue = ArrayDeque<NsdServiceInfo>(); var resolving = false
        lateinit var self: NsdManager.DiscoveryListener
        fun next() {
            if (resolving || disc !== self) return
            val i = queue.removeFirstOrNull() ?: return
            resolving = true
            @Suppress("DEPRECATION")
            runCatching {
                nsd.resolveService(i, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(s: NsdServiceInfo, c: Int) { main.post { resolving = false; next() } }
                    override fun onServiceResolved(s: NsdServiceInfo) {
                        val h = (if (Build.VERSION.SDK_INT >= 34) s.hostAddresses.firstOrNull { it is Inet4Address } else s.host)?.hostAddress
                        val id = s.serviceName.substringAfterLast('~', "").take(8)
                        main.post {
                            resolving = false
                            if (h != null && id.isNotEmpty() && disc === self) { peers.removeAll { it.id == id }; peers += Peer(id, s.serviceName.substringBeforeLast('~'), h, s.port) }
                            next()
                        }
                    }
                })
            }.onFailure { resolving = false }
        }
        self = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, c: Int) {}
            override fun onStopDiscoveryFailed(t: String, c: Int) {}
            override fun onServiceLost(i: NsdServiceInfo) { main.post { peers.removeAll { it.id == i.serviceName.substringAfterLast('~', "").take(8) } } }
            override fun onServiceFound(i: NsdServiceInfo) { if (!i.serviceName.contains("~$myId")) main.post { queue.addLast(i); next() } }
        }
        disc = self
        runCatching { nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, self) }
    }
    private fun unbrowse() { val d = disc; disc = null; d?.let { runCatching { nsd.stopServiceDiscovery(it) } }; runCatching { lock?.release() }; lock = null }

    /** Telefonun yerel ağ adresleri. */
    fun addresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.name.startsWith("rmnet") && !it.name.startsWith("tun") }
            .flatMap { n -> n.inetAddresses.toList().filter { it is Inet4Address && it.isSiteLocalAddress }.map { it.hostAddress!! } }
    }.getOrDefault(emptyList())

    // ---------- HTTP ----------
    private fun serve(k: Socket) = k.use { s ->
        try {
            s.soTimeout = 60_000
            val a = s.inetAddress
            if (!(a.isSiteLocalAddress || a.isLinkLocalAddress || a.isLoopbackAddress)) return@use
            val inp = s.getInputStream().buffered(64 * 1024); val out = s.getOutputStream()
            val head = head(inp) ?: return@use
            val lines = head.split("\r\n"); val req = lines[0].split(" "); if (req.size < 2) return@use
            val h = lines.drop(1).filter { ':' in it }.associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
            val len = h["content-length"]?.toLongOrNull() ?: 0L
            if (h["expect"].equals("100-continue", true)) { out.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray()); out.flush() }
            val u = Uri.parse("http://x" + req[1]); val seg = u.pathSegments
            when {
                req[0] == "POST" && u.path == "/offer" -> offer(inp, len, out)
                req[0] == "POST" && u.path == "/upload" -> upload(u, len, inp, out)
                seg.size >= 2 && seg[0] == "w" -> {
                    val t = webToken
                    if (t == null || seg[1] != t) reply(out, 403, "Bu paylaşım kapanmış.")
                    else if (req[0] == "GET" && seg.size == 2) if (u.path!!.endsWith("/")) reply(out, 200, page(), "text/html") else redirect(out, "/w/$t/")
                    else if (req[0] == "GET" && seg.size == 4 && seg[2] == "d") webDownload(seg[3].toIntOrNull() ?: -1, out)
                    else if (req[0] == "POST" && seg.size == 3 && seg[2] == "u") webUpload(u, len, inp, out)
                    else reply(out, 404, "")
                }
                else -> reply(out, 404, "")
            }
        } catch (_: Exception) { }
    }

    private fun head(i: InputStream): String? {
        val b = java.io.ByteArrayOutputStream(); var m = 0
        while (m < 4) { val x = i.read(); if (x < 0) return null; b.write(x); m = if (x == (if (m % 2 == 0) 13 else 10)) m + 1 else if (x == 13) 1 else 0; if (b.size() > 16384) return null }
        return b.toString("UTF-8")
    }
    private fun reply(o: OutputStream, code: Int, body: String, type: String = "text/plain") {
        val d = body.toByteArray()
        o.write("HTTP/1.1 $code X\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${d.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n".toByteArray()); o.write(d); o.flush()
    }
    private fun redirect(o: OutputStream, to: String) { o.write("HTTP/1.1 302 X\r\nLocation: $to\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()); o.flush() }

    private fun offer(i: InputStream, len: Long, o: OutputStream) {
        if (len !in 2..2_000_000) return reply(o, 400, "")
        val b = ByteArray(len.toInt()); var g = 0; while (g < b.size) { val r = i.read(b, g, b.size - g); if (r < 0) return; g += r }
        val j = JSONObject(String(b)); val f = j.getJSONArray("files")
        val of = Offer(UUID.randomUUID().toString(), j.optString("from").take(40).ifBlank { "Telefon" }, List(f.length()) { clean(f.getJSONObject(it).getString("n")) }, List(f.length()) { f.getJSONObject(it).getLong("s") })
        if (of.names.isEmpty() || of.sizes.any { it !in 0..MAX }) return reply(o, 400, "")
        val l = CountDownLatch(1)
        synchronized(this) {
            // Karşı taraf yarıda bıraktıysa bir dakika sonra meşgul sayma
            sessions.entries.removeAll { System.currentTimeMillis() - it.value.last > 60_000 }
            if (latch != null || sessions.isNotEmpty() || (job?.out == true && busy)) return reply(o, 409, "")
            latch = l; yes = false
        }
        main.post { offer = of }; Notify.ask(ctx, of)
        l.await(90, TimeUnit.SECONDS)
        val ok = yes
        synchronized(this) { latch = null; if (ok) sessions[of.id] = Session(of) }
        main.post { if (offer?.id == of.id) offer = null }; Notify.clearAsk(ctx)
        if (ok) { show(Job(false, of.from, of.names.size, of.total, phase = Phase.RUNNING), true); try { reply(o, 200, of.id) } catch (e: IOException) { sessions.remove(of.id); show(Job(false, of.from, of.names.size, of.total, phase = Phase.FAILED, note = "Gönderen vazgeçti"), true) } }
        else reply(o, 403, "")
    }
    fun answer(ok: Boolean) = synchronized(this) { yes = ok; latch?.countDown() }

    private fun upload(u: Uri, len: Long, i: InputStream, o: OutputStream) {
        val t = u.getQueryParameter("t").orEmpty(); val s = sessions[t] ?: return reply(o, 403, "")
        val n = u.getQueryParameter("i")?.toIntOrNull() ?: -1; val of = s.offer
        if (n !in of.names.indices || n in s.done || len != of.sizes[n]) return reply(o, 400, "")
        val base = s.received
        try {
            save(of.names[n], len, i, of.from) { got -> s.last = System.currentTimeMillis(); show(Job(false, of.from, of.names.size, of.total, base + got, of.names[n], Phase.RUNNING, speed = rate(s.start, base + got))) }
        } catch (e: Exception) {
            sessions.remove(t); show(Job(false, of.from, of.names.size, of.total, base, phase = Phase.FAILED, note = reason(e, "Aktarım yarıda kesildi")), true); throw e
        }
        s.done += n; s.received += len
        if (s.done.size == of.names.size) { sessions.remove(t); show(Job(false, of.from, of.names.size, of.total, of.total, phase = Phase.DONE, note = "İndirilenler/Paylaş klasörüne kaydedildi"), true) }
        reply(o, 200, "ok")
    }

    private fun clean(n: String) = n.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trimStart('.').takeLast(120).ifBlank { "dosya" }
    private fun mime(n: String) = when (val e = n.substringAfterLast('.', "").lowercase()) { "apk" -> "application/vnd.android.package-archive"; else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(e) ?: "application/octet-stream" }

    private fun save(rawName: String, len: Long, i: InputStream, from: String, progress: (Long) -> Unit) {
        val name = clean(rawName); val m = mime(name); val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, m)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Paylaş"); put(MediaStore.Downloads.IS_PENDING, 1)
        }) ?: throw IOException("Dosya kaydedilemedi")
        try {
            cr.openOutputStream(uri)!!.use { o ->
                val b = ByteArray(256 * 1024); var got = 0L
                while (got < len) { val r = i.read(b, 0, minOf(b.size.toLong(), len - got).toInt()); if (r < 0) throw IOException(); o.write(b, 0, r); got += r; progress(got) }
            }
            cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { runCatching { cr.delete(uri, null, null) }; throw e }
        main.post { history.add(0, Got(name, len, uri.toString(), m, from, System.currentTimeMillis())); while (history.size > 200) history.removeAt(history.size - 1); persist() }
    }
    private fun persist() = prefs().edit().putString("gecmis", JSONArray(history.map { JSONObject().put("n", it.name).put("s", it.size).put("u", it.uri).put("m", it.mime).put("f", it.from).put("t", it.time) }).toString()).apply()
    fun clearHistory() { history.clear(); persist() }

    private fun rate(start: Long, bytes: Long) = bytes * 1000 / (System.currentTimeMillis() - start).coerceAtLeast(1)
    private fun reason(e: Throwable, d: String) = if (e.message?.contains("ENOSPC") == true) "Telefonda yer kalmadı" else d
    /** İlerleme ekranı saniyede en çok 8 kez güncellenir. */
    private fun show(j: Job, force: Boolean = false) { val n = System.currentTimeMillis(); if (!force && n - lastPost < 120) return; lastPost = n; main.post { job = j; if (force) Notify.job(ctx, j) } }
    fun dismissJob() { if (!busy) job = null }

    // ---------- Gönderme ----------
    fun send(p: Peer, items: List<Item>) {
        if (busy) return
        cancel = false; job = Job(true, p.name, items.size, items.sumOf { it.size }, note = "Karşı telefonda onay bekleniyor")
        pool.execute {
            val total = items.sumOf { it.size }; var before = 0L
            try {
                val base = "http://${p.host}:${p.port}"
                val body = JSONObject().put("from", name).put("files", JSONArray(items.map { JSONObject().put("n", it.name).put("s", it.size) })).toString().toByteArray()
                val t = post("$base/offer", body.size.toLong(), 100_000) { it.write(body) }
                val start = System.currentTimeMillis()
                items.forEachIndexed { n, f ->
                    post("$base/upload?t=$t&i=$n", f.size, 90_000) { o ->
                        f.open(ctx).use { i ->
                            val b = ByteArray(256 * 1024); var sent = 0L
                            while (sent < f.size) {
                                if (cancel) throw IOException("İptal edildi")
                                val r = i.read(b, 0, minOf(b.size.toLong(), f.size - sent).toInt()); if (r < 0) throw IOException("${f.name} okunamadı")
                                o.write(b, 0, r); sent += r
                                show(Job(true, p.name, items.size, total, before + sent, f.name, Phase.RUNNING, speed = rate(start, before + sent)))
                            }
                        }
                    }
                    before += f.size
                }
                show(Job(true, p.name, items.size, total, total, phase = Phase.DONE, note = "Gönderildi"), true)
            } catch (e: Exception) {
                val m = when { cancel -> "İptal edildi"; e is java.net.ConnectException || e is java.net.NoRouteToHostException -> "${p.name} telefonuna ulaşılamadı. Aynı Wi-Fi'da mı?"; e is java.net.SocketTimeoutException -> "Yanıt gelmedi"; e is Refused -> e.message!!; else -> "Aktarım yarıda kesildi" }
                show(Job(true, p.name, items.size, total, before, phase = Phase.FAILED, note = m), true)
            }
        }
    }
    fun cancelSend() { cancel = true; val a = active; pool.execute { runCatching { a?.disconnect() } } }
    private class Refused(m: String) : IOException(m)

    private fun post(url: String, len: Long, timeout: Int, write: (OutputStream) -> Unit): String {
        val c = URL(url).openConnection() as HttpURLConnection
        active = c
        try {
            c.requestMethod = "POST"; c.connectTimeout = 8000; c.readTimeout = timeout; c.doOutput = true; c.setFixedLengthStreamingMode(len)
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.outputStream.use(write)
            return when (c.responseCode) {
                200 -> c.inputStream.bufferedReader().readText().trim()
                403 -> throw Refused("Karşı taraf kabul etmedi"); 409 -> throw Refused("Karşı telefon şu an meşgul"); else -> throw Refused("Karşı telefon dosyayı alamadı (${c.responseCode})")
            }
        } finally { active = null; c.disconnect() }
    }

    // ---------- Tarayıcı ----------
    fun openWeb(items: List<Item>): String { webItems = items; return UUID.randomUUID().toString().replace("-", "").take(12).also { webToken = it } }
    fun closeWeb() { webToken = null; webItems = emptyList() }

    private fun webDownload(n: Int, o: OutputStream) {
        val f = webItems.getOrNull(n) ?: return reply(o, 404, "")
        f.open(ctx).use { i ->
            o.write("HTTP/1.1 200 OK\r\nContent-Type: ${f.mime.replace(Regex("[\r\n]"), "")}\r\nContent-Length: ${f.size}\r\nContent-Disposition: attachment; filename*=UTF-8''${URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")}\r\nConnection: close\r\n\r\n".toByteArray())
            val b = ByteArray(256 * 1024); var s = 0L
            while (s < f.size) { val r = i.read(b, 0, minOf(b.size.toLong(), f.size - s).toInt()); if (r < 0) break; o.write(b, 0, r); s += r }
            o.flush()
        }
    }
    private fun webUpload(u: Uri, len: Long, i: InputStream, o: OutputStream) {
        if (len !in 0..MAX) return reply(o, 400, "")
        val n = clean(u.getQueryParameter("n").orEmpty()); val st = System.currentTimeMillis()
        try { save(n, len, i, "Tarayıcı") { g -> show(Job(false, "Tarayıcı", 1, len, g, n, Phase.RUNNING, speed = rate(st, g))) } }
        catch (e: Exception) { show(Job(false, "Tarayıcı", 1, len, phase = Phase.FAILED, note = reason(e, "Aktarım yarıda kesildi")), true); throw e }
        show(Job(false, "Tarayıcı", 1, len, len, phase = Phase.DONE, note = "İndirilenler/Paylaş klasörüne kaydedildi"), true)
        reply(o, 200, "ok")
    }
    private fun esc(s: String) = android.text.TextUtils.htmlEncode(s)
    private fun page(): String {
        val rows = webItems.mapIndexed { i, f -> "<a href=\"d/$i\" download><b>${esc(f.name)}</b><span>${android.text.format.Formatter.formatShortFileSize(ctx, f.size)} · İndir</span></a>" }.joinToString("")
        return """<!doctype html><html lang="tr"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Paylaş</title><style>
:root{color-scheme:light dark;--b:#f1f4fa;--c:#fff;--i:#111318;--m:#5f6673;--a:#147d6c}@media(prefers-color-scheme:dark){:root{--b:#0e1015;--c:#1c1f27;--i:#fff;--m:#9ca3af;--a:#4fd8c0}}
body{margin:0;background:var(--b);color:var(--i);font:16px system-ui;padding:24px 16px}main{max-width:560px;margin:auto}h1{font-size:26px;margin:0 0 4px}p{color:var(--m);margin:0 0 20px}
a,label,.r{display:flex;flex-direction:column;gap:4px;background:var(--c);border-radius:20px;padding:16px 18px;margin:0 0 10px;color:inherit;text-decoration:none;overflow-wrap:anywhere}span{color:var(--m);font-size:14px}
label{align-items:center;border:2px dashed var(--a);color:var(--a);font-weight:600;cursor:pointer;margin-top:22px}label:focus-within{outline:3px solid var(--a);outline-offset:2px}input{position:absolute;opacity:0;width:1px;height:1px}progress{width:100%;accent-color:var(--a)}</style>
<main><h1>${esc(name)}</h1><p>${if (rows.isEmpty()) "Bu telefona dosya gönder" else "Dosyaya dokun, insin"}</p>$rows<label>Bu telefona dosya gönder<input type="file" multiple id="f"></label><div id="l" aria-live="polite"></div></main>
<script>f.onchange=async()=>{const s=[...f.files];f.value='';for(const x of s){const d=document.createElement('div');d.className='r';const b=document.createElement('b'),p=document.createElement('progress'),t=document.createElement('span');b.textContent=x.name;p.max=1;p.value=0;t.textContent='Gönderiliyor';d.append(b,p,t);l.prepend(d);await new Promise(r=>{const q=new XMLHttpRequest;q.open('POST','u?n='+encodeURIComponent(x.name));q.upload.onprogress=e=>{p.value=e.loaded/(e.total||1)};q.onload=()=>{t.textContent=q.status==200?'Gönderildi':'Gönderilemedi';p.remove();r()};q.onerror=()=>{t.textContent='Gönderilemedi';p.remove();r()};q.send(x)})}}</script></html>"""
    }

    /** Seçilen içeriklerin adını ve boyutunu okur; boyutu bilinmeyen içerik önce önbelleğe kopyalanır. */
    fun items(uris: List<Uri>): List<Item> = uris.mapNotNull { u ->
        runCatching {
            var n = ""; var s = -1L
            runCatching { ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst()) { n = c.getString(0).orEmpty(); if (!c.isNull(1)) s = c.getLong(1) } } }
            val m = ctx.contentResolver.getType(u) ?: mime(n)
            if (n.isBlank()) n = (u.lastPathSegment?.substringAfterLast('/') ?: "dosya").let { if ('.' in it) it else it + (MimeTypeMap.getSingleton().getExtensionFromMimeType(m)?.let { e -> ".$e" } ?: "") }
            val real = runCatching { ctx.contentResolver.openAssetFileDescriptor(u, "r")?.use { it.length } }.getOrNull() ?: -1L
            if (real >= 0) s = real
            if (s < 0 || real < 0) {
                val t = File.createTempFile("gonder", null, ctx.cacheDir); ctx.contentResolver.openInputStream(u)!!.use { i -> t.outputStream().use { i.copyTo(it) } }
                Item(clean(n), t.length(), m, path = t.path)
            } else Item(clean(n), s, m, uri = u)
        }.getOrNull()
    }
}

// ---------- Bildirimler ve arka plan ----------
object Notify {
    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)
    fun channels(c: Context) {
        nm(c).createNotificationChannel(NotificationChannel("acik", "Telefon görünür", NotificationManager.IMPORTANCE_LOW))
        nm(c).createNotificationChannel(NotificationChannel("istek", "Gelen dosyalar", NotificationManager.IMPORTANCE_HIGH))
    }
    fun open(c: Context): PendingIntent = PendingIntent.getActivity(c, 0, Intent(c, PaylasActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
    fun action(c: Context, a: String): PendingIntent = PendingIntent.getBroadcast(c, a.hashCode(), Intent(c, AnswerReceiver::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)
    fun act(c: Context, t: String, a: String): Notification.Action = Notification.Action.Builder(null, t, action(c, a)).build()
    fun running(c: Context): Notification = Notification.Builder(c, "acik").setSmallIcon(android.R.drawable.stat_sys_upload_done).setContentTitle("Dosya alma açık").setContentText("Yakındaki telefonlar dosya gönderebilir")
        .setContentIntent(open(c)).setOngoing(true).addAction(act(c, "Kapat", "kapat")).build()
    fun ask(c: Context, o: Offer) { runCatching { nm(c).notify(2, Notification.Builder(c, "istek").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("${o.from} dosya gönderiyor")
        .setContentText((if (o.names.size == 1) o.names[0] else "${o.names.size} dosya") + " · " + android.text.format.Formatter.formatShortFileSize(c, o.total)).setContentIntent(open(c)).setAutoCancel(true)
        .addAction(act(c, "Kabul et", "kabul")).addAction(act(c, "Reddet", "ret")).build()) } }
    fun clearAsk(c: Context) = nm(c).cancel(2)
    fun job(c: Context, j: Job) {
        if (j.phase != Phase.DONE && j.phase != Phase.FAILED) return nm(c).cancel(3)
        runCatching { nm(c).notify(3, Notification.Builder(c, "acik").setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(if (j.phase == Phase.FAILED) j.note else if (j.out) "${j.peer}: gönderildi" else "${j.peer}: ${j.count} dosya alındı")
            .setContentText(if (j.phase == Phase.DONE) j.note else null).setContentIntent(open(c)).setAutoCancel(true).build()) }
    }
}

class AnswerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { when (i.action) { "kabul" -> Hub.answer(true); "ret" -> Hub.answer(false); "kapat" -> c.stopService(Intent(c, HubService::class.java)) } }
}

class HubService : Service() {
    private var wake: PowerManager.WakeLock? = null
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Hub.init(this); Notify.channels(this)
        runCatching { if (Build.VERSION.SDK_INT >= 34) startForeground(1, Notify.running(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(1, Notify.running(this)) }
            .onFailure { stopSelf(); return START_NOT_STICKY }
        if (wake == null) wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "paylas:hub").apply { setReferenceCounted(false); acquire(30 * 60_000L) }
        Hub.start(); return START_NOT_STICKY
    }
    /** Uygulama son kullanılanlardan silinince, süren aktarım yoksa kapan. */
    override fun onTaskRemoved(i: Intent?) { if (!Hub.busy) stopSelf() }
    override fun onDestroy() { Hub.stop(); runCatching { wake?.release() }; super.onDestroy() }
}
