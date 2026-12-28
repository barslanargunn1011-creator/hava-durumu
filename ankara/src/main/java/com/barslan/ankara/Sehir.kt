package com.barslan.ankara

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * Gerçekçi 3B şehir: binalar, yollar, ağaçlar, gölgeler ve yolda akan otobüsler. Çizen motor assets/sehir içinde (WebGL2),
 * harita verisi OpenFreeMap'ten gelir. Telefon kaldıramazsa [bozuk] olur ve harita eski haliyle açılır.
 */
object Sehir {
    var bozuk by mutableStateOf(false)

    fun sayfa(c: Context, koyu: Boolean): String {
        fun oku(ad: String) = c.assets.open("sehir/$ad").use { it.readBytes().toString(Charsets.UTF_8) }
        return oku("index.html").replace("/*SINIF*/", if (koyu) "koyu" else "").replace("/*ISCI*/", oku("isci.js")).replace("/*AYAR*/{}", "{\"koyu\":$koyu}")
            .replace("/*DOKULAR*/", oku("dokular.js")).replace("/*MOTOR*/", oku("motor.js"))
    }
}

private fun hex6(c: Color) = String.format("#%06X", c.toArgb() and 0xFFFFFF)
private fun Nokta.json() = JSONObject().put("lat", lat).put("lng", lng)
private fun <T> List<T>.dizi(f: (T) -> Any) = JSONArray().also { a -> forEach { a.put(f(it)) } }

