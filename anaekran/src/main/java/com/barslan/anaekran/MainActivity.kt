package com.barslan.anaekran

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Accent = Color(0xFFFFB86B)
private const val WEATHER_REFRESH_MS = 15 * 60_000L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HomeScreen() }
    }
}

// ---------- Uygulama listesi ----------

data class LaunchApp(val label: String, val packageName: String, val intent: Intent)

private fun loadApps(pm: PackageManager, self: String): List<LaunchApp> {
    val seen = HashSet<String>()
    val apps = ArrayList<LaunchApp>()
    for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
        val query = Intent(Intent.ACTION_MAIN).addCategory(category)
        for (info in pm.queryIntentActivities(query, 0)) {
            val pkg = info.activityInfo.packageName
            if (pkg == self || !seen.add(pkg)) continue
            val launch = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: continue
            apps += LaunchApp(info.loadLabel(pm).toString(), pkg, launch)
        }
    }
    return apps.sortedBy { it.label.lowercase(Locale.forLanguageTag("tr")) }
}

private fun launch(context: Context, app: LaunchApp) {
    runCatching { context.startActivity(Intent(app.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// ---------- Hava durumu verisi ----------

data class Place(val name: String, val lat: Double, val lon: Double)

private val DEFAULT_PLACE = Place("İstanbul", 41.0082, 28.9784)

object Weather {
    data class Now(val temp: Int, val code: Int, val isDay: Boolean)

    private const val PREFS = "ana_ekran"

    fun savedPlace(context: Context): Place {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Place(
            name = prefs.getString("name", DEFAULT_PLACE.name) ?: DEFAULT_PLACE.name,
            lat = prefs.getFloat("lat", DEFAULT_PLACE.lat.toFloat()).toDouble(),
            lon = prefs.getFloat("lon", DEFAULT_PLACE.lon.toFloat()).toDouble(),
        )
    }

    fun save(context: Context, place: Place) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("name", place.name)
            .putFloat("lat", place.lat.toFloat())
            .putFloat("lon", place.lon.toFloat())
            .apply()
    }

    suspend fun now(place: Place): Now = withContext(Dispatchers.IO) {
        val lat = "%.4f".format(Locale.US, place.lat)
        val lon = "%.4f".format(Locale.US, place.lon)
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day&timezone=auto"
        val current = get(url).getJSONObject("current")
        Now(
            temp = Math.round(current.getDouble("temperature_2m")).toInt(),
            code = current.getInt("weather_code"),
            isDay = current.getInt("is_day") == 1,
        )
    }

    // Önce Türkiye'deki il, ilçe, belde ve köyler; bulunamazsa tüm dünya.
    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val base = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=30&language=tr&format=json"
        val turkey = get("$base&countryCode=TR").optJSONArray("results")
        val results = turkey?.takeIf { it.length() > 0 }
            ?: get(base).optJSONArray("results")
            ?: return@withContext emptyList()
        (0 until results.length()).mapNotNull { index ->
            val item = results.optJSONObject(index) ?: return@mapNotNull null
            val name = item.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val lat = item.optDouble("latitude")
            val lon = item.optDouble("longitude")
            if (lat.isNaN() || lon.isNaN()) return@mapNotNull null
            val parts = listOf(item.optString("admin3"), item.optString("admin2"), item.optString("admin1"))
                .filter { it.isNotBlank() && it != name }
                .distinct()
                .toMutableList()
            if (item.optString("country_code") != "TR") {
                item.optString("country").takeIf { it.isNotBlank() }?.let { parts.add(it) }
            }
            Place((listOf(name) + parts).joinToString(", "), lat, lon)
        }
    }

    private fun get(url: String): org.json.JSONObject {
        val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return org.json.JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }
}

private fun conditionText(code: Int): String = when (code) {
    0, 1 -> "Açık"
    2 -> "Parçalı bulutlu"
    3 -> "Bulutlu"
    45, 48 -> "Sisli"
    in 51..67, in 80..82 -> "Yağmurlu"
    in 71..77, 85, 86 -> "Karlı"
    95, 96, 99 -> "Fırtınalı"
    else -> "Bulutlu"
}

private fun conditionEmoji(code: Int, isDay: Boolean): String = when (code) {
    0, 1 -> if (isDay) "☀️" else "🌙"
    2 -> "⛅"
    3 -> "☁️"
    45, 48 -> "🌫️"
    in 51..67, in 80..82 -> "🌧️"
    in 71..77, 85, 86 -> "❄️"
    95, 96, 99 -> "⛈️"
    else -> "☁️"
}

// ---------- Ekran ----------

@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    val apps = remember { loadApps(context.packageManager, context.packageName) }
    var place by remember { mutableStateOf(Weather.savedPlace(context)) }
    var now by remember { mutableStateOf<Weather.Now?>(null) }
    var failed by remember { mutableStateOf(false) }
    var pickingCity by remember { mutableStateOf(false) }

    LaunchedEffect(place) {
        now = null
        while (true) {
            runCatching { Weather.now(place) }
                .onSuccess { now = it; failed = false }
                .onFailure { failed = true }
            delay(WEATHER_REFRESH_MS)
        }
    }

    BackHandler(enabled = pickingCity) { pickingCity = false }

    Box(Modifier.fillMaxSize()) {
        Aurora()
        Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Clock(Modifier.weight(1f))
                WeatherCard(place = place, now = now, failed = failed) { pickingCity = true }
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "UYGULAMALAR",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 14.sp,
                letterSpacing = 3.sp,
            )
            Spacer(Modifier.height(12.dp))
            if (apps.isEmpty()) {
                Text("Uygulama bulunamadı", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(apps, key = { it.packageName }) { app ->
                    AppTile(app) { launch(context, app) }
                }
            }
        }
        if (pickingCity) {
            CityPicker(
                onPick = {
                    Weather.save(context, it)
                    place = it
                    pickingCity = false
                },
                onClose = { pickingCity = false },
            )
        }
    }
}

