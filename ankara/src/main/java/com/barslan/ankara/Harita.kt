package com.barslan.ankara

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

data class Isaret(val nokta: Nokta, val renk: Color, val yazi: String = "", val buyuk: Boolean = false, val baslik: String = "", val tikla: (() -> Unit)? = null)
data class Cizgi(val noktalar: List<Nokta>, val renk: Color, val kesikli: Boolean = false)

private fun GeoPoint.n() = Nokta(latitude, longitude)
private fun Nokta.g() = GeoPoint(lat, lng)

/** OpenStreetMap haritası. [sigdir] değişince görünüm oradaki noktalara ayarlanır. */
@Composable
fun Harita(modifier: Modifier, isaretler: List<Isaret>, cizgiler: List<Cizgi> = emptyList(), sigdir: List<Nokta> = emptyList(), yakinlik: Double = 16.0, uzunBas: ((Nokta) -> Unit)? = null) {
    val c = LocalContext.current; val p = LocalPal.current
    val uzun by rememberUpdatedState(uzunBas)
    val harita = remember {
        Configuration.getInstance().apply {
            userAgentValue = c.packageName
            osmdroidBasePath = File(c.cacheDir, "harita"); osmdroidTileCache = File(c.cacheDir, "harita/kare")
        }
        MapView(c).apply {
            setTileSource(TileSourceFactory.MAPNIK); setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 9.0; maxZoomLevel = 19.0; isTilesScaledToDpi = true
            controller.setZoom(14.0); controller.setCenter(KIZILAY.g())
            // Harita kaydırılırken sayfa kaymasın
            setOnTouchListener { v, _ -> v.parent?.requestDisallowInterceptTouchEvent(true); false }
        }
    }
    DisposableEffect(Unit) { harita.onResume(); onDispose { harita.onPause(); harita.onDetach() } }
    LaunchedEffect(p.dark) { harita.overlayManager.tilesOverlay.setColorFilter(if (p.dark) TilesOverlay.INVERT_COLORS else null); harita.invalidate() }
    LaunchedEffect(isaretler, cizgiler) {
        harita.overlays.clear()
        harita.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(g: GeoPoint?) = false
            override fun longPressHelper(g: GeoPoint?): Boolean { val u = uzun ?: return false; if (g != null) u(g.n()); return true }
        }))
        cizgiler.filter { it.noktalar.size > 1 }.forEach { z ->
            harita.overlays.add(Polyline(harita).apply {
                setPoints(z.noktalar.map { it.g() })
                outlinePaint.color = z.renk.toArgb(); outlinePaint.strokeWidth = c.resources.displayMetrics.density * 5; outlinePaint.strokeCap = Paint.Cap.ROUND
                if (z.kesikli) outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 22f), 0f)
                infoWindow = null
            })
        }
        isaretler.forEach { i ->
            harita.overlays.add(Marker(harita).apply {
                position = i.nokta.g(); icon = BitmapDrawable(c.resources, simge(c, i)); setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = i.baslik; infoWindow = null
                setOnMarkerClickListener { _, _ -> i.tikla?.invoke(); true }
            })
        }
        harita.invalidate()
    }
    LaunchedEffect(sigdir) {
        if (sigdir.isEmpty()) return@LaunchedEffect
        harita.post {
            if (sigdir.size == 1) { harita.controller.setZoom(yakinlik); harita.controller.setCenter(sigdir[0].g()) }
            else runCatching { harita.zoomToBoundingBox(BoundingBox.fromGeoPoints(sigdir.map { it.g() }), false, (36 * c.resources.displayMetrics.density).toInt()) }
        }
    }
    Box(modifier.clipToBounds()) {
        AndroidView({ harita }, Modifier.matchParentSize())
        Text("© OpenStreetMap katkıcıları", Modifier.align(Alignment.BottomEnd).padding(6.dp), color = p.muted, fontSize = 9.sp)
    }
}

/** Yazısız: küçük nokta. Yazılı: hat adı taşıyan hap. */
private fun simge(c: Context, i: Isaret): Bitmap {
    val d = c.resources.displayMetrics.density
    val yazi = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 12 * d; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    val h = (if (i.yazi.isNotEmpty()) 26 else if (i.buyuk) 24 else 15) * d
    val w = if (i.yazi.isEmpty()) h else maxOf(h, yazi.measureText(i.yazi) + 16 * d)
    val b = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888); val k = Canvas(b)
    val r = h / 2
    k.drawRoundRect(RectF(0f, 0f, w, h), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
    k.drawRoundRect(RectF(2 * d, 2 * d, w - 2 * d, h - 2 * d), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = i.renk.toArgb() })
    if (i.yazi.isNotEmpty()) k.drawText(i.yazi, w / 2, h / 2 - (yazi.ascent() + yazi.descent()) / 2, yazi)
    return b
}
