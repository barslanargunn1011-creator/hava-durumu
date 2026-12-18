package com.barslan.anaekran

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.BitmapFactory
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

private const val PREFS = "ana_ekran"
private const val WEATHER_REFRESH_MS = 15 * 60_000L
private const val RECENT_MAX = 8
private val Accent = Color(0xFFFFB86B)
private val BaseBackdrop = Color(0xFF080A14)
private val DefaultGlow = Color(0xFF232A4A)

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

// Medya geçmişi için bildirim erişimi açık mı?
private fun listenerEnabled(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

// Son açılan uygulamalar: "İzlemeye devam et" satırı bunlardan oluşur.
object Recents {
    private const val KEY = "recent"

    fun load(context: Context): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "").orEmpty()
            .split(',')
            .filter { it.isNotBlank() }

    fun push(context: Context, packageName: String) {
        val updated = (listOf(packageName) + load(context).filter { it != packageName }).take(RECENT_MAX)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, updated.joinToString(","))
            .apply()
    }
}

// ---------- Hava durumu verisi ----------

data class Place(val name: String, val region: String, val lat: Double, val lon: Double)

private val DEFAULT_PLACE = Place("İstanbul", "Türkiye", 41.0082, 28.9784)

object Weather {
    data class Now(val temp: Int, val code: Int, val isDay: Boolean)

    fun savedPlace(context: Context): Place {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Place(
            name = prefs.getString("name", DEFAULT_PLACE.name) ?: DEFAULT_PLACE.name,
            region = prefs.getString("region", DEFAULT_PLACE.region) ?: DEFAULT_PLACE.region,
            lat = prefs.getFloat("lat", DEFAULT_PLACE.lat.toFloat()).toDouble(),
            lon = prefs.getFloat("lon", DEFAULT_PLACE.lon.toFloat()).toDouble(),
        )
    }

