package com.barslan.iptv

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/**
 * Telefon ile TV'yi aynı Wi-Fi'da eşitler. Arada sunucu yok: cihazlar birbirini bulur, kayıtları birleştirir,
 * "TV'de oynat" gibi komutları gönderir. Her şey eşleştirme koduyla şifrelidir.
 */
object Ag {
    private const val TUR = "_bariptv._tcp."
    private const val KAPI = 47113
    data class Es(val ad: String, val tv: Boolean, val adres: InetAddress, val kapi: Int, val son: Long)
    /** Şu an ulaşılabilen cihazlar. */
    var esler by mutableStateOf<List<Es>>(emptyList()); private set
    var durum by mutableStateOf("")
    /** Öteki cihazdan gelen kumanda komutları burada işlenir. */
    var komut: ((JSONObject) -> JSONObject)? = null
    private val is1 = Executors.newSingleThreadScheduledExecutor()
    private val p get() = Merkez.ctx.getSharedPreferences("ag", Context.MODE_PRIVATE)
    private val liste = ConcurrentHashMap<String, Es>()
    private var takas: Takas? = null; private var kilit: Kilit? = null; private var kayit: NsdManager.RegistrationListener? = null; private var arama: NsdManager.DiscoveryListener? = null
    private var bekleyen: ScheduledFuture<*>? = null; private var coklu: WifiManager.MulticastLock? = null; private var kullanan = 0; private var nabiz: ScheduledFuture<*>? = null
    private val nsd get() = Merkez.ctx.getSystemService(Context.NSD_SERVICE) as NsdManager

