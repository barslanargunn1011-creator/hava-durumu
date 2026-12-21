package com.barslan.galeri

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Yerler (iOS Fotoğraflar'daki gibi): fotoğrafların çekildiği konumlar haritada küçük resimlerle gösterilir.
 * Konum fotoğrafın içindeki EXIF bilgisinden okunur; sonuçlar telefonda saklanır, her açılışta yalnızca yeni fotoğraflar taranır.
 */
object Places {
    /** id -> (enlem, boylam); konumu olmayanlar da (NaN) kaydedilir ki tekrar taranmasın. */
    private var cache: MutableMap<Long, Pair<Double, Double>>? = null
    var selection by mutableStateOf<Set<Long>>(emptySet())
    var selectionTitle by mutableStateOf("Yerler")
    var version by mutableIntStateOf(0)

    private fun file(c: Context) = File(c.filesDir, "places.json")

    private fun load(c: Context): MutableMap<Long, Pair<Double, Double>> = cache ?: runCatching {
        val o = JSONObject(file(c).readText())
        o.keys().asSequence().associate { k -> val a = o.getJSONArray(k); k.toLong() to (a.optDouble(0) to a.optDouble(1)) }.toMutableMap()
    }.getOrDefault(mutableMapOf()).also { cache = it }

    private fun save(c: Context) {
        val o = JSONObject()
        load(c).forEach { (k, v) -> o.put(k.toString(), JSONArray().put(if (v.first.isNaN()) JSONObject.NULL else v.first).put(if (v.second.isNaN()) JSONObject.NULL else v.second)) }
        runCatching { file(c).writeText(o.toString()) }
    }

    /** Konumlu fotoğraflar (gizli albüm ve çöp hariç). */
    fun located(c: Context, media: List<Media>): List<Pair<Media, Pair<Double, Double>>> {
        val m = load(c)
        return media.filter { !it.video && !it.trashed && !Vault.hides(it) }.mapNotNull { x ->
            m[x.id]?.takeIf { !it.first.isNaN() }?.let { x to it }
        }
    }

    fun pending(c: Context, media: List<Media>) = load(c).let { m -> media.count { !it.video && it.id !in m } }

    /** Yeni fotoğrafların konumunu okur. [progress] taranan sayıyı verir. */
    suspend fun scan(c: Context, media: List<Media>, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val m = load(c)
        val todo = media.filter { !it.video && it.id !in m }
        todo.forEachIndexed { i, x ->
            val ll = runCatching {
                val uri = runCatching { MediaStore.setRequireOriginal(x.uri) }.getOrDefault(x.uri)
                c.contentResolver.openInputStream(uri)?.use { s ->
                    val e = ExifInterface(s)
                    val out = FloatArray(2)
                    if (e.getLatLong(out) && !(out[0] == 0f && out[1] == 0f)) out[0].toDouble() to out[1].toDouble() else null
                }
            }.getOrNull()
            m[x.id] = ll ?: (Double.NaN to Double.NaN)
            if (i % 50 == 49) { save(c); withContext(Dispatchers.Main) { progress(i + 1) } }
        }
        save(c)
        withContext(Dispatchers.Main) { version++ }
    }

    fun placeName(c: Context, lat: Double, lng: Double): String? = runCatching {
        @Suppress("DEPRECATION")
        android.location.Geocoder(c, java.util.Locale("tr")).getFromLocation(lat, lng, 1)?.firstOrNull()?.let {
            it.subAdminArea ?: it.locality ?: it.adminArea ?: it.countryName
        }
    }.getOrNull()
}

/** Harita ekranı: Leaflet + CARTO harita karoları, fotoğraflar yakınlığa göre gruplanır. */
@Composable
fun PlacesMap(media: List<Media>, onBack: () -> Unit, onOpen: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    var scanned by remember { mutableIntStateOf(0) }
    val pending = remember(media, Places.version) { Places.pending(context, media) }
    // İzin yokken taranırsa konumlar boş okunur ve kaydedilir; bu yüzden izin gelene kadar taranmaz
    val allowed = android.os.Build.VERSION.SDK_INT < 29 ||
        context.checkSelfPermission(android.Manifest.permission.ACCESS_MEDIA_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    LaunchedEffect(media, allowed, Places.version) { if (allowed && pending > 0) Places.scan(context, media) { scanned = it } }
    val points = remember(media, Places.version) { Places.located(context, media) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val json = remember(points) {
            JSONArray().apply { points.forEach { (m, ll) -> put(JSONArray().put(m.id).put(ll.first).put(ll.second)) } }.toString()
        }
        AndroidView(factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                addJavascriptInterface(object {
                    @JavascriptInterface fun thumb(id: String): String {
                        val m = media.firstOrNull { it.id.toString() == id } ?: return ""
                        val b = thumbnail(ctx, m.uri) ?: return ""
                        val s = Bitmap.createScaledBitmap(b, 140, (140f * b.height / b.width).toInt().coerceAtLeast(1), true)
                        val o = ByteArrayOutputStream(); s.compress(Bitmap.CompressFormat.JPEG, 72, o)
                        return "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
                    }
                    @JavascriptInterface fun open(ids: String, lat: Double, lng: Double) {
                        val set = ids.split(',').mapNotNull { it.toLongOrNull() }.toSet()
                        post {
                            Places.selection = set
                            Places.selectionTitle = "Yerler"
                            onOpen()
                            Thread { Places.placeName(ctx, lat, lng)?.let { n -> post { Places.selectionTitle = n } } }.start()
                        }
                    }
                }, "Android")
                loadDataWithBaseURL("https://galeri.local/", MAP_HTML, "text/html", "utf-8", null)
                tag = ""
            }
        }, update = { w ->
            if (w.tag != json) { w.tag = json; w.evaluateJavascript("window.setPoints && setPoints($json)", null)
                // Sayfa henüz yüklenmediyse yüklenince çağrılır
                w.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) { view.evaluateJavascript("setPoints($json)", null) }
                }
            }
        }, modifier = Modifier.fillMaxSize())

        Row(Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xCC1C1C22)).clickable(onClick = onBack)
                .padding(horizontal = 16.dp, vertical = 6.dp), color = Color.White, fontSize = 24.sp)
            Column(Modifier.padding(start = 10.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xCC1C1C22)).padding(horizontal = 14.dp, vertical = 6.dp)) {
                Text("Yerler", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(if (!allowed) "Fotoğraf konumu izni gerekli" else if (pending > 0) "Konumlar okunuyor… $scanned / $pending" else "${points.size} fotoğraf",
                    color = Color(0xFFB0B0B8), fontSize = 12.sp)
            }
        }
    }
}

