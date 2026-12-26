package com.barslan.takvim

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

val TR: Locale = Locale("tr", "TR")
val zone: ZoneId get() = ZoneId.systemDefault()

/** Etkinlik renkleri (iOS takvim renkleri). */
val EVENT_COLORS = longArrayOf(0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF007AFF, 0xFFAF52DE, 0xFFA2845E)
val COLOR_NAMES = listOf("Kırmızı", "Turuncu", "Sarı", "Yeşil", "Mavi", "Mor", "Kahverengi")

const val REPEAT_NONE = 0
const val REPEAT_DAILY = 1
const val REPEAT_WEEKLY = 2
const val REPEAT_MONTHLY = 3
const val REPEAT_YEARLY = 4
val REPEAT_NAMES = listOf("Hiçbir zaman", "Her gün", "Her hafta", "Her ay", "Her yıl")

val ALERT_OPTIONS = listOf(-1, 0, 5, 15, 30, 60, 120, 1440)
fun alertName(m: Int) = when (m) {
    -1 -> "Yok"; 0 -> "Etkinlik anında"; 60 -> "1 saat önce"; 120 -> "2 saat önce"; 1440 -> "1 gün önce"
    else -> "$m dakika önce"
}

data class Event(
    val id: Long,
    val title: String,
    val location: String = "",
    val notes: String = "",
    val allDay: Boolean = false,
    val start: Long,          // epoch ms
    val end: Long,            // epoch ms
    val color: Int = 4,
    val repeat: Int = REPEAT_NONE,
    val alert: Int = 15
) {
    val startDate: LocalDate get() = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
    val endDate: LocalDate get() = Instant.ofEpochMilli(end).atZone(zone).toLocalDate()

    /** Bu etkinlik (tekrarlarıyla) verilen günü kapsıyor mu? Kapsıyorsa o günkü başlangıcını verir. */
    fun occurrenceOn(day: LocalDate): LocalDate? {
        val s = startDate
        val e = endDate
        val span = if (e.isBefore(s)) 0L else ChronoUnit.DAYS.between(s, e)
        if (day.isBefore(s)) return null
        // Tekrarlamayanlarda ve uzun etkinliklerde gün aralığını kontrol et
        for (back in 0..span) {
            val origin = day.minusDays(back)
            if (origin.isBefore(s)) break
            val hits = when (repeat) {
                REPEAT_DAILY -> true
                REPEAT_WEEKLY -> origin.dayOfWeek == s.dayOfWeek
                REPEAT_MONTHLY -> origin.dayOfMonth == s.dayOfMonth
                REPEAT_YEARLY -> origin.dayOfMonth == s.dayOfMonth && origin.month == s.month
                else -> origin == s
            }
            if (hits) return origin
        }
        return null
    }

    /** Verilen gündeki tekrarının başlangıç/bitiş zamanı. */
    fun timesFor(origin: LocalDate): Pair<LocalDateTime, LocalDateTime> {
        val s = Instant.ofEpochMilli(start).atZone(zone).toLocalDateTime()
        val e = Instant.ofEpochMilli(end).atZone(zone).toLocalDateTime()
        val shift = ChronoUnit.DAYS.between(s.toLocalDate(), origin)
        return s.plusDays(shift) to e.plusDays(shift)
    }

    fun toJson() = JSONObject().put("id", id).put("title", title).put("location", location).put("notes", notes)
        .put("allDay", allDay).put("start", start).put("end", end).put("color", color).put("repeat", repeat).put("alert", alert)

    companion object {
        fun from(o: JSONObject) = Event(
            o.getLong("id"), o.optString("title"), o.optString("location"), o.optString("notes"),
            o.optBoolean("allDay"), o.getLong("start"), o.getLong("end"), o.optInt("color", 4),
            o.optInt("repeat", 0), o.optInt("alert", 15)
        )
    }
}

