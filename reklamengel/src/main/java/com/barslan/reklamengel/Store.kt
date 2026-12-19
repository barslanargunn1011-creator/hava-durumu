package com.barslan.reklamengel

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

class Source(val name: String, val url: String)

val DEFAULT_SOURCES = listOf(
    Source("StevenBlack Unified", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"),
    Source("AdGuard DNS filtresi", "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"),
    Source("HaGeZi Pro", "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/domains/pro.txt"),
)

val UPSTREAMS = listOf("Cloudflare" to "1.1.1.1", "Google" to "8.8.8.8", "Quad9" to "9.9.9.9", "AdGuard" to "94.140.14.14")

/** Engelleme kararı: beyaz liste > kara liste > indirilen listeler. */
object Filter {
    @Volatile var blocked: Set<String> = emptySet()
    val allow: MutableSet<String> = ConcurrentHashMap.newKeySet()
    val deny: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun isBlocked(domain: String): Boolean {
        if (withParents(domain, allow)) return false
        return withParents(domain, deny) || domain in blocked
    }

    private fun withParents(d: String, set: Set<String>): Boolean {
        if (set.isEmpty()) return false
        var s = d
        while (true) {
            if (s in set) return true
            val i = s.indexOf('.')
            if (i < 0) return false
            s = s.substring(i + 1)
        }
    }
}

object Store {
    @Volatile var upstream = "1.1.1.1"
    @Volatile var listCount = 0
    @Volatile var lastUpdate = 0L
    @Volatile var updating = false
    private var inited = false

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("re", Context.MODE_PRIVATE)
    private fun file(c: Context) = File(c.applicationContext.filesDir, "blocklist.txt")

    @Synchronized fun init(c: Context) {
        if (inited) return
        inited = true
        val p = prefs(c)
        upstream = p.getString("up", "1.1.1.1") ?: "1.1.1.1"
        lastUpdate = p.getLong("last", 0L)
        Filter.allow.addAll(p.getStringSet("allow", emptySet()) ?: emptySet())
        Filter.deny.addAll(p.getStringSet("deny", emptySet()) ?: emptySet())
        val f = file(c)
        thread {
            if (f.exists()) {
                val s = HashSet<String>(200_000)
                f.forEachLine { if (it.isNotEmpty()) s.add(it) }
                if (!updating) { Filter.blocked = s; listCount = s.size }
            }
        }
    }

    fun enabled(c: Context): Set<String> = HashSet(prefs(c).getStringSet("on", setOf(DEFAULT_SOURCES[0].url)) ?: emptySet())
    fun custom(c: Context): Set<String> = HashSet(prefs(c).getStringSet("custom", emptySet()) ?: emptySet())

    fun setEnabled(c: Context, url: String, on: Boolean) {
        val s = enabled(c).toMutableSet()
        if (on) s.add(url) else s.remove(url)
        prefs(c).edit().putStringSet("on", s).apply()
    }

    fun addCustom(c: Context, url: String) {
        prefs(c).edit().putStringSet("custom", custom(c) + url).apply()
        setEnabled(c, url, true)
    }

    fun removeCustom(c: Context, url: String) {
        prefs(c).edit().putStringSet("custom", custom(c) - url).apply()
        setEnabled(c, url, false)
    }

    fun want(c: Context) = prefs(c).getBoolean("want", false)
    fun setWant(c: Context, on: Boolean) { prefs(c).edit().putBoolean("want", on).apply() }

    fun setUpstream(c: Context, ip: String) {
        upstream = ip
        prefs(c).edit().putString("up", ip).apply()
    }

    fun allow(c: Context, d: String) { Filter.deny.remove(d); Filter.allow.add(d); save(c) }
    fun deny(c: Context, d: String) { Filter.allow.remove(d); Filter.deny.add(d); save(c) }
    fun remove(c: Context, d: String) { Filter.allow.remove(d); Filter.deny.remove(d); save(c) }

    private fun save(c: Context) {
        prefs(c).edit().putStringSet("allow", HashSet(Filter.allow)).putStringSet("deny", HashSet(Filter.deny)).apply()
    }

    /** Açık listeleri indirir, birleştirir ve kaydeder. Arka planda çağrılmalı. */
    fun update(c: Context): String {
        updating = true
        try {
            val s = HashSet<String>(300_000)
            var ok = 0
            var fail = 0
            for (url in enabled(c)) {
                try { download(url, s); ok++ } catch (_: Exception) { fail++ }
            }
            if (ok == 0) return if (fail > 0) "Listeler indirilemedi" else "Hiç liste açık değil"
            val tmp = File(c.applicationContext.filesDir, "blocklist.tmp")
            tmp.bufferedWriter().use { w -> for (d in s) { w.write(d); w.newLine() } }
            tmp.renameTo(file(c))
            Filter.blocked = s
            listCount = s.size
            lastUpdate = System.currentTimeMillis()
            prefs(c).edit().putLong("last", lastUpdate).apply()
            return "%,d alan adı yüklendi".format(s.size) + if (fail > 0) " ($fail liste indirilemedi)" else ""
        } finally {
            updating = false
        }
    }

    private fun download(url: String, out: MutableSet<String>) {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 15_000
        con.readTimeout = 30_000
        try {
            if (con.responseCode !in 200..299) throw Exception("HTTP ${con.responseCode}")
            con.inputStream.bufferedReader().useLines { lines -> lines.forEach { line -> parse(line)?.let { out.add(it) } } }
        } finally {
            con.disconnect()
        }
    }

    /** hosts ("0.0.0.0 alan.adi"), düz alan adı ve "||alan.adi^" satırlarını anlar. */
    fun parse(raw: String): String? {
        var l = raw.trim()
        if (l.isEmpty() || l[0] == '#' || l[0] == '!' || l[0] == '[') return null
        val h = l.indexOf('#')
        if (h > 0) l = l.substring(0, h).trim()
        val d = if (l.startsWith("||")) {
            val e = l.indexOf('^')
            if (e != l.length - 1) return null
            l.substring(2, e)
        } else {
            val parts = l.split(' ', '\t').filter { it.isNotEmpty() }
            if (parts.size >= 2) parts[1] else parts[0]
        }
        val x = d.lowercase().trimEnd('.')
        if (x.isEmpty() || '.' !in x || x == "localhost" || x == "0.0.0.0" || x == "localhost.localdomain") return null
        if (!x.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' || it == '_' }) return null
        if (x.all { it in '0'..'9' || it == '.' }) return null
        return x
    }
}