private const val MAP_HTML = """<!DOCTYPE html><html><head>
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
html,body,#map{margin:0;height:100%;background:#e8e4dc}
.ph{width:58px;height:58px;border-radius:12px;border:3px solid #fff;box-shadow:0 3px 10px rgba(0,0,0,.35);background:#ccc center/cover;position:relative}
.ph:after{content:'';position:absolute;left:50%;bottom:-9px;margin-left:-7px;border:7px solid transparent;border-top-color:#fff;border-bottom:0}
.n{position:absolute;top:-8px;right:-8px;background:#0a84ff;color:#fff;font:600 12px -apple-system,Roboto,sans-serif;min-width:22px;height:22px;line-height:22px;border-radius:11px;text-align:center;padding:0 5px;box-sizing:border-box;border:2px solid #fff}
.leaflet-control-attribution{font-size:9px}
</style></head><body><div id="map"></div><script>
var map=L.map('map',{zoomControl:false,attributionControl:true}).setView([39,35],5);
L.tileLayer('https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png',{maxZoom:19,subdomains:'abcd',
 attribution:'&copy; OpenStreetMap &copy; CARTO'}).addTo(map);
var pts=[],layer=L.layerGroup().addTo(map),thumbs={},fitted=false;
function th(id){if(!(id in thumbs)){thumbs[id]=Android.thumb(String(id));}return thumbs[id];}
function draw(){
 layer.clearLayers();var cell=72,groups={};
 pts.forEach(function(p){var q=map.project([p[1],p[2]],map.getZoom());var k=Math.floor(q.x/cell)+':'+Math.floor(q.y/cell);
  (groups[k]=groups[k]||[]).push(p);});
 Object.keys(groups).forEach(function(k){var g=groups[k];var lat=0,lng=0;g.forEach(function(p){lat+=p[1];lng+=p[2];});lat/=g.length;lng/=g.length;
  var html='<div class="ph" style="background-image:url('+th(g[0][0])+')">'+(g.length>1?'<div class="n">'+g.length+'</div>':'')+'</div>';
  var m=L.marker([lat,lng],{icon:L.divIcon({html:html,className:'',iconSize:[58,58],iconAnchor:[29,67]})});
  m.on('click',function(){Android.open(g.map(function(p){return p[0];}).join(','),lat,lng);});
  layer.addLayer(m);});
}
function setPoints(a){pts=a||[];if(!fitted&&pts.length){fitted=true;
 var b=L.latLngBounds(pts.map(function(p){return [p[1],p[2]];}));map.fitBounds(b,{padding:[60,60],maxZoom:12});}draw();}
map.on('zoomend moveend',draw);
</script></body></html>"""
