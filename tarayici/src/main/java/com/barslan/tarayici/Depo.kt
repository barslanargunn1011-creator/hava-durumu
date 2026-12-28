package com.barslan.tarayici

import android.content.Context
import java.io.File
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

data class Yer(val ad: String, val url: String, val zaman: Long = 0)

val MOTORLAR = listOf("Google" to "https://www.google.com/search?q=", "DuckDuckGo" to "https://duckduckgo.com/?q=", "Brave Arama" to "https://search.brave.com/search?q=",
    "Bing" to "https://www.bing.com/search?q=", "Yandex" to "https://yandex.com.tr/search/?text=", "Startpage" to "https://www.startpage.com/do/search?q=")

val HAZIR_DNS = listOf("Cloudflare" to "https://cloudflare-dns.com/dns-query", "AdGuard (reklam engeller)" to "https://dns.adguard-dns.com/dns-query", "Google" to "https://dns.google/dns-query", "Quad9" to "https://dns.quad9.net/dns-query")

data class Ayar(
    val engel: Int = Koruma.STANDART, val cerez: Boolean = true, val ucuncu: Boolean = true, val https: Boolean = true, val sadeceHttps: Boolean = false,
    val script: Boolean = false, val gpc: Boolean = true, val pencere: Boolean = true, val sosyal: Set<String> = emptySet(), val guvenli: Boolean = true,
    val motor: Int = 0, val gizliMotor: Int = 1, val altta: Boolean = false, val karanlik: Boolean = false, val yazi: Int = 100, val masaustu: Boolean = false, val otoOynat: Boolean = false,
    val cikinca: Boolean = false, val gecmisTut: Boolean = true, val uygulama: Boolean = true,
    /** 0 kapalı, 1 Tor (Orbot), 2 kendi sunucum */
    val vpn: Int = 0, val vpnOto: Boolean = true, val sunucu: String = "",
    /** [dns] seçili sunucu, [dnsKendi] kullanıcının yazdığı; ikincisi yalnızca kullanıcı silince silinir */
    val dnsAcik: Boolean = false, val dns: String = "", val dnsKendi: String = "",
    val oneri: Boolean = true, val takip: Boolean = true, val kilit: Boolean = false, val zum: Boolean = true, val tasarruf: Boolean = false, val kucuk: Boolean = true, val gecis: Boolean = true,
    /** Korumanın kapatıldığı ve scriptin engellendiği siteler */
    val kapali: Set<String> = emptySet(), val scriptsiz: Set<String> = emptySet(),
    /** 0 sistem, 1 gündüz, 2 gece */
    val tema: Int = 0, val il: String = "Ankara", val kartlar: Boolean = true
) {
    fun kapaliMi(h: String) = kapali.isNotEmpty() && Koruma.icinde(h, kapali)
    /** Arama motorları scriptsiz açılmıyor; genel engel onlara uygulanmaz, siteye özel engel uygulanır. */
    fun jsVar(h: String) = kapaliMi(h) || !((script && !aramaMi(h)) || (scriptsiz.isNotEmpty() && Koruma.icinde(h, scriptsiz)))
    fun ara(q: String, gizli: Boolean) = MOTORLAR[(if (gizli) gizliMotor else motor).coerceIn(MOTORLAR.indices)].second + URLEncoder.encode(q, "UTF-8")
    fun json() = JSONObject().put("engel", engel).put("cerez", cerez).put("ucuncu", ucuncu).put("https", https).put("sadeceHttps", sadeceHttps).put("script", script).put("gpc", gpc).put("pencere", pencere)
        .put("sosyal", JSONArray(sosyal.toList())).put("guvenli", guvenli).put("motor", motor).put("gizliMotor", gizliMotor).put("altta2", altta).put("karanlik", karanlik).put("yazi", yazi).put("masaustu", masaustu)
        .put("otoOynat", otoOynat).put("cikinca", cikinca).put("gecmisTut", gecmisTut).put("uygulama", uygulama).put("vpn", vpn).put("vpnOto", vpnOto).put("sunucu", sunucu).put("dns", dns).put("dnsAcik", dnsAcik).put("dnsKendi", dnsKendi).put("oneri", oneri).put("takip", takip).put("kilit", kilit).put("zum", zum).put("tasarruf", tasarruf).put("kucuk", kucuk).put("gecis", gecis)
        .put("kapali", JSONArray(kapali.toList())).put("scriptsiz", JSONArray(scriptsiz.toList())).put("tema", tema).put("il", il).put("kartlar", kartlar)
    companion object {
        fun aramaMi(h: String) = Regex("(www\\.)?google\\.[a-z.]{2,6}").matches(h) || h in setOf("duckduckgo.com", "search.brave.com", "www.bing.com", "yandex.com.tr", "www.startpage.com", "translate.google.com", "consent.google.com")
        private fun JSONObject.set(k: String) = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
        fun oku(o: JSONObject) = Ayar(o.optInt("engel", 1), o.optBoolean("cerez", true), o.optBoolean("ucuncu", true), o.optBoolean("https", true), o.optBoolean("sadeceHttps"), o.optBoolean("script"),
            o.optBoolean("gpc", true), o.optBoolean("pencere", true), o.set("sosyal"), o.optBoolean("guvenli", true), o.optInt("motor"), o.optInt("gizliMotor", 1), o.optBoolean("altta2", false), o.optBoolean("karanlik"),
            o.optInt("yazi", 100), o.optBoolean("masaustu"), o.optBoolean("otoOynat"), o.optBoolean("cikinca"), o.optBoolean("gecmisTut", true), o.optBoolean("uygulama", true), o.optInt("vpn"), o.optBoolean("vpnOto", true),
            o.optString("sunucu"), o.optBoolean("dnsAcik", o.optString("dns").isNotEmpty()), o.optString("dns"), o.optString("dnsKendi", o.optString("dns").let { d -> if (HAZIR_DNS.any { it.second == d }) "" else d }), o.optBoolean("oneri", true), o.optBoolean("takip", true), o.optBoolean("kilit"), o.optBoolean("zum", true), o.optBoolean("tasarruf"), o.optBoolean("kucuk", true), o.optBoolean("gecis", true), o.set("kapali"), o.set("scriptsiz"), o.optInt("tema"), o.optString("il", "Ankara"), o.optBoolean("kartlar", true))
    }
}