@Composable
private fun Aurora() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFF0A0C18))
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x663D7BFF), Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.05f),
                radius = size.width * 0.6f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x55FF6B9A), Color.Transparent),
                center = Offset(size.width * 0.92f, size.height * 0.95f),
                radius = size.width * 0.5f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x33FFB86B), Color.Transparent),
                center = Offset(size.width * 0.75f, size.height * 0.2f),
                radius = size.width * 0.35f,
            ),
        )
    }
}

@Composable
private fun Clock(modifier: Modifier = Modifier) {
    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1_000L)
        }
    }
    Column(modifier) {
        Text(
            now.format(TIME_FORMAT),
            color = Color.White,
            fontSize = 92.sp,
            fontWeight = FontWeight.Light,
            lineHeight = 92.sp,
        )
        Text(
            now.format(DATE_FORMAT).replaceFirstChar { it.uppercaseChar() },
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 20.sp,
        )
    }
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("tr"))

@Composable
private fun WeatherCard(place: Place, now: Weather.Now?, failed: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(32.dp)
    Column(
        Modifier
            .width(380.dp)
            .tvFocusable(shape, onClick)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .padding(24.dp),
    ) {
        Text(
            "KONUM · DEĞİŞTİR",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            letterSpacing = 2.sp,
        )
        Text(
            place.name,
            color = Color.White,
            fontSize = 20.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (now != null) conditionEmoji(now.code, now.isDay) else "⏳",
                fontSize = 48.sp,
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    if (now != null) "${now.temp}°" else "--°",
                    color = Color.White,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Light,
                )
                Text(
                    when {
                        now != null -> conditionText(now.code)
                        failed -> "Alınamadı"
                        else -> "Yükleniyor"
                    },
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 16.sp,
                )
            }
        }
    }
}

@Composable
private fun AppTile(app: LaunchApp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .tvFocusable(shape, onClick)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.07f))
            .padding(vertical = 16.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app.packageName, Modifier.size(72.dp))
        Spacer(Modifier.height(10.dp))
        Text(
            app.label,
            color = Color.White,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AppIcon(packageName: String, modifier: Modifier) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(packageName)
                    .toBitmap(width = 192, height = 192)
                    .asImageBitmap()
            }.getOrNull()
        }
    }
    val bitmap = icon
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = modifier)
    } else {
        Box(modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)))
    }
}

@Composable
private fun CityPicker(onPick: (Place) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(query) {
        failed = false
        if (query.trim().length < 2) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(500L)
        searching = true
        runCatching { Weather.search(query) }
            .onSuccess { results = it }
            .onFailure {
                results = emptyList()
                failed = true
            }
        searching = false
    }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(680.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0xFF151A2E))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(32.dp),
        ) {
            Text("Konum seç", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(
                "İl, ilçe ya da köy adını yazın",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 16.sp,
            )
            Spacer(Modifier.height(20.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 22.sp),
                cursorBrush = SolidColor(Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text("Örnek: Kadıköy, Bodrum", color = Color.White.copy(alpha = 0.4f), fontSize = 22.sp)
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(16.dp))
            when {
                searching -> Text("Aranıyor…", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
                failed -> Text(
                    "Arama yapılamadı, internet bağlantısını kontrol edin",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 18.sp,
                )
                query.trim().length >= 2 && results.isEmpty() ->
                    Text("Sonuç yok", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
            }
            LazyColumn(Modifier.fillMaxWidth().height(380.dp)) {
                items(results) { place ->
                    val shape = RoundedCornerShape(16.dp)
                    Text(
                        place.name,
                        color = Color.White,
                        fontSize = 20.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .tvFocusable(shape) { onPick(place) }
                            .clip(shape)
                            .background(Color.White.copy(alpha = 0.07f))
                            .padding(18.dp),
                    )
                }
            }
        }
    }
}

// Kumanda odağı: odaklanan öğe hafifçe büyür ve sarı çerçeve alır.
private fun Modifier.tvFocusable(shape: Shape, onClick: () -> Unit): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (focused) 1.06f else 1f, label = "focusScale")
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .onFocusChanged { focused = it.isFocused }
        .border(if (focused) 3.dp else 0.dp, if (focused) Accent else Color.Transparent, shape)
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        )
}