/** Motorun haber verdikleri; çağrılar arka plan ipliğinde gelir, ekrana ana iplikten geçer. */
private class SehirKopru(val olay: (String, List<Any>) -> Unit) {
    private val el = Handler(Looper.getMainLooper())
    private fun ver(ad: String, vararg a: Any) { el.post { olay(ad, a.toList()) } }
    @JavascriptInterface fun acildi() = ver("acildi")
    @JavascriptInterface fun hazir() = ver("hazir")
    @JavascriptInterface fun hata(ne: String) = ver("hata", ne)
    @JavascriptInterface fun durdu(lat: Double, lng: Double, zum: Double) = ver("durdu", lat, lng, zum)
    @JavascriptInterface fun durak(i: Int) = ver("durak", i)
    @JavascriptInterface fun arac(id: String) = Unit
    @JavascriptInterface fun takip(id: String) = Unit
    @JavascriptInterface fun uzun(lat: Double, lng: Double) = Unit
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
/** [duz]: düz haritaya geç; true ise kullanıcı istedi, seçim hatırlanır. */
fun SehirHarita(modifier: Modifier, isaretler: List<Isaret>, cizgiler: List<Cizgi>, sigdir: List<Nokta>, araclar: List<Arac>, ben: Nokta?, altBosluk: Dp,
                bana: (() -> Unit)?, durdu: ((Nokta, Double) -> Unit)?, duz: (Boolean) -> Unit) {
    val p = LocalPal.current
    // Tema değişince şehir gece/gündüz olarak yeniden kurulur
    key(p.dark) {
        val c = LocalContext.current
        val isaretS by rememberUpdatedState(isaretler); val durduS by rememberUpdatedState(durdu); val duzS by rememberUpdatedState(duz)
        var acik by remember { mutableStateOf(false) }; var hazir by remember { mutableStateOf(false) }
        val web = remember {
            WebView(c).apply {
                // Şart: varsayılan (içeriğe göre) yükseklikte WebView sayfayı 0 yükseklikte dizer, şehir görünmez
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(if (p.dark) 0xFF131620.toInt() else 0xFFECEDEF.toInt())
                isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false; overScrollMode = WebView.OVER_SCROLL_NEVER; isHapticFeedbackEnabled = false
                setOnLongClickListener { true }
                settings.apply { javaScriptEnabled = true; allowFileAccess = false; allowContentAccess = false; textZoom = 100 }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = true
                    override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { Sehir.bozuk = true; duzS(false); return true }
                }
                addJavascriptInterface(SehirKopru { ad, a ->
                    when (ad) {
                        "acildi" -> acik = true
                        "hazir" -> hazir = true
                        "hata" -> { Toast.makeText(c, "3B şehir açılamadı: ${a[0]}", Toast.LENGTH_LONG).show(); if (a[0] != "harita verisi") Sehir.bozuk = true; duzS(false) }
                        "durdu" -> durduS?.invoke(Nokta(a[0] as Double, a[1] as Double), a[2] as Double)
                        "durak" -> isaretS.getOrNull(a[0] as Int)?.tikla?.invoke()
                    }
                }, "Kopru")
                // Karolarla aynı kök adres: harita verisi doğrudan okunabilsin
                loadDataWithBaseURL("https://tiles.openfreemap.org/", Sehir.sayfa(c, p.dark), "text/html", "utf-8", null)
            }
        }
        val sahip = LocalLifecycleOwner.current
        DisposableEffect(sahip) {
            val g = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) web.onResume() else if (e == Lifecycle.Event.ON_PAUSE) web.onPause() }
            sahip.lifecycle.addObserver(g)
            onDispose { sahip.lifecycle.removeObserver(g); web.removeJavascriptInterface("Kopru"); web.stopLoading(); web.destroy() }
        }
        fun ver(j: JSONObject) = web.evaluateJavascript("Sehir.ver($j)", null)
        // Tek nokta: oraya bak. Yolun tamamı: başından başla, ilk otobüs görününce onu izle
        LaunchedEffect(acik, sigdir, sigdir.isEmpty() && ben == null) {
            // Yer henüz belli değilse beklenir; yanlış semtin durakları sorulmasın
            if (!acik || (sigdir.isEmpty() && ben == null)) return@LaunchedEffect
            val h = (if (sigdir.distinct().size > 1) araclar.firstOrNull()?.nokta else null) ?: sigdir.firstOrNull() ?: ben!!
            ver(JSONObject().put("bak", h.json()).put("oto", sigdir.distinct().size > 1).put("alt", altBosluk.value.toDouble()))
        }
        LaunchedEffect(acik, altBosluk) { if (acik) ver(JSONObject().put("alt", altBosluk.value.toDouble())) }
        LaunchedEffect(acik, sigdir.isEmpty(), ben == null, cizgiler) {
            if (acik) ver(JSONObject().put("cizgiler", cizgiler.filter { it.noktalar.size > 1 }.dizi { z ->
                JSONObject().put("renk", hex6(z.renk)).put("k", z.kesikli).put("n", z.noktalar.dizi { n -> JSONArray().put(n.lat).put(n.lng) })
            }))
        }
        LaunchedEffect(acik, sigdir.isEmpty(), ben == null, isaretler) {
            if (acik) ver(JSONObject().put("duraklar", isaretler.withIndex().toList().dizi { (i, x) ->
                val ray = if (x.tur != null) x.tur != Tur.OTOBUS else Tur.entries.any { it != Tur.OTOBUS && it.c == x.renk }
                x.nokta.json().put("i", i).put("ad", x.yazi).put("buyuk", x.buyuk).put("renk", hex6(x.tur?.c ?: x.renk)).put("tur", if (ray) "ray" else if (x.tur == null && x.buyuk) "hedef" else "oto")
            }))
        }
        LaunchedEffect(acik, sigdir.isEmpty(), ben == null, araclar) {
            if (acik) ver(JSONObject().put("buslar", araclar.dizi { a -> a.nokta.json().put("id", a.kimlik).put("yon", a.yon.toDouble()).put("hat", a.hat).put("plaka", a.kimlik).put("bilgi", a.bilgi).put("renk", hex6(a.renk)) }))
        }
        LaunchedEffect(acik, sigdir.isEmpty(), ben == null, ben) { if (acik) ver(JSONObject().put("ben", ben?.let { JSONArray().put(it.lat).put(it.lng) } ?: JSONObject.NULL)) }
        // İnternet çok yavaşsa boş ekranda bekletme
        LaunchedEffect(Unit) { delay(40_000); if (!hazir) { Toast.makeText(c, "3B şehir açılamadı: ${if (acik) "harita verisi gelmedi" else "motor başlamadı"}", Toast.LENGTH_LONG).show(); duzS(false) } }

        Box(modifier.clipToBounds()) {
            AndroidView({ web }, Modifier.matchParentSize())
            AnimatedVisibility(!hazir, Modifier.align(Alignment.Center).padding(bottom = altBosluk), enter = fadeIn(), exit = fadeOut()) {
                Row(Modifier.glass(p, CircleShape).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = p.accent, strokeWidth = 2.dp); Text("Şehir hazırlanıyor", Modifier.padding(start = 10.dp), color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(Modifier.align(Alignment.BottomEnd).padding(bottom = altBosluk).padding(10.dp), horizontalAlignment = Alignment.End) {
                Column(Modifier.glass(p, RoundedCornerShape(24.dp)).background(p.bg.copy(alpha = 0.55f)), horizontalAlignment = Alignment.CenterHorizontally) {
                    val git = bana ?: ben?.let { b -> { ver(JSONObject().put("bak", b.json().put("uz", 170))) } }
                    if (git != null) Box(Modifier.size(46.dp).clickable(onClickLabel = "Konumum", onClick = git), contentAlignment = Alignment.Center) { LineIcon(Line.LOCATION, p.ink, 21.dp) }
                    if (araclar.isNotEmpty()) Box(Modifier.size(46.dp).clickable(onClickLabel = "Otobüsü izle") { web.evaluateJavascript("Sehir.sec(${JSONObject.quote(araclar.first().kimlik)})", null) }, contentAlignment = Alignment.Center) { LineIcon(Line.BUS, p.ink, 21.dp) }
                    Box(Modifier.size(46.dp).clickable(onClickLabel = "Kuzeye çevir") { web.evaluateJavascript("Sehir.kuzey()", null) }, contentAlignment = Alignment.Center) { LineIcon(Line.COMPASS, p.ink, 21.dp) }
                    Box(Modifier.size(46.dp).clickable { duz(true) }, contentAlignment = Alignment.Center) { Text("2B", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
                Text("OpenFreeMap © OpenMapTiles © OpenStreetMap", Modifier.padding(top = 6.dp), color = p.muted, fontSize = 8.sp)
            }
        }
    }
}