    fun save(context: Context, place: Place) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("name", place.name)
            .putString("region", place.region)
            .putFloat("lat", place.lat.toFloat())
            .putFloat("lon", place.lon.toFloat())
            .apply()
    }

    // Konum otomatik bulunsun mu? İlk açılışta açık; elle il seçilince kapanır.
    fun followsLocation(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("auto", true)

    fun setFollowsLocation(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("auto", value).apply()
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
            Place(name, parts.joinToString(", "), lat, lon)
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
// Üstte saat ve hava, "İzlemeye devam et" satırı, ortada buzlu cam uygulama rafı,
// altta seçili uygulamanın adı. Arka plan odaklanan uygulamanın renginde yumuşakça parlar.

@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    val apps = remember { loadApps(context.packageManager, context.packageName) }
    var place by remember { mutableStateOf(Weather.savedPlace(context)) }
    var now by remember { mutableStateOf<Weather.Now?>(null) }
    var failed by remember { mutableStateOf(false) }
    var pickingCity by remember { mutableStateOf(false) }
    var focusedApp by remember { mutableStateOf<LaunchApp?>(null) }
    var recents by remember { mutableStateOf(Recents.load(context)) }
    // Raf düzeni: sıra ya da gizlenenler değişince artar, raf yeniden hesaplanır
    var layout by remember { mutableIntStateOf(0) }
    var dockMenu by remember { mutableStateOf<LaunchApp?>(null) }
    var restoring by remember { mutableStateOf(false) }
    val glowColors = remember { mutableStateMapOf<String, Color>() }
    val firstTile = remember { FocusRequester() }
    val watchNext = remember { WatchNext(context) }
    var hasAccess by remember { mutableStateOf(watchNext.hasAccess()) }
    val watchEntries by watchNext.entries.collectAsState(initial = emptyMap())
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        watchNext.onAccessChanged()
        hasAccess = watchNext.hasAccess()
    }

    // Medya geçmişi: MediaListener kaydeder, ana ekran okur.
    val mediaHistory = remember { MediaHistory.get(context) }
    val mediaEntries by mediaHistory.entries.collectAsState()
    var listenerGranted by remember { mutableStateOf(listenerEnabled(context)) }

    // Konum: "Konumumu bul" ya da açılışta otomatik. Bulunamazsa son konum kalır.
    var locating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun findLocation() {
        locating = true
        scope.launch {
            val found = runCatching { currentPlace(context) }.getOrNull()
            if (found != null) {
                Weather.save(context, found)
                place = found
            }
            locating = false
        }
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) findLocation()
    }
    val locate: () -> Unit = {
        Weather.setFollowsLocation(context, true)
        if (hasLocationPermission(context)) findLocation() else locationLauncher.launch(LOCATION_PERMISSIONS)
    }

    // Ana ekrana dönüldüğünde "İzlemeye devam et" listesini yenile.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                recents = Recents.load(context)
                watchNext.onAccessChanged()
                hasAccess = watchNext.hasAccess()
                listenerGranted = listenerEnabled(context)
                // İzin verilince ya da ayarlardan dönülünce konum yeniden bulunur.
                if (Weather.followsLocation(context) && hasLocationPermission(context) && !locating) findLocation()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(place) {
        now = null
        while (true) {
            runCatching { Weather.now(place) }
                .onSuccess {
                    now = it
                    failed = false
                }
                .onFailure { failed = true }
            delay(WEATHER_REFRESH_MS)
        }
    }

    LaunchedEffect(apps) {
        runCatching { firstTile.requestFocus() }
    }

    // Açılışta konum otomatik bulunur; ilk açılışta izin istenir.
    LaunchedEffect(Unit) {
        if (Weather.followsLocation(context)) locate()
    }

    BackHandler(enabled = pickingCity) { pickingCity = false }

    val recentApps = recents.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
    val liveTv = apps.firstOrNull { isLiveTv(it.label) }
        ?: pmLiveTvFallback(context)
    val otherApps = remember(apps, liveTv?.packageName, layout) {
        Shortcuts.arrange(context, apps.filter { it.packageName != liveTv?.packageName })
    }
    val hiddenCount = remember(layout) { Shortcuts.hidden(context).size }
    val open: (LaunchApp) -> Unit = { app ->
        Recents.push(context, app.packageName)
        recents = Recents.load(context)
        launch(context, app)
    }

    // İzlemeye devam et: TV'nin Watch Next kaydına tıklayınca uygulamanın kendi ekranı açılır.
    val openContinue: (LastPlayed) -> Unit = { entry ->
        val intent = watchNext.intentFor(entry)
        if (intent != null) {
            runCatching { context.startActivity(intent) }
        } else {
            apps.firstOrNull { it.packageName == entry.packageName }?.let { open(it) }
        }
    }

    val glowTarget = focusedApp?.let { glowColors[it.packageName] } ?: DefaultGlow
    val glow by animateColorAsState(targetValue = glowTarget, animationSpec = tween(700), label = "glow")

    Box(Modifier.fillMaxSize()) {
        SkyScene(code = now?.code, isDay = now?.isDay ?: true, hour = LocalDateTime.now().hour)
        Backdrop(glow)
        Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 24.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Clock()
                WeatherPill(place = place, now = now, failed = failed, locating = locating) { pickingCity = true }
            }
            Spacer(Modifier.height(12.dp))

            // Aynı uygulamanın iki kaydı varsa en yenisi alınır; TV'nin uygulama bağlantısı korunur.
            val continueWatch = remember(watchEntries, mediaEntries) {
                (watchEntries.values + mediaEntries.values)
                    .groupBy { it.packageName }
                    .map { (_, group) ->
                        val newest = group.maxBy { it.updatedAt }
                        newest.copy(intentUri = newest.intentUri ?: group.firstNotNullOfOrNull { it.intentUri })
                    }
                    .sortedByDescending { it.updatedAt }
            }
            val watchNeeded = watchNext.isOffered() && !hasAccess
            val permissionNeeded = watchNeeded || !listenerGranted
            if (continueWatch.isNotEmpty() || recentApps.isNotEmpty() || permissionNeeded) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "İZLEMEYE DEVAM ET",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        letterSpacing = 3.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    if (permissionNeeded) {
                        AccessChip(
                            text = if (watchNeeded) "İzleme geçmişi için izin ver" else "Medya geçmişi için izin ver",
                            onClick = {
                                if (watchNeeded) {
                                    permissionLauncher.launch(WatchNext.PERMISSION)
                                } else {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // Beş kart yan yana sığacak genişlikte
                    val cardWidth = (maxWidth - 16.dp * 4) / 5
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().height(128.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (continueWatch.isNotEmpty()) {
                            items(continueWatch, key = { "watch:${it.packageName}" }) { entry ->
                                ContinueCard(
                                    entry = entry,
                                    appLabel = apps.firstOrNull { it.packageName == entry.packageName }?.label ?: entry.packageName,
                                    width = cardWidth,
                                    onFocus = { focusedApp = apps.firstOrNull { it.packageName == entry.packageName } },
                                    onClick = { openContinue(entry) },
                                )
                            }
                        } else {
                            items(recentApps, key = { it.packageName }) { app ->
                                RecentCard(
                                    app = app,
                                    width = cardWidth,
                                    onFocus = { focusedApp = app },
                                    onClick = { open(app) },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            if (apps.isEmpty()) {
                Text("Uygulama bulunamadı", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
            }
            Box(
                Modifier
                    .fillMaxWidth(),
            ) {
                // Canlı TV sabit: en başta durur, diğer uygulamalar onun sağından kayar.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .padding(horizontal = 40.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiveTvSlot(
                        app = liveTv,
                        focusRequester = firstTile,
                        onFocus = { focusedApp = liveTv },
                        onColor = { liveTv?.let { app -> glowColors[app.packageName] = it } },
                        onClick = { liveTv?.let { open(it) } },
                    )
                    Spacer(Modifier.width(28.dp))
                    LazyRow(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(vertical = 17.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        items(otherApps, key = { it.packageName }) { app ->
                            DockPill(
                                app = app,
                                focusRequester = null,
                                onFocus = { focusedApp = app },
                                onColor = { glowColors[app.packageName] = it },
                                onClick = { open(app) },
                                onLongClick = { dockMenu = app },
                            )
                        }
                        // Gizlenen uygulamalar varsa sonda sayısı görünür; dokununca geri eklenir
                        if (hiddenCount > 0) item(key = "gizliler") {
                            Box(
                                Modifier.fillMaxHeight()
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable { restoring = true }
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("＋ $hiddenCount gizli", color = Color.White, fontSize = 17.sp)
                            }
                        }
                    }
                }
            }
        }
        if (pickingCity) {
            CityPicker(
                onPick = {
                    Weather.setFollowsLocation(context, false)
                    Weather.save(context, it)
                    place = it
                    pickingCity = false
                },
                onLocate = {
                    pickingCity = false
                    locate()
                },
                onClose = { pickingCity = false },
            )
        }

        // Uzun basılan raf uygulaması: taşı ya da gizle
        dockMenu?.let { app ->
            val index = otherApps.indexOfFirst { it.packageName == app.packageName }
            AlertDialog(
                onDismissRequest = { dockMenu = null },
                title = { Text(app.label) },
                text = {
                    Column {
                        if (index > 0) TextButton(onClick = {
                            Shortcuts.move(context, otherApps, app.packageName, -1); layout++; dockMenu = null
                        }) { Text("← Sola taşı") }
                        if (index in 0 until otherApps.lastIndex) TextButton(onClick = {
                            Shortcuts.move(context, otherApps, app.packageName, 1); layout++; dockMenu = null
                        }) { Text("Sağa taşı →") }
                        if (index > 0) TextButton(onClick = {
                            Shortcuts.move(context, otherApps, app.packageName, Shortcuts.TO_FRONT); layout++; dockMenu = null
                        }) { Text("Başa taşı") }
                        TextButton(onClick = {
                            Shortcuts.hide(context, app.packageName); layout++; dockMenu = null
                        }) { Text("Gizle") }
                    }
                },
                confirmButton = { TextButton(onClick = { dockMenu = null }) { Text("Kapat") } },
            )
        }

        // Gizlenenleri geri ekle
        if (restoring) {
            val hiddenApps = apps.filter { it.packageName in Shortcuts.hidden(context) }
            AlertDialog(
                onDismissRequest = { restoring = false },
                title = { Text("Gizlenen uygulamalar") },
                text = {
                    Column {
                        if (hiddenApps.isEmpty()) Text("Gizli uygulama yok")
                        hiddenApps.forEach { app ->
                            TextButton(onClick = { Shortcuts.unhide(context, app.packageName); layout++ }) {
                                Text("+ ${app.label}")
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { restoring = false }) { Text("Kapat") } },
            )
        }
    }
}

@Composable
private fun Backdrop(glow: Color) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            Brush.radialGradient(
                listOf(glow.copy(alpha = 0.4f), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.4f),
                radius = size.width * 0.55f,
            ),
        )
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, BaseBackdrop.copy(alpha = 0.85f)),
                startY = size.height * 0.6f,
                endY = size.height,
            ),
        )
    }
}

@Composable
private fun Clock() {
    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1_000L)
        }
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(
            now.format(TIME_FORMAT),
            color = Color.White,
            fontSize = 64.sp,
            fontWeight = FontWeight.Light,
        )
        Text(
            now.format(DATE_FORMAT).replaceFirstChar { it.uppercaseChar() },
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 18.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            greetingFor(now.hour),
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun greetingFor(hour: Int): String = when (hour) {
    in 5..11 -> "Günaydın"
    in 12..17 -> "İyi günler"
    in 18..21 -> "İyi akşamlar"
    else -> "İyi geceler"
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("tr"))

@Composable
private fun WeatherPill(place: Place, now: Weather.Now?, failed: Boolean, locating: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .tvFocusable(shape, onClick = onClick)
            .glass(shape, alpha = 0.12f)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (now != null) conditionEmoji(now.code, now.isDay) else "⏳",
            fontSize = 26.sp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (now != null) "${now.temp}°" else "--°",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.widthIn(max = 460.dp)) {
            Text(
                if (locating) "Konum aranıyor…" else place.name,
                color = Color.White,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    when {
                        now != null -> conditionText(now.code)
                        failed -> "Alınamadı"
                        else -> "Yükleniyor"
                    },
                    place.region.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


// "İzlemeye devam et" kartı: son açılan uygulama, buzlu cam üzerinde, beş tane yan yana.
@Composable
private fun RecentCard(app: LaunchApp, width: Dp, onFocus: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .width(width)
            .height(128.dp)
            .tvFocusable(shape, onFocus = onFocus, onClick = onClick)
            .glass(shape, alpha = 0.14f)
            .padding(horizontal = 12.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppIcon(app.packageName, Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)), onColor = {})
        Spacer(Modifier.height(12.dp))
        Text(
            app.label,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// Canlı TV: etiketi "Canlı TV" / "Live TV" / "TV" olan uygulama.
private fun isLiveTv(label: String): Boolean {
    val text = label.trim()
    return text.contains("canlı tv", ignoreCase = true) ||
        text.contains("live tv", ignoreCase = true) ||
        text.equals("TV", ignoreCase = true)
}

// Uygulama listesinde bulunamazsa sistemin TV uygulamasını dene.
private fun pmLiveTvFallback(context: Context): LaunchApp? {
    val pm = context.packageManager
    val pkg = "com.android.tv"
    val intent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: return null
    return LaunchApp("Canlı TV", pkg, intent)
}

// Sabit Canlı TV kutusu. Uygulama yoksa boş bir kutu gösterir, böylece yeri hep aynı kalır.
@Composable
private fun LiveTvSlot(
    app: LaunchApp?,
    focusRequester: FocusRequester,
    onFocus: () -> Unit,
    onColor: (Color) -> Unit,
    onClick: () -> Unit,
) {
    if (app != null) {
        DockPill(
            app = app,
            focusRequester = focusRequester,
            onFocus = onFocus,
            onColor = onColor,
            onClick = onClick,
        )
    } else {
        val shape = RoundedCornerShape(40.dp)
        Column(
            Modifier
                .size(150.dp)
                .focusRequester(focusRequester)
                .tvFocusable(shape, onFocus = onFocus, onClick = onClick)
                .glass(shape, alpha = 0.14f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("📺", fontSize = 40.sp)
            Spacer(Modifier.height(6.dp))
            Text("Canlı TV", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

// Hava durumuna ve saate göre gökyüzü: gün batımı, ay ve yıldızlar, yağmur, kar, sis, şimşek.
private enum class SkyKind { NONE, CLEAR, CLOUD, RAIN, SNOW, STORM, FOG }

private fun skyKind(code: Int?): SkyKind = when (code) {
    null -> SkyKind.NONE
    0, 1 -> SkyKind.CLEAR
    2, 3 -> SkyKind.CLOUD
    45, 48 -> SkyKind.FOG
    in 51..67, in 80..82 -> SkyKind.RAIN
    in 71..77, 85, 86 -> SkyKind.SNOW
    95, 96, 99 -> SkyKind.STORM
    else -> SkyKind.CLOUD
}

private fun skyPalette(hour: Int): Pair<Color, Color> = when (hour) {
    in 5..7 -> Color(0xFF2B3A7A) to Color(0xFFF2A77A)
    in 8..16 -> Color(0xFF2F6FC4) to Color(0xFFA9D6F5)
    in 17..19 -> Color(0xFF3B2A6B) to Color(0xFFFF8A65)
    in 20..21 -> Color(0xFF1B1F4A) to Color(0xFF6B4E9B)
    else -> Color(0xFF060918) to Color(0xFF18214A)
}

@Composable
private fun SkyScene(code: Int?, isDay: Boolean, hour: Int) {
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameNanos { frame ->
                if (start < 0L) start = frame
                clock.floatValue = (frame - start) / 1_000_000_000f
            }
        }
    }
    val seeds = remember {
        val random = java.util.Random(7)
        FloatArray(600) { random.nextFloat() }
    }
    val kind = skyKind(code)
    val night = !isDay || hour < 6 || hour > 20
    val (top, bottom) = skyPalette(hour)

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // Animasyon sadece çizim aşamasında okunur; ekran yeniden kurulmaz.
        val t = clock.floatValue

        drawRect(Brush.verticalGradient(listOf(top, bottom), startY = 0f, endY = h))

        // Güneş ya da ay
        val body = Offset(w * 0.82f, h * 0.2f)
        if (night) {
            drawCircle(Brush.radialGradient(listOf(Color(0x55E8ECFF), Color.Transparent), center = body, radius = w * 0.1f), radius = w * 0.1f, center = body)
            drawCircle(Color(0xFFEFF3FF).copy(alpha = 0.85f), radius = w * 0.018f, center = body)
        } else {
            drawCircle(Brush.radialGradient(listOf(Color(0x88FFE08A), Color.Transparent), center = body, radius = w * 0.16f), radius = w * 0.16f, center = body)
            drawCircle(Color(0xFFFFF4C8), radius = w * 0.022f, center = body)
        }

        // Tepeler: iki katman siluet manzara
        fun hill(baseY: Float, amp: Float, phase: Float, color: Color) {
            val path = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w) {
                    val y = baseY + sin(x * 0.0032f + phase) * amp + sin(x * 0.0091f + phase * 2f) * amp * 0.35f
                    lineTo(x, y)
                    x += 14f
                }
                lineTo(w, h)
                close()
            }
            drawPath(path, color)
        }
        hill(h * 0.78f, h * 0.05f, 0.6f, Color(0xFF0B1030).copy(alpha = 0.55f))
        hill(h * 0.86f, h * 0.035f, 2.1f, Color(0xFF05070F).copy(alpha = 0.75f))

        // Hava durumu hareketi
        when (kind) {
            SkyKind.RAIN, SkyKind.STORM -> {
                for (i in 0 until 150) {
                    val x = seeds[i * 4] * w
                    val speed = 0.9f + seeds[i * 4 + 1] * 0.7f
                    val y = ((seeds[i * 4 + 2] + t * speed) % 1f) * h
                    drawLine(Color.White.copy(alpha = 0.28f), Offset(x, y), Offset(x - 8f, y + 28f), strokeWidth = 2f)
                }
                if (kind == SkyKind.STORM) {
                    val phase = t % 6.3f
                    if (phase < 0.14f) drawRect(Color.White.copy(alpha = 0.32f * (1f - phase / 0.14f)))
                }
            }
            SkyKind.SNOW -> {
                for (i in 0 until 110) {
                    val speed = 0.05f + seeds[i * 4 + 1] * 0.08f
                    val y = ((seeds[i * 4 + 2] + t * speed) % 1f) * h
                    val x = seeds[i * 4] * w + sin(t * 0.8f + i) * 16f
                    drawCircle(Color.White.copy(alpha = 0.7f), radius = 2f + seeds[i * 4 + 3] * 3f, center = Offset(x, y))
                }
            }
            SkyKind.CLOUD -> {
                for (i in 0 until 5) {
                    val speed = 0.012f + seeds[i] * 0.02f
                    val x = (((seeds[100 + i] + t * speed) % 1.3f) - 0.15f) * w
                    val y = h * (0.1f + seeds[110 + i] * 0.22f)
                    drawOval(Color.White.copy(alpha = 0.12f), topLeft = Offset(x, y), size = Size(w * (0.2f + seeds[120 + i] * 0.1f), h * 0.09f))
                }
            }
            SkyKind.FOG -> {
                for (i in 0 until 5) {
                    val y = h * (0.18f + i * 0.15f)
                    val dx = sin(t * 0.12f + i) * w * 0.08f
                    drawRect(Color.White.copy(alpha = 0.08f), topLeft = Offset(dx, y), size = Size(w, h * 0.12f))
                }
            }
            else -> {}
        }

        // Açık gecede yıldızlar
        if (night && (kind == SkyKind.CLEAR || kind == SkyKind.CLOUD || kind == SkyKind.NONE)) {
            for (i in 0 until 90) {
                val x = seeds[(i * 5) % 600] * w
                val y = seeds[(i * 5 + 1) % 600] * h * 0.6f
                val alpha = 0.35f + 0.65f * abs(sin(t * (0.6f + seeds[(i * 5 + 2) % 600] * 1.4f) + i))
                drawCircle(Color.White.copy(alpha = alpha), radius = 1.2f + seeds[(i * 5 + 3) % 600] * 1.4f, center = Offset(x, y))
            }
        }

        // Yazıların okunması için hafif karartma
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.55f)),
                startY = 0f,
                endY = h,
            ),
        )
    }
}

