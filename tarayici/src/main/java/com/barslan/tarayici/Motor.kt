package com.barslan.tarayici

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.*
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.webkit.*
import java.io.File
import kotlin.concurrent.thread
import org.json.JSONArray

class Sekme(val id: Long, val gizli: Boolean, url: String = "", baslik: String = "", val anne: Long = 0) {
    var url by mutableStateOf(url); var baslik by mutableStateOf(baslik)
    var ilerleme by mutableIntStateOf(100); var engel by mutableIntStateOf(0); var cerez by mutableStateOf(false)
    var geri by mutableStateOf(false); var ileri by mutableStateOf(false); var hata by mutableStateOf<String?>(null)
    var web by mutableStateOf<WebView?>(null); var resim by mutableStateOf<Bitmap?>(null)
    var durum: Bundle? = null; var son = 0L; var sonArama = ""; var sonDeneme = 0L; var belge: ScriptHandler? = null; var gpc: ScriptHandler? = null; var zum: ScriptHandler? = null
    @Volatile var host = ""
    /** Sayfada oynayan ya da küçük pencereden duraklatılan video. */
    var video: Oynayan? = null
    /** Bu sayfada görülen videolar. */
    val videolar = mutableStateListOf<Bulunan>()
    val ev get() = url.isEmpty()
}

/** Kullanıcıya sorulan soru; [yanit] mutlaka bir kez çağrılır. */
class Soru(val metin: String, val evet: String, val yanit: (Boolean) -> Unit)
class Uzun(val link: String?, val resim: String?)

/** Sekmeler, WebView kurulumu ve bütün tarama işleri. */
class Motor(val act: MainActivity) {
    val ana = Handler(Looper.getMainLooper())
    var veri by mutableStateOf(Depo.oku(act)); private set
    @Volatile var ayar: Ayar = veri.ayar; private set
    val sekmeler = mutableStateListOf<Sekme>()
    var secili by mutableStateOf(0L)
    val sekme: Sekme get() = sekmeler.firstOrNull { it.id == secili } ?: sekmeler.first()
    var soru by mutableStateOf<Soru?>(null); var uzun by mutableStateOf<Uzun?>(null)
    var tam by mutableStateOf<View?>(null); private var tamKapat: WebChromeClient.CustomViewCallback? = null
    /** Son kapatılan sekmeler (gizliler hariç). */
    val kapanan = mutableStateListOf<Yer>(); var kapandi by mutableStateOf<Yer?>(null)
    var gizliAcik by mutableStateOf(false); private val bekleyen = HashMap<String, Pair<String, String>>()
    /** Kısayoldan gelen, açılacak pano. */
    var acilacak by mutableStateOf("")
    /** Uygulama küçük pencerede. */
    var kucuk by mutableStateOf(false)
    var bulunan by mutableStateOf(""); var vpnDurum by mutableStateOf("")
    private var no = System.currentTimeMillis()
    private val yukseltilen = HashMap<String, Long>(); private val httpKalan = HashSet<String>()
    private val js: String by lazy { act.assets.open("cerez.js").bufferedReader().readText() }
    private val tamJs: String by lazy { act.assets.open("tam.js").bufferedReader().readText() }
    private val kucukJs: String by lazy { act.assets.open("kucuk.js").bufferedReader().readText() }
    private val cokProfil = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    private var vekil: DnsVekil? = null; private var dnsBekle = false; private var vekilVar = false
    private val yazici = Runnable { kaydet() }

