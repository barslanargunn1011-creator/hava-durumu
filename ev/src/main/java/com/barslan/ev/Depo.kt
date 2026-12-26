package com.barslan.ev

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import java.io.File
import java.time.LocalDate
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/** Defter dosyada JSON olarak durur; Yedekle uygulaması da oradan yedekler. */
object Depo {
    private fun f(c: Context) = File(c.filesDir, "ev.json")
    private fun p(c: Context) = c.getSharedPreferences("ev", Context.MODE_PRIVATE)
    fun ben(c: Context) = p(c).getString("ben", "")!!
    fun benYaz(c: Context, a: String) = p(c).edit().putString("ben", a).apply()
    fun kod(c: Context) = p(c).getString("kod", "")!!
    fun kodYaz(c: Context, k: String) = p(c).edit().putString("kod", k).remove("son").apply()
    fun son(c: Context) = p(c).getLong("son", 0)
    fun sonYaz(c: Context) = p(c).edit().putLong("son", System.currentTimeMillis()).apply()
    fun odemeler(c: Context) = p(c).getBoolean("odemeler", true)
    fun odemelerYaz(c: Context, v: Boolean) = p(c).edit().putBoolean("odemeler", v).apply()

    fun json(d: Defter): String = JSONObject()
        .put("h", JSONArray(d.h.values.map { JSONObject().put("i", it.id).put("d", it.tarih).put("t", it.tur).put("a", it.tutar).put("k", it.kim).put("n", it.not).put("z", it.degisti).put("s", it.sil) }))
        .put("t", JSONArray(d.t.values.map { JSONObject().put("i", it.id).put("t", it.tur).put("a", it.tutar).put("k", it.kim).put("n", it.not).put("g", it.gun).put("b", it.bas).put("e", it.bit).put("z", it.degisti).put("s", it.sil) }))
        .put("o", JSONObject().put("b", d.o.butce).put("tb", JSONObject().apply { d.o.turButce.forEach { (k, v) -> put(k, v) } }).put("k", JSONArray(d.o.kisiler.toList())).put("z", d.o.degisti)).toString()
    fun coz(s: String): Defter {
        val o = JSONObject(s); fun <T> l(k: String, f: (JSONObject) -> T) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { f(a.getJSONObject(it)) } }.orEmpty()
        val r = o.optJSONObject("o") ?: JSONObject(); val tb = r.optJSONObject("tb") ?: JSONObject()
        return Defter(l("h") { Harcama(it.getString("i"), it.getLong("d"), it.optString("t"), it.optDouble("a", 0.0), it.optString("k"), it.optString("n"), it.optLong("z"), it.optBoolean("s")) }.associateBy { it.id },
            l("t") { Tekrar(it.getString("i"), it.optString("t"), it.optDouble("a", 0.0), it.optString("k"), it.optString("n"), it.optInt("g", 1).coerceIn(1, 31), it.optString("b"), it.optString("e"), it.optLong("z"), it.optBoolean("s")) }.associateBy { it.id },
            Ortak(r.optDouble("b", 0.0), tb.keys().asSequence().associateWith { tb.optDouble(it, 0.0) }.filterValues { it > 0 }, r.optJSONArray("k")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSortedSet() } ?: emptySet(), r.optLong("z")))
    }
    @Synchronized fun oku(c: Context): Defter {
        if (!f(c).exists()) return Defter()
        val d = runCatching { coz(f(c).readText()) }.getOrElse { f(c).copyTo(File(c.filesDir, "ev-bozuk-${System.currentTimeMillis()}.json"), true); Defter() }
        return Birlestir.tekrarla(d, LocalDate.now())
    }
    @Synchronized fun yaz(c: Context, d: Defter) { val t = File(c.filesDir, "ev.tmp"); t.writeText(json(d)); t.renameTo(f(c)); EvWidget.refresh(c) }
    /** Öteki telefondan geleni katar, birleşmiş defteri verir. */
    @Synchronized fun kat(c: Context, gelen: ByteArray): ByteArray { val m = Birlestir.iki(oku(c), coz(String(gelen))); yaz(c, m); sonYaz(c); return json(m).toByteArray() }

    /** Ödemeler'de bu aydan beri ödenen faturalar (yalnızca aynı imzalı uygulamalar okuyabilir). */
    fun faturalariAl(c: Context): Boolean {
        val kim = ben(c); if (!odemeler(c) || kim.isEmpty()) return false
        val s = runCatching { c.contentResolver.call(Uri.parse("content://com.barslan.abonelik.ekle"), "odenen", null, null)?.getString("liste") }.getOrNull() ?: return false
        val bas = LocalDate.now().withDayOfMonth(1).toEpochDay()
        return runCatching { synchronized(this) {
            val d = oku(c); val a = JSONArray(s); val y = LinkedHashMap(d.h)
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); val gun = o.getLong("gun"); val id = "o${o.getLong("id")}-$gun"; val tl = o.optDouble("tutar", 0.0)
                val e = y[id]
                if (gun >= bas && tl > 0 && e == null) y[id] = Harcama(id, minOf(gun, LocalDate.now().toEpochDay()), if (o.optString("ad").contains(Regex("kira|aidat", RegexOption.IGNORE_CASE))) "Kira ve aidat" else "Faturalar", tl, kim, o.optString("ad"), 1) }
            if (y.size == d.h.size) false else { yaz(c, d.copy(h = y)); true }
        } }.getOrDefault(false)
    }
}

