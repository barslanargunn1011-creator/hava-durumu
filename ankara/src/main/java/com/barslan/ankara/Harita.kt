package com.barslan.ankara

import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** [tur] varsa araç simgeli iğne, yoksa düz nokta. [yazi] altında görünür. */
data class Isaret(val nokta: Nokta, val renk: Color, val yazi: String = "", val buyuk: Boolean = false, val tur: Tur? = null, val tikla: (() -> Unit)? = null)
data class Cizgi(val noktalar: List<Nokta>, val renk: Color, val kesikli: Boolean = false)
/** Haritada hareket eden araç; [yon] kuzeyden saat yönünde derece. */
data class Arac(val kimlik: String, val nokta: Nokta, val yon: Float, val hat: String)

private const val BINA = "building-3d"
private const val UC_ZUM = 15.3f
private fun Nokta.p(): Point = Point.fromLngLat(lng, lat)
private fun Nokta.ll() = LatLng(lat, lng)
private fun hex(c: Color) = String.format("#%06X", c.toArgb() and 0xFFFFFF)

/**
 * OpenFreeMap verili 3B vektör harita (MapLibre). [sigdir] değişince görünüm oradaki noktalara ayarlanır.
 * [altBosluk]: üstüne binen panelin yüksekliği; ortalama buna göre kaydırılır.
 */
