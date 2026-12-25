package com.barslan.havadurumu

import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

const val EV = "ev"
const val IS = "is"
const val FAV = ""

/** Kayıtlı yer: ev, iş yeri ([kind] EV/IS, birer tane) ya da favori. */
data class Saved(val kind: String, val place: Place) {
    val title get() = when (kind) { EV -> "Ev"; IS -> "İş"; else -> place.name }
}

/** Aynı yer mi (yaklaşık 100 m; ayarlarda koordinat kısaltılarak saklanıyor). */
fun Place.same(o: Place) = abs(lat - o.lat) < 0.001 && abs(lon - o.lon) < 0.001

fun loadSaved(prefs: SharedPreferences): List<Saved> = runCatching {
    val a = JSONArray(prefs.getString("saved", "[]"))
    (0 until a.length()).map { a.getJSONObject(it) }.map { Saved(it.getString("k"), Place(it.getString("n"), it.optString("r"), it.getDouble("lat"), it.getDouble("lon"))) }
}.getOrDefault(emptyList())

/** Ev ve iş hep başta durur. */
fun storeSaved(prefs: SharedPreferences, list: List<Saved>): List<Saved> {
    val sorted = list.sortedBy { when (it.kind) { EV -> 0; IS -> 1; else -> 2 } }
    val a = JSONArray()
    sorted.forEach { a.put(JSONObject().put("k", it.kind).put("n", it.place.name).put("r", it.place.region).put("lat", it.place.lat).put("lon", it.place.lon)) }
    prefs.edit().putString("saved", a.toString()).apply()
    return sorted
}

data class Now(val temp: Double, val code: Int, val day: Boolean)

/** Kayıtlı yerlerin şu anki havası; alınamayan yer listede olmaz. */
suspend fun loadNow(places: List<Place>): Map<Place, Now> = coroutineScope {
    places.distinct().map { p ->
        async {
            try {
                val c = get("https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}&current=temperature_2m,weather_code,is_day&timezone=auto").getJSONObject("current")
                p to Now(c.getDouble("temperature_2m"), c.getInt("weather_code"), c.getInt("is_day") == 1)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
        }
    }.awaitAll().filterNotNull().toMap()
}

/** Ev, iş ve favori ikonları; LineIcon ile aynı çizgi kalınlığında. */
@Composable
fun SavedIcon(kind: String, color: Color, size: Dp) {
    if (kind == FAV) { LineIcon(Line.STAR_ON, color, size); return }
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 24f
        val st = Stroke(2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (kind == EV) {
            drawPath(Path().apply { moveTo(3.5f * k, 11.5f * k); lineTo(12f * k, 4f * k); lineTo(20.5f * k, 11.5f * k) }, color, style = st)
            drawPath(Path().apply { moveTo(5.8f * k, 10f * k); lineTo(5.8f * k, 20f * k); lineTo(18.2f * k, 20f * k); lineTo(18.2f * k, 10f * k) }, color, style = st)
            drawPath(Path().apply { moveTo(10f * k, 20f * k); lineTo(10f * k, 14.5f * k); lineTo(14f * k, 14.5f * k); lineTo(14f * k, 20f * k) }, color, style = st)
        } else {
            drawRoundRect(color, Offset(3f * k, 8f * k), Size(18f * k, 12f * k), CornerRadius(2.5f * k), style = st)
            drawPath(Path().apply { moveTo(8.5f * k, 8f * k); lineTo(8.5f * k, 4.5f * k); lineTo(15.5f * k, 4.5f * k); lineTo(15.5f * k, 8f * k) }, color, style = st)
            drawLine(color, Offset(3f * k, 13.5f * k), Offset(21f * k, 13.5f * k), 2f * k, StrokeCap.Round)
        }
    }
}
