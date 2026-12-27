package com.barslan.harita

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import android.location.LocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.CustomZoomButtonsController

/** Harita bileşeni: işaretçiler, rota çizgisi ve dokunulan nokta. */
@Composable
fun Harita(
    isaretler: List<Yer>, cizgi: List<GeoPoint>, merkez: GeoPoint?, zoom: Double,
    onDokun: (GeoPoint) -> Unit, modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val guncelDokun by rememberUpdatedState(onDokun)
    val harita = remember {
        Configuration.getInstance().load(ctx, ctx.getSharedPreferences("osmdroid", 0))
        Configuration.getInstance().userAgentValue = "BarslanHarita/1.0 (barslan.com)"
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(14.0)
            controller.setCenter(GeoPoint(41.0082, 28.9784))
            overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean { guncelDokun(p); return true }
                override fun longPressHelper(p: GeoPoint): Boolean { guncelDokun(p); return true }
            }))
        }
    }
    DisposableEffect(harita) {
        harita.onResume()
        onDispose { harita.onPause(); harita.onDetach() }
    }
    AndroidView(factory = { harita }, modifier = modifier)

    LaunchedEffect(isaretler, cizgi) {
        harita.overlays.removeAll { it is Marker || it is Polyline }
        isaretler.forEach { y ->
            harita.overlays.add(Marker(harita).apply {
                position = y.nokta(); title = y.ad
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            })
        }
        if (cizgi.isNotEmpty()) {
            harita.overlays.add(Polyline(harita).apply {
                setPoints(cizgi); outlinePaint.color = Color(0xFF1F6FEB).toArgb(); outlinePaint.strokeWidth = 14f
            })
        }
        harita.invalidate()
    }
    LaunchedEffect(merkez, zoom) {
        merkez?.let { harita.controller.setZoom(zoom); harita.controller.animateTo(it) }
    }
}

private fun Color.toArgb(): Int = android.graphics.Color.argb(
    (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt()
)

/** Ana ekran: arama, favoriler, rota ve seçilen yer. */
@Composable
fun HaritaEkrani() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sorgu by remember { mutableStateOf("") }
    var sonuclar by remember { mutableStateOf<List<Yer>>(emptyList()) }
    var secili by remember { mutableStateOf<Yer?>(null) }
    var rota by remember { mutableStateOf<Rota?>(null) }
    var mod by remember { mutableStateOf("car") }
    var favoriler by remember { mutableStateOf(Favoriler.oku(ctx)) }
    var merkez by remember { mutableStateOf<GeoPoint?>(null) }
    var zoom by remember { mutableStateOf(14.0) }
    var mesaj by remember { mutableStateOf("") }
    var yukleniyor by remember { mutableStateOf(false) }

    fun konumAl(): GeoPoint? {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = ctx.getSystemService(LocationManager::class.java)
        val son = runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        return son?.let { GeoPoint(it.latitude, it.longitude) }
    }

    val izin = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { sonuc ->
        if (sonuc.values.any { it }) konumAl()?.let { merkez = it; zoom = 15.0 } ?: run { mesaj = "Konum alınamadı, GPS'i açıp tekrar dene." }
        else mesaj = "Konum izni verilmedi."
    }

    fun rotaHesapla(hedef: Yer, yeniMod: String) {
        val baslangic = konumAl()
        if (baslangic == null) { mesaj = "Başlangıç konumu yok. Konum butonuna bas."; return }
        mod = yeniMod
        yukleniyor = true
        scope.launch {
            val sonuc = withContext(Dispatchers.IO) { runCatching { Ag.rota(yeniMod, baslangic, hedef.nokta()) }.getOrNull() }
            yukleniyor = false
            rota = sonuc
            mesaj = if (sonuc == null) "Rota bulunamadı. İnternet bağlantını kontrol et." else ""
        }
    }

    Box(Modifier.fillMaxSize()) {
        Harita(
            isaretler = listOfNotNull(secili), cizgi = rota?.cizgi ?: emptyList(), merkez = merkez, zoom = zoom,
            onDokun = { p -> secili = Yer("Seçilen nokta", p.latitude, p.longitude); rota = null; mesaj = "" },
            modifier = Modifier.fillMaxSize()
        )

        // Üst: arama kutusu ve sonuçlar
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp)) {
            OutlinedTextField(
                value = sorgu, onValueChange = { sorgu = it }, singleLine = true,
                placeholder = { Text("Yer veya adres ara") }, modifier = Modifier.fillMaxWidth(),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = {
                    scope.launch {
                        yukleniyor = true
                        sonuclar = withContext(Dispatchers.IO) { runCatching { Ag.ara(sorgu) }.getOrDefault(emptyList()) }
                        yukleniyor = false
                        if (sonuclar.isEmpty()) mesaj = "Sonuç yok veya bağlantı yok."
                    }
                }),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search)
            )
            if (sonuclar.isNotEmpty()) {
                Card(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(sonuclar) { y ->
                            Text(
                                y.ad, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(12.dp)
                                    .clickable { secili = y; merkez = y.nokta(); zoom = 16.0; sonuclar = emptyList(); rota = null }
                            )
                        }
                    }
                }
            }
            if (sorgu.isEmpty() && favoriler.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp)) {
                    favoriler.forEach { f ->
                        AssistChip(onClick = { secili = f; merkez = f.nokta(); zoom = 16.0; rota = null }, label = { Text(f.ad, maxLines = 1) }, modifier = Modifier.padding(end = 6.dp))
                    }
                }
            }
        }

        // Sağ: konum butonu
        FloatingActionButton(
            onClick = {
                if (konumAl() != null) konumAl()?.let { merkez = it; zoom = 15.0 }
                else izin.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp, bottom = 180.dp)
        ) { Text("◎") }

        // Alt: seçilen yer, ulaşım modu ve rota bilgisi
        val y = secili
        if (y != null) {
            Card(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(y.ad, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    Spacer(Modifier.height(8.dp))
                    Row {
                        listOf("car" to "Araba", "foot" to "Yürüyüş", "bike" to "Bisiklet").forEach { (k, ad) ->
                            FilterChip(selected = mod == k, onClick = { rotaHesapla(y, k) }, label = { Text(ad) }, modifier = Modifier.padding(end = 6.dp))
                        }
                    }
                    rota?.let {
                        Spacer(Modifier.height(8.dp))
                        Text("%.1f km · %d dk".format(it.mesafe / 1000, (it.sure / 60).toInt()), style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Button(onClick = { rotaHesapla(y, mod) }) { Text("Yol tarifi") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = {
                            if (favoriler.none { it.lat == y.lat && it.lon == y.lon }) {
                                favoriler = favoriler + y.copy(ad = y.ad.substringBefore(",").take(30))
                                Favoriler.yaz(ctx, favoriler)
                            }
                        }) { Text("Favori") }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { secili = null; rota = null }) { Text("Kapat") }
                    }
                    if (yukleniyor) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
        if (mesaj.isNotEmpty()) {
            Snackbar(Modifier.align(Alignment.BottomCenter).padding(16.dp).padding(bottom = if (secili != null) 200.dp else 0.dp)) { Text(mesaj) }
        }
    }
}