@Composable
fun Harita(
    modifier: Modifier, isaretler: List<Isaret>, cizgiler: List<Cizgi> = emptyList(), sigdir: List<Nokta> = emptyList(), yakinlik: Double = 16.0,
    araclar: List<Arac> = emptyList(), ben: Nokta? = null, etkilesim: Boolean = true, altBosluk: Dp = 0.dp, bana: (() -> Unit)? = null,
    durdu: ((Nokta, Double) -> Unit)? = null, uzunBas: ((Nokta) -> Unit)? = null
) {
    val c = LocalContext.current; val p = LocalPal.current; val d = LocalDensity.current; val dpi = c.resources.displayMetrics.densityDpi
    val uzun by rememberUpdatedState(uzunBas); val durduS by rememberUpdatedState(durdu); val isaretS by rememberUpdatedState(isaretler)
    var harita by remember { mutableStateOf<MapLibreMap?>(null) }
    var stil by remember { mutableStateOf<Style?>(null) }
    var egik by remember { mutableStateOf(Depo.harita3b) }
    var kare by remember { mutableIntStateOf(0) }
    var canliArac by remember { mutableStateOf<List<Arac>>(emptyList()) }
    val gorunum = remember {
        MapLibre.getInstance(c.applicationContext)
        MapView(c, MapLibreMapOptions.createFromAttributes(c).textureMode(true).camera(CameraPosition.Builder().target(KIZILAY.ll()).zoom(13.0).tilt(if (etkilesim && Depo.harita3b) 52.0 else 0.0).build())).apply {
            onCreate(null)
            getMapAsync { m ->
                m.uiSettings.apply { isLogoEnabled = false; isAttributionEnabled = false; compassGravity = Gravity.TOP or Gravity.START; isCompassEnabled = false; setAllGesturesEnabled(etkilesim) }
                m.setMinZoomPreference(8.0)
                m.addOnMapLongClickListener { n -> uzun?.let { it(Nokta(n.latitude, n.longitude)); true } ?: false }
                m.addOnMapClickListener { n ->
                    val q = m.projection.toScreenLocation(n)
                    // İğnenin gövdesi, ucunun üstünde durur
                    val t = isaretS.filter { it.tikla != null }.map { x -> val e = m.projection.toScreenLocation(x.nokta.ll()); x to hypot(e.x - q.x, (if (x.tur != null) e.y - 18 * d.density else e.y) - q.y) }
                        .filter { it.second < 26 * d.density }.minByOrNull { it.second }?.first
                    t?.tikla?.invoke(); t != null
                }
                m.addOnCameraMoveListener { kare++ }
                m.addOnCameraIdleListener {
                    kare++; val k = m.cameraPosition
                    k.target?.let { t -> durduS?.invoke(Nokta(t.latitude, t.longitude), k.zoom) }
                }
                harita = m
            }
        }
    }
    val sahip = LocalLifecycleOwner.current
    DisposableEffect(sahip) {
        val g = LifecycleEventObserver { _, e ->
            when (e) { Lifecycle.Event.ON_START -> gorunum.onStart(); Lifecycle.Event.ON_RESUME -> gorunum.onResume(); Lifecycle.Event.ON_PAUSE -> gorunum.onPause(); Lifecycle.Event.ON_STOP -> gorunum.onStop(); else -> {} }
        }
        val durum = sahip.lifecycle
        durum.addObserver(g)
        onDispose {
            durum.removeObserver(g)
            if (durum.currentState.isAtLeast(Lifecycle.State.RESUMED)) gorunum.onPause()
            if (durum.currentState.isAtLeast(Lifecycle.State.STARTED)) gorunum.onStop()
            stil = null; harita = null; gorunum.onDestroy()
        }
    }
    // Harita stili ve kendi katmanlarımız
    LaunchedEffect(harita, p.dark) {
        val m = harita ?: return@LaunchedEffect
        stil = null
        m.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/" + if (p.dark) "dark" else "liberty")) { s -> katmanlar(s, p.dark); stil = s }
    }
    LaunchedEffect(stil, Depo.harita3b) {
        val s = stil ?: return@LaunchedEffect; val m = harita ?: return@LaunchedEffect; val uc = Depo.harita3b
        s.getLayer(BINA)?.setProperties(PropertyFactory.visibility(if (uc) Property.VISIBLE else Property.NONE))
        // Yalnızca düğmeyle değişince; açılışta sığdırma hareketini yarıda kesmesin
        if (etkilesim && egik != uc) { egik = uc; m.easeCamera(CameraUpdateFactory.tiltTo(if (uc) 52.0 else 0.0), 500) }
    }
    LaunchedEffect(stil, cizgiler) {
        val s = stil ?: return@LaunchedEffect
        (s.getSource("cizgi") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(cizgiler.filter { it.noktalar.size > 1 }.map { z ->
            Feature.fromGeometry(LineString.fromLngLats(z.noktalar.map { it.p() })).apply { addStringProperty("renk", hex(z.renk)); addStringProperty("k", if (z.kesikli) "1" else "0") }
        }))
    }
    // Araçlar yeni konumlarına kayarak gider
    val eski = remember { HashMap<String, Arac>() }
    LaunchedEffect(araclar) {
        val ilk = araclar.associate { a -> a.kimlik to (eski[a.kimlik]?.takeIf { it.nokta.metre(a.nokta) in 3..1500 } ?: a) }
        val adim = if (araclar.any { ilk[it.kimlik]!!.nokta != it.nokta }) 30 else 1
        for (n in 1..adim) {
            val t = n / adim.toFloat()
            val simdi = araclar.map { a -> val e = ilk[a.kimlik]!!.nokta; a.copy(nokta = Nokta(e.lat + (a.nokta.lat - e.lat) * t, e.lng + (a.nokta.lng - e.lng) * t)) }
            simdi.forEach { eski[it.kimlik] = it }
            canliArac = simdi
            if (n < adim) delay(40)
        }
    }
    LaunchedEffect(harita, sigdir, altBosluk) {
        val m = harita ?: return@LaunchedEffect
        if (sigdir.isEmpty()) return@LaunchedEffect
        val alt = with(d) { altBosluk.toPx() }
        gorunum.post {
            if (harita == null) return@post
            val egim = if (etkilesim && Depo.harita3b) 52.0 else 0.0
            if (sigdir.distinct().size == 1) m.easeCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(sigdir[0].ll()).zoom(yakinlik).tilt(egim).padding(0.0, 0.0, 0.0, alt.toDouble()).build()), 600)
            else runCatching {
                val k = (44 * d.density).toInt()
                m.easeCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(sigdir.map { it.ll() }).build(), k, (96 * d.density).toInt(), k, k + alt.toInt()), 600)
            }
        }
    }
    Box(modifier.clipToBounds()) {
        AndroidView({ gorunum }, Modifier.matchParentSize())
        val resimler = remember(d) { HashMap<String, ImageBitmap>() }
        val boya = remember(d) { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; strokeJoin = Paint.Join.ROUND } }
        // İğneler, adlar ve otobüsler haritanın üstüne çizilir; her karede ekrandaki yerleri yeniden bulunur
        Canvas(Modifier.matchParentSize()) {
            val m = harita; kare
            if (m == null || stil == null) return@Canvas
            val yer = ArrayList<RectF>(); val pr = m.projection; val kamera = m.cameraPosition; val b = d.density
            fun icinde(q: PointF) = q.x > -60 * b && q.y > -60 * b && q.x < size.width + 60 * b && q.y < size.height + 80 * b
            fun yaz(t: String, x: Float, y: Float, boy: Float, zorla: Boolean) {
                if (t.isEmpty()) return
                boya.textSize = boy * b; val w = boya.measureText(t) / 2 + 3 * b; val k = RectF(x - w, y - boy * b, x + w, y + 3 * b)
                if (!zorla && yer.any { RectF.intersects(it, k) }) return
                yer += k; val cv = drawContext.canvas.nativeCanvas
                boya.style = Paint.Style.STROKE; boya.strokeWidth = 3.4f * b; boya.color = if (p.dark) 0xFF0E1015.toInt() else -1; cv.drawText(t, x, y, boya)
                boya.style = Paint.Style.FILL; boya.color = if (p.dark) -1 else 0xFF111318.toInt(); cv.drawText(t, x, y, boya)
            }
            ben?.let { val q = pr.toScreenLocation(it.ll()); drawCircle(Color(0x332F7BF6), 22 * b, Offset(q.x, q.y)); drawCircle(Color.White, 11 * b, Offset(q.x, q.y)); drawCircle(Color(0xFF2F7BF6), 8 * b, Offset(q.x, q.y)) }
            val l = isaretler.map { it to pr.toScreenLocation(it.nokta.ll()) }.filter { icinde(it.second) }.sortedByDescending { it.first.buyuk }
                // Çok sıkışan iğnelerden biri gösterilir; yaklaşınca öbürleri de açılır
                .fold(ArrayList<Pair<Isaret, PointF>>()) { al, x -> if (x.first.buyuk || x.first.tur == null || al.none { it.first.tur != null && hypot(it.second.x - x.second.x, it.second.y - x.second.y) < 20 * b }) al += x; al }
                .sortedWith(compareBy({ it.first.buyuk }, { it.second.y }))
            for ((x, q) in l) {
                if (x.tur != null) { val g = resimler.getOrPut("${x.tur}${x.buyuk}") { igne(x.tur, x.buyuk, d, dpi).asImageBitmap() }; drawImage(g, Offset(q.x - g.width / 2f, q.y - g.height)) }
                else { val g = if (x.buyuk) 11 * b else 5.5f * b; drawCircle(Color.White, g, Offset(q.x, q.y)); drawCircle(x.renk, g * .68f, Offset(q.x, q.y)) }
            }
            for ((x, q) in l.asReversed()) yaz(x.yazi.let { if (it.length > 24) it.take(23).trim() + "…" else it }, q.x, q.y + (if (x.tur != null) 15 else 24) * b, if (x.buyuk) 14f else 12f, x.buyuk)
            val kutulu = Depo.harita3b && kamera.zoom >= UC_ZUM
            for (a in canliArac) {
                val q = pr.toScreenLocation(a.nokta.ll()); if (!icinde(q)) continue
                if (kutulu) {
                    fun birim(o: Nokta) = pr.toScreenLocation(o.ll()).let { Offset(it.x - q.x, it.y - q.y) / 20f }
                    val dogu = birim(Nokta(a.nokta.lat, a.nokta.lng + 20 / (111_320 * cos(Math.toRadians(a.nokta.lat))))); val kuzey = birim(Nokta(a.nokta.lat + 20 / 111_320.0, a.nokta.lng))
                    val metre = maxOf(dogu.getDistance(), kuzey.getDistance())
                    otobus3(q, a.yon, dogu, kuzey, metre * sin(Math.toRadians(kamera.tilt)).toFloat(), maxOf(1.1f, 50 * b / (12 * metre)))
                } else { val g = resimler.getOrPut("kus") { kusbakisi(Tur.OTOBUS, d, dpi).asImageBitmap() }
                    withTransform({ scale(1f, cos(Math.toRadians(kamera.tilt)).toFloat().coerceAtLeast(.6f), Offset(q.x, q.y)); rotate((a.yon - kamera.bearing).toFloat(), Offset(q.x, q.y)) }) { drawImage(g, Offset(q.x - g.width / 2f, q.y - g.height / 2f)) } }
                yaz(a.hat, q.x, q.y + 32 * b, 13f, true)
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(bottom = altBosluk).padding(10.dp), horizontalAlignment = Alignment.End) {
            if (etkilesim) Column(Modifier.glass(p, RoundedCornerShape(24.dp)).background(p.bg.copy(alpha = 0.7f)), horizontalAlignment = Alignment.CenterHorizontally) {
                if (bana != null) Box(Modifier.size(46.dp).clickable(onClick = bana), contentAlignment = Alignment.Center) { LineIcon(Line.LOCATION, p.ink, 21.dp) }
                Box(Modifier.size(46.dp).clickable { Depo.harita3bYap(!Depo.harita3b) }, contentAlignment = Alignment.Center) { Text(if (Depo.harita3b) "2B" else "3B", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
            Text("OpenFreeMap © OpenMapTiles © OpenStreetMap", Modifier.padding(top = 6.dp), color = p.muted, fontSize = 8.sp)
        }
    }
}

private fun katmanlar(s: Style, koyu: Boolean) {
    if (s.getLayer(BINA) == null) s.addLayer(FillExtrusionLayer(BINA, "openmaptiles").apply {
        sourceLayer = "building"; minZoom = 14f
        setProperties(PropertyFactory.fillExtrusionColor("#2B303B"), PropertyFactory.fillExtrusionOpacity(0.85f),
            PropertyFactory.fillExtrusionHeight(Expression.toNumber(Expression.get("render_height"))), PropertyFactory.fillExtrusionBase(Expression.toNumber(Expression.get("render_min_height"))))
    })
    // Dükkân adları kalabalık yapmasın
    listOf("poi_r20", "poi_r7").forEach { s.getLayer(it)?.setProperties(PropertyFactory.visibility(Property.NONE)) }
    s.addSource(GeoJsonSource("cizgi"))
    fun cizgi(ad: String, k: String, kalin: Float, renk: Expression) = LineLayer(ad, "cizgi").apply {
        setFilter(Expression.eq(Expression.get("k"), Expression.literal(k)))
        setProperties(PropertyFactory.lineColor(renk), PropertyFactory.lineWidth(kalin), PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND))
    }
    val renk = Expression.toColor(Expression.get("renk"))
    s.addLayerBelow(cizgi("cizgi-kenar", "0", 9f, Expression.color(if (koyu) 0xFF14171E.toInt() else -1)), BINA)
    s.addLayerBelow(cizgi("cizgi", "0", 5.5f, renk), BINA)
    s.addLayerBelow(cizgi("cizgi-yuru", "1", 5f, renk).apply { setProperties(PropertyFactory.lineDasharray(arrayOf(0.1f, 1.8f))) }, BINA)
}

/**
 * 3B otobüs. Harita motoruna değil üstüne çizilir: binanın arkasında kaybolmaz.
 * [dogu], [kuzey]: yerde bir metrenin ekrandaki karşılığı; [dik]: bir metre yüksekliğin.
 */
private fun DrawScope.otobus3(q: PointF, yon: Float, dogu: Offset, kuzey: Offset, dik: Float, k: Float) {
    val y = Math.toRadians(yon.toDouble()); val c = cos(y).toFloat(); val n = sin(y).toFloat()
    fun taban(boy: Float, en: Float, kay: Float = 0f): List<Offset> = listOf(-en / 2 to kay - boy / 2, en / 2 to kay - boy / 2, en / 2 to kay + boy / 2, -en / 2 to kay + boy / 2)
        .map { (sag, ileri) -> Offset(q.x, q.y) + dogu * ((sag * c + ileri * n) * k) + kuzey * ((ileri * c - sag * n) * k) }
    fun Path.cokgen(l: List<Offset>) = apply { moveTo(l[0].x, l[0].y); l.drop(1).forEach { lineTo(it.x, it.y) }; close() }
    fun kat(t: List<Offset>, alt: Float, ust: Float, renk: Color, tavan: Boolean) {
        val a = Offset(0f, -alt * dik * k); val u = Offset(0f, -ust * dik * k); val oy = t.map { it.y }.average().toFloat()
        for (i in 0..3) {
            val p1 = t[i]; val p2 = t[(i + 1) % 4]
            // Yalnızca bize bakan yüzler
            if ((p1.y + p2.y) / 2 <= oy) continue
            drawPath(Path().cokgen(listOf(p1 + a, p2 + a, p2 + u, p1 + u)), lerp(renk, Color.Black, if (i % 2 == 0) .16f else .04f))
        }
        if (tavan) drawPath(Path().cokgen(t.map { it + u }), renk)
    }
    val g = taban(12f, 3f)
    drawPath(Path().cokgen(taban(12.8f, 3.8f)), Color(0x38000000))
    kat(g, .25f, 1.5f, Color(0xFFE0304E), false); kat(g, 1.5f, 2.7f, Color(0xFF1B2540), false); kat(g, 2.7f, 3.2f, Color(0xFFF7F8FC), true)
    kat(taban(3.2f, 1.8f, -2.2f), 3.2f, 3.6f, Color(0xFFCDD4E2), true)
}

/** Otobüsün yönü: hattın en yakın parçasından; hat bilinmiyorsa [hedef]e doğru. */
fun araclar(l: List<Otobus>, hat: List<Nokta>, hedef: Nokta?): List<Arac> = l.mapNotNull { o ->
    val n = o.nokta ?: return@mapNotNull null
    val i = (0 until hat.size - 1).minByOrNull { j -> hat[j].metre(n) + hat[j + 1].metre(n) - hat[j].metre(hat[j + 1]) }
    Arac(o.plaka, n, if (i != null) yon(hat[i], hat[i + 1]) else hedef?.let { yon(n, it) } ?: 0f, hatAdi(o.hat))
}