    val kod: String get() = p.getString("kod", "").orEmpty()
    val bagli get() = p.getBoolean("eslesti", false)
    private val ben: String get() = p.getString("ben", null) ?: Merkez.yeniId().takeLast(6).also { p.edit().putString("ben", it).apply() }
    /** TV'nin gösterdiği kod; ilk seferde üretilir. */
    fun kodum(): String { if (kod.isEmpty()) kodYaz(Kilit.yeniKod()); return kod }
    private fun kodYaz(k: String) { p.edit().putString("kod", k).apply() }
    fun kare(): String = "bariptv://esles?kod=${kodum()}&h=${ip().orEmpty()}&p=${takas?.port ?: KAPI}"
    fun ip(): String? = runCatching { NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }.flatMap { it.inetAddresses.toList() }.firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }?.hostAddress }.getOrNull()

    fun baslat() { kullanan++; is1.execute { runCatching { ac() } } }
    fun birak() { kullanan--; is1.execute { if (kullanan <= 0) kapat() } }
    private fun yeniden() = is1.execute { kapat(); if (kullanan > 0) runCatching { ac() } }

    private fun ac() {
        if (takas != null || (kod.isEmpty() && !Merkez.tv)) return
        val k = Kilit(kodum()); kilit = k
        val t = Takas(k, ::yanitla); val port = t.ac(KAPI); takas = t
        runCatching { coklu = (Merkez.ctx.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("bariptv").apply { setReferenceCounted(false); acquire() } }
        val kl = object : NsdManager.RegistrationListener { override fun onServiceRegistered(i: NsdServiceInfo) {}; override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}; override fun onServiceUnregistered(i: NsdServiceInfo) {}; override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {} }
        runCatching { nsd.registerService(NsdServiceInfo().apply { serviceName = "${k.iz}-$ben"; serviceType = TUR; setPort(port) }, NsdManager.PROTOCOL_DNS_SD, kl); kayit = kl }
        val al = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(s: String) {}; override fun onDiscoveryStopped(s: String) {}; override fun onStartDiscoveryFailed(s: String, e: Int) {}; override fun onStopDiscoveryFailed(s: String, e: Int) {}
            override fun onServiceLost(i: NsdServiceInfo) {}
            override fun onServiceFound(i: NsdServiceInfo) { if (i.serviceName.startsWith(k.iz) && !i.serviceName.contains(ben)) cozumle(i, 0) }
        }
        runCatching { nsd.discoverServices(TUR, NsdManager.PROTOCOL_DNS_SD, al); arama = al }
        // Ağ keşfi çalışmayan modemlerde son bilinen adres denenir; ayrıca kapanan cihazlar listeden düşer
        nabiz = is1.scheduleWithFixedDelay({ runCatching { tara() } }, 0, 20, TimeUnit.SECONDS)
    }
    private fun kapat() {
        nabiz?.cancel(false); nabiz = null; kayit?.let { runCatching { nsd.unregisterService(it) } }; arama?.let { runCatching { nsd.stopServiceDiscovery(it) } }; kayit = null; arama = null
        takas?.kapat(); takas = null; runCatching { coklu?.release() }; coklu = null; liste.clear(); yay()
    }
    @Suppress("DEPRECATION")
    private fun cozumle(i: NsdServiceInfo, n: Int) {
        runCatching { nsd.resolveService(i, object : NsdManager.ResolveListener {
            override fun onResolveFailed(x: NsdServiceInfo, e: Int) { if (n < 5) Merkez.ana.postDelayed({ cozumle(i, n + 1) }, 900L * (n + 1)) }
            override fun onServiceResolved(x: NsdServiceInfo) { val h = x.host ?: return; is1.execute { esitle(h, x.port) } }
        }) }
    }
    private fun tara() {
        liste.values.toList().forEach { if (!esitle(it.adres, it.kapi)) { liste.remove(anahtar(it.adres)); yay() } }
        p.getStringSet("adresler", emptySet()).orEmpty().forEach { a -> val h = a.substringBeforeLast(':'); if (h !in liste.keys && h != ip()) esitle(InetAddress.getByName(h), a.substringAfterLast(':').toInt()) }
    }
    private fun anahtar(a: InetAddress) = a.hostAddress.orEmpty().substringBefore('%')
    private fun yay() { val l = liste.values.sortedByDescending { it.tv }; Merkez.ana.post { esler = l } }

    /** Kayıtları karşıya verir, birleşmiş hâlini alır. */
    private fun esitle(h: InetAddress, port: Int): Boolean = runCatching {
        val k = kilit ?: return false
        val y = JSONObject(Takas.sor(k, h, port, JSONObject().put("t", "esit").put("ad", Merkez.cihazAdi).put("tv", Merkez.tv).put("kapi", takas?.port ?: 0).put("k", JSONArray(Merkez.disaAktar())).toString()))
        Merkez.iceAktar(y.getJSONArray("k")); gorundu(h, port, y); true
    }.getOrDefault(false)
    private fun gorundu(h: InetAddress, port: Int, j: JSONObject) {
        val a = anahtar(h); liste[a] = Es(j.optString("ad"), j.optBoolean("tv"), h, port, System.currentTimeMillis()); yay()
        val s = p.getStringSet("adresler", emptySet()).orEmpty(); if ("$a:$port" !in s) p.edit().putStringSet("adresler", (s.filter { !it.startsWith("$a:") } + "$a:$port").toList().takeLast(4).toSet()).apply()
        p.edit().putBoolean("eslesti", true).apply()
    }

    private fun yanitla(s: String, h: InetAddress): String {
        val j = JSONObject(s)
        return when (j.optString("t")) {
            "esit" -> { Merkez.iceAktar(j.getJSONArray("k")); if (j.optInt("kapi") > 0) gorundu(h, j.optInt("kapi"), j)
                JSONObject().put("ad", Merkez.cihazAdi).put("tv", Merkez.tv).put("k", JSONArray(Merkez.disaAktar())).toString() }
            // Yeni TV, telefonun önceden kullandığı ortak koda geçer (birden çok TV aynı evde)
            "kod" -> { val y = j.optString("kod"); if (Kilit.gecerli(y)) { kodYaz(y); is1.schedule({ yeniden() }, 600, TimeUnit.MILLISECONDS) }; "{}" }
            else -> {
                val c = java.util.concurrent.CompletableFuture<JSONObject>()
                Merkez.ana.post { c.complete(runCatching { komut?.invoke(j) }.getOrNull() ?: JSONObject().put("hata", 1)) }
                c.get(5, TimeUnit.SECONDS).toString()
            }
        }
    }

    /** Yerel değişiklikten kısa süre sonra bağlı cihazlara gönderir. */
    fun gonder() { bekleyen?.cancel(false); bekleyen = is1.schedule({ liste.values.toList().forEach { esitle(it.adres, it.kapi) } }, 1200, TimeUnit.MILLISECONDS) }
    fun simdiEsitle() = is1.execute { runCatching { tara() } }

    /** Uygulama ekranda değilken (kumanda kullanırken) bağlantıyı bir dakika açık tutar. */
    private var uyku: Runnable? = null
    fun uyanik() = Merkez.ana.post { val u = uyku; if (u == null) baslat() else Merkez.ana.removeCallbacks(u); uyku = Runnable { uyku = null; birak() }.also { Merkez.ana.postDelayed(it, 60_000) } }
    fun tv(): Es? = liste.values.firstOrNull { it.tv }
    fun sor(e: Es, j: JSONObject): JSONObject? = kilit?.let { k -> runCatching { JSONObject(Takas.sor(k, e.adres, e.kapi, j.toString())) }.getOrNull() }

    fun komutGonder(e: Es, j: JSONObject, sonuc: (JSONObject?) -> Unit = {}) = Merkez.havuz.execute {
        val r = runCatching { JSONObject(Takas.sor(kilit!!, e.adres, e.kapi, j.toString())) }.getOrNull(); Merkez.ana.post { sonuc(r) }
    }

    /** Telefondan: TV'deki kodu yazınca ya da kareyi okutunca. */
    fun esles(yeni: String, h: String, port: Int, bitti: (Boolean, String) -> Unit) = is1.execute {
        if (!Kilit.gecerli(yeni)) { Merkez.ana.post { bitti(false, "Kod 12 harf ve rakamdan oluşur") }; return@execute }
        val eski = kod; val yk = Kilit(yeni)
        if (bagli && Kilit.gecerli(eski) && Kilit.sade(eski) != Kilit.sade(yeni) && h.isNotEmpty()) {
            val t = runCatching { Takas.sor(yk, InetAddress.getByName(h), port, JSONObject().put("t", "kod").put("kod", eski).toString()) }.isSuccess
            if (t) { Thread.sleep(1500); kapat(); runCatching { ac() }; val o = esitle(InetAddress.getByName(h), port); Merkez.ana.post { bitti(o, if (o) "Bağlandı" else "TV birazdan bağlanacak") }; return@execute }
        }
        kodYaz(yeni); kapat(); if (kullanan <= 0) kullanan = 1; runCatching { ac() }
        if (h.isNotEmpty() && esitle(InetAddress.getByName(h), port)) { Merkez.ana.post { bitti(true, "Bağlandı") }; return@execute }
        // Yalnız kod yazıldıysa ağ keşfi beklenir
        Merkez.havuz.execute { val son = System.currentTimeMillis() + 15_000; while (liste.isEmpty() && System.currentTimeMillis() < son) Thread.sleep(400)
            val o = liste.isNotEmpty(); Merkez.ana.post { bitti(o, if (o) "Bağlandı" else "TV bulunamadı. TV'de $AD açık ve aynı Wi-Fi'da olmalı.") } }
    }
    fun ayir() { p.edit().clear().apply(); yeniden() }
}

/** Telefonda arada bir çalışır: TV açıksa favoriler ve geçmiş uygulama açılmadan da eşitlenir. */
class EsitIs : JobService() {
    override fun onStartJob(p: JobParameters): Boolean { Ag.baslat(); Merkez.havuz.execute { Merkez.gerekeniYenile(); Thread.sleep(18_000); Ag.birak(); jobFinished(p, false) }; return true }
    override fun onStopJob(p: JobParameters): Boolean { return false }
    companion object {
        fun kur(c: Context) { val j = c.getSystemService(JobScheduler::class.java) ?: return; if (j.getPendingJob(71) == null) j.schedule(JobInfo.Builder(71, ComponentName(c, EsitIs::class.java)).setRequiredNetworkType(if (Merkez.tv) JobInfo.NETWORK_TYPE_ANY else JobInfo.NETWORK_TYPE_UNMETERED).setPeriodic(30 * 60_000L).build()) }
    }
}
