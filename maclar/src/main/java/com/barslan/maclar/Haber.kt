package com.barslan.maclar

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.*
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Spor basınının herkese açık haber akışları. Yalnızca başlık, özet ve resim adresi okunur; haberin kendisi kendi sitesinden açılır. */
class HaberKaynak(val ad: String, val url: String, val dil: String)
val HABER_KAYNAK = listOf(
    HaberKaynak("A Spor", "https://www.aspor.com.tr/rss/futbol.xml", "tr"), HaberKaynak("NTV Spor", "https://www.ntvspor.net/rss/anasayfa", "tr"), HaberKaynak("Anadolu Ajansı", "https://www.aa.com.tr/tr/rss/default?cat=spor", "tr"),
    HaberKaynak("TRT Haber", "https://www.trthaber.com/spor_articles.rss", "tr"), HaberKaynak("Habertürk", "https://www.haberturk.com/rss/spor.xml", "tr"), HaberKaynak("Fotomaç", "https://www.fotomac.com.tr/rss/son24saat.xml", "tr"),
    HaberKaynak("BBC Sport", "https://feeds.bbci.co.uk/sport/football/rss.xml", "en"), HaberKaynak("Sky Sports", "https://www.skysports.com/rss/11095", "en"), HaberKaynak("The Guardian", "https://www.theguardian.com/football/rss", "en"),
    HaberKaynak("Marca", "https://e00-marca.uecdn.es/rss/portada.xml", "es"), HaberKaynak("Mundo Deportivo", "https://www.mundodeportivo.com/rss/futbol", "es"),
    HaberKaynak("Tuttosport", "https://www.tuttosport.com/rss/calcio", "it"), HaberKaynak("Corriere dello Sport", "https://www.corrieredellosport.it/rss/calcio", "it"),
    HaberKaynak("RMC Sport", "https://rmcsport.bfmtv.com/rss/football/", "fr"), HaberKaynak("Kicker", "https://newsfeed.kicker.de/news/fussball", "de"))
val DIL_AD = mapOf("en" to "İngilizce", "es" to "İspanyolca", "it" to "İtalyanca", "fr" to "Fransızca", "de" to "Almanca")

data class Haber(val baslik: String, val ozet: String, val resim: String, val url: String, val ts: Long, val kaynak: String, val dil: String)

private suspend fun <T> Task<T>.bekle(): T = suspendCancellableCoroutine { k -> addOnSuccessListener { if (k.isActive) k.resume(it) }.addOnFailureListener { if (k.isActive) k.resumeWithException(it) }.addOnCanceledListener { k.cancel() } }

/** Telefonda çalışan çeviri; her dilin paketi bir kez iner (yaklaşık 30 MB). */
object Ceviri {
    private val c = HashMap<String, Translator>(); private val hazir = HashSet<String>()
    var inen by mutableStateOf<String?>(null); private set
    /** Wi-Fi beklendiği için henüz inmemiş diller. */
    var bekleyen by mutableStateOf<Set<String>>(emptySet()); private set
    private fun al(d: String) = c.getOrPut(d) { Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(d).setTargetLanguage("tr").build()) }
    suspend fun hazirla(d: String, mobil: Boolean, wifi: Boolean): Boolean { if (d in hazir) return true
        val kos = if (mobil || wifi) DownloadConditions.Builder().build() else { bekleyen = bekleyen + d; DownloadConditions.Builder().requireWifi().build() }
        // Paket telefonda varsa Wi-Fi olmadan da hemen döner; yoksa ağ yüzünden sonsuza dek beklemesin
        return try { inen = d; withTimeout(if (mobil || wifi) 180_000 else 4_000) { al(d).downloadModelIfNeeded(kos).bekle() }; hazir += d; bekleyen = bekleyen - d; true } catch (e: TimeoutCancellationException) { false } catch (e: CancellationException) { throw e } catch (e: Exception) { false } finally { inen = null } }
    suspend fun cevir(d: String, s: String): String = if (s.isBlank()) s else al(d).translate(s).bekle()
}