// İzlemeye devam et kartı: içeriğin kapağı, adı, uygulama adı ve ilerleme çizgisi.
@Composable
private fun ContinueCard(entry: LastPlayed, appLabel: String, width: Dp, onFocus: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .width(width)
            .height(128.dp)
            .tvFocusable(shape, onFocus = onFocus, onClick = onClick)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.25f)),
    ) {
        ArtworkImage(entry.artworkPath, Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                entry.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                appLabel,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        entry.progress?.let { progress ->
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress)
                    .height(4.dp)
                    .background(Color.White),
            )
        }
        Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.25f), shape))
    }
}

@Composable
private fun ArtworkImage(path: String?, modifier: Modifier) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
            }
        }
    }
    val image = bitmap
    if (image != null) {
        Image(bitmap = image, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(Color.White.copy(alpha = 0.08f)))
    }
}

@Composable
private fun AccessChip(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        color = Color.White,
        fontSize = 14.sp,
        modifier = Modifier
            .tvFocusable(shape, onClick = onClick)
            .glass(shape, alpha = 0.14f)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

// Yuvarlak uçlu cam hap: uygulamanın ikonu ve adı. Odaklanınca beyaza döner ve büyür.
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun DockPill(
    app: LaunchApp,
    focusRequester: FocusRequester?,
    onFocus: () -> Unit,
    onColor: (Color) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val pill = RoundedCornerShape(50)
    Row(
        Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                shadowElevation = 0f
                this.shape = pill
                clip = false
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .clip(pill)
            .background(if (focused) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f))
            .padding(start = 10.dp, end = 26.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.packageName, Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)), onColor)
        Spacer(Modifier.width(16.dp))
        Text(
            app.label,
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Raftaki uygulama: odaklanınca büyür, parıltı alır ve ortamın rengini ekranın arkasına yayar.
@Composable
private fun DockTile(
    app: LaunchApp,
    focusRequester: FocusRequester?,
    onFocus: () -> Unit,
    onColor: (Color) -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (focused) 1.16f else 1f, animationSpec = tween(220), label = "tileScale")
    val tileShape = RoundedCornerShape(40.dp)
    Box(
        Modifier
            .size(150.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (focused) 40f else 0f
                this.shape = tileShape
                clip = false
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        AppIcon(app.packageName, Modifier.fillMaxSize().clip(tileShape), onColor)
        if (focused) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(tileShape)
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent))),
            )
        }
    }
}

