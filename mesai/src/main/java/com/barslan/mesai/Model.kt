package com.barslan.mesai

import android.content.Context
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

val TR = Locale("tr", "TR")
val trFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", TR)
val trDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM EEEE", TR)
val trShort: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", TR)
fun money(d: Double): String = String.format(TR, "%,.2f ₺", d)
fun hm(min: Int): String = when { min == 0 -> "0 sa"; min % 60 == 0 -> "${min / 60} sa"; min < 60 -> "$min dk"; else -> "${min / 60} sa ${min % 60} dk" }
fun num(d: Double): String = if (d == 0.0) "" else if (d % 1.0 == 0.0) d.toLong().toString() else String.format(Locale.US, "%.2f", d).trimEnd('0').replace('.', ',')
fun gun(d: Double): String = (if (d == 0.0) "0" else num(d)) + " gün"
/** "45.000", "45.000,50" ve "45000.50" yazımlarının hepsi kabul edilir. */
fun parseNum(s: String): Double? {
    val t = s.trim().replace(" ", "")
    val n = if (t.contains(',')) t.replace(".", "").replace(',', '.')
    else if (Regex("\\d{1,3}(\\.\\d{3})+").matches(t)) t.replace(".", "") else t
    return n.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
}
fun ymText(ym: YearMonth): String = ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", TR)).replaceFirstChar { it.titlecase(TR) }

/** Resmî tatiller. Dinî bayramlar Diyanet takviminden; arifeler ve 28 Ekim saat 13.00'ten sonra tatildir. */
object Holidays {
    private val fixed = mapOf(
        (1 to 1) to "Yılbaşı", (4 to 23) to "Ulusal Egemenlik ve Çocuk Bayramı", (5 to 1) to "Emek ve Dayanışma Günü",
        (5 to 19) to "Atatürk'ü Anma, Gençlik ve Spor Bayramı", (7 to 15) to "Demokrasi ve Millî Birlik Günü",
        (8 to 30) to "Zafer Bayramı", (10 to 28) to "Cumhuriyet Bayramı arifesi", (10 to 29) to "Cumhuriyet Bayramı"
    )
    private val religious: Map<LocalDate, String> = buildMap {
        fun add(arife: String, name: String, days: Int) {
            val a = LocalDate.parse(arife)
            put(a, "$name arifesi")
            for (i in 1..days) put(a.plusDays(i.toLong()), "$name $i. gün")
        }
        add("2026-03-19", "Ramazan Bayramı", 3); add("2026-05-26", "Kurban Bayramı", 4)
        add("2027-03-08", "Ramazan Bayramı", 3); add("2027-05-15", "Kurban Bayramı", 4)
    }
    fun on(d: LocalDate): String? = listOfNotNull(religious[d], fixed[d.monthValue to d.dayOfMonth]).joinToString(" · ").ifEmpty { null }
    fun half(d: LocalDate): Boolean = on(d)?.endsWith("arifesi") == true
    fun year(y: Int): List<Pair<LocalDate, String>> {
        val s = LocalDate.of(y, 1, 1)
        return (0 until s.lengthOfYear()).map { s.plusDays(it.toLong()) }.mapNotNull { d -> on(d)?.let { d to it } }
    }
}

const val WEEKDAY = 0; const val REST = 1; const val HOLIDAY = 2
val TYPE_NAMES = listOf("Hafta içi", "Hafta tatili", "Resmî tatil")

enum class Leave(val code: String, val title: String) {
    YILLIK("Y", "Yıllık izin"), RAPOR("R", "Rapor"), UCRETSIZ("U", "Ücretsiz"), MAZERET("M", "Mazeret"), SAATLIK("S", "Saatlik");
    companion object { fun of(c: String) = entries.firstOrNull { it.code == c } }
}

val SHIFT_NAMES = linkedMapOf('G' to "Gündüz", 'A' to "Akşam", 'N' to "Gece", 'I' to "Tatil")

data class Expense(val cat: String, val amount: Double)
val EXPENSE_CATS = listOf("Yol", "Yemek", "Yakıt", "Konaklama", "Malzeme", "Diğer")

/** Bir günün kaydı. [type] -1: otomatik (tatile ve vardiyaya göre). Saatler gece yarısından dakika, -1: girilmedi. */
data class Day(
    val ot: Int = 0, val type: Int = -1, val from: Int = -1, val to: Int = -1,
    val leave: String = "", val leaveMin: Int = 0, val shift: String = "",
    val expenses: List<Expense> = emptyList(), val note: String = ""
) {
    val empty get() = this == Day()
    fun json() = JSONObject().put("o", ot).put("t", type).put("f", from).put("e", to).put("l", leave).put("lm", leaveMin).put("s", shift)
        .put("n", note).put("x", JSONArray().apply { expenses.forEach { put(JSONObject().put("c", it.cat).put("a", it.amount)) } })
    companion object {
        fun from(o: JSONObject) = Day(o.optInt("o"), o.optInt("t", -1), o.optInt("f", -1), o.optInt("e", -1), o.optString("l"), o.optInt("lm"),
            o.optString("s"), o.optJSONArray("x")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { x -> Expense(x.optString("c"), x.optDouble("a", 0.0)) } } }.orEmpty(),
            o.optString("n"))
    }
}

