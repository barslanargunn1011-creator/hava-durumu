package com.barslan.baslatici

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.session.MediaController
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

val TR: Locale = Locale("tr", "TR")

/* ---------------- Ayarlar ---------------- */

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    private fun b(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun i(k: String, d: Int) = sp.getInt(k, d)
    private fun s(k: String, d: String) = sp.getString(k, d) ?: d
    private fun list(k: String) = s(k, "").split("|").filter { it.isNotBlank() }

    var classic: Boolean get() = b("classic", true); set(v) = sp.edit().putBoolean("classic", v).apply()
    var cols: Int get() = i("cols", 5); set(v) = sp.edit().putInt("cols", v).apply()
    var rows: Int get() = i("rows", 6); set(v) = sp.edit().putInt("rows", v).apply()
    var dblTap: Boolean get() = b("dblTap", true); set(v) = sp.edit().putBoolean("dblTap", v).apply()
    var iconScale: Int get() = i("iconScale", 100); set(v) = sp.edit().putInt("iconScale", v).apply()
    var labels: Boolean get() = b("labels", true); set(v) = sp.edit().putBoolean("labels", v).apply()
    var themed: Boolean get() = b("themed", false); set(v) = sp.edit().putBoolean("themed", v).apply()
    var clockWidget: Boolean get() = b("clockWidget", true); set(v) = sp.edit().putBoolean("clockWidget", v).apply()
    var badges: Boolean get() = b("badges", true); set(v) = sp.edit().putBoolean("badges", v).apply()

    /** Ana ekran sırası: uygulama anahtarı, "folder:ID", "w:ID" (widget) ya da "#" (sayfa sonu). */
    var home: List<String>
        get() = if (sp.contains("home2")) s("home2", "").split("\n").filter { it.isNotBlank() }
            else listOf("w:-1") + list("home")
        set(v) = sp.edit().putString("home2", v.joinToString("\n")).apply()

    var folders: List<Folder>
        get() = runCatching {
            val arr = JSONArray(s("folders", "[]"))
            (0 until arr.length()).map { k ->
                val o = arr.getJSONObject(k)
                val a = o.optJSONArray("apps") ?: JSONArray()
                Folder(o.getString("id"), o.optString("name", "Klasör"), (0 until a.length()).map { a.getString(it) }, o.optInt("size", 1))
            }
        }.getOrDefault(emptyList())
        set(v) = sp.edit().putString("folders", JSONArray(v.map {
            JSONObject().put("id", it.id).put("name", it.name).put("apps", JSONArray(it.apps)).put("size", it.size)
        }).toString()).apply()
    var dock: List<String> get() = list("dock"); set(v) = sp.edit().putString("dock", v.joinToString("|")).apply()
    var recent: List<String> get() = list("recent"); set(v) = sp.edit().putString("recent", v.joinToString("|")).apply()

    fun addRecent(key: String) {
        recent = (listOf(key) + recent.filter { it != key }).take(10)
    }

    /** Ana ekrandaki widget'lar: id ve sayfa numarası. */
    var widgets: List<Pair<Int, Int>>
        get() = s("widgets", "-1:0").split(";").mapNotNull {
            val p = it.split(":")
            if (p.size == 2) p[0].toIntOrNull()?.let { id -> id to (p[1].toIntOrNull() ?: 0) } else null
        }
        set(v) = sp.edit().putString("widgets", v.joinToString(";") { "${it.first}:${it.second}" }).apply()

    var lockOn: Boolean get() = b("lockOn", true); set(v) = sp.edit().putBoolean("lockOn", v).apply()
    var lockStyle: Int get() = i("lockStyle", 2); set(v) = sp.edit().putInt("lockStyle", v).apply()
    var lockColor: Int get() = i("lockColor", 0); set(v) = sp.edit().putInt("lockColor", v).apply()
    var lockNotifs: Boolean get() = b("lockNotifs", true); set(v) = sp.edit().putBoolean("lockNotifs", v).apply()
    var lockDim: Boolean get() = b("lockDim", true); set(v) = sp.edit().putBoolean("lockDim", v).apply()
    var chargeAnim: Boolean get() = b("chargeAnim", true); set(v) = sp.edit().putBoolean("chargeAnim", v).apply()
    var headsetCard: Boolean get() = b("headsetCard", true); set(v) = sp.edit().putBoolean("headsetCard", v).apply()
    var scoreNotif: Boolean get() = b("scoreNotif", true); set(v) = sp.edit().putBoolean("scoreNotif", v).apply()
    var goalAlert: Boolean get() = b("goalAlert", true); set(v) = sp.edit().putBoolean("goalAlert", v).apply()

    var city: String get() = s("city", ""); set(v) = sp.edit().putString("city", v).apply()
    var cityChosen: Boolean get() = b("cityChosen", false); set(v) = sp.edit().putBoolean("cityChosen", v).apply()
    var lat: Float get() = sp.getFloat("lat", 41.01f); set(v) = sp.edit().putFloat("lat", v).apply()
    var lon: Float get() = sp.getFloat("lon", 28.98f); set(v) = sp.edit().putFloat("lon", v).apply()

    var teamId: String get() = s("teamId", ""); set(v) = sp.edit().putString("teamId", v).apply()
    var teamName: String get() = s("teamName", ""); set(v) = sp.edit().putString("teamName", v).apply()
    var teamSlug: String get() = s("teamSlug", ""); set(v) = sp.edit().putString("teamSlug", v).apply()
    var teamLogo: String get() = s("teamLogo", ""); set(v) = sp.edit().putString("teamLogo", v).apply()

    var weatherJson: String get() = s("weather", ""); set(v) = sp.edit().putString("weather", v).apply()
    var weatherTime: Long get() = sp.getLong("weatherTime", 0); set(v) = sp.edit().putLong("weatherTime", v).apply()
}