object Haberler {
    var liste by mutableStateOf<List<Haber>?>(null); private set
    var hata by mutableStateOf(false); private set
    private var zaman = 0L; private val kilit = kotlinx.coroutines.sync.Mutex()

    private val PARCA = Regex("<(item|entry)[ >].*?</\\1>", RegexOption.DOT_MATCHES_ALL)
    private fun etiket(s: String, ad: String): String = Regex("<$ad(?: [^>]*)?>(.*?)</$ad>", RegexOption.DOT_MATCHES_ALL).find(s)?.groupValues?.get(1)?.trim().orEmpty().replace("<![CDATA[", "").replace("]]>", "").trim()
    @Suppress("DEPRECATION") private fun duz(s: String): String { var x = s; repeat(2) { x = android.text.Html.fromHtml(x.replace(Regex("<(script|style).*?</\\1>", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("<img[^>]*>"), ""), 0).toString() }; return x.replace(Regex("[\\s\\uFFFC]+"), " ").trim() }
    private fun tarih(s: String): Long { if (s.isEmpty()) return 0
        for (b in listOf("EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss z", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")) runCatching { return SimpleDateFormat(b, Locale.US).parse(s)!!.time }; return 0 }
    fun coz(x: String, k: HaberKaynak): List<Haber> { val simdi = System.currentTimeMillis()
        return PARCA.findAll(x).mapNotNull { m -> val s = m.value; val govde = etiket(s, "description").ifEmpty { etiket(s, "summary") }
            val url = etiket(s, "link").ifEmpty { Regex("<link[^>]*href=\"([^\"]+)\"").find(s)?.groupValues?.get(1).orEmpty() }.replace("&amp;", "&"); val b = duz(etiket(s, "title"))
            // Son iki alan: resim adresi akıştan akışa başka etikettedir
            val r = (Regex("<media:content[^>]*url=\"([^\"]+)\"").findAll(s).lastOrNull() ?: Regex("<media:thumbnail[^>]*url=\"([^\"]+)\"").findAll(s).lastOrNull() ?: Regex("<enclosure[^>]*url=\"([^\"]+)\"").find(s) ?: Regex("<img[^>]*src=\"([^\"]+)\"").find(s))?.groupValues?.get(1) ?: etiket(s, "image").takeIf { it.startsWith("http") } ?: Regex("&lt;img[^&]*src=(?:\"|&quot;)(.+?)(?:\"|&quot;)").find(s)?.groupValues?.get(1)
            val t = tarih(etiket(s, "pubDate").ifEmpty { etiket(s, "published").ifEmpty { etiket(s, "updated") } }).let { if (it > simdi) simdi - 60_000 else it }
            if (b.isEmpty() || !url.startsWith("https://") || t < simdi - 3 * 86_400_000L) null else Haber(b, duz(govde).take(260), r.orEmpty().replace("&amp;", "&"), url, t, k.ad, k.dil) }.take(20).toList() }

    private val kap = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** Sayfa kapansa da sürer; yoksa sekme değişince çeviri yarıda kalır. */
    fun iste(zorla: Boolean = false, mobil: Boolean = false) { kap.launch { yenile(zorla, mobil) } }
    private suspend fun yenile(zorla: Boolean, mobil: Boolean) = kilit.withLock2 {
        if (!zorla && liste != null && System.currentTimeMillis() - zaman < 10 * 60_000L) return@withLock2
        hata = false
        val ham = coroutineScope { HABER_KAYNAK.map { k -> async(Dispatchers.IO) { runCatching { coz(Depo.uzakMetin(k.url), k) }.getOrDefault(emptyList()) } }.awaitAll() }.flatten()
        if (ham.isEmpty()) { hata = liste == null; return@withLock2 }
        val tr = ham.filter { it.dil == "tr" }; val eski = liste.orEmpty().associateBy { it.url }
        // Türkçe haberler beklemeden görünür, çevrilenler geldikçe eklenir
        var top = tr + ham.filter { it.dil != "tr" }.mapNotNull { eski[it.url] }; liste = sirala(top); zaman = System.currentTimeMillis()
        val wifi = Depo.wifi()
        for ((d, l) in ham.filter { it.dil != "tr" && it.url !in eski }.groupBy { it.dil }) {
            if (!Ceviri.hazirla(d, mobil, wifi)) continue
            val y = l.sortedByDescending { it.ts }.take(24).mapNotNull { h -> try { Depo.ceviriOku(h.url)?.let { h.copy(baslik = it.first, ozet = it.second) } ?: h.copy(baslik = Ceviri.cevir(d, h.baslik), ozet = Ceviri.cevir(d, h.ozet)).also { Depo.ceviriYaz(h.url, it.baslik, it.ozet) } } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
            top = top + y; liste = sirala(top)
        }
    }
    private suspend fun kotlinx.coroutines.sync.Mutex.withLock2(f: suspend () -> Unit) { lock(); try { f() } finally { unlock() } }
    /** Yeniden eskiye; aynı sitenin arka arkaya gelen haberleri biraz geriye kayar ki liste tek kaynağa dönmesin. */
    private fun sirala(l: List<Haber>) = l.distinctBy { it.url }.groupBy { it.kaynak }.flatMap { (_, x) -> x.sortedByDescending { it.ts }.mapIndexed { i, h -> h to h.ts - i * 20 * 60_000L } }.sortedByDescending { it.second }.map { it.first }
}

fun once(ts: Long, simdi: Long): String { val d = ((simdi - ts) / 60_000).coerceAtLeast(0); return if (d < 1) "şimdi" else if (d < 60) "$d dk" else if (d < 1440) "${d / 60} sa" else "${d / 1440} gün" }
private val TRANSFER_SOZ = Regex("transfer|imza|bonservis|kiral|sözleşme|teklif|ayrıl|kadrosuna kat", RegexOption.IGNORE_CASE)

@Composable
fun HaberlerEkrani() {
    val r = R_; val simdi = simdiki(); var tur by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { Haberler.iste() }
    val hepsi = Haberler.liste; val l = remember(hepsi, tur) { hepsi.orEmpty().filter { when (tur) { 1 -> it.dil == "tr"; 2 -> it.dil != "tr"; 3 -> TRANSFER_SOZ.containsMatchIn(it.baslik); else -> true } } }
    Column(Modifier.fillMaxSize()) {
        Sekmeler(listOf("Hepsi", "Türkiye", "Avrupa", "Transfer"), tur, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { tur = it }
        if (hepsi == null) { if (Haberler.hata) Bos("Haberler alınamadı. İnternetini kontrol et.", dugme = "Tekrar dene") { Haberler.iste(true) } else Bekle(); return@Column }
        // Çevrilenler üste eklenince liste başta kalsın
        val kay = androidx.compose.foundation.lazy.rememberLazyListState(); LaunchedEffect(l.firstOrNull()?.url, tur) { withFrameNanos { }; if (kay.firstVisibleItemIndex < 8) kay.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxSize(), kay, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 130.dp)) {
            val inen = Ceviri.inen; val bek = Ceviri.bekleyen
            if (tur != 1 && inen != null) item { Yazi("${DIL_AD[inen]} çevirisi hazırlanıyor…", Modifier.padding(6.dp, 6.dp), r.soluk, 13.sp) }
            else if (tur != 1 && bek.isNotEmpty()) item { Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).kart(r).padding(16.dp)) { Yazi("Avrupa basını Türkçe gelsin diye çeviri paketleri bir kez iner: ${bek.joinToString { DIL_AD[it].orEmpty() }}. Dil başına yaklaşık 30 MB.", renk = r.soluk, boy = 14.sp, satir = 5)
                Yazi("Şimdi indir", Modifier.padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(r.vurgu).clickable { Haberler.iste(true, true) }.padding(16.dp, 10.dp), r.vurguUstu, 14.sp, FontWeight.SemiBold) } }
            if (l.isEmpty()) item { Bos(if (tur == 2) "Avrupa haberleri çeviri hazır olunca burada görünür." else "Haber yok.") }
            itemsIndexed(l, key = { _, h -> h.url }) { i, h -> if (i == 0 || (i % 9 == 0 && h.resim.isNotEmpty())) Manset(h, simdi) else HaberSatiri(h, simdi) }
        }
    }
}

/** Haber sitelerinin kendi simgeleri (assets/site); olmayanlarınki sayfa açılınca tarayıcıdan gelir. */
private val SIMGELI = listOf("A Spor", "NTV Spor", "Anadolu Ajansı", "TRT Haber", "Habertürk", "Fotomaç", "BBC Sport", "Sky Sports", "", "Marca", "Mundo Deportivo", "Tuttosport", "Corriere dello Sport", "RMC Sport")
private val siteSimge = mutableStateMapOf<String, android.graphics.Bitmap>()
@Composable
fun SiteSimgesi(kaynak: String, boy: androidx.compose.ui.unit.Dp, yedek: @Composable () -> Unit = {}) { val i = SIMGELI.indexOf(kaynak); val m = Modifier.size(boy).clip(RoundedCornerShape(boy * .26f)); val b = siteSimge[kaynak]
    if (i >= 0) AsyncImage("file:///android_asset/site/%02d.png".format(Locale.US, i), kaynak, m) else if (b != null) androidx.compose.foundation.Image(b.asImageBitmap(), kaynak, m.background(Color.White), contentScale = ContentScale.Fit) else yedek() }

@Composable
private fun kaynakYazi(h: Haber, simdi: Long) = h.kaynak + (if (h.dil != "tr") " (çeviri)" else "") + " · " + once(h.ts, simdi)

@Composable
private fun Manset(h: Haber, simdi: Long) = Box(Modifier.padding(bottom = 10.dp).fillMaxWidth().height(212.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF232C36)).clickable { Yol.git(Sayfa.HaberS(h)) }) {
    if (h.resim.isNotEmpty()) AsyncImage(h.resim, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))).padding(start = 16.dp, end = 16.dp, top = 44.dp, bottom = 14.dp)) { Yazi(h.baslik, renk = Color.White, boy = 19.sp, kalin = FontWeight.ExtraBold, satir = 3); Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { SiteSimgesi(h.kaynak, 20.dp); Yazi(kaynakYazi(h, simdi), Modifier.padding(start = 7.dp), Color(0xD9FFFFFF), 12.5.sp) } }
}