data class Settings(
    val salary: Double = 0.0, val net: Boolean = true, val hourly: Boolean = false, val hoursMonth: Double = 225.0,
    val rates: List<Double> = listOf(1.5, 1.5, 1.0), val restDays: Set<Int> = setOf(7), val cutDay: Int = 1,
    val start: Long = 0, val leaveLeft: Double = -1.0, val leaveLeftOn: Long = 0, val cutHourly: Boolean = false,
    val rota: String = "", val rotaStart: Long = 0, val remind: Boolean = false, val remindHour: Int = 19,
    val params: List<Params> = emptyList()
) {
    val monthly get() = if (hourly) salary * hoursMonth else salary
    val hour get() = if (hourly) salary else if (hoursMonth > 0) salary / hoursMonth else 0.0
    /** Yılın katsayıları; tanımlı olmayan yılda en yakın yıl. */
    fun p(year: Int): Params {
        val all = Bordro.DEFAULTS.map { d -> params.firstOrNull { it.year == d.year } ?: d }
        return all.minBy { kotlin.math.abs(it.year - year) }
    }
    fun shiftOf(d: LocalDate, day: Day?): Char? {
        day?.shift?.firstOrNull()?.let { return it }
        // Düzen başlangıcından önceki günlerin mesai türü değişmesin
        if (rota.isEmpty() || rotaStart == 0L || d.toEpochDay() < rotaStart) return null
        return rota[Math.floorMod(d.toEpochDay() - rotaStart, rota.length.toLong()).toInt()]
    }
    fun isRest(d: LocalDate, day: Day?): Boolean = shiftOf(d, day)?.let { it == 'I' } ?: (d.dayOfWeek.value in restDays)
    fun typeOf(d: LocalDate, day: Day?): Int = when {
        day != null && day.type >= 0 -> day.type
        Holidays.on(d) != null -> HOLIDAY
        isRest(d, day) -> REST
        else -> WEEKDAY
    }
    fun earn(d: LocalDate, day: Day): Double = day.ot / 60.0 * hour * rates[typeOf(d, day)]
    /** Puantaj dönemi: başlangıç 21 ise Ocak dönemi 21 Aralık – 20 Ocak'tır. */
    fun period(ym: YearMonth): Pair<LocalDate, LocalDate> =
        if (cutDay <= 1) ym.atDay(1) to ym.atEndOfMonth() else ym.minusMonths(1).atDay(cutDay) to ym.atDay(cutDay - 1)
    fun periodOf(d: LocalDate): YearMonth = YearMonth.from(d).let { if (cutDay > 1 && d.dayOfMonth >= cutDay) it.plusMonths(1) else it }

    fun json() = JSONObject().put("salary", salary).put("net", net).put("hourly", hourly).put("hoursMonth", hoursMonth)
        .put("rates", JSONArray(rates)).put("rest", JSONArray(restDays.toList())).put("cut", cutDay).put("start", start)
        .put("left", leaveLeft).put("leftOn", leaveLeftOn).put("cutHourly", cutHourly).put("rota", rota).put("rotaStart", rotaStart)
        .put("remind", remind).put("remindHour", remindHour)
        .put("params", JSONArray().apply { params.forEach { put(JSONObject().put("y", it.year).put("m", it.minGross).put("k1", it.kidem1).put("k2", it.kidem2).put("l", JSONArray(it.limits))) } })

    companion object {
        private fun JSONArray.doubles() = (0 until length()).map { getDouble(it) }
        fun from(o: JSONObject): Settings {
            val d = Settings()
            return Settings(o.optDouble("salary", 0.0), o.optBoolean("net", true), o.optBoolean("hourly"), o.optDouble("hoursMonth", 225.0),
                o.optJSONArray("rates")?.doubles()?.takeIf { it.size == 3 } ?: d.rates,
                o.optJSONArray("rest")?.doubles()?.map { it.toInt() }?.toSet() ?: d.restDays, o.optInt("cut", 1).coerceIn(1, 28), o.optLong("start"),
                o.optDouble("left", -1.0), o.optLong("leftOn"), o.optBoolean("cutHourly"), o.optString("rota"), o.optLong("rotaStart"),
                o.optBoolean("remind"), o.optInt("remindHour", 19),
                o.optJSONArray("params")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { x ->
                    Params(x.getInt("y"), x.getDouble("m"), x.getDouble("k1"), x.getDouble("k2"), x.getJSONArray("l").doubles()) } }.orEmpty())
        }
    }
}

typealias Days = Map<Long, Day>