    init {
        // Önceki oturumun gizli verisi hiçbir zaman kalmasın
        if (cokProfil) runCatching { ProfileStore.getInstance().deleteProfile("gizli") }
        if (ayar.cikinca) { temizle(gecmis = true, cerez = true, onbellek = true); degis { it.copy(sekmeler = emptyList()) } }
        // Açılışta hep boş sekme görünür; önceki sekmeler sekme listesinde durur
        veri.sekmeler.filter { it.url.isNotEmpty() }.forEach { sekmeler += Sekme(++no, false, it.url, it.ad) }
        sekmeler += Sekme(++no, false); secili = sekmeler.last().id
        Koruma.baslat(act.applicationContext, ayar)
        if (ayar.vpn != 0 && ayar.vpnOto) vpnAc() else { if (ayar.vpn != 0) vpnDurum = "Kapalı"; dnsKur() }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE) && WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_SHOULD_INTERCEPT_REQUEST))
            ServiceWorkerControllerCompat.getInstance().setServiceWorkerClient(object : ServiceWorkerClientCompat() {
                override fun shouldInterceptRequest(r: WebResourceRequest): WebResourceResponse? = Koruma.karar(r, runCatching { Uri.parse(r.requestHeaders["Referer"] ?: "").host }.getOrNull() ?: "", ayar)
            })
    }

    fun degis(f: (Veri) -> Veri) { veri = f(veri); ayar = veri.ayar; ana.removeCallbacks(yazici); ana.postDelayed(yazici, 800) }
    fun kaydet() {
        ana.removeCallbacks(yazici)
        val acik = sekmeler.filter { !it.gizli }
        veri = veri.copy(sekmeler = acik.map { Yer(it.baslik, it.url) }, secili = acik.indexOfFirst { it.id == secili }.coerceAtLeast(0))
        val v = veri; val c = act.applicationContext; thread { Depo.yaz(c, v) }
    }
    fun ayarla(f: (Ayar) -> Ayar) {
        val once = ayar; degis { it.copy(ayar = f(it.ayar)) }
        sekmeler.forEach { s -> s.web?.let { uygula(s, it) } }
        if (once.engel != ayar.engel && ayar.engel != Koruma.KAPALI) thread { Koruma.guncelle(act.applicationContext, ayar) }
        if (once.karanlik != ayar.karanlik) sekmeler.forEach { it.web?.reload() }
    }
    /** Bulunulan moda göre yer imleri: gizli sekmede gizli olanlar. */
    fun imler(gizli: Boolean) = if (gizli) veri.gizliIm else veri.imler
    fun imDegis(gizli: Boolean, f: (List<Yer>) -> List<Yer>) = degis { if (gizli) it.copy(gizliIm = f(it.gizliIm)) else it.copy(imler = f(it.imler)) }
    fun kopyala(u: String) { act.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Bağlantı", Temiz.link(u))); mesaj("Kopyalandı") }
    fun kopyalaYazi(t: String) { act.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Sonuç", t)); mesaj("Kopyalandı") }
    /** Sayfanın yazısını telefondaki yapay zekâ uygulamasına gönderir; seçimi kullanıcı yapar. */
    fun zekaya(istek: String) {
        val s = sekme; val w = s.web ?: return
        w.evaluateJavascript(OKU_JS) { r ->
            val y = runCatching { val o = org.json.JSONObject(org.json.JSONTokener(r).nextValue() as String); val a = o.getJSONArray("m"); o.getString("b") + "\n\n" + (0 until a.length()).joinToString("\n") { a.getJSONArray(it).getString(1) } }.getOrDefault("")
            val t = istek + "\n\nSayfa: " + Temiz.link(s.url) + if (y.length > 100) "\n\n" + y.take(12_000) else ""
            runCatching { act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Hangi yapay zekâya sorulsun?")) }.onFailure { mesaj("Açılamadı") }
        }
    }
    fun mesaj(t: String) = Toast.makeText(act, t, Toast.LENGTH_LONG).show()

    // ---- Sekmeler ----
    fun yeni(url: String = "", gizli: Boolean = false, sec: Boolean = true, anne: Long = 0): Sekme {
        if (gizli && !cokProfil) mesaj("Gizli sekmede çerezler ayrı tutulamıyor. Android System WebView'ı güncelle.")
        val s = Sekme(++no, gizli, anne = anne)
        val i = sekmeler.indexOfFirst { it.id == (if (anne != 0L) anne else secili) }
        if (anne != 0L && i >= 0) sekmeler.add(i + 1, s) else sekmeler += s
        if (sec) sec(s)
        if (url.isNotEmpty()) git(url, s)
        return s
    }
    fun sec(s: Sekme) { if (s.id != secili) { cek(sekme); sekme.web?.onPause(); secili = s.id }; s.web?.onResume(); s.son = System.currentTimeMillis(); if (!s.ev && s.web == null) ac(s); ayikla(); kaydet() }
    fun yan(yon: Int) { val i = sekmeler.indexOf(sekme) + yon; if (i in sekmeler.indices) sec(sekmeler[i]) }
    fun kapat(s: Sekme) {
        val i = sekmeler.indexOf(s); if (i < 0) return
        val oncekiSecili = s.id == secili
        if (!s.gizli && s.url.startsWith("http")) { val y = Yer(s.baslik.ifBlank { s.host }, s.url, System.currentTimeMillis()); kapanan.add(0, y); while (kapanan.size > 25) kapanan.removeAt(kapanan.lastIndex); kapandi = y; ana.postDelayed({ if (kapandi === y) kapandi = null }, 5000) }
        yokEt(s, false); sekmeler.removeAt(i)
        if (s.gizli && sekmeler.none { it.gizli }) gizliyiSil()
        if (sekmeler.isEmpty()) sekmeler += Sekme(++no, false)
        if (oncekiSecili) { val h = sekmeler.firstOrNull { it.id == s.anne } ?: sekmeler[(i - 1).coerceIn(sekmeler.indices)]; secili = h.id; sec(h) }
        kaydet()
    }
    fun geriAc(y: Yer? = kapanan.firstOrNull()) { if (y == null) return; kapanan.remove(y); kapandi = null; yeni(y.url) }
    fun hepsiniKapat(gizli: Boolean) = sekmeler.filter { it.gizli == gizli }.forEach { kapat(it) }
    private fun gizliyiSil() { if (cokProfil) runCatching { ProfileStore.getInstance().getProfile("gizli")?.let { it.cookieManager.removeAllCookies(null); it.webStorage.deleteAllData(); it.geolocationPermissions.clearAll() } } }
    private fun yokEt(s: Sekme, sakla: Boolean) {
        val w = s.web ?: return
        s.durum = if (sakla) Bundle().also { w.saveState(it) } else null
        if (s.gizli && !sakla) w.clearCache(true)
        s.web = null; s.video = null; s.belge = null; s.gpc = null; s.zum = null; (w.parent as? android.view.ViewGroup)?.removeView(w); w.stopLoading(); w.destroy()
    }
    /** En çok 6 sayfa bellekte durur; eskiler kapatılır, dönünce yeniden açılır. */
    private fun ayikla() { val canli = sekmeler.filter { it.web != null && it.id != secili }.sortedBy { it.son }; canli.take(maxOf(0, canli.size - 5)).forEach { yokEt(it, true) } }
    fun cek(s: Sekme) {
        val w = s.web ?: return; if (w.width <= 0 || w.height <= 0 || s.ev) return
        runCatching { val o = 320f / w.width; val b = Bitmap.createBitmap(320, (320 * 1.25f).toInt(), Bitmap.Config.RGB_565); val c = Canvas(b); c.drawColor(-1); c.scale(o, o); c.translate(-w.scrollX.toFloat(), -w.scrollY.toFloat()); w.draw(c); s.resim = b }
    }

    // ---- Gezinme ----
    fun adres(t0: String, gizli: Boolean): String {
        val t = t0.trim()
        if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*").matches(t)) return if (t.startsWith("http://", true) || t.startsWith("https://", true)) t else ayar.ara(t, gizli)
        val h = t.substringBefore('/').substringBefore('?').substringBefore(':')
        val site = !t.contains(' ') && (h == "localhost" || Regex("^(\\d{1,3}\\.){3}\\d{1,3}$").matches(h) || (h.contains('.') && !h.startsWith('.') && !h.endsWith('.') && h.substringAfterLast('.').length >= 2 && !h.substringAfterLast('.').all { it.isDigit() }))
        return if (site) (if (yerel(h)) "http://$t" else "https://$t") else ayar.ara(t, gizli)
    }
    private fun yerel(h: String) = h == "localhost" || h.endsWith(".local") || Regex("^(10|127|192\\.168|172\\.(1[6-9]|2\\d|3[01]))\\..*").matches(h)
    fun git(t: String, s: Sekme = sekme) {
        val u = yukselt(adres(t, s.gizli).let { if (ayar.takip) Temiz.link(it) else it }); val h = Uri.parse(u).host?.lowercase() ?: ""
        s.hata = null; s.url = u; s.host = h; s.durum = null
        if (vpnEngel) { s.hata = vpnYok(); return }
        if (dnsBekle) return
        val w = s.web ?: kur(s)
        js(w, h); w.loadUrl(u)
    }
    private fun yukselt(u: String): String {
        val x = Uri.parse(u); val h = x.host ?: return u
        if (!ayar.https || x.scheme != "http" || yerel(h) || (h in httpKalan && !ayar.sadeceHttps)) return u
        yukseltilen[h] = System.currentTimeMillis(); return "https" + u.substring(4)
    }
    /** VPN isteniyor ama bağlı değilse sayfa açılmaz; IP adresi yanlışlıkla görünmesin. */
    val vpnEngel get() = ayar.vpn != 0 && vpnDurum != "Açık" && vpnDurum != "Kapalı"
    private fun vpnYok() = "VPN bağlı değil: ${vpnDurum.ifEmpty { "Bağlanıyor" }}. IP adresin görünmesin diye sayfa açılmadı."
    private fun ac(s: Sekme) { if (vpnEngel) { s.hata = vpnYok(); return }; if (dnsBekle) return; val u = s.url; s.host = Uri.parse(u).host ?: ""; val w = kur(s); js(w, s.host); val d = s.durum; if (d == null || w.restoreState(d) == null) w.loadUrl(u) }
    fun hazirla() { val s = sekme; if (!s.ev && s.web == null) ac(s) }
    fun eve(s: Sekme = sekme) { yokEt(s, false); s.url = ""; s.baslik = ""; s.host = ""; s.hata = null; s.geri = false; s.ileri = false; s.ilerleme = 100; s.engel = 0; s.resim = null; kaydet() }
    /** Geri tuşu; yapacak bir şey yoksa false. */
    fun geri(): Boolean {
        val s = sekme
        return when {
            tam != null -> { tamBitir(); true }
            s.web?.canGoBack() == true -> { s.hata = null; s.web?.goBack(); true }
            s.anne != 0L && sekmeler.any { it.id == s.anne } -> { kapat(s); true }
            !s.ev -> { eve(s); true }
            else -> false
        }
    }
    /** Scriptleri bu sitede (ve kapalıysa genelde) açar. */
    fun scriptAc() { val h = sekme.host; ayarla { a -> a.copy(script = false, scriptsiz = a.scriptsiz.filterNot { h == it || h.endsWith(".$it") }.toSet()) }; sekme.sonDeneme = 0; yenile() }
    fun yenile() { val s = sekme; s.hata = null; if (s.web == null) hazirla() else if (s.web?.url == null) s.web?.loadUrl(s.url) else s.web?.reload() }

    private fun js(w: WebView, h: String) { val v = ayar.jsVar(h); if (w.settings.javaScriptEnabled != v) w.settings.javaScriptEnabled = v }
    private fun uygula(s: Sekme, w: WebView) {
        w.settings.apply {
            textZoom = ayar.yazi; mediaPlaybackRequiresUserGesture = !ayar.otoOynat || ayar.tasarruf; blockNetworkImage = ayar.tasarruf; safeBrowsingEnabled = ayar.guvenli
            // Kimlik olduğu gibi bırakılır: Chrome gibi görünmek öteki başlıklarla çelişiyor, Google da robot sanıyordu
            val ua = WebSettings.getDefaultUserAgent(act)
            userAgentString = if (ayar.masaustu) ua.replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)").replace(" Mobile ", " ") else ua
        }
        js(w, s.host)
        cerezci(s, w).setAcceptThirdPartyCookies(w, !ayar.ucuncu)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            s.belge?.remove(); s.gpc?.remove(); s.zum?.remove(); s.belge = null; s.gpc = null; s.zum = null
            if (ayar.cerez) s.belge = WebViewCompat.addDocumentStartJavaScript(w, betik(), setOf("*"))
            if (ayar.zum) s.zum = WebViewCompat.addDocumentStartJavaScript(w, "if(!/(^|\\.)google\\./.test(location.hostname))document.addEventListener('DOMContentLoaded',function(){document.querySelectorAll('meta[name=viewport]').forEach(function(m){var c=m.content||'',y=c.replace(/,?\\s*(user-scalable|maximum-scale)\\s*=\\s*[^,;]+/gi,'');if(y!==c)m.content=y})})", setOf("*"))
            if (ayar.gpc) s.gpc = WebViewCompat.addDocumentStartJavaScript(w, "try{if(!/(^|\\.)google\\./.test(location.hostname))Object.defineProperty(Navigator.prototype,'globalPrivacyControl',{get:function(){return true},configurable:true})}catch(e){}", setOf("*"))
        }
    }
    /** V:1:çerçeve:en:boy oynuyor, V:0:çerçeve durdu. */
    private fun videoGeldi(s: Sekme, t: String, kanal: androidx.webkit.JavaScriptReplyProxy) {
        val p = t.split(':'); val no = p.getOrNull(2) ?: return; val e = s.video
        if (p[1] == "1") s.video = Oynayan(no, p.getOrNull(3)?.toIntOrNull() ?: 0, p.getOrNull(4)?.toIntOrNull() ?: 0, true, kanal)
        else if (e?.no == no) s.video = Oynayan(no, e.en, e.boy, false, e.kanal) else return
        if (s === sekme) act.kucuk.yenile()
    }
    private fun betik() = js.replace("__KAPALI__", JSONArray(ayar.kapali.toList()).toString())
    private fun cerezci(s: Sekme, w: WebView): CookieManager = if (s.gizli && cokProfil) WebViewCompat.getProfile(w).cookieManager else CookieManager.getInstance()

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun kur(s: Sekme): WebView {
        val w = WebView(act)
        if (s.gizli && cokProfil) { ProfileStore.getInstance().getOrCreateProfile("gizli"); WebViewCompat.setProfile(w, "gizli") }
        w.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true; useWideViewPort = true; loadWithOverviewMode = true; builtInZoomControls = true; displayZoomControls = false
            setSupportMultipleWindows(true); javaScriptCanOpenWindowsAutomatically = !ayar.pencere; allowFileAccess = false; allowContentAccess = false; mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            if (s.gizli) cacheMode = WebSettings.LOAD_NO_CACHE
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))
            WebViewCompat.addWebMessageListener(w, "bkoruma", setOf("*")) { _, mesaj, _, _, kanal -> val t = mesaj.data ?: ""; if (t.startsWith("V:")) videoGeldi(s, t, kanal) else if (t.startsWith("D:")) dosyaGeldi(t) else if (t == "T:yatay") { if (tam != null) act.yatay() } else if (!s.cerez) { s.cerez = true; degis { it.copy(cerez = it.cerez + 1) } } }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) { WebViewCompat.addDocumentStartJavaScript(w, tamJs, setOf("*")); WebViewCompat.addDocumentStartJavaScript(w, kucukJs, setOf("*")) }
        w.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
        uygula(s, w)
        w.webViewClient = istemci(s); w.webChromeClient = krom(s)
        w.setDownloadListener { u, ua, cd, mime, boy -> indir(s, u, ua, cd, mime, boy) }
        w.setFindListener { i, n, bitti -> if (bitti) bulunan = if (n == 0) "Yok" else "${i + 1}/$n" }
        w.setOnLongClickListener {
            val h = w.hitTestResult; val x = h.extra
            when (h.type) {
                WebView.HitTestResult.SRC_ANCHOR_TYPE -> { uzun = Uzun(x, null); true }
                WebView.HitTestResult.IMAGE_TYPE -> { uzun = Uzun(null, x); true }
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> { w.requestFocusNodeHref(object : Handler(Looper.getMainLooper()) { override fun handleMessage(m: Message) { uzun = Uzun(m.data.getString("url"), x) } }.obtainMessage()); true }
                else -> false
            }
        }
        s.web = w; ana.post { ayikla() }
        return w
    }

    private fun istemci(s: Sekme) = object : WebViewClient() {
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
            val k = Koruma.karar(r, s.host, ayar)
            if (k == null) videoMu(r.url)?.let { v -> ana.post { if (s.videolar.size < 30 && s.videolar.none { it.url == v.url }) s.videolar += v } }
            if (k != null) ana.post { s.engel++; degis { it.copy(engellenen = it.engellenen + 1) } }
            return k
        }
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            val u = r.url.toString(); val sema = r.url.scheme?.lowercase() ?: return true
            if (sema == "http" || sema == "https") {
                if (!r.isForMainFrame) return false
                val y = yukselt(if (ayar.takip && !r.isRedirect && r.method == "GET") Temiz.link(u) else u); val h = r.url.host?.lowercase() ?: ""; val jsDegisti = v.settings.javaScriptEnabled != ayar.jsVar(h)
                if (y != u || jsDegisti) { js(v, h); v.loadUrl(y); return true }
                return false
            }
            if (sema in setOf("about", "blob", "data", "javascript")) return false
            if (r.hasGesture() && ayar.uygulama) disari(s, u)
            return true
        }
        override fun onPageStarted(v: WebView, u: String, f: Bitmap?) {
            if (u.startsWith("http")) { s.host = Uri.parse(u).host?.lowercase() ?: ""; s.url = u }
            s.engel = 0; s.cerez = false; s.hata = null; s.ilerleme = 5; s.videolar.clear()
            if (s.video != null) { s.video = null; if (s === sekme) act.kucuk.yenile() }
            // Google'ın "JavaScript'i etkinleştirin" sayfası: scriptler açıksa aramaya kendiliğinden geri dön
            if (u.contains("google.") && u.contains("/enablejs")) {
                if (ayar.jsVar(s.host) && System.currentTimeMillis() - s.sonDeneme > 20_000) { s.sonDeneme = System.currentTimeMillis(); val hedef = s.sonArama.ifEmpty { "https://${s.host}/" }; ana.post { js(v, s.host); v.loadUrl(hedef) } }
            } else if (s.host.contains("google.") && u.contains("/sorry/")) {
                // Google robot doğrulaması isteyince doğrulamaya dokunulmaz, aynı arama başka motorda açılır
                val q = runCatching { Uri.parse(Uri.parse(u).getQueryParameter("continue") ?: s.sonArama).getQueryParameter("q") }.getOrNull()
                if (ayar.gecis && !q.isNullOrBlank()) { mesaj("Google doğrulama istedi, arama DuckDuckGo'da açılıyor"); ana.post { git(MOTORLAR[1].second + java.net.URLEncoder.encode(q, "UTF-8"), s) } }
            } else if (u.startsWith("http") && Uri.parse(u).path == "/search") s.sonArama = u
        }
        override fun onPageCommitVisible(v: WebView, u: String) { karart(v) }
        override fun doUpdateVisitedHistory(v: WebView, u: String, yeniden: Boolean) { if (u.startsWith("http")) { s.url = u; s.host = Uri.parse(u).host?.lowercase() ?: "" }; s.geri = v.canGoBack(); s.ileri = v.canGoForward() }
        override fun onPageFinished(v: WebView, u: String) {
            s.geri = v.canGoBack(); s.ileri = v.canGoForward(); s.ilerleme = 100; karart(v); videoTara(s)
            if (ayar.cerez && !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) v.evaluateJavascript(betik(), null)
            if (!s.gizli && ayar.gecmisTut && s.hata == null && u.startsWith("http")) {
                val y = Yer(v.title?.ifBlank { null } ?: u, u, System.currentTimeMillis())
                degis { it.copy(gecmis = (listOf(y) + if (it.gecmis.firstOrNull()?.url == u) it.gecmis.drop(1) else it.gecmis).take(2000)) }
            }
        }
        override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
            if (!r.isForMainFrame) return
            val h = r.url.host ?: ""
            // HTTPS'e biz çevirdiysek ve site desteklemiyorsa bir kez HTTP ile dene
            if (r.url.scheme == "https" && yukseltilen.remove(h) != null && !ayar.sadeceHttps) { httpKalan += h; ana.post { v.loadUrl("http" + r.url.toString().substring(5)) }; return }
            s.hata = when (e.errorCode) {
                ERROR_HOST_LOOKUP -> "Site bulunamadı. Adresi ya da internet bağlantını kontrol et."; ERROR_CONNECT, ERROR_TIMEOUT -> "Siteye bağlanılamadı."
                ERROR_PROXY_AUTHENTICATION -> "VPN sunucusu kabul etmedi."; ERROR_UNSUPPORTED_SCHEME -> "Bu adres açılamıyor."; else -> "Sayfa açılamadı (${e.description})."
            } + if (vpnDurum == "Açık") " VPN açık; Orbot'un ya da sunucunun çalıştığını kontrol et." else if (vekil != null) " Özel DNS açık: site bulunamamış, engellenmiş ya da DNS yanıt vermemiş olabilir." else ""
        }
        override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) { h.cancel(); if (e.url == v.url || Uri.parse(e.url).host == s.host) s.hata = "Bu sitenin güvenlik sertifikası geçersiz. Bilgilerin çalınabileceği için açılmadı." }
        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { if (s.web === v) { s.web = null; s.video = null; s.belge = null; s.gpc = null; s.zum = null; s.hata = "Sayfa beklenmedik şekilde kapandı." }; (v.parent as? android.view.ViewGroup)?.removeView(v); v.destroy(); return true }
    }

    private fun krom(s: Sekme) = object : WebChromeClient() {
        override fun onProgressChanged(v: WebView, p: Int) { s.ilerleme = p }
        override fun onReceivedIcon(v: WebView, b: Bitmap?) { if (b != null && !s.gizli && ayar.gecmisTut) Ikonlar.geldi(act.applicationContext, s.host, b) }
        override fun onReceivedTitle(v: WebView, t: String?) { s.baslik = t ?: "" }
        override fun onCreateWindow(v: WebView, dialog: Boolean, dokunus: Boolean, m: Message): Boolean {
            if (!dokunus && ayar.pencere) return false
            val y = Sekme(++no, s.gizli, anne = s.id).also { it.url = "about:blank" }
            sekmeler.add(sekmeler.indexOf(s) + 1, y); (m.obj as WebView.WebViewTransport).webView = kur(y); m.sendToTarget(); sec(y); return true
        }
        override fun onCloseWindow(v: WebView) { if (s.anne != 0L) kapat(s) }
        override fun onShowCustomView(v: View, c: CustomViewCallback) { if (tam != null) { c.onCustomViewHidden(); return }; (v.parent as? android.view.ViewGroup)?.removeView(v); tam = v; tamKapat = c; act.tamEkran(true) }
        override fun onHideCustomView() { tam = null; tamKapat = null; act.tamEkran(false); if (kucuk) ana.postDelayed({ act.kucuk.daralt() }, 150) }
        override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean = act.dosyaSec(cb, p)
        override fun onPermissionRequest(r: PermissionRequest) {
            val ses = PermissionRequest.RESOURCE_AUDIO_CAPTURE in r.resources; val kam = PermissionRequest.RESOURCE_VIDEO_CAPTURE in r.resources
            if (!ses && !kam) { r.deny(); return }
            soru = Soru("${r.origin.host} ${if (ses && kam) "kameranı ve mikrofonunu" else if (kam) "kameranı" else "mikrofonunu"} kullanmak istiyor.", "İzin ver") { e ->
                if (!e) r.deny() else act.izinIste(listOfNotNull(if (kam) android.Manifest.permission.CAMERA else null, if (ses) android.Manifest.permission.RECORD_AUDIO else null)) { ok ->
                    if (ok) r.grant(r.resources.filter { it == PermissionRequest.RESOURCE_AUDIO_CAPTURE || it == PermissionRequest.RESOURCE_VIDEO_CAPTURE }.toTypedArray()) else r.deny() }
            }
        }
        override fun onGeolocationPermissionsShowPrompt(o: String, cb: GeolocationPermissions.Callback) {
            soru = Soru("${Uri.parse(o).host} konumunu görmek istiyor.", "İzin ver") { e -> if (!e) cb.invoke(o, false, false) else act.izinIste(listOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), false) { cb.invoke(o, it, false) } }
        }
    }
    private fun tamBitir() { tamKapat?.onCustomViewHidden(); tam = null; tamKapat = null; act.tamEkran(false) }

    /** Karanlık sayfa: açık renkli sayfaları ters çevirir, resim ve videolara dokunmaz. */
    private fun karart(v: WebView) {
        if (!ayar.karanlik) return
        v.evaluateJavascript("""(function(){if(document.getElementById('__bkoyu'))return;function r(e){var m=getComputedStyle(e).backgroundColor.match(/[\d.]+/g);return m&&(m.length<4||+m[3]>0.5)?(+m[0]*0.3+ +m[1]*0.59+ +m[2]*0.11):-1}
            var b=document.body?r(document.body):-1;if(b<0)b=r(document.documentElement);if(b>=0&&b<110)return;var s=document.createElement('style');s.id='__bkoyu';
            s.textContent='html{background:#fff!important;filter:invert(.9) hue-rotate(180deg)!important}img,video,picture,canvas,iframe,embed,object,[style*="background-image"]{filter:invert(1) hue-rotate(180deg)!important}picture img{filter:none!important}';(document.head||document.documentElement).appendChild(s)})()""", null)
    }

    /** Başka uygulamada açılacak bağlantı. Sayfa, uygulamaların içini hedefleyemesin diye süzülür ve sorulur. */
    private fun disari(s: Sekme, u: String) {
        val i = runCatching { if (u.startsWith("intent:")) Intent.parseUri(u, Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, Uri.parse(u)) }.getOrNull() ?: return
        val yedek = i.getStringExtra("browser_fallback_url")?.takeIf { it.startsWith("http") }
        i.addCategory(Intent.CATEGORY_BROWSABLE); i.component = null; i.selector = null; i.flags = Intent.FLAG_ACTIVITY_NEW_TASK; i.replaceExtras(null as Bundle?)
        if (i.`package` == act.packageName || i.data?.scheme in setOf("file", "content", "javascript")) return
        soru = Soru("${s.host} başka bir uygulama açmak istiyor.", "Aç") { e -> if (e) runCatching { act.startActivity(i) }.onFailure { if (yedek != null) git(yedek, s) else mesaj("Bu bağlantıyı açacak uygulama yok") } else if (yedek != null) git(yedek, s) }
    }

    // ---- İndirme ----
    fun indir(s: Sekme, u: String, ua: String? = null, cd: String? = null, mime: String? = null, boy: Long = 0) {
        if (u.startsWith("blob:") || u.startsWith("data:")) { icerden(s, u, cd, mime); return }
        if (!u.startsWith("http")) { mesaj("Bu dosya indirilemiyor"); return }
        val ad = URLUtil.guessFileName(u, cd, mime).replace(Regex("[\\\\/:*?\"<>|]"), "_")
        soru = Soru("$ad${if (boy > 0) " (${android.text.format.Formatter.formatShortFileSize(act, boy)})" else ""}\n${Uri.parse(u).host} sitesinden indirilsin mi?", "İndir") { e ->
            if (e) runCatching {
                val r = DownloadManager.Request(Uri.parse(u)).setTitle(ad).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, ad)
                if (!mime.isNullOrBlank()) r.setMimeType(mime)
                s.web?.let { w -> cerezci(s, w).getCookie(u)?.let { r.addRequestHeader("Cookie", it) }; r.addRequestHeader("User-Agent", ua ?: w.settings.userAgentString); w.url?.let { r.addRequestHeader("Referer", it) } }
                (act.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(r); mesaj("İndiriliyor: $ad" + if (vpnDurum == "Açık") " (indirmeler VPN'den geçmez)" else "")
            }.onFailure { mesaj("İndirilemedi") }
        }
    }

    /** Sayfanın kendi ürettiği dosya: sayfadan okunur, yalnızca burada istenen numarayla gelen yanıt kabul edilir. */
    private fun icerden(s: Sekme, u: String, cd: String?, mime: String?) {
        val w = s.web ?: return; val tur = mime?.ifBlank { null } ?: "application/octet-stream"
        val uz = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(tur) ?: "bin"
        val ad = Regex("filename=\"?([^\";]+)").find(cd ?: "")?.groupValues?.get(1)?.replace(Regex("[\\\\/:*?\"<>|]"), "_") ?: "${s.host.removePrefix("www.").ifEmpty { "dosya" }}-${System.currentTimeMillis() / 1000}.$uz"
        soru = Soru("$ad\nindirilsin mi?", "İndir") { e -> if (e) {
            val no = java.util.UUID.randomUUID().toString(); bekleyen[no] = ad to tur
            w.evaluateJavascript("fetch(${org.json.JSONObject.quote(u)}).then(function(r){return r.blob()}).then(function(b){if(b.size>60000000)throw 0;var o=new FileReader();o.onload=function(){bkoruma.postMessage('D:$no:'+o.result.split(',')[1])};o.readAsDataURL(b)}).catch(function(){bkoruma.postMessage('D:$no:')})", null)
        } }
    }
    private fun dosyaGeldi(t: String) {
        val p = t.split(':', limit = 3); val (ad, tur) = bekleyen.remove(p.getOrNull(1) ?: "") ?: return; val c = act.applicationContext
        thread { val ok = runCatching { android.util.Base64.decode(p[2], android.util.Base64.DEFAULT) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { indirilenlereYaz(c, ad, tur, it) } ?: false; ana.post { mesaj(if (ok) "İndirildi: $ad" else "İndirilemedi") } }
    }
    // ---- Video ----
    private fun videoMu(u: Uri): Bulunan? {
        val p = u.path?.lowercase() ?: return null; if (u.scheme != "https" && u.scheme != "http") return null
        return if (p.endsWith(".m3u8")) Bulunan(u.toString(), true) else if (p.endsWith(".mp4") || p.endsWith(".webm") || p.endsWith(".m4v") || p.endsWith(".mov")) Bulunan(u.toString(), false) else null
    }
    /** Sayfadaki oynatıcılara da bakar. */
    fun videoTara(s: Sekme) {
        val w = s.web ?: return; if (!w.settings.javaScriptEnabled) return
        w.evaluateJavascript("(function(){var o=[];document.querySelectorAll('video,video source,meta[property=\"og:video\"],meta[property=\"og:video:url\"]').forEach(function(e){var u=e.currentSrc||e.src||e.content;if(u&&u.indexOf('http')==0)o.push(u)});return JSON.stringify(o.slice(0,20))})()") { r ->
            runCatching { val a = JSONArray(org.json.JSONTokener(r).nextValue() as String); (0 until a.length()).map { a.getString(it) }.forEach { u -> if (s.videolar.none { it.url == u }) { val y = videoMu(Uri.parse(u)) ?: if (Uri.parse(u).path?.endsWith(".html") == true || u.contains("/embed")) null else Bulunan(u, false); if (y != null) s.videolar += y } } }
        }
    }
    fun istek(s: Sekme): Istek { val w = s.web; val ck = if (w != null) cerezci(s, w) else CookieManager.getInstance(); return Istek(w?.settings?.userAgentString ?: "Mozilla/5.0", s.url, { ck.getCookie(it) }) }
    fun videoIndir(s: Sekme, k: Hls.Kalite) {
        val ad = s.baslik.ifBlank { s.host }.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(70).ifEmpty { "video" } + (if (k.ad.endsWith("p")) " ${k.ad}" else "")
        val basla = { VideoServis.ekle(act, VideoServis.Is(ad, k.url, k.ses, istek(s))); mesaj("İndiriliyor, bildirimden izleyebilirsin") }
        if (android.os.Build.VERSION.SDK_INT >= 33) act.izinIste(listOf("android.permission.POST_NOTIFICATIONS")) { basla() } else basla()
    }
    fun pdf() { val w = sekme.web ?: return; val ad = sekme.baslik.ifBlank { sekme.host }.replace(Regex("[\\\\/:*?\"<>|]"), " ").take(60)
        runCatching { (act.getSystemService(Context.PRINT_SERVICE) as android.print.PrintManager).print(ad, w.createPrintDocumentAdapter(ad), android.print.PrintAttributes.Builder().build()) }.onFailure { mesaj("Açılamadı") } }

    // ---- Gizli sekme kilidi ----
    val kilitli get() = ayar.kilit && sekme.gizli && !gizliAcik
    fun kilitAc() = kilitSor(act) { r -> when (r) { true -> gizliAcik = true; null -> { gizliAcik = true; mesaj("Telefonunda ekran kilidi yok, gizli sekmeler korunamıyor") }; else -> {} } }

    // ---- Veri temizleme ----
    fun temizle(gecmis: Boolean, cerez: Boolean, onbellek: Boolean) {
        if (gecmis) { degis { it.copy(gecmis = emptyList()) }; Ikonlar.sil(act.applicationContext); Bilgi.temizle(act.applicationContext) }
        if (cerez) { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush(); WebStorage.getInstance().deleteAllData(); GeolocationPermissions.getInstance().clearAll() }
        if (onbellek) { val w = sekmeler.firstNotNullOfOrNull { it.web }; if (w != null) w.clearCache(true) else runCatching { WebView(act).run { clearCache(true); destroy() } } }
    }

    // ---- VPN: bütün sayfa trafiği vekil sunucudan geçer; sunucu yoksa doğrudan bağlanmaz ----
    val orbot: Boolean get() = runCatching { act.packageManager.getPackageInfo("org.torproject.android", 0) }.isSuccess
    fun vpnAc() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) { vpnDurum = "Android System WebView eski"; return }
        val adres = if (ayar.vpn == 1) "http://127.0.0.1:8118" else ayar.sunucu.trim()
        if (ayar.vpn == 1 && !orbot) { vpnDurum = "Orbot kurulu değil"; return }
        if (!Regex("^(https?|socks)://[^\\s/:]+:\\d{2,5}$").matches(adres)) { vpnDurum = "Sunucu adresi yanlış"; return }
        if (ayar.vpn == 1) runCatching { act.sendBroadcast(Intent("org.torproject.android.intent.action.START").setPackage("org.torproject.android").putExtra("org.torproject.android.intent.extra.PACKAGE_NAME", act.packageName)) }
        vpnDurum = "Bağlanıyor"; vekil?.kapat(); vekil = null; vekilVar = true; dnsBekle = false
        runCatching { ProxyController.getInstance().setProxyOverride(ProxyConfig.Builder().addProxyRule(adres).build(), { ana.post(it) }) { vpnDurum = "Açık"; if (!sekme.ev) yenile() } }.onFailure { vpnDurum = "Açılamadı" }
    }
    fun vpnKapat() { vpnDurum = if (ayar.vpn == 0) "" else "Kapalı"; dnsKur() }

    // ---- Özel DNS: VPN kapalıyken adlar seçilen sunucudan çözülür (VPN açıkken adları VPN çözer) ----
    fun dnsKur() {
        vekil?.kapat(); vekil = null
        val bitti = { dnsBekle = false; if (!sekme.ev) yenile() }
        val a = if (ayar.dnsAcik) ayar.dns.trim() else ""
        if (a.isNotEmpty() && Cozucu.gecerli(a) && WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) runCatching {
            val v = DnsVekil(a); vekil = v; dnsBekle = true; vekilVar = true
            ProxyController.getInstance().setProxyOverride(ProxyConfig.Builder().addProxyRule("http://127.0.0.1:${v.port}").build(), { ana.post(it) }) { bitti() }
        }.onFailure { dnsBekle = false; mesaj("Özel DNS açılamadı") }
        else if (vekilVar) { vekilVar = false; runCatching { ProxyController.getInstance().clearProxyOverride({ ana.post(it) }) { bitti() } } }
        else dnsBekle = false
    }
    fun dnsAyar(f: (Ayar) -> Ayar) { ayarla(f); if (vpnDurum != "Açık" && vpnDurum != "Bağlanıyor") dnsKur() }
    /** Yazılan DNS çalışıyor mu; sonucu ana iş parçacığında verir. */
    fun dnsDene(a: String, son: (String) -> Unit) = thread {
        val t = System.currentTimeMillis()
        val r = if (!Cozucu.gecerli(a.trim())) "Adres yanlış yazılmış" else runCatching { Cozucu(a).coz("www.google.com"); "Çalışıyor (${System.currentTimeMillis() - t} ms)" }.getOrElse { "Yanıt vermedi. Adresi kontrol et." }
        ana.post { son(r) }
    }.let { }

    fun cikis() { CookieManager.getInstance().flush(); kaydet() }
    fun yikil() { vekil?.kapat(); sekmeler.forEach { yokEt(it, false) }; gizliyiSil() }
}
