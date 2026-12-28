package com.barslan.havadurumu

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import android.content.res.Configuration
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        scheduleAlerts(applicationContext)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { App() } }
    }
}

@Composable
private fun WeatherIcon(code: Int, day: Boolean, size: Dp) {
    Canvas(Modifier.size(size)) {
        drawIntoCanvas { drawWeatherIcon(it.nativeCanvas, this.size.minDimension, code, day) }
    }
}

fun label(code: Int) = when (code) {
    0 -> "Açık"
    1 -> "Çoğunlukla açık"
    2 -> "Parçalı bulutlu"
    3 -> "Bulutlu"
    45, 48 -> "Sisli"
    in 51..57 -> "Çisenti"
    in 61..67 -> "Yağmurlu"
    in 71..77, 85, 86 -> "Karlı"
    in 80..82 -> "Sağanak"
    in 95..99 -> "Gök gürültülü"
    else -> "Bulutlu"
}

private fun sky(w: Weather?) = Brush.verticalGradient(
    when {
        w == null -> listOf(Color(0xFF1E3C72), Color(0xFF2A5298))
        !w.day -> listOf(Color(0xFF0B1026), Color(0xFF2B3A67))
        w.code >= 3 -> listOf(Color(0xFF4B5D73), Color(0xFF8296AC))
        else -> listOf(Color(0xFF2F6FD6), Color(0xFF7FB8F0))
    }
)

private fun deg(v: Double) = "${v.roundToInt()}°"