/** Uygulama açıkken aynı Wi-Fi'daki eşleşmiş telefonu bulur ve iki defteri birleştirir. */
class Ag(private val c: Context, private val durum: (String) -> Unit, private val degisti: () -> Unit) {
    private val nsd = c.getSystemService(NsdManager::class.java); private val ana = Handler(Looper.getMainLooper())
    private var al: Alisveris? = null; private var kayit: NsdManager.RegistrationListener? = null; private var arama: NsdManager.DiscoveryListener? = null
    @Volatile private var canli = false; private val benim = "ev" + (100000..999999).random(); private val hedefler = java.util.concurrent.ConcurrentHashMap<String, Pair<java.net.InetAddress, Int>>(); private val sonGonderim = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var kilit: Kilit? = null

    fun baslat() {
        val kod = Depo.kod(c); if (kod.isEmpty() || canli) return
        canli = true
        thread {
            runCatching {
                val k = Kilit(kod); kilit = k
                val a = Alisveris(k) { g -> Depo.kat(c, g).also { ana.post { durum("Eşitlendi"); degisti() } } }; al = a; val port = a.ac()
                if (!canli) { a.kapat(); return@thread }
                val kl = object : NsdManager.RegistrationListener { override fun onServiceRegistered(i: NsdServiceInfo) {}; override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}; override fun onServiceUnregistered(i: NsdServiceInfo) {}; override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {} }
                kayit = kl; nsd.registerService(NsdServiceInfo().apply { serviceName = "${k.iz}-$benim"; serviceType = TUR; setPort(port) }, NsdManager.PROTOCOL_DNS_SD, kl)
                val al2 = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(t: String) {}; override fun onDiscoveryStopped(t: String) {}; override fun onStartDiscoveryFailed(t: String, e: Int) {}; override fun onStopDiscoveryFailed(t: String, e: Int) {}
                    override fun onServiceLost(i: NsdServiceInfo) { hedefler.remove(i.serviceName) }
                    override fun onServiceFound(i: NsdServiceInfo) { if (i.serviceName.startsWith(k.iz) && !i.serviceName.contains(benim)) cozumle(i, 0) }
                }
                arama = al2; nsd.discoverServices(TUR, NsdManager.PROTOCOL_DNS_SD, al2)
            }.onFailure { ana.post { durum("Eşitleme açılamadı") } }
        }
    }
    @Suppress("DEPRECATION")
    private fun cozumle(i: NsdServiceInfo, n: Int) {
        if (!canli) return
        runCatching { nsd.resolveService(i, object : NsdManager.ResolveListener {
            override fun onResolveFailed(x: NsdServiceInfo, e: Int) { if (n < 4) ana.postDelayed({ cozumle(i, n + 1) }, 1200) }
            override fun onServiceResolved(x: NsdServiceInfo) { val h = x.host ?: return; hedefler[x.serviceName] = h to x.port; gonder(true, x.serviceName) }
        }) }
    }
    /** Bulunan telefona defteri yollar. Değişiklik yoksa sessiz kalır. */
    fun gonder(zorla: Boolean = false, yalniz: String? = null) {
        val a = al ?: return; val l = hedefler.filterKeys { yalniz == null || it == yalniz }.toList(); if (l.isEmpty()) return
        thread { l.forEach { (ad, y) -> runCatching {
            val b = Depo.json(Depo.oku(c)); if (!zorla && b == sonGonderim[ad]) return@runCatching
            a.git(y.first, y.second, b.toByteArray()); sonGonderim[ad] = Depo.json(Depo.oku(c)); ana.post { durum("Eşitlendi"); degisti() }
        }.onFailure { ana.post { durum("Bir telefona ulaşılamadı") } } } }
    }
    fun bitir() { canli = false; kayit?.let { runCatching { nsd.unregisterService(it) } }; arama?.let { runCatching { nsd.stopServiceDiscovery(it) } }; kayit = null; arama = null; hedefler.clear(); al?.kapat(); al = null }
    private companion object { const val TUR = "_evmasraf._tcp." }
}