/** Bir BJK maçı. kickoff epoch ms (saat belli değilse gün 00:00 ve timeKnown=false). */
data class Match(
    val kickoff: Long,
    val timeKnown: Boolean,
    val home: String,
    val away: String,
    val bjkHome: Boolean,
    val competition: String,
    val score: String = "",
    val source: String = "",
    /** Günü kesinleşmediyse aralık: "12–14 Oca". Boşsa [date] kesindir. */
    val range: String = ""
) {
    val date: LocalDate get() = Instant.ofEpochMilli(kickoff).atZone(zone).toLocalDate()
    val time: LocalTime get() = Instant.ofEpochMilli(kickoff).atZone(zone).toLocalTime()
    val opponent get() = if (bjkHome) away else home
    val timeText get() = if (timeKnown) "%02d:%02d".format(time.hour, time.minute) else if (range.isNotEmpty()) "$range, günü belli değil" else "Saat belli değil"
    /** "17 Ocak Pazar · 19:00" ya da "12–14 Oca, günü belli değil" */
    val whenText get() = if (range.isNotEmpty()) timeText else "${date.dayOfMonth} ${monthName(date.monthValue)} ${dayName(date.dayOfWeek)} · $timeText"
    val label get() = if (bjkHome) "BJK – ${pretty(away)}" else "${pretty(home)} – BJK"

    /** Oynandıysa skoruyla: "BJK 3-0 Rizespor". */
    val title get() = if (score.isEmpty()) label else if (bjkHome) "BJK $score ${pretty(away)}" else "${pretty(home)} $score BJK"

    /** Beşiktaş'ın sonucu: 1 galibiyet, 0 beraberlik, -1 yenilgi; oynanmadıysa null. */
    val result: Int? get() {
        val (h, a) = score.split("-").mapNotNull { it.trim().toIntOrNull() }.takeIf { it.size == 2 } ?: return null
        return (if (bjkHome) h - a else a - h).coerceIn(-1, 1)
    }

    fun toJson() = JSONObject().put("k", kickoff).put("t", timeKnown).put("h", home).put("a", away)
        .put("bh", bjkHome).put("c", competition).put("s", score).put("src", source).put("r", range)

    companion object {
        fun from(o: JSONObject) = Match(
            o.getLong("k"), o.optBoolean("t", true), o.optString("h"), o.optString("a"),
            o.optBoolean("bh"), o.optString("c"), o.optString("s"), o.optString("src"), o.optString("r")
        )
    }
}

/** Ekranda görünen takım adı: düzgün büyük harf, sponsorsuz ("Corendon Alanyaspor" -> "Alanyaspor"). */
fun pretty(name: String): String = withoutSponsor(turkish(capitals(name)))

/** UEFA ve FIFA adları Türkçe harfsiz veriyor ("Kasimpasa"); kulüp adları doğru yazılışına çevrilir. */
private val TURKISH = ("Beşiktaş Kasımpaşa Başakşehir İstanbul İstanbulspor Göztepe Fenerbahçe Gençlerbirliği Karagümrük Eyüpspor Çorum Çorumspor " +
    "Çaykur Ümraniyespor Bandırmaspor Eskişehirspor Keçiörengücü Keçiören Iğdır Iğdırspor Sarıyer Muşspor Diyarbakır Diyarbakırspor " +
    "Şanlıurfaspor Şanlıurfa Kırklarelispor Kahramanmaraşspor Balıkesirspor Altınordu Ankaragücü Yeşilyurt Yeşilyurtspor Karşıyaka " +
    "Gümüşhanespor İskenderunspor İnegölspor Elazığspor Elazığ Beyoğlu Ağrı Çankaya Kırıkkalespor Kırşehir Kırşehirspor Uşakspor " +
    "Muğlaspor Aydınspor Kütahyaspor Tekirdağspor Çanakkalespor Çankırı Niğde Nevşehir Karabükspor Bartınspor Adıyaman Büyükşehir " +
    "Belediyespor Kulübü").split(" ").associateBy(::plainKey)

private fun plainKey(s: String) = java.text.Normalizer.normalize(s.lowercase(TR).replace('ı', 'i'), java.text.Normalizer.Form.NFD)
    .replace(Regex("\\p{M}"), "")

private fun turkish(name: String) = name.split(" ").joinToString(" ") { TURKISH[plainKey(it)] ?: it }

private fun withoutSponsor(name: String): String {
    if (name.contains("Başakşehir")) return "Başakşehir"
    if (name.startsWith("Amed ")) return "Amedspor"
    if (name.startsWith("Gaziantep F")) return "Gaziantep FK"
    if (name.contains("Çorum")) return "Çorum FK"
    // Adı "...spor" ile bitmeyen kulüpler: önündeki sponsor atılır
    listOf("Kasımpaşa", "Göztepe", "Gençlerbirliği", "Karagümrük", "Fenerbahçe", "Galatasaray", "Keçiörengücü", "Ankaragücü").firstOrNull { name.contains(it) }?.let { return it }
    val words = name.split(" ")
    // Kulüp adı "...spor" ile bitiyorsa önündekiler sponsor ya da şehirdir; "Yeni" adın parçası
    val i = words.indexOfFirst { it.length > 5 && it.endsWith("spor") }
    if (i > 0) return if (words[i - 1] == "Yeni") "Yeni ${words[i]}" else words[i]
    return name
}