@Composable
fun App() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("app", Context.MODE_PRIVATE) }
    var place by remember {
        mutableStateOf(
            prefs.getString("name", null)?.let {
                Place(
                    it, prefs.getString("region", "") ?: "",
                    prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lon", 0f).toDouble()
                )
            } ?: CITIES.first { it.name == "İstanbul" }
        )
    }
    var weather by remember { mutableStateOf<Weather?>(null) }
    var error by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var radar by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var alerts by remember { mutableStateOf<List<Alert>>(emptyList()) }

    var follow by remember { mutableStateOf(prefs.getBoolean("follow", !prefs.contains("name"))) }
    var notice by remember { mutableStateOf("") }

    var saved by remember { mutableStateOf(loadSaved(prefs)) }
    var nows by remember { mutableStateOf<Map<Place, Now>>(emptyMap()) }
    // Boş değilse seçilen yer ev ya da iş olarak kaydedilir
    var target by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun setSaved(kind: String, p: Place) {
        saved = storeSaved(prefs, saved.filter { if (kind == FAV) !(it.kind == FAV && it.place.same(p)) else it.kind != kind } + Saved(kind, p))
    }
    fun removeSaved(x: Saved) { saved = storeSaved(prefs, saved - x) }
    fun toggleFav(p: Place) { saved.firstOrNull { it.kind == FAV && it.place.same(p) }?.let { removeSaved(it) } ?: setSaved(FAV, p) }

    fun save(p: Place) {
        if (p.name != place.name || abs(p.lat - place.lat) > 0.05 || abs(p.lon - place.lon) > 0.05) weather = null
        place = p
        prefs.edit().putString("name", p.name).putString("region", p.region)
            .putFloat("lat", p.lat.toFloat()).putFloat("lon", p.lon.toFloat())
            .putBoolean("follow", follow).apply()
    }

    fun select(p: Place) {
        follow = false
        notice = ""
        picking = false
        if (target.isNotEmpty()) { setSaved(target, p); target = "" }
        save(p)
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (follow && !hasLocationPermission(context)) notice = "Konum izni verilmedi. \"Konum seç\" ile şehir arayabilirsin."
        reload++
    }

    fun useLocation() {
        if (target.isNotEmpty()) {
            // Ev/iş için o anki konumu bir kez alıp kaydet
            if (!hasLocationPermission(context)) { permission.launch(LOCATION_PERMISSIONS); return }
            android.widget.Toast.makeText(context, "Konum alınıyor", android.widget.Toast.LENGTH_SHORT).show()
            scope.launch {
                val p = currentPlace(context)
                if (p == null) android.widget.Toast.makeText(context, "Konum bulunamadı. Telefonun konumunu aç ya da yeri ara.", android.widget.Toast.LENGTH_LONG).show()
                else if (picking && target.isNotEmpty()) select(p)
            }
            return
        }
        follow = true
        picking = false
        prefs.edit().putBoolean("follow", true).apply()
        if (hasLocationPermission(context)) reload++ else permission.launch(LOCATION_PERMISSIONS)
    }

    LaunchedEffect(Unit) {
        val missing = mutableListOf<String>()
        if (follow && !hasLocationPermission(context)) missing.addAll(LOCATION_PERMISSIONS)
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) missing.add(Manifest.permission.POST_NOTIFICATIONS)
        if (missing.isNotEmpty()) permission.launch(missing.toTypedArray())
    }

    // Uygulamaya her dönüldüğünde konumu ve havayı tazele
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) reload++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(reload) {
        if (follow && hasLocationPermission(context)) {
            val found = currentPlace(context)
            if (!follow) return@LaunchedEffect
            if (found != null) {
                notice = ""
                save(found)
            } else {
                notice = "Konum bulunamadı. Telefonun konumunu açıp yenile."
            }
        }
    }

    LaunchedEffect(place, reload) {
        error = false
        runCatching { loadWeather(place) }
            .onSuccess {
                weather = it
                updateWidgets(context, place, it)
            }
            .onFailure { if (it is CancellationException) throw it else error = true }
    }

    LaunchedEffect(saved, reload) {
        if (saved.isNotEmpty()) loadNow(saved.map { it.place }).let { if (it.isNotEmpty()) nows = it }
    }

    LaunchedEffect(place, reload) {
        alerts = emptyList()
        runCatching { fetchReport(place) }
            .onSuccess {
                alerts = it.alerts
                notifyReport(context, place, it)
                showAlerts(context, place, it)
            }
            .onFailure { if (it is CancellationException) throw it }
    }

    Box(Modifier.fillMaxSize().background(sky(weather))) {
        // Yumuşak ışık: üst köşeden güneş/ay parıltısı ve alt kısımda hafif ton
        Canvas(Modifier.fillMaxSize()) {
            val glow = if (weather?.day == false) Color(0x335A7BFF) else Color(0x55FFF3C4)
            drawCircle(Brush.radialGradient(listOf(glow, Color.Transparent), Offset(size.width * 0.85f, size.height * 0.05f), size.width * 0.9f),
                size.width * 0.9f, Offset(size.width * 0.85f, size.height * 0.05f))
            drawCircle(Brush.radialGradient(listOf(Color(0x22FFFFFF), Color.Transparent), Offset(size.width * 0.1f, size.height * 0.95f), size.width * 0.8f),
                size.width * 0.8f, Offset(size.width * 0.1f, size.height * 0.95f))
        }
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            if (radar) {
                BackHandler { radar = false }
                Radar(place) { radar = false }
            } else if (picking) {
                BackHandler { picking = false; target = "" }
                Picker(target, saved, ::select, ::useLocation, { target = it }, ::toggleFav, ::removeSaved)
            } else if (havaAcik.value) {
                BackHandler { havaAcik.value = false }
                HavaSayfasi(place) { havaAcik.value = false }
            } else if (settingsOpen) {
                BackHandler { settingsOpen = false }
                AlertSettings(prefs) { settingsOpen = false }
            } else {
                val favs = FavUi(saved, nows, follow, ::select, ::useLocation, { target = it; picking = true }, ::toggleFav)
                Forecast(favs, place, weather, error, notice, alerts, { picking = true }, { reload++ }, { radar = true }, { settingsOpen = true })
            }
        }
    }
}

@Composable
private fun Card(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass().padding(16.dp)) {
        Text(title, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        Spacer(Modifier.height(8.dp))
        content()
    }
}

private val TAB_NAMES = listOf("Koşullar", "Yağış", "Rüzgâr")

@Composable
private fun Forecast(favs: FavUi, place: Place, w: Weather?, error: Boolean, notice: String, alerts: List<Alert>, onPick: () -> Unit, onReload: () -> Unit, onRadar: () -> Unit, onSettings: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val onTab: (Int) -> Unit = { tab = it }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val gap = Arrangement.spacedBy(12.dp)
    val pad = PaddingValues(vertical = 16.dp)
    if (landscape && w != null) {
        // Yatayda iki sütun: solda şimdi ve saatlik, sağda günlük ve ayrıntılar
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = gap, contentPadding = pad) {
                top(favs, place, w, error, notice, onPick, onReload, onRadar)
                alertSection(alerts)
                adviceSection(w)
                highlightSection(w)
                hourlySection(w, tab, onTab)
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = gap, contentPadding = pad) {
                dailySection(w, tab)
                detailSection(w, onSettings)
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = gap, contentPadding = pad) {
            top(favs, place, w, error, notice, onPick, onReload, onRadar)
            if (w == null) {
                if (!error) item { CircularProgressIndicator(color = Color.White) }
            } else {
                alertSection(alerts)
                adviceSection(w)
                highlightSection(w)
                hourlySection(w, tab, onTab)
                dailySection(w, tab)
                detailSection(w, onSettings)
            }
        }
    }
}