@Composable
private fun HaberSatiri(h: Haber, simdi: Long) { val r = R_
    Row(Modifier.padding(bottom = 8.dp).fillMaxWidth().kart(r, 20.dp).clickable { Yol.git(Sayfa.HaberS(h)) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (h.resim.isNotEmpty()) { AsyncImage(h.resim, null, Modifier.size(104.dp, 76.dp).clip(RoundedCornerShape(14.dp)).background(r.kart2), contentScale = ContentScale.Crop); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) { Yazi(h.baslik, kalin = FontWeight.SemiBold, satir = 3); Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) { SiteSimgesi(h.kaynak, 18.dp); Yazi(kaynakYazi(h, simdi), Modifier.padding(start = 6.dp), r.soluk, 12.sp) } } } }

/** Maçlar sayfasının üstündeki kapatılabilir haber. */
@Composable
fun HaberKarti(h: Haber, kapat: () -> Unit) { val r = R_
    Row(Modifier.fillMaxWidth().kart(r, 22.dp).clickable { Yol.git(Sayfa.HaberS(h)) }.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        if (h.resim.isNotEmpty()) AsyncImage(h.resim, null, Modifier.width(122.dp).height(92.dp).background(r.kart2), contentScale = ContentScale.Crop)
        Yazi(h.baslik, Modifier.weight(1f).padding(start = 12.dp, top = 10.dp, bottom = 10.dp), kalin = FontWeight.Bold, satir = 3); KapatDugme(kapat) } }