private fun capitals(name: String): String {
    val cleaned = name.replace(Regex("\\s+(A\\.Ş\\.|AŞ|A\\.S\\.)$", RegexOption.IGNORE_CASE), "").trim()
    if (cleaned.any { it.isLowerCase() }) return cleaned
    return cleaned.lowercase(TR).split(" ").joinToString(" ") { w ->
        if (w.length <= 2 && w != "ve") w.uppercase(TR) else w.replaceFirstChar { it.titlecase(TR) }
    }
}

/** Resmi tatiller. */
object Holidays {
    private val fixed = mapOf(
        (1 to 1) to "Yılbaşı",
        (4 to 23) to "Ulusal Egemenlik ve Çocuk Bayramı",
        (5 to 1) to "Emek ve Dayanışma Günü",
        (5 to 19) to "Atatürk'ü Anma, Gençlik ve Spor Bayramı",
        (7 to 15) to "Demokrasi ve Millî Birlik Günü",
        (8 to 30) to "Zafer Bayramı",
        (10 to 29) to "Cumhuriyet Bayramı"
    )
    // Diyanet takvimi (arefe yarım gün)
    private val religious: Map<LocalDate, String> = buildMap {
        fun add(arefe: String, name: String, days: Int) {
            val a = LocalDate.parse(arefe)
            put(a, "$name Arifesi")
            for (i in 1..days) put(a.plusDays(i.toLong()), "$name ($i. gün)")
        }
        add("2026-03-19", "Ramazan Bayramı", 3)
        add("2026-05-26", "Kurban Bayramı", 4)
        add("2027-03-08", "Ramazan Bayramı", 3)
        add("2027-05-15", "Kurban Bayramı", 4)
    }

    fun on(day: LocalDate): List<String> = listOfNotNull(fixed[day.monthValue to day.dayOfMonth], religious[day])
}

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("takvim", Context.MODE_PRIVATE)

    @Volatile private var cachedEvents: List<Event>? = null
    @Volatile private var cachedMatches: List<Match>? = null

    fun events(c: Context): List<Event> = cachedEvents ?: runCatching {
        val a = JSONArray(prefs(c).getString("events", "[]"))
        (0 until a.length()).map { Event.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList()).also { cachedEvents = it }

    fun saveEvents(c: Context, list: List<Event>) {
        cachedEvents = list
        prefs(c).edit().putString("events", JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()).apply()
        Changes.notify(c)
    }

    fun upsert(c: Context, e: Event) = saveEvents(c, events(c).filter { it.id != e.id } + e)
    fun delete(c: Context, id: Long) = saveEvents(c, events(c).filter { it.id != id })

    fun matches(c: Context): List<Match> = cachedMatches ?: runCatching {
        val a = JSONArray(prefs(c).getString("matches", "[]"))
        (0 until a.length()).map { Match.from(a.getJSONObject(it)) }.sortedBy { it.kickoff }
    }.getOrDefault(emptyList()).also { cachedMatches = it }

    fun saveMatches(c: Context, list: List<Match>) {
        cachedMatches = list.sortedBy { it.kickoff }
        prefs(c).edit().putString("matches", JSONArray().apply { cachedMatches!!.forEach { put(it.toJson()) } }.toString()).apply()
    }

    fun flag(c: Context, key: String, def: Boolean = true) = prefs(c).getBoolean(key, def)
    fun setFlag(c: Context, key: String, v: Boolean) { prefs(c).edit().putBoolean(key, v).apply(); Changes.notify(c) }
    fun long(c: Context, key: String) = prefs(c).getLong(key, 0L)
    fun setLong(c: Context, key: String, v: Long) = prefs(c).edit().putLong(key, v).apply()
    fun string(c: Context, key: String) = prefs(c).getString(key, "") ?: ""
    fun setString(c: Context, key: String, v: String) = prefs(c).edit().putString(key, v).apply()

    fun showMatches(c: Context) = flag(c, "show_matches")
    fun showHolidays(c: Context) = flag(c, "show_holidays")
    fun matchNotify(c: Context) = flag(c, "match_notify")
}

/** Bir günde gösterilecek her şey. */
data class DayItem(
    val title: String,
    val subtitle: String,
    val color: Long,
    val allDay: Boolean,
    val start: LocalDateTime?,
    val end: LocalDateTime?,
    val event: Event? = null,
    val match: Match? = null,
    val holiday: Boolean = false
)