private fun LazyListScope.top(favs: FavUi, place: Place, w: Weather?, error: Boolean, notice: String, onPick: () -> Unit, onReload: () -> Unit, onRadar: () -> Unit) {
    item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.glass(RoundedCornerShape(22.dp)).clickable(onClick = onPick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(Line.SEARCH, Color.White, 16.dp); Text("Konum seç", Modifier.padding(start = 6.dp), color = Color.White, fontSize = 14.sp)
            }
            Row {
                Row(Modifier.padding(end = 8.dp).glass(RoundedCornerShape(22.dp)).clickable(onClick = onRadar).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(Line.CLOUD, Color.White, 16.dp); Text("Radar", Modifier.padding(start = 6.dp), color = Color.White, fontSize = 14.sp)
                }
                Box(Modifier.size(42.dp).glass(CircleShape).clickable(onClick = onReload), contentAlignment = Alignment.Center) { LineIcon(Line.REFRESH, Color.White, 20.dp) }
            }
        }
        SavedStrip(favs, place)
        Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val on = favs.list.any { it.kind == FAV && it.place.same(place) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(44.dp))
                Text(place.name, Modifier.weight(1f, fill = false), fontSize = 30.sp, textAlign = TextAlign.Center)
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = if (on) "Favoriden çıkar" else "Favoriye ekle") { favs.toggle(place) }, contentAlignment = Alignment.Center) {
                    LineIcon(if (on) Line.STAR_ON else Line.STAR, if (on) Color(0xFFFFD54A) else Color.White, 22.dp)
                }
            }
            val tag = favs.list.firstOrNull { !favs.follow && it.kind != FAV && it.place.same(place) }
            Text(listOfNotNull(tag?.title, place.region.ifBlank { null }).joinToString(" · "), fontSize = 13.sp)
            if (w != null) {
                Text(deg(w.temp), fontSize = 96.sp, fontWeight = FontWeight.Thin)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(w.code, w.day, 44.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(label(w.code), fontSize = 20.sp)
                }
                Text("Y: ${deg(w.days[0].max)}  D: ${deg(w.days[0].min)}", fontSize = 18.sp)
            }
        }
    }
    if (notice.isNotEmpty()) item { Text(notice) }
    if (error) item { Text("Veri alınamadı. İnternetini kontrol edip yenile.") }
}