val LOCK_COLORS = listOf(
    0xFFFFFFFF, 0xFFFFF1DC, 0xFFB5DCFF, 0xFFFFC7DA, 0xFFC1F2CF, 0xFFFFCB94, 0xFFE0D1FF, 0xFF1C1C1E
)
val LOCK_STYLES = listOf("Klasik", "Kalın", "Dikey", "Sola yaslı", "Ayrık", "Analog")

/* ---------------- Ortak durum ---------------- */

data class Notif(
    val key: String, val pkg: String, val app: String, val title: String, val text: String,
    val time: Long, val intent: PendingIntent?, val num: Int = 1
)

/** size: 0 = küçük (1×1), 1 = büyük 2×2 (iri simgeler), 2 = büyük 2×2 (3×3 görünüm) */
data class Folder(val id: String, val name: String, val apps: List<String>, val size: Int = 1)

data class Media(
    val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val pkg: String,
    val controller: MediaController
)

data class Battery(val level: Int, val charging: Boolean)
data class Headset(val name: String, val battery: Int, val wired: Boolean)

data class WeatherNow(val temp: Int, val code: Int, val day: Boolean, val max: Int, val min: Int, val city: String)

data class Live(
    val id: String, val league: String, val home: String, val away: String,
    val homeLogo: String, val awayLogo: String, val homeScore: String, val awayScore: String,
    val state: String, val clock: String, val time: Long
)

object Bus {
    val notifs = MutableStateFlow<List<Notif>>(emptyList())
    val media = MutableStateFlow<Media?>(null)
    val weather = MutableStateFlow<WeatherNow?>(null)
    val live = MutableStateFlow<Live?>(null)
    val battery = MutableStateFlow(Battery(0, false))
    val headset = MutableSharedFlow<Headset>(extraBufferCapacity = 4)
    val charge = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val listenerOn = MutableStateFlow(false)
    val scoreKick = MutableStateFlow(0)
    @Volatile var lockVisible = false
}

/* ---------------- Ağ ve resimler ---------------- */

suspend fun getJson(url: String): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10000
    c.readTimeout = 10000
    try {
        JSONObject(c.inputStream.bufferedReader().use { it.readText() })
    } finally {
        c.disconnect()
    }
}

object Img {
    private val mem = LruCache<String, Bitmap>(80)

    suspend fun load(ctx: Context, url: String, size: Int = 160): Bitmap? {
        if (url.isBlank()) return null
        mem.get(url)?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(ctx.cacheDir, "img_" + url.hashCode().toString().replace('-', 'n'))
                if (!f.exists() || f.length() == 0L) {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.connectTimeout = 10000
                    c.readTimeout = 10000
                    try {
                        c.inputStream.use { input -> f.outputStream().use { input.copyTo(it) } }
                    } finally {
                        c.disconnect()
                    }
                }
                val raw = BitmapFactory.decodeFile(f.path) ?: return@runCatching null
                if (raw.width > size) Bitmap.createScaledBitmap(raw, size, raw.height * size / raw.width, true) else raw
            }.getOrNull()
        }
        if (bmp != null) mem.put(url, bmp)
        return bmp
    }
}

fun Drawable.toBitmap(w: Int, h: Int): Bitmap {
    if (this is BitmapDrawable && bitmap != null && bitmap.width == w && bitmap.height == h) return bitmap
    val b = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val old = copyBounds()
    setBounds(0, 0, w, h)
    draw(c)
    bounds = old
    return b
}

/* ---------------- HyperOS köşe şekli (süper elips) ---------------- */