data class Veri(val ayar: Ayar = Ayar(), val imler: List<Yer> = emptyList(), val gecmis: List<Yer> = emptyList(), val sekmeler: List<Yer> = emptyList(), val secili: Int = 0,
    val kisa: List<Yer> = listOf(Yer("Google", "https://www.google.com"), Yer("YouTube", "https://m.youtube.com"), Yer("BJK", "https://bjk.com.tr"), Yer("e-Devlet", "https://www.turkiye.gov.tr")),
    val engellenen: Long = 0, val cerez: Long = 0, /** Yalnızca gizli sekmede görünür */ val gizliIm: List<Yer> = emptyList())

object Depo {
    private fun f(c: Context) = File(c.filesDir, "tarayici.json")
    private fun JSONObject.yer(k: String) = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { x -> Yer(x.optString("a"), x.optString("u"), x.optLong("z")) } } }
    private fun List<Yer>.json() = JSONArray(map { JSONObject().put("a", it.ad).put("u", it.url).put("z", it.zaman) })
    fun oku(c: Context): Veri = runCatching {
        val o = JSONObject(f(c).readText()); val b = Veri()
        Veri(Ayar.oku(o.optJSONObject("ayar") ?: JSONObject()), o.yer("im").orEmpty(), o.yer("gecmis").orEmpty(), o.yer("sekme").orEmpty(), o.optInt("secili"), o.yer("kisa") ?: b.kisa, o.optLong("engellenen"), o.optLong("cerez"), o.yer("gizliIm").orEmpty())
    }.getOrDefault(Veri())
    @Synchronized fun yaz(c: Context, v: Veri) = runCatching {
        val t = File(c.filesDir, "tarayici.tmp")
        t.writeText(JSONObject().put("ayar", v.ayar.json()).put("im", v.imler.json()).put("gecmis", v.gecmis.take(2000).json()).put("sekme", v.sekmeler.json()).put("secili", v.secili).put("kisa", v.kisa.json())
            .put("engellenen", v.engellenen).put("cerez", v.cerez).put("gizliIm", v.gizliIm.json()).toString()); t.renameTo(f(c))
    }.let { }
}