private fun LazyListScope.alertSection(alerts: List<Alert>) {
    if (alerts.isEmpty()) return
    item {
        Card("UYARILAR") {
            alerts.forEach {
                Text(it.title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(it.text, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private fun LazyListScope.adviceSection(w: Weather) {
    item {
        val list = remember(w) { oneriler(w) }
        if (list.isNotEmpty()) Card(if (oneriYarin(w)) "YARIN NE YAPMALI" else "BUGÜN NE YAPMALI") { list.forEach { OneriSatiri(it) } }
    }
}

private fun LazyListScope.highlightSection(w: Weather) {
    item {
        Card("ÖNE ÇIKANLAR") {
            highlights(w).forEach {
                Text("• $it", fontSize = 15.sp)
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

private fun LazyListScope.hourlySection(w: Weather, tab: Int, onTab: (Int) -> Unit) {
    val maxWind = w.hours.maxOfOrNull { it.wind }?.coerceAtLeast(20.0) ?: 20.0
    item {
        Card("SAATLİK TAHMİN") {
            TabChips(tab, onTab)
            if (tab == 1) Text("Çubuklar yağış olasılığını (%) gösterir", fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(if (tab == 0) 20.dp else 8.dp), verticalAlignment = Alignment.Bottom) {
                items(w.hours) { h ->
                    when (tab) {
                        0 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(h.time, fontSize = 13.sp)
                            WeatherIcon(h.code, h.day, 40.dp)
                            Text(deg(h.temp), fontSize = 18.sp)
                        }
                        1 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%${h.rain}", fontSize = 10.sp)
                            Box(Modifier.width(14.dp).height(4.dp + (80.dp * h.rain / 100f))
                                .clip(RoundedCornerShape(4.dp)).background(Color(0xFF6EC6FF)))
                            Text(h.time, fontSize = 10.sp)
                        }
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${h.wind.roundToInt()}", fontSize = 13.sp)
                            Box(Modifier.width(14.dp).height(4.dp + (80.dp * (h.wind / maxWind).toFloat()))
                                .clip(RoundedCornerShape(4.dp)).background(Color(0xFFB0BEC5)))
                            Text(h.time, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.dailySection(w: Weather, tab: Int) {
    val low = w.days.minOf { it.min }
    val high = w.days.maxOf { it.max }
    val maxWind = w.days.maxOfOrNull { it.wind }?.coerceAtLeast(20.0) ?: 20.0
    val sub = when (tab) {
        1 -> "Yağış olasılığı, miktar ve sabah · öğleden sonra · akşam"
        2 -> "En yüksek rüzgâr hızı"
        else -> "Sıcaklık aralığı"
    }
    item {
        Card("10 GÜNLÜK TAHMİN") {
            Text(sub, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            w.days.forEachIndexed { i, d ->
                DayRow(if (i == 0) "Bugün" else dayName(d.date), d, low, high, tab, maxWind)
            }
        }
    }
}

private fun LazyListScope.detailSection(w: Weather, onSettings: () -> Unit) {
    item { GokKarti(w) }
    item { HavaKarti(w.aqi) }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Pair2("HİSSEDİLEN", deg(w.feels), "NEM", "%${w.humidity}")
            Pair2("RÜZGAR", "${w.wind.roundToInt()} km/sa", "UV İNDEKSİ", "${w.uv.roundToInt()}")
            Pair2("BASINÇ", "${w.pressure.roundToInt()} hPa", "YAĞIŞ OLASILIĞI", "%${w.days[0].rain}")
            Pair2("BUGÜNKÜ YAĞIŞ", "${w.days[0].mm.roundToInt()} mm", "ŞU AN YAĞIŞ", "%${w.hours.firstOrNull()?.rain ?: 0}")
        }
    }
    item {
        Row(Modifier.fillMaxWidth().glass().clickable(onClick = onSettings).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Line.GEAR, Color.White, 18.dp)
            Text("Bildirim ayarları", Modifier.weight(1f).padding(start = 10.dp), fontSize = 16.sp)
            Text("›", fontSize = 20.sp, color = Color.White.copy(alpha = 0.7f))
        }
    }
    item { Text("Veri: Open-Meteo.com (CC BY 4.0)", fontSize = 11.sp) }
}

/** Verilerden kısa Türkçe özet üretir; ağ çağrısı yapmaz. */
private fun highlights(w: Weather): List<String> {
    val out = mutableListOf<String>()
    val today = w.days.first()
    out += "Bugün ${label(w.code).lowercase()}, en yüksek ${today.max.roundToInt()}°, en düşük ${today.min.roundToInt()}°."
    val soon = w.hours.indexOfFirst { it.rain >= 50 }
    out += when {
        soon < 0 -> "Önümüzdeki 24 saatte yağış beklenmiyor."
        soon == 0 -> "Şu an yağış olasılığı yüksek (%${w.hours[0].rain})."
        else -> "Saat ${w.hours[soon].time} civarı yağış başlayabilir (%${w.hours[soon].rain})."
    }
    val next = w.days.getOrNull(1)
    if (next != null && abs(next.max - today.max) >= 4) {
        val artis = if (next.max > today.max) "artacak" else "düşecek"
        out += "Yarın sıcaklık $artis: en yüksek ${next.max.roundToInt()}°."
    }
    val wet = w.days.drop(1).take(4).filter { it.rain >= 50 }
    if (wet.isNotEmpty()) out += "Yağışlı gün: ${wet.joinToString(", ") { dayName(it.date) }}."
    val windy = w.days.take(5).withIndex().firstOrNull { it.value.wind >= 40 }
    if (windy != null) {
        val gun = if (windy.index == 0) "bugün" else dayName(windy.value.date)
        out += "Rüzgâr kuvvetli olacak ($gun, en fazla ${windy.value.wind.roundToInt()} km/sa)."
    }
    return out
}

@Composable
private fun TabChips(selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TAB_NAMES.forEachIndexed { i, name ->
            Text(
                name,
                Modifier.clip(RoundedCornerShape(14.dp))
                    .background(if (i == selected) Color.White.copy(alpha = 0.28f) else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

private fun dayName(date: String) = LocalDate.parse(date).dayOfWeek
    .getDisplayName(TextStyle.SHORT, Locale("tr", "TR"))

@Composable
private fun DayRow(name: String, d: Day, low: Double, high: Double, tab: Int, maxWind: Double) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(56.dp))
        Box(Modifier.width(48.dp)) { WeatherIcon(d.code, true, 34.dp) }
        when (tab) {
            1 -> {
                Text("%${d.rain}", Modifier.width(40.dp), fontSize = 13.sp)
                PartBars(d.parts, Modifier.weight(1f))
                Text("${"%.1f".format(d.mm)} mm", Modifier.width(64.dp), fontSize = 12.sp, textAlign = TextAlign.End)
            }
            2 -> {
                Canvas(Modifier.weight(1f).height(5.dp).padding(horizontal = 6.dp)) {
                    val len = (d.wind / maxWind).toFloat().coerceIn(0f, 1f) * size.width
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(Color.Black.copy(alpha = 0.2f), cornerRadius = radius)
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(Color(0xFFB0BEC5), Color(0xFF90CAF9))),
                        topLeft = Offset.Zero,
                        size = Size(len.coerceAtLeast(size.height), size.height),
                        cornerRadius = radius
                    )
                }
                Text("${d.wind.roundToInt()} km/sa", Modifier.width(72.dp), fontSize = 12.sp, textAlign = TextAlign.End)
            }
            else -> {
                Text(deg(d.min), Modifier.width(36.dp), color = Color.White.copy(alpha = 0.7f))
                Canvas(Modifier.weight(1f).height(5.dp).padding(horizontal = 6.dp)) {
                    val range = (high - low).coerceAtLeast(1.0)
                    val from = ((d.min - low) / range).toFloat() * size.width
                    val to = ((d.max - low) / range).toFloat() * size.width
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(Color.Black.copy(alpha = 0.2f), cornerRadius = radius)
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(Color(0xFF6DD5FA), Color(0xFFFFD54F), Color(0xFFFF8A50))),
                        topLeft = Offset(from, 0f),
                        size = Size((to - from).coerceAtLeast(size.height), size.height),
                        cornerRadius = radius
                    )
                }
                Text(deg(d.max), Modifier.width(36.dp))
            }
        }
    }
}

/** Gün bölümlerinin (sabah, öğleden sonra, akşam) yağış olasılığı çubukları. */
@Composable
private fun PartBars(parts: List<Int>, modifier: Modifier) {
    Row(modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        parts.forEach { p ->
            Box(Modifier.weight(1f).height(3.dp + (21.dp * p / 100f)).clip(RoundedCornerShape(3.dp)).background(Color(0xFF6EC6FF)))
        }
    }
}

@Composable
private fun Pair2(t1: String, v1: String, t2: String, v2: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(t1, Modifier.weight(1f)) { Text(v1, fontSize = 26.sp) }
        Card(t2, Modifier.weight(1f)) { Text(v2, fontSize = 26.sp) }
    }
}

/** Ana ekrandaki kayıtlı yerler ve işlemleri. */
private class FavUi(val list: List<Saved>, val nows: Map<Place, Now>, val follow: Boolean, val select: (Place) -> Unit,
                    val locate: () -> Unit, val setup: (String) -> Unit, val toggle: (Place) -> Unit)

/** Konumum, Ev, İş ve favoriler; dokununca o yerin havasına geçer. */
@Composable
private fun SavedStrip(f: FavUi, place: Place) {
    LazyRow(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { StripChip(f.follow, f.locate, { LineIcon(Line.LOCATION, Color.White, 16.dp) }, "Konumum", null) }
        listOf(EV to "Ev ekle", IS to "İş ekle").forEach { (k, add) ->
            val x = f.list.firstOrNull { it.kind == k }
            item(k) {
                StripChip(x != null && !f.follow && x.place.same(place), { if (x == null) f.setup(k) else f.select(x.place) },
                    { SavedIcon(k, Color.White, 16.dp) }, x?.title ?: add, x?.let { f.nows[it.place] })
            }
        }
        items(f.list.filter { it.kind == FAV }) { x ->
            StripChip(!f.follow && x.place.same(place), { f.select(x.place) }, { SavedIcon(FAV, Color(0xFFFFD54A), 14.dp) }, x.title, f.nows[x.place])
        }
    }
}

@Composable
private fun StripChip(on: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit, text: String, now: Now?) {
    val shape = RoundedCornerShape(22.dp)
    Row(Modifier.height(44.dp).glass(shape).then(if (on) Modifier.background(Color.White.copy(alpha = 0.26f)) else Modifier)
        .clickable(onClick = onClick).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        icon()
        Text(text, Modifier.padding(start = 6.dp), color = Color.White, fontSize = 14.sp, maxLines = 1, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
        if (now != null) {
            Spacer(Modifier.width(8.dp)); WeatherIcon(now.code, now.day, 20.dp)
            Text(deg(now.temp), Modifier.padding(start = 4.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Picker(target: String, saved: List<Saved>, onSelect: (Place) -> Unit, onLocate: () -> Unit, onTarget: (String) -> Unit, onStar: (Place) -> Unit, onRemove: (Saved) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(CITIES) }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(query) {
        message = ""
        if (query.trim().length < 2) {
            results = CITIES
        } else {
            delay(400)
            try {
                results = searchPlaces(query.trim())
                if (results.isEmpty()) message = "Sonuç yok."
            } catch (e: CancellationException) { throw e } catch (e: Exception) { message = "Arama yapılamadı." }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 16.dp)) {
        if (target.isNotEmpty()) Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SavedIcon(target, Color.White, 22.dp)
            Text(if (target == EV) "Evin nerede?" else "İş yerin nerede?", Modifier.padding(start = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        androidx.compose.foundation.text.BasicTextField(
            query, { query = it }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 17.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
            modifier = Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp)).padding(horizontal = 20.dp, vertical = 15.dp),
            decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { LineIcon(Line.SEARCH, Color.White.copy(alpha = 0.7f), 18.dp)
                Box(Modifier.padding(start = 8.dp)) { if (query.isEmpty()) Text("İl, ilçe veya köy ara", color = Color.White.copy(alpha = 0.7f), fontSize = 17.sp); inner() } } }
        )
        Row(Modifier.padding(vertical = 12.dp).glass(RoundedCornerShape(22.dp)).clickable(onClick = onLocate)
            .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Line.LOCATION, Color.White, 18.dp)
            Text(if (target.isEmpty()) "Konumumu kullan" else "Şu an oradayım, konumumu kaydet", Modifier.padding(start = 6.dp), color = Color.White, fontSize = 15.sp)
        }
        if (message.isNotEmpty()) Text(message)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (target.isEmpty() && query.isBlank()) {
                item { Text("Kayıtlı yerler", Modifier.padding(top = 4.dp), fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f)) }
                listOf(EV, IS).forEach { k ->
                    val x = saved.firstOrNull { it.kind == k }
                    item(k) {
                        PlaceRow(if (k == EV) "Ev" else "İş", x?.place?.let { listOf(it.name, it.region).filter(String::isNotBlank).joinToString(", ") } ?: "Eklemek için dokun",
                            { SavedIcon(k, Color.White, 20.dp) }, { if (x == null) onTarget(k) else onSelect(x.place) }) {
                            if (x != null) { IconBtn(Line.COMPOSE, "Değiştir") { onTarget(k) }; IconBtn(Line.TRASH, "Kaldır") { onRemove(x) } }
                        }
                    }
                }
                items(saved.filter { it.kind == FAV }) { x ->
                    PlaceRow(x.title, x.place.region, null, { onSelect(x.place) }) { StarBtn(true) { onStar(x.place) } }
                }
                item { Text("İller", Modifier.padding(top = 10.dp), fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f)) }
            }
            items(results) { r ->
                PlaceRow(r.name, r.region, null, { onSelect(r) }) {
                    if (target.isEmpty()) StarBtn(saved.any { it.kind == FAV && it.place.same(r) }) { onStar(r) }
                }
            }
        }
    }
}

@Composable
private fun PlaceRow(title: String, sub: String, icon: (@Composable () -> Unit)?, onClick: () -> Unit, trailing: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(start = 18.dp, end = 6.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { icon(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f))
        }
        trailing()
    }
}

@Composable
private fun IconBtn(icon: Line, label: String, color: Color = Color.White, onClick: () -> Unit) =
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) { LineIcon(icon, color, 20.dp) }

@Composable
private fun StarBtn(on: Boolean, onClick: () -> Unit) =
    IconBtn(if (on) Line.STAR_ON else Line.STAR, if (on) "Favoriden çıkar" else "Favoriye ekle", if (on) Color(0xFFFFD54A) else Color.White, onClick)

/** Gökyüzü üzerinde buzlu cam: yarı saydam beyaz, üstten ışık, parlak ince kenar. */
private fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(26.dp)): Modifier = this
    .clip(shape)
    .background(Color.White.copy(alpha = 0.13f))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.0f))))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.4f), Color.White.copy(alpha = 0.06f))), shape)