@Composable
private fun AppIcon(packageName: String, modifier: Modifier, onColor: (Color) -> Unit) {
    val context = LocalContext.current
    val loaded by produceState<Pair<ImageBitmap, Color>?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val big = drawable.toBitmap(width = 256, height = 256).asImageBitmap()
                Pair(big, averageColor(drawable.toBitmap(width = 8, height = 8)))
            }.getOrNull()
        }
    }
    LaunchedEffect(loaded) {
        loaded?.let { onColor(it.second) }
    }
    val icon = loaded?.first
    if (icon != null) {
        Image(bitmap = icon, contentDescription = null, modifier = modifier)
    } else {
        Box(modifier.background(Color.White.copy(alpha = 0.12f)))
    }
}

// İkonun ortalama rengi; arka planda koyulaştırılmış olarak kullanılır.
private fun averageColor(bitmap: android.graphics.Bitmap): Color {
    var r = 0f
    var g = 0f
    var b = 0f
    var n = 0
    for (x in 0 until bitmap.width) {
        for (y in 0 until bitmap.height) {
            val px = bitmap.getPixel(x, y)
            if (android.graphics.Color.alpha(px) < 128) continue
            r += android.graphics.Color.red(px)
            g += android.graphics.Color.green(px)
            b += android.graphics.Color.blue(px)
            n++
        }
    }
    if (n == 0) return DefaultGlow
    return Color(
        red = r / n / 255f * 0.6f,
        green = g / n / 255f * 0.6f,
        blue = b / n / 255f * 0.6f,
    )
}