@Composable
fun KapatDugme(bas: () -> Unit) = Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = bas), contentAlignment = Alignment.Center) { Ikon(Ik.KAPAT, R_.soluk, 16.dp) }

/** Haber Tabela'nın içinde açılır; yabancı sayfanın yazıları Türkçeye çevrilir. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HaberEkrani(h: Haber, geri: () -> Unit) {
    val r = R_; val kap = rememberCoroutineScope(); var yukleniyor by remember { mutableStateOf(true) }; var web by remember { mutableStateOf<WebView?>(null) }; var asil by remember { mutableStateOf(false) }; var is_ by remember { mutableStateOf<Job?>(null) }; val c = androidx.compose.ui.platform.LocalContext.current
    UstCubuk(h.kaynak, geri, { SiteSimgesi(h.kaynak, 58.dp) { SeritSimge(Ik.HABER) } }, ara = false) { Dugme(Ik.KURE) { runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(h.url))) } } }
    androidx.activity.compose.BackHandler { val w = web; if (w != null && w.canGoBack()) w.goBack() else geri() }
    val hafiza = remember { HashMap<String, String>() }
    // Site yazıyı sonradan yeniden çizebilir ya da geç getirebilir; bu yüzden birkaç kez bakılır, çevrilen cümle hafızadan gelir
    fun cevir(w: WebView) { if (is_?.isActive == true) return; is_ = kap.launch {
        val cev = h.dil != "tr" && !asil && Ceviri.hazirla(h.dil, true, true)
        for (t in listOf(0L, 700L, 1500L, 2500L, 4000L, 6000L, 9000L)) { delay(t); w.evaluateJavascript(REKLAM_KUTU, null); if (!cev) continue
            val s = suspendCancellableCoroutine<String> { k -> w.evaluateJavascript(TOPLA) { if (k.isActive) k.resume(it ?: "") } }
            val a = runCatching { JSONArray(org.json.JSONTokener(s).nextValue() as String) }.getOrNull() ?: continue
            for (i in 0 until a.length()) { val o = a.getJSONArray(i); val m = o.getString(1); val y = hafiza[m] ?: try { Ceviri.cevir(h.dil, m).also { hafiza[m] = it } } catch (e: CancellationException) { throw e } catch (e: Exception) { continue }
                w.evaluateJavascript("(()=>{const e=(window.__tb||[])[${o.getInt(0)}];if(e){e.textContent=${org.json.JSONObject.quote(y)};e.__y=(e.innerText||'').trim()}})()", null) } } } }
    Column(Modifier.fillMaxSize().padding(top = 6.dp)) {
        if (h.dil != "tr") Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Yazi(if (Ceviri.inen != null) "${DIL_AD[h.dil]} çevirisi iniyor…" else if (asil) "Haberin aslı" else "${DIL_AD[h.dil]} dilinden çevrildi", Modifier.weight(1f), r.soluk, 13.sp); Yazi(if (asil) "Türkçesi" else "Aslını göster", Modifier.clip(RoundedCornerShape(12.dp)).clickable { asil = !asil; is_?.cancel(); web?.reload() }.padding(8.dp, 5.dp), r.vurgu, 13.sp, FontWeight.SemiBold) }
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Color.White)) {
            AndroidView({ x -> WebView(x).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.allowFileAccess = false; settings.setSupportMultipleWindows(false)
                webChromeClient = object : android.webkit.WebChromeClient() { override fun onReceivedIcon(v: WebView, i: android.graphics.Bitmap?) { if (i != null && i.width >= (siteSimge[h.kaynak]?.width ?: 32)) siteSimge[h.kaynak] = i } }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, q: WebResourceRequest) = q.url.scheme != "https" // uygulama açtıran ve güvensiz bağlantılar çalışmaz
                    override fun shouldInterceptRequest(v: WebView, q: WebResourceRequest): android.webkit.WebResourceResponse? { val k = q.url.host.orEmpty(); return if (!q.isForMainFrame && REKLAM.any { k == it || k.endsWith(".$it") }) android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0))) else null }
                    override fun onPageCommitVisible(v: WebView, u: String) { yukleniyor = false; is_?.cancel(); cevir(v) }
                    override fun onPageFinished(v: WebView, u: String) { yukleniyor = false; cevir(v) }
                }; loadUrl(h.url); web = this } }, Modifier.fillMaxSize(), onRelease = { it.stopLoading(); it.destroy() })
            if (yukleniyor) Box(Modifier.fillMaxSize().background(r.zemin)) { Bekle() }
        }
    }
}
/** Haber sayfasında açılmayan reklam ağları. */
private val REKLAM = setOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagservices.com", "adservice.google.com", "amazon-adsystem.com", "criteo.com", "criteo.net", "taboola.com", "outbrain.com", "teads.tv", "adnxs.com", "rubiconproject.com", "pubmatic.com", "openx.net", "casalemedia.com", "smartadserver.com", "admatic.com.tr", "virgul.com", "adform.net", "seedtag.com", "3lift.com", "sharethrough.com", "gemius.pl", "scorecardresearch.com", "imasdk.googleapis.com", "vidoomy.com", "mgid.com", "yieldlove.com", "ayads.co", "sascdn.com", "id5-sync.com", "33across.com", "moatads.com", "adsafeprotected.com", "onetag-sys.com", "richaudience.com", "missena.io", "connatix.com", "primis.tech")
/** Sayfadaki henüz çevrilmemiş paragraf ve başlıkları sırayla verir. */
private const val TOPLA = "(()=>{const b=window.__tb=[];const o=[];const uz=e=>(e.innerText||'').length;const a=[...document.querySelectorAll('article,main,[role=main]')].sort((x,y)=>uz(y)-uz(x))[0]||document.body;const h=[...document.querySelectorAll('h1')];const q='h1,h2,h3,h4,p,figcaption,li,blockquote';[...new Set([...h,...a.querySelectorAll(q),...document.body.querySelectorAll(q)])].forEach(e=>{if(o.length>160)return;if(e.tagName!=='H1'&&e.closest('nav,header,footer,[role=navigation],[role=banner],[role=dialog],[class*=skip i],[class*=consent i]'))return;if(e.tagName==='LI'&&(e.innerText||'').trim().length<40)return;const t=(e.innerText||'').trim();if(t.length<3||t===e.__y||e.querySelector('p,h1,h2,h3,h4,li,img,video,iframe,button,input,svg'))return;while(e.children.length===1&&(e.children[0].innerText||'').trim()===t)e=e.children[0];if(t===e.__y)return;b.push(e);o.push([b.length-1,t.slice(0,1800)])});return JSON.stringify(o)})()"
/** Reklamı engellenince boş kalan kutuları kapatır; içinde yazı olan bölüme dokunmaz. */
private const val REKLAM_KUTU = "(()=>{const ad=/(^|[-_ ])(ad|ads|adv|advert|advertisement|advertorial|adslot|ad-slot|adunit|reklam|dfp|gpt|pub|publicite|publicidad|pubblicita|anzeige)([-_ ]|[0-9]|$)/i,yz=/^(reklam|advertisement|publicit\u00e9|publicidad|pubblicit\u00e0|anzeige|werbung)?$/i;document.querySelectorAll('div,aside,section,ins,span').forEach(e=>{const t=(e.innerText||'').trim();if(t.length>24||e.querySelector('h1,h2,article,video,input'))return;const k=(e.id||'')+' '+(typeof e.className==='string'?e.className:'');const im=e.querySelector('img');if((ad.test(k)&&yz.test(t)&&!im)||(t&&yz.test(t)&&!im&&e.offsetHeight>60)){e.style.setProperty('display','none','important');let p=e.parentElement;while(p&&p!==document.body&&!(p.innerText||'').trim()&&!p.querySelector('img,video,input,svg,canvas,h1,article')&&![...p.querySelectorAll('iframe')].some(f=>/youtube|player|video|twitter|instagram/i.test(f.src))){p.style.setProperty('display','none','important');p=p.parentElement}}})})()"