/** Bildirim ayarları: uyarı ve anlık durum bildirimleri ile uyarı saat aralığı. Değerler hemen kaydedilir. */
@Composable
private fun AlertSettings(prefs: SharedPreferences, onBack: () -> Unit) {
    var alertsOn by remember { mutableStateOf(prefs.getBoolean("alerts_on", true)) }
    var statusOn by remember { mutableStateOf(prefs.getBoolean("status_on", true)) }
    var from by remember { mutableIntStateOf(prefs.getInt("alert_from", 0)) }
    var to by remember { mutableIntStateOf(prefs.getInt("alert_to", 24)) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹ Geri", Modifier.glass(RoundedCornerShape(22.dp)).clickable(onClick = onBack).padding(horizontal = 16.dp, vertical = 10.dp), fontSize = 14.sp)
            Text("Bildirim ayarları", Modifier.padding(start = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Card("UYARILAR") {
            SwitchRow("Yağış, fırtına, don gibi hava uyarıları", alertsOn) {
                alertsOn = it
                prefs.edit().putBoolean("alerts_on", it).apply()
            }
        }
        Card("ANLIK DURUM") {
            SwitchRow("Bildirim çubuğunda güncel hava", statusOn) {
                statusOn = it
                prefs.edit().putBoolean("status_on", it).apply()
            }
        }
        Card("UYARI SAAT ARALIĞI") {
            HourRow("Başlangıç", from, 24) {
                from = it
                prefs.edit().putInt("alert_from", it).apply()
            }
            HourRow("Bitiş", to, 25) {
                to = it
                prefs.edit().putInt("alert_to", it).apply()
            }
            Spacer(Modifier.height(4.dp))
            val text = if (from == to || (from == 0 && to == 24)) {
                "Uyarılar gün boyu gelir."
            } else {
                "Uyarılar ${"%02d:00".format(from)} ile ${"%02d:00".format(to)} arasında gelir."
            }
            Text(text, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontSize = 15.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Saat seçici. [count] değer sayısı: başlangıç 0–23 (24), bitiş 0–24 (25). Uçlarda döner. */
@Composable
private fun HourRow(label: String, value: Int, count: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 16.sp)
        Box(Modifier.size(40.dp).glass(CircleShape).clickable { onChange((value - 1 + count) % count) }, contentAlignment = Alignment.Center) {
            Text("−", fontSize = 20.sp)
        }
        Text("%02d:00".format(value), Modifier.width(76.dp), textAlign = TextAlign.Center, fontSize = 18.sp)
        Box(Modifier.size(40.dp).glass(CircleShape).clickable { onChange((value + 1) % count) }, contentAlignment = Alignment.Center) {
            Text("+", fontSize = 20.sp)
        }
    }
}

/** Yağış radarı: Windy'nin gömülü haritası (yağmur katmanı), seçili konum merkezde. */
@Composable
private fun Radar(place: Place, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ Geri", Modifier.glass(RoundedCornerShape(22.dp)).clickable(onClick = onBack).padding(horizontal = 16.dp, vertical = 10.dp), color = Color.White, fontSize = 14.sp)
            Text("Yağış radarı · ${place.name}", Modifier.padding(start = 12.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        val url = "https://embed.windy.com/embed2.html?lat=${place.lat}&lon=${place.lon}&detailLat=${place.lat}&detailLon=${place.lon}" +
            "&zoom=7&level=surface&overlay=radar&product=radar&menu=&message=&marker=true&calendar=now&pressure=&type=map&location=coordinates&detail=&metricWind=km%2Fh&metricTemp=%C2%B0C&radarRange=-1"
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { ctx ->
                android.webkit.WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = android.webkit.WebViewClient()
                    loadUrl(url)
                }
            },
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(22.dp))
        )
    }
}