fun squirclePoints(w: Float, h: Float, n: Double = 4.4, steps: Int = 120): List<Pair<Float, Float>> {
    val a = w / 2f
    val b = h / 2f
    return (0 until steps).map { k ->
        val t = 2 * PI * k / steps
        val c = cos(t)
        val s = sin(t)
        val x = a + a * (sign(c) * abs(c).pow(2.0 / n)).toFloat()
        val y = b + b * (sign(s) * abs(s).pow(2.0 / n)).toFloat()
        x to y
    }
}

/* ---------------- Hava durumu ---------------- */

object Weather {
    fun cached(ctx: Context): WeatherNow? {
        val p = Prefs(ctx)
        if (!p.cityChosen) return null
        val j = runCatching { JSONObject(p.weatherJson) }.getOrNull() ?: return null
        return WeatherNow(
            j.optInt("t"), j.optInt("c"), j.optBoolean("d", true), j.optInt("mx"), j.optInt("mn"), p.city
        )
    }

    suspend fun refresh(ctx: Context, force: Boolean = false): WeatherNow? {
        val p = Prefs(ctx)
        if (!p.cityChosen) { Bus.weather.value = null; return null }
        if (Bus.weather.value == null) Bus.weather.value = cached(ctx)
        if (!force && System.currentTimeMillis() - p.weatherTime < 30 * 60_000L && Bus.weather.value != null) {
            return Bus.weather.value
        }
        return runCatching {
            val j = getJson(
                "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
                    "&current=temperature_2m,weather_code,is_day" +
                    "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
            )
            val cur = j.getJSONObject("current")
            val d = j.getJSONObject("daily")
            val w = WeatherNow(
                Math.round(cur.getDouble("temperature_2m")).toInt(),
                cur.getInt("weather_code"),
                cur.optInt("is_day", 1) == 1,
                Math.round(d.getJSONArray("temperature_2m_max").getDouble(0)).toInt(),
                Math.round(d.getJSONArray("temperature_2m_min").getDouble(0)).toInt(),
                p.city
            )
            p.weatherJson = JSONObject().put("t", w.temp).put("c", w.code).put("d", w.day)
                .put("mx", w.max).put("mn", w.min).toString()
            p.weatherTime = System.currentTimeMillis()
            Bus.weather.value = w
            w
        }.getOrElse { Bus.weather.value }
    }

    suspend fun searchCity(q: String): List<Triple<String, Float, Float>> = runCatching {
        val j = getJson(
            "https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(q, "UTF-8") +
                "&count=10&language=tr&format=json"
        )
        val r = j.optJSONArray("results") ?: JSONArray()
        (0 until r.length()).mapNotNull { r.optJSONObject(it) }.map {
            val extra = listOf(it.optString("admin1"), it.optString("country")).filter { s -> s.isNotBlank() }
            Triple(
                it.optString("name") + if (extra.isEmpty()) "" else " · " + extra.joinToString(", "),
                it.optDouble("latitude").toFloat(), it.optDouble("longitude").toFloat()
            )
        }
    }.getOrDefault(emptyList())
}

fun weatherText(code: Int): String = when (code) {
    0 -> "Açık"
    1 -> "Az bulutlu"
    2 -> "Parçalı bulutlu"
    3 -> "Kapalı"
    45, 48 -> "Sisli"
    51, 53, 55, 56, 57 -> "Çiseleme"
    61, 63, 65, 66, 67, 80, 81, 82 -> "Yağmurlu"
    71, 73, 75, 77, 85, 86 -> "Karlı"
    95, 96, 99 -> "Gök gürültülü"
    else -> ""
}

/* ---------------- Canlı skor (ESPN) ---------------- */

object Score {
    const val BASE = "https://site.api.espn.com/apis/site/v2/sports/soccer"

    val LEAGUES = listOf(
        "tur.1" to "Süper Lig", "tur.2" to "1. Lig", "eng.1" to "Premier Lig", "esp.1" to "La Liga",
        "ita.1" to "Serie A", "ger.1" to "Bundesliga", "fra.1" to "Ligue 1", "por.1" to "Liga Portugal",
        "ned.1" to "Eredivisie", "bel.1" to "Belçika", "sco.1" to "İskoçya", "ksa.1" to "Suudi Arabistan",
        "usa.1" to "MLS", "bra.1" to "Brezilya", "arg.1" to "Arjantin",
        "uefa.euro" to "Milli takımlar (Avrupa)", "fifa.world" to "Milli takımlar (Dünya)"
    )

    private val CUPS = listOf(
        "uefa.champions", "uefa.europa", "uefa.europa.conf", "tur.cup", "tur.super_cup", "club.friendly",
        "uefa.nations", "fifa.worldq.uefa", "fifa.friendly"
    )

    data class TeamItem(val id: String, val name: String, val logo: String)

