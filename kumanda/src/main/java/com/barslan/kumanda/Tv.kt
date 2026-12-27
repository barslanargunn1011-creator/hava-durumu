package com.barslan.kumanda

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class Tv(val name: String, val host: String, val fp: String = "")
data class TvApp(val pkg: String, val name: String, val color: Long = 0xFF475569)

enum class Link { NONE, CONNECTING, ON, STANDBY, LOST, UNPAIRED, CHANGED }

/** Seçili TV ile tek bağlantı; ekran açıkken kopunca kendiliğinden yeniden bağlanır. */
object Remote : RemoteListener {
    private val main = Handler(Looper.getMainLooper())
    private val sender = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue(40), ThreadPoolExecutor.DiscardPolicy())
    val work = Executors.newCachedThreadPool()

    var link by mutableStateOf(Link.NONE); private set
    var current by mutableStateOf<Tv?>(null); private set
    val saved = mutableStateListOf<Tv>()
    val apps = mutableStateListOf<TvApp>()
    var openApp by mutableStateOf(""); private set
    var volume by mutableStateOf<Pair<Int, Int>?>(null); private set
    var muted by mutableStateOf(false); private set

    private lateinit var ctx: Context
    @Volatile private var conn: RemoteLink? = null
    @Volatile private var session = 0
    private var identity: Identity? = null

    private fun prefs() = ctx.getSharedPreferences("kumanda", Context.MODE_PRIVATE)
    @Synchronized fun id(): Identity = identity ?: Identity.load(ctx.filesDir).also { identity = it }

    fun init(c: Context) {
        if (::ctx.isInitialized) return
        ctx = c.applicationContext
        runCatching {
            val a = JSONArray(prefs().getString("tvs", "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let { saved += Tv(it.getString("n"), it.getString("h"), it.optString("f")) }
        }
        apps += DEFAULT_APPS
        runCatching {
            val a = JSONArray(prefs().getString("apps", "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let { apps += TvApp(it.getString("p"), it.getString("n")) }
        }
        loadKeys()
        val last = prefs().getString("last", null)
        current = saved.firstOrNull { it.host == last } ?: saved.firstOrNull()
    }

    private fun persist() {
        val a = JSONArray(); saved.forEach { a.put(JSONObject().put("n", it.name).put("h", it.host).put("f", it.fp)) }
        val b = JSONArray(); apps.drop(DEFAULT_APPS.size).forEach { b.put(JSONObject().put("p", it.pkg).put("n", it.name)) }
        prefs().edit().putString("tvs", a.toString()).putString("apps", b.toString()).putString("last", current?.host).apply()
    }

    fun paired(tv: Tv) {
        saved.removeAll { it.host == tv.host || it.name == tv.name }
        saved.add(0, tv); select(tv)
    }
    fun forget(tv: Tv) {
        saved.remove(tv)
        if (current?.host == tv.host) { stop(); current = saved.firstOrNull(); if (current != null) start() }
        persist()
    }
    fun select(tv: Tv) { stop(); current = tv; persist(); start() }
    fun addApp(pkg: String, name: String) { if (apps.none { it.pkg == pkg }) { apps += TvApp(pkg, name); persist() } }
    fun removeApp(a: TvApp) { if (a !in DEFAULT_APPS) { apps.remove(a); persist() } }

    /** Modem TV'ye yeni adres verdiyse aynı adlı TV'nin adresini düzelt. */
    fun seen(tv: Tv) {
        val i = saved.indexOfFirst { it.name == tv.name }
        if (i < 0 || saved[i].host == tv.host || saved.any { it.host == tv.host }) return
        val old = saved[i]; saved[i] = old.copy(host = tv.host)
        if (current?.host == old.host) select(saved[i]) else persist()
    }

    fun start() {
        val tv = current ?: return
        if (link == Link.CONNECTING || link == Link.ON || link == Link.STANDBY) return
        val mine = ++session
        link = Link.CONNECTING
        work.execute { run(tv, mine) }
    }

    fun stop() {
        session++
        val c = conn; conn = null
        if (c != null) work.execute { c.close() }
        link = Link.NONE; openApp = ""; volume = null
    }

    private fun post(mine: Int, b: () -> Unit) = main.post { if (session == mine) b() }

    private fun run(tv: Tv, mine: Int) {
        var fp = tv.fp
        while (session == mine) {
            var fatal: Link? = null
            try {
                val c = RemoteLink(id(), tv.host, this)
                if (session != mine) { c.close(); return }
                if (fp.isNotEmpty() && fp != c.fingerprint) { c.close(); fatal = Link.CHANGED }
                else {
                    if (fp.isEmpty()) {
                        fp = c.fingerprint
                        post(mine) { val i = saved.indexOfFirst { it.host == tv.host }; if (i >= 0) { saved[i] = saved[i].copy(fp = fp); current = saved[i]; persist() } }
                    }
                    conn = c
                    try { c.listen() } finally { c.close(); if (conn === c) conn = null }
                }
            } catch (e: SSLException) {
                // TV bu telefonu tanımıyor (eşleştirme silinmiş)
                if (generateSequence<Throwable>(e) { it.cause }.any { it.message.orEmpty().contains("certificate", true) }) fatal = Link.UNPAIRED
            } catch (_: Exception) { }
            if (session != mine) return
            post(mine) { link = fatal ?: Link.LOST; volume = null }
            if (fatal != null) return
            Thread.sleep(2500)
        }
    }

    override fun ready(on: Boolean) { val m = session; post(m) { link = if (on) Link.ON else Link.STANDBY } }
    override fun app(pkg: String) { val m = session; post(m) { openApp = pkg } }
    override fun volume(level: Int, max: Int, muted: Boolean) { val m = session; post(m) { volume = if (max > 0) level to max else null; this.muted = muted } }

    // ---- Araç tuşları: uygulama kapalıyken kısa süreli kendi bağlantısı ----
    private val quickLock = Any()
    @Volatile private var quickLink: RemoteLink? = null
    @Volatile private var quickUse = 0L

    /** Tuşu gönderir; [done] hata iletisiyle (ya da null) çağrılır. Bağlantı 20 sn boşta kalınca kapanır. */
    fun quick(code: Int, done: (String?) -> Unit) {
        val tv = current ?: return done("Önce uygulamadan TV'ni seç")
        work.execute {
            val r = runCatching {
                synchronized(quickLock) {
                    val live = conn ?: quickLink
                    if (live != null && runCatching { live.key(code) }.isSuccess) { quickUse = System.currentTimeMillis(); return@runCatching }
                    val ok = java.util.concurrent.CountDownLatch(1)
                    val l = RemoteLink(id(), tv.host, object : RemoteListener {
                        override fun ready(on: Boolean) { ok.countDown() }
                        override fun app(pkg: String) {}
                        override fun volume(level: Int, max: Int, muted: Boolean) {}
                    }, timeout = 4000)
                    if (tv.fp.isNotEmpty() && tv.fp != l.fingerprint) { l.close(); throw java.io.IOException("kimlik") }
                    quickLink = l; quickUse = System.currentTimeMillis()
                    work.execute { try { l.listen() } catch (_: Exception) { } finally { l.close(); if (quickLink === l) quickLink = null } }
                    work.execute { while (quickLink === l) { Thread.sleep(3000); if (System.currentTimeMillis() - quickUse > 20_000) { l.close(); break } } }
                    if (!ok.await(4, TimeUnit.SECONDS)) { l.close(); throw java.io.IOException("yanıt yok") }
                    l.key(code)
                }
            }
            done(if (r.isSuccess) null else "TV'ye ulaşılamadı")
        }
    }

    private fun act(b: RemoteLink.() -> Unit): Boolean {
        val c = conn ?: return false
        sender.execute { runCatching { c.b() }.onFailure { c.close() } }
        return true
    }
    fun key(code: Int) = act { key(code) }
    fun hold(code: Int, down: Boolean) = act { key(code, if (down) RemoteLink.START_LONG else RemoteLink.END_LONG) }
    fun text(t: String) = act { text(t) }
    /** Prizma Home'dan gelen uygulamada önce TV'ye doğrudan söyler (Play Store dışı uygulamalar da açılır), olmazsa kumanda bağlantısı. */
    fun launch(pkg: String): Boolean {
        val tv = current ?: return false
        val token = Bugok.token(ctx, tv)
        val link = conn
        if (token == null) return act { open("market://launch?id=$pkg") }
        work.execute {
            if (!Bugok.launch(tv, token, pkg)) runCatching { link?.open("market://launch?id=$pkg") }
        }
        return true
    }

    /** Kumandanın ana sayfasındaki uygulama tuşları (en çok 8). */
    val keys = mutableStateListOf<TvApp>()
    fun setKey(i: Int, a: TvApp?) {
        if (a == null) { if (i in keys.indices) keys.removeAt(i) }
        else { val old = keys.indexOfFirst { it.pkg == a.pkg }
            if (i in keys.indices) { if (old >= 0 && old != i) keys[old] = keys[i]; keys[i] = a } else if (old < 0 && keys.size < 8) keys += a }
        val j = JSONArray(); keys.forEach { j.put(JSONObject().put("p", it.pkg).put("n", it.name)) }
        prefs().edit().putString("keys", j.toString()).apply()
    }
    private fun loadKeys() {
        val s = prefs().getString("keys", null)
        if (s == null) keys += DEFAULT_APPS.take(3)
        else runCatching { val a = JSONArray(s); for (i in 0 until a.length()) a.getJSONObject(i).let { o -> keys += DEFAULT_APPS.firstOrNull { it.pkg == o.getString("p") } ?: TvApp(o.getString("p"), o.getString("n")) } }
        work.execute { keys.toList().forEach { k -> Bugok.saved(ctx, k.pkg)?.let { b -> main.post { icons[k.pkg] = b } } } }
    }

    /** TV'de gerçekten kurulu uygulamalar (Prizma Home'dan); boşsa hazır liste gösterilir. */
    val installed = mutableStateListOf<TvApp>()
    val icons = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.graphics.ImageBitmap>()
    var fetching by mutableStateOf(false); private set
    private var installedFrom = ""

    /** [ask]: izin yoksa TV ekranında sorulur. [done] hata yazısı ya da null alır. */
    fun fetchApps(ask: Boolean, done: (String?) -> Unit = {}) {
        val tv = current ?: return
        if (installedFrom != tv.name) { installed.clear(); installedFrom = tv.name }
        if (fetching || (!ask && Bugok.token(ctx, tv) == null)) return
        fetching = true
        work.execute {
            val r = runCatching {
                val list = Bugok.token(ctx, tv)?.let { Bugok.apps(ctx, tv, it) }
                    ?: if (ask) Bugok.apps(ctx, tv, Bugok.ask(ctx, tv)) else null
                list ?: throw java.io.IOException("TV'de izin kaldırılmış")
            }
            main.post {
                fetching = false
                if (current?.name == tv.name) r.onSuccess { l -> installed.clear(); installed += l }
                done(r.exceptionOrNull()?.let { it.message ?: "TV'ye ulaşılamadı" })
            }
            val token = Bugok.token(ctx, tv)
            if (token != null) r.getOrNull()?.forEach { a ->
                if (icons[a.pkg] == null) Bugok.icon(ctx, tv, token, a.pkg)?.let { b -> main.post { icons[a.pkg] = b } }
            }
        }
    }

    val DEFAULT_APPS = listOf(
        TvApp("com.google.android.youtube.tv", "YouTube", 0xFFFF3B30), TvApp("com.netflix.ninja", "Netflix", 0xFFB20710),
        TvApp("com.disney.disneyplus", "Disney+", 0xFF1746A2), TvApp("com.amazon.amazonvideo.livingroom", "Prime Video", 0xFF1399D6),
        TvApp("com.spotify.tv.android", "Spotify", 0xFF1DB954), TvApp("com.plexapp.android", "Plex", 0xFFD99A0B),
        TvApp("org.xbmc.kodi", "Kodi", 0xFF1688C9), TvApp("org.videolan.vlc", "VLC", 0xFFFF8800),
        TvApp("com.android.vending", "Play Store", 0xFF16A34A),
    )
}

/** Ağdaki Android TV / Google TV'leri arar. Dönen fonksiyon aramayı durdurur. */
fun discover(context: Context, onFound: (Tv) -> Unit): () -> Unit {
    val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    val lock = (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("kumanda")
    runCatching { lock.acquire() }
    val main = Handler(Looper.getMainLooper())
    val queue = ArrayDeque<NsdServiceInfo>()
    var busy = false; var stopped = false
    fun next() {
        if (stopped || busy) return
        val info = queue.removeFirstOrNull() ?: return
        busy = true
        @Suppress("DEPRECATION")
        runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(s: NsdServiceInfo, code: Int) { main.post { busy = false; next() } }
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val h = (if (Build.VERSION.SDK_INT >= 34) s.hostAddresses.firstOrNull { it is java.net.Inet4Address } ?: s.hostAddresses.firstOrNull() else s.host)?.hostAddress
                    main.post { busy = false; if (h != null && !stopped) onFound(Tv(s.serviceName, h)); next() }
                }
            })
        }.onFailure { busy = false }
    }
    val l = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(t: String) {}
        override fun onDiscoveryStopped(t: String) {}
        override fun onStartDiscoveryFailed(t: String, c: Int) {}
        override fun onStopDiscoveryFailed(t: String, c: Int) {}
        override fun onServiceLost(i: NsdServiceInfo) {}
        override fun onServiceFound(i: NsdServiceInfo) { main.post { queue.addLast(i); next() } }
    }
    runCatching { nsd.discoverServices("_androidtvremote2._tcp.", NsdManager.PROTOCOL_DNS_SD, l) }
    return { stopped = true; runCatching { nsd.stopServiceDiscovery(l) }; runCatching { lock.release() } }
}
