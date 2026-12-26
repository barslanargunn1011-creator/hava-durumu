package com.barslan.arac

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Bütün araçlar ve seçili olan. */
data class Data(val cars: List<Car> = emptyList(), val sel: Long = 0) {
    val car: Car? get() = cars.firstOrNull { it.id == sel } ?: cars.firstOrNull()
    fun put(c: Car) = copy(cars = if (cars.any { it.id == c.id }) cars.map { if (it.id == c.id) c else it } else cars + c)
}

/** Veriler uygulamanın kendi klasöründe JSON olarak durur; Yedekle uygulaması da oradan yedekler. */
object Store {
    private fun f(c: Context) = File(c.filesDir, "arac.json")
    fun docDir(c: Context) = File(c.filesDir, "belge").apply { mkdirs() }

    @Synchronized fun load(c: Context): Data {
        if (!f(c).exists()) return Data()
        return runCatching { JSONObject(f(c).readText()).let { o -> Data(o.arr("cars") { car(it) }, o.optLong("sel")) } }.getOrElse {
            // Okunamayan dosyanın üstüne yazılıp kayıtlar kaybolmasın
            f(c).copyTo(File(c.filesDir, "arac-bozuk-${System.currentTimeMillis()}.json"), true); Data()
        }
    }
    @Synchronized fun save(c: Context, d: Data) {
        val t = File(c.filesDir, "arac.json.tmp")
        t.writeText(JSONObject().put("sel", d.sel).put("cars", JSONArray(d.cars.map { json(it) })).toString())
        t.renameTo(f(c)); MiniWidget.refresh(c)
    }

    private fun <T> JSONObject.arr(k: String, f: (JSONObject) -> T): List<T> = optJSONArray(k)?.let { a -> (0 until a.length()).map { f(a.getJSONObject(it)) } }.orEmpty()
    private fun fuel(s: String) = Fuel.entries.firstOrNull { it.name == s }

    private fun json(x: Car) = JSONObject().put("id", x.id).put("name", x.name).put("plate", x.plate).put("fuels", JSONArray(x.fuels.map { it.name })).put("km", x.km)
        .put("guess", x.petrolGuess).put("mtv", x.mtv).put("mtvOn", x.mtvOn).put("mtvPaid", JSONArray(x.mtvPaid.toList()))
        .put("fills", JSONArray(x.fills.map { JSONObject().put("id", it.id).put("d", it.date).put("km", it.km).put("f", it.fuel.name).put("l", it.litre).put("p", it.price).put("t", it.total)
            .put("full", it.full).put("miss", it.missed).put("to", it.to?.name ?: "") }))
        .put("sw", JSONArray(x.switches.map { JSONObject().put("id", it.id).put("d", it.date).put("km", it.km).put("to", it.to.name) }))
        .put("maints", JSONArray(x.maints.map { JSONObject().put("id", it.id).put("n", it.name).put("ek", it.everyKm).put("em", it.everyMonths).put("lk", it.lastKm).put("ld", it.lastDate) }))
        .put("dates", JSONArray(x.dates.map { JSONObject().put("id", it.id).put("n", it.name).put("d", it.date) }))
        .put("exp", JSONArray(x.expenses.map { JSONObject().put("id", it.id).put("d", it.date).put("c", it.cat).put("a", it.amount).put("km", it.km).put("s", it.shop).put("n", it.note) }))
        .put("docs", JSONArray(x.docs.map { JSONObject().put("id", it.id).put("n", it.name).put("f", it.file).put("d", it.date) }))
        .apply { x.park?.let { put("park", JSONObject().put("la", it.lat).put("ln", it.lng).put("t", it.time).put("a", it.acc).put("n", it.note)) } }

    private fun car(o: JSONObject) = Car(o.getLong("id"), o.optString("name"), o.optString("plate"),
        o.optJSONArray("fuels")?.let { a -> (0 until a.length()).mapNotNull { fuel(a.getString(it)) } }?.ifEmpty { null } ?: listOf(Fuel.BENZIN), o.optInt("km"),
        o.optDouble("guess", 0.0), o.optDouble("mtv", 0.0), o.optBoolean("mtvOn", true), o.optJSONArray("mtvPaid")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty(),
        o.arr("fills") { Fill(it.getLong("id"), it.getLong("d"), it.getInt("km"), fuel(it.optString("f")) ?: Fuel.BENZIN, it.getDouble("l"), it.optDouble("p", 0.0), it.optDouble("t", 0.0),
            it.optBoolean("full", true), it.optBoolean("miss"), fuel(it.optString("to"))) },
        o.arr("sw") { Gecis(it.getLong("id"), it.getLong("d"), it.getInt("km"), fuel(it.optString("to")) ?: Fuel.BENZIN) },
        o.arr("maints") { Maint(it.getLong("id"), it.optString("n"), it.optInt("ek"), it.optInt("em"), it.optInt("lk"), it.optLong("ld")) },
        o.arr("dates") { DateItem(it.getLong("id"), it.optString("n"), it.getLong("d")) },
        o.arr("exp") { Expense(it.getLong("id"), it.getLong("d"), it.optString("c"), it.optDouble("a", 0.0), it.optInt("km"), it.optString("s"), it.optString("n")) },
        o.arr("docs") { Doc(it.getLong("id"), it.optString("n"), it.optString("f"), it.optLong("d")) },
        o.optJSONObject("park")?.let { Park(it.getDouble("la"), it.getDouble("ln"), it.getLong("t"), it.optInt("a"), it.optString("n")) })
}