    suspend fun teams(slug: String): List<TeamItem> = runCatching {
        val j = getJson("$BASE/$slug/teams")
        val arr = j.optJSONArray("sports")?.optJSONObject(0)?.optJSONArray("leagues")?.optJSONObject(0)
            ?.optJSONArray("teams") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optJSONObject("team") }.map {
            TeamItem(it.optString("id"), it.optString("displayName"), logoOf(it))
        }.sortedBy { it.name }
    }.getOrDefault(emptyList())

    private fun logoOf(team: JSONObject?): String =
        team?.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.isNotBlank() }
            ?: team?.optString("logo")?.takeIf { it.isNotBlank() }
            ?: team?.optString("id")?.takeIf { it.isNotBlank() }?.let { "https://a.espncdn.com/i/teamlogos/soccer/500/$it.png" }
            ?: ""

    suspend fun today(ctx: Context): Live? {
        val p = Prefs(ctx)
        if (p.teamId.isBlank()) return null
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        val now = System.currentTimeMillis()
        val dates = listOf(fmt.format(Date(now)), fmt.format(Date(now - 6 * 3600_000L))).distinct()
        val slugs = (listOf(p.teamSlug).filter { it.isNotBlank() } + CUPS).distinct()
        val found = coroutineScope {
            slugs.flatMap { s -> dates.map { d -> s to d } }.map { (s, d) ->
                async { runCatching { parse(getJson("$BASE/$s/scoreboard?dates=$d"), p.teamId) }.getOrNull() }
            }.awaitAll()
        }.filterNotNull().distinctBy { it.id }
        return found.firstOrNull { it.state == "in" }
            ?: found.filter { it.state == "pre" }.minByOrNull { it.time }
            ?: found.filter { it.state == "post" }.maxByOrNull { it.time }
    }

    private fun parse(j: JSONObject, teamId: String): Live? {
        val evs = j.optJSONArray("events") ?: return null
        val leagueName = j.optJSONArray("leagues")?.optJSONObject(0)?.optString("name").orEmpty()
        for (i in 0 until evs.length()) {
            val ev = evs.optJSONObject(i) ?: continue
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val cs = comp.optJSONArray("competitors") ?: continue
            val all = (0 until cs.length()).mapNotNull { cs.optJSONObject(it) }
            if (all.none { it.optJSONObject("team")?.optString("id") == teamId || it.optString("id") == teamId }) continue
            val home = all.firstOrNull { it.optString("homeAway") == "home" } ?: all.firstOrNull() ?: continue
            val away = all.firstOrNull { it !== home } ?: continue
            val status = comp.optJSONObject("status") ?: ev.optJSONObject("status")
            val type = status?.optJSONObject("type")
            val state = type?.optString("state", "pre") ?: "pre"
            val time = runCatching { Instant.parse(ev.optString("date")).toEpochMilli() }
                .recoverCatching { Instant.parse(ev.optString("date").replace("Z", ":00Z")).toEpochMilli() }
                .getOrDefault(0L)
            val detail = type?.optString("shortDetail").orEmpty()
            val clock = when (state) {
                "in" -> when {
                    detail.equals("HT", true) || detail.contains("Half", true) -> "İY"
                    else -> status?.optString("displayClock")?.takeIf { it.isNotBlank() && it != "0'" } ?: detail
                }
                "post" -> "MS"
                else -> SimpleDateFormat("HH:mm", TR).format(Date(time))
            }
            fun name(c: JSONObject) = c.optJSONObject("team")?.optString("shortDisplayName")?.takeIf { it.isNotBlank() }
                ?: c.optJSONObject("team")?.optString("displayName").orEmpty()
            fun score(c: JSONObject): String = when (val v = c.opt("score")) {
                is JSONObject -> v.optString("displayValue", v.optString("value"))
                null -> ""
                else -> v.toString()
            }.substringBefore('.')
            return Live(
                id = ev.optString("id"),
                league = ev.optJSONObject("league")?.optString("name")?.takeIf { it.isNotBlank() } ?: leagueName,
                home = name(home), away = name(away),
                homeLogo = logoOf(home.optJSONObject("team")), awayLogo = logoOf(away.optJSONObject("team")),
                homeScore = if (state == "pre") "" else score(home),
                awayScore = if (state == "pre") "" else score(away),
                state = state, clock = clock, time = time
            )
        }
        return null
    }

    /** Kilit ekranında/bildirimde gösterilecek mi? */
    fun showable(l: Live?): Boolean {
        if (l == null) return false
        val now = System.currentTimeMillis()
        return when (l.state) {
            "in" -> true
            "pre" -> l.time - now < 3 * 3600_000L
            else -> now - l.time < 3 * 3600_000L
        }
    }
}