const val BJK_COLOR = 0xFF1C1C1E
const val HOLIDAY_COLOR = 0xFF34C759

object Agenda {
    fun matchOn(c: Context, day: LocalDate): Match? =
        if (Store.showMatches(c)) Store.matches(c).firstOrNull { it.date == day } else null

    fun items(c: Context, day: LocalDate): List<DayItem> {
        val out = mutableListOf<DayItem>()
        if (Store.showHolidays(c)) Holidays.on(day).forEach { out += DayItem(it, "Resmi tatil", HOLIDAY_COLOR, true, null, null, holiday = true) }
        Birthdays.on(c, day).forEach { b ->
            out += DayItem("${b.name} doğum günü", b.year?.let { "${day.year - it} yaşına giriyor" } ?: "Doğum günü", 0xFFFF2D55, true, null, null)
        }
        matchOn(c, day)?.let { m ->
            val s = if (m.timeKnown) LocalDateTime.of(day, m.time) else null
            out += DayItem(m.title, listOf(m.competition, m.timeText).filter { it.isNotBlank() }.joinToString(" · "),
                BJK_COLOR, !m.timeKnown, s, s?.plusMinutes(105), match = m)
        }
        Store.events(c).forEach { e ->
            val origin = e.occurrenceOn(day) ?: return@forEach
            val (s, en) = e.timesFor(origin)
            val sub = if (e.allDay) "Tüm gün" else "%02d:%02d – %02d:%02d".format(s.hour, s.minute, en.hour, en.minute)
            out += DayItem(e.title.ifBlank { "Yeni Etkinlik" }, listOf(sub, e.location).filter { it.isNotBlank() }.joinToString(" · "),
                EVENT_COLORS[e.color.coerceIn(0, EVENT_COLORS.size - 1)], e.allDay, s, en, event = e)
        }
        return out.sortedWith(compareBy<DayItem> { !it.allDay }.thenBy { it.start })
    }

    fun hasAnything(c: Context, day: LocalDate) =
        (Store.showHolidays(c) && Holidays.on(day).isNotEmpty()) || Store.events(c).any { it.occurrenceOn(day) != null } ||
            Birthdays.on(c, day).isNotEmpty()

    /** Bugünden itibaren sıradaki öğeler (bitmemiş). */
    fun upcoming(c: Context, from: LocalDateTime, days: Int = 14, limit: Int = 6): List<Pair<LocalDate, DayItem>> {
        val out = mutableListOf<Pair<LocalDate, DayItem>>()
        for (i in 0 until days) {
            val d = from.toLocalDate().plusDays(i.toLong())
            items(c, d).forEach { item ->
                val finished = item.end != null && !item.allDay && item.end.isBefore(from)
                if (!finished) out += d to item
            }
            if (out.size >= limit) break
        }
        return out.take(limit)
    }

    /** Bitmiş ama skoru henüz gelmemiş maç var mı? */
    fun scoreMissing(c: Context): Boolean {
        val now = System.currentTimeMillis()
        return Store.matches(c).any { it.score.isEmpty() && it.kickoff + (if (it.timeKnown) 2 else 26) * 3600_000L < now && now - it.kickoff < 200L * 86400_000 }
    }

    fun nextMatch(c: Context): Match? = nextMatches(c, 1).firstOrNull()

    fun nextMatches(c: Context, limit: Int): List<Match> {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        return Store.matches(c).filter { (it.timeKnown && it.kickoff + 2 * 3600_000 > now) || (!it.timeKnown && !it.date.isBefore(today)) }.take(limit)
    }
}

fun monthName(m: Int) = java.time.Month.of(m).getDisplayName(TextStyle.FULL_STANDALONE, TR).replaceFirstChar { it.titlecase(TR) }
fun dayName(d: DayOfWeek) = d.getDisplayName(TextStyle.FULL, TR).replaceFirstChar { it.titlecase(TR) }
fun shortDay(d: DayOfWeek) = d.getDisplayName(TextStyle.SHORT, TR).replaceFirstChar { it.titlecase(TR) }
val WEEK_LETTERS = listOf("P", "S", "Ç", "P", "C", "C", "P")

/** Ayın takvim ızgarasının ilk günü (pazartesi başlangıçlı). */
fun gridStart(month: LocalDate): LocalDate {
    val first = month.withDayOfMonth(1)
    return first.minusDays((first.dayOfWeek.value - 1).toLong())
}
fun weeksIn(month: LocalDate): Int {
    val first = month.withDayOfMonth(1)
    val cells = (first.dayOfWeek.value - 1) + first.lengthOfMonth()
    return (cells + 6) / 7
}
