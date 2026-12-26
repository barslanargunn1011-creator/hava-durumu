package com.barslan.tarayici

import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Reklam, izleyici ve sosyal medya engeli. Karar WebView'ın arka plan iş parçacığında verilir. */
object Koruma {
    const val KAPALI = 0; const val STANDART = 1; const val SIKI = 2
    private const val STD = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
    private const val PRO = "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/domains/pro.txt"

    @Volatile private var liste: Set<String> = emptySet()
    @Volatile var sayi = 0; @Volatile var yukleniyor = false

    /** Liste inene kadar en yaygınlar. */
    private val TEMEL = ("doubleclick.net googlesyndication.com googleadservices.com google-analytics.com googletagservices.com adservice.google.com adnxs.com criteo.com criteo.net taboola.com outbrain.com " +
        "amazon-adsystem.com scorecardresearch.com hotjar.com adform.net adform.com pubmatic.com rubiconproject.com openx.net casalemedia.com smartadserver.com teads.tv mgid.com revcontent.com moatads.com " +
        "adsrvr.org bidswitch.net mathtag.com rlcdn.com bluekai.com krxd.net demdex.net quantserve.com quantcount.com chartbeat.com mixpanel.com segment.io segment.com amplitude.com fullstory.com clarity.ms mouseflow.com " +
        "crazyegg.com yandexadexchange.net an.yandex.ru mc.yandex.ru gemius.pl hit.gemius.pl adocean.pl admatic.com.tr reklamstore.com virgul.com medyanetads.com adjust.com appsflyer.com branch.io popads.net " +
        "popcash.net propellerads.com exoclick.com adsterra.com onclickads.net zedo.com 33across.com sharethrough.com indexww.com 3lift.com yieldmo.com gumgum.com seedtag.com id5-sync.com").split(' ').toSet()
    private val SIKI_EK = setOf("googletagmanager.com", "connect.facebook.net", "bat.bing.com", "analytics.tiktok.com", "static.ads-twitter.com", "px.ads.linkedin.com", "snap.licdn.com", "newrelic.com", "nr-data.net", "optimizely.com", "sentry-cdn.com", "onesignal.com")
    private val SIKI_YOL = Regex("/(ads?|adserver|adframe|advert|banner[-_]?ads?|pagead|prebid|analytics|tracker|tracking|pixel)([/._?-]|$)", RegexOption.IGNORE_CASE)
    private val SOSYAL = mapOf("facebook" to setOf("facebook.com", "facebook.net", "fbcdn.net", "instagram.com", "cdninstagram.com"), "x" to setOf("twitter.com", "x.com", "twimg.com"),
        "linkedin" to setOf("linkedin.com", "licdn.com"), "google" to setOf("accounts.google.com", "apis.google.com"))

    private fun dosya(c: Context) = File(c.filesDir, "engel.txt")

    fun baslat(c: Context, a: Ayar) = thread {
        val f = dosya(c)
        if (f.exists()) runCatching { oku(f) }
        val seviye = c.getSharedPreferences("koruma", 0).getInt("seviye", -1)
        if (System.currentTimeMillis() - f.lastModified() > 3 * 86_400_000L || !f.exists() || seviye != a.engel) guncelle(c, a)
    }
    private fun oku(f: File) { val s = HashSet<String>(200_000); f.forEachLine { if (it.isNotEmpty()) s.add(it) }; liste = s; sayi = s.size }

    /** Listeyi indirir; arka planda çağrılır. */
    fun guncelle(c: Context, a: Ayar): Boolean {
        if (a.engel == KAPALI || yukleniyor) return false
        yukleniyor = true
        return try {
            val s = HashSet<String>(300_000)
            (if (a.engel == SIKI) listOf(STD, PRO) else listOf(STD)).forEach { u ->
                val con = (URL(u).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000 }
                try { if (con.responseCode == 200) con.inputStream.bufferedReader().useLines { l -> l.forEach { x -> satir(x)?.let(s::add) } } } finally { con.disconnect() }
            }
            if (s.size < 1000) false else {
                val t = File(c.filesDir, "engel.tmp"); t.bufferedWriter().use { w -> s.forEach { w.write(it); w.newLine() } }; t.renameTo(dosya(c))
                c.getSharedPreferences("koruma", 0).edit().putInt("seviye", a.engel).apply(); liste = s; sayi = s.size; true
            }
        } catch (e: Exception) { false } finally { yukleniyor = false }
    }
    fun satir(x: String): String? {
        val l = x.substringBefore('#').trim(); if (l.isEmpty()) return null
        val p = l.split(' ', '\t').filter { it.isNotEmpty() }; val d = (if (p.size > 1) p[1] else p[0]).lowercase()
        return if ('.' !in d || d == "0.0.0.0" || d == "localhost.localdomain" || d.all { it.isDigit() || it == '.' }) null else d
    }

    fun icinde(host: String, s: Set<String>): Boolean {
        var h = host
        while (true) { if (h in s) return true; val i = h.indexOf('.'); if (i < 0) return false; h = h.substring(i + 1) }
    }
    /** Aynı kuruluşun adresi mi (kabaca alan adının son iki ya da üç parçası). */
    fun kok(h: String): String { val p = h.split('.'); val n = if (p.size > 2 && p[p.size - 2].length <= 3 && p.last().length == 2) 3 else 2; return p.takeLast(n).joinToString(".") }

    /** Engellenecekse boş yanıt, değilse null. */
    fun karar(r: WebResourceRequest, sayfa: String, a: Ayar): WebResourceResponse? {
        if (r.isForMainFrame || sayfa.isEmpty() || a.kapaliMi(sayfa)) return null
        val h = r.url.host?.lowercase() ?: return null
        if (kok(h) == kok(sayfa)) return null
        val engelle = (a.engel != KAPALI && (icinde(h, TEMEL) || h in liste)) ||
            (a.engel == SIKI && (icinde(h, SIKI_EK) || SIKI_YOL.containsMatchIn(r.url.path ?: ""))) ||
            a.sosyal.any { k -> SOSYAL[k]?.let { icinde(h, it) } == true }
        return if (engelle) WebResourceResponse("text/plain", "utf-8", 403, "Engellendi", mapOf("Access-Control-Allow-Origin" to "*"), ByteArrayInputStream(ByteArray(0))) else null
    }
}