/** Bir dönemin toplamları. */
class Sum(days: Days, val st: Settings, val from: LocalDate, val to: LocalDate, ym: YearMonth?) {
    val list = days.entries.filter { it.key in from.toEpochDay()..to.toEpochDay() }.sortedBy { it.key }.map { LocalDate.ofEpochDay(it.key) to it.value }
    val byType = IntArray(3).also { a -> list.forEach { (d, x) -> if (x.ot > 0) a[st.typeOf(d, x)] += x.ot } }
    val minutes = byType.sum()
    val payByType = byType.mapIndexed { i, m -> m / 60.0 * st.hour * st.rates[i] }
    val pay = payByType.sum()
    fun leave(l: Leave) = list.count { it.second.leave == l.code }
    val hourlyLeave = list.filter { it.second.leave == Leave.SAATLIK.code }.sumOf { it.second.leaveMin }
    val expense = list.sumOf { d -> d.second.expenses.sumOf { it.amount } }
    val cut = leave(Leave.UCRETSIZ) * st.monthly / 30 + if (st.cutHourly) hourlyLeave / 60.0 * st.hour else 0.0
    /** Maaş + mesai − kesinti; ücret nasıl girildiyse (net ya da brüt) öyle. */
    val total = maxOf(0.0, st.monthly + pay - cut)
    /** Ücret brütse tahmini net: yılın önceki aylarında düz maaş alındığı varsayılır. */
    val net: Double? = if (st.net || ym == null) null else {
        val p = st.p(ym.year); val m = ym.monthValue
        Bordro.pay(total, Bordro.pay(st.monthly, 0.0, 1, p).matrah * (m - 1), m, p).net
    }
}

/** Yıllık izin durumu. */
class LeaveState(val left: Double, val entitled: Int, val years: Int, val next: LocalDate?, val used: Int)

fun leaveState(days: Days, st: Settings, today: LocalDate): LeaveState? {
    if (st.start == 0L && st.leaveLeft < 0) return null
    val begin = if (st.start != 0L) LocalDate.ofEpochDay(st.start) else null
    val years = begin?.let { maxOf(0, java.time.Period.between(it, today).years) } ?: 0
    val lastAnn = begin?.plusYears(years.toLong())
    // Bakiye elle girildiyse o günden, girilmediyse son yıl dönümünden itibaren sayılır
    val since = if (st.leaveLeft >= 0) st.leaveLeftOn else lastAnn?.toEpochDay() ?: 0L
    val used = days.count { it.value.leave == Leave.YILLIK.code && it.key >= since }
    val gained = if (st.leaveLeft < 0) Bordro.annualLeave(years) else if (begin == null) 0 else
        (1..years).filter { begin.plusYears(it.toLong()).toEpochDay() > st.leaveLeftOn }.sumOf { Bordro.annualLeave(it) }
    return LeaveState(maxOf(0.0, st.leaveLeft) + gained - used, Bordro.annualLeave(maxOf(1, years)), years, begin?.plusYears(years + 1L), used)
}

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("mesai", Context.MODE_PRIVATE)
    fun days(c: Context): Days = runCatching {
        val o = JSONObject(prefs(c).getString("days", "{}")!!)
        o.keys().asSequence().associate { it.toLong() to Day.from(o.getJSONObject(it)) }
    }.getOrDefault(emptyMap())

    fun saveDays(c: Context, d: Days) {
        val o = JSONObject(); d.forEach { (k, v) -> if (!v.empty) o.put(k.toString(), v.json()) }
        prefs(c).edit().putString("days", o.toString()).apply()
        Widget.refresh(c)
    }
    fun settings(c: Context): Settings = runCatching { Settings.from(JSONObject(prefs(c).getString("settings", "{}")!!)) }.getOrDefault(Settings())
    fun saveSettings(c: Context, s: Settings) { prefs(c).edit().putString("settings", s.json().toString()).apply(); Widget.refresh(c) }
    /** Çalışan sayacın başlangıcı (ms); 0: kapalı. */
    fun timer(c: Context): Long = prefs(c).getLong("timer", 0)
    fun setTimer(c: Context, ms: Long) = prefs(c).edit().putLong("timer", ms).apply()
    /** Sayacı durdurur, süreyi başladığı güne ekler; eklenen dakikayı döndürür. */
    fun stopTimer(c: Context): Int {
        val t = timer(c); if (t == 0L) return 0
        setTimer(c, 0)
        val min = ((System.currentTimeMillis() - t) / 60_000).toInt().coerceIn(0, 24 * 60)
        if (min > 0) addMinutes(c, java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay(), min)
        return min
    }
    fun addMinutes(c: Context, day: Long, min: Int) {
        val all = days(c); val d = all[day] ?: Day()
        saveDays(c, all + (day to d.copy(ot = (d.ot + min).coerceAtMost(24 * 60), from = -1, to = -1)))
    }
}