@Composable
private fun CityPicker(onPick: (Place) -> Unit, onLocate: () -> Unit, onClose: () -> Unit) {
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
            .background(Color.Black.copy(alpha = 0.6f))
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
                .background(Color(0xE6151A2E))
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
            val locateShape = RoundedCornerShape(50)
            Text(
                "📍  Konumumu bul",
                color = Color.White,
                fontSize = 18.sp,
                modifier = Modifier
                    .tvFocusable(locateShape, onClick = onLocate)
                    .glass(locateShape, alpha = 0.12f)
                    .padding(horizontal = 22.dp, vertical = 12.dp),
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
                    .glass(RoundedCornerShape(16.dp), alpha = 0.08f)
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
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .tvFocusable(shape) { onPick(place) }
                            .glass(shape, alpha = 0.07f)
                            .padding(18.dp),
                    ) {
                        Text(
                            place.name,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (place.region.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                place.region,
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

// Buzlu cam: yarı saydam dolgu, üstten alta sönen parıltı ve ince ışıklı kenar.
private fun Modifier.glass(shape: Shape, alpha: Float): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = alpha + 0.12f), Color.White.copy(alpha = alpha * 0.4f)),
        ),
    )
    .border(
        1.dp,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.08f))),
        shape,
    )

// Kumanda odağı: odaklanan öğe hafifçe büyür ve beyaz ışıklı çerçeve alır.
private fun Modifier.tvFocusable(shape: Shape, onFocus: () -> Unit = {}, onClick: () -> Unit): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (focused) 1.06f else 1f, label = "focusScale")
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .onFocusChanged {
            focused = it.isFocused
            if (it.isFocused) onFocus()
        }
        .border(if (focused) 2.dp else 0.dp, if (focused) Color.White.copy(alpha = 0.9f) else Color.Transparent, shape)
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        )
}
