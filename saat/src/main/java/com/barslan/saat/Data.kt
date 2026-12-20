package com.barslan.saat

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

val TR: Locale = Locale("tr")

/** Alarm. days boşsa tek seferlik; snoozeUntil > 0 ise ertelenmiş (epoch ms). */
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Set<Int> = emptySet(),          // 1 = Pazartesi … 7 = Pazar
    val label: String = "",
    val enabled: Boolean = true,
    val sound: String = "",                   // boş = varsayılan alarm sesi
    val vibrate: Boolean = true,
    val snooze: Boolean = true,
    val snoozeMin: Int = 9,
    val snoozeUntil: Long = 0L
) {
    val timeText: String get() = "%02d:%02d".format(hour, minute)

    /** Bir sonraki çalma anı (erteleme dahil). */
    fun next(now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime? {
        if (!enabled) return null
        val nowMs = now.toInstant().toEpochMilli()
        val regular = regularNext(now)
        if (snoozeUntil > nowMs) {
            val sz = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(snoozeUntil), now.zone)
            return if (regular == null || sz.isBefore(regular)) sz else regular
        }
        return regular
    }

    fun regularNext(now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime? {
        val base = now.withSecond(0).withNano(0)
        for (i in 0..7) {
            val d = base.toLocalDate().plusDays(i.toLong())
            val t = d.atTime(hour, minute).atZone(now.zone)
            if (!t.isAfter(now)) continue
            if (days.isEmpty() || d.dayOfWeek.value in days) return t
        }
        return null
    }

    /** "Her gün", "Hafta içi", "Pzt, Çar" gibi. */
    val repeatText: String get() = when {
        days.isEmpty() -> ""
        days.size == 7 -> "Her gün"
        days == setOf(1, 2, 3, 4, 5) -> "Hafta içi"
        days == setOf(6, 7) -> "Hafta sonu"
        else -> days.sorted().joinToString(", ") { shortDay(it) }
    }

    val subtitle: String get() = listOf(label.ifBlank { "Alarm" }, repeatText).filter { it.isNotBlank() }.joinToString(", ")
}

fun shortDay(d: Int): String = DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, TR).replaceFirstChar { it.titlecase(TR) }

/** Bir sonraki alarm için "Yarın 07:30" gibi kısa metin. */
fun whenText(t: ZonedDateTime, now: ZonedDateTime = ZonedDateTime.now()): String {
    val days = t.toLocalDate().toEpochDay() - now.toLocalDate().toEpochDay()
    return when (days) {
        0L -> "Bugün"
        1L -> "Yarın"
        else -> t.dayOfWeek.getDisplayName(TextStyle.FULL, TR).replaceFirstChar { it.titlecase(TR) }
    }
}

/** "7 sa 12 dk sonra çalacak" */
fun untilText(t: ZonedDateTime, now: ZonedDateTime = ZonedDateTime.now()): String {
    val mins = ((t.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()) / 60000L).coerceAtLeast(0) + 1
    val d = mins / 1440; val h = (mins % 1440) / 60; val m = mins % 60
    val parts = buildList {
        if (d > 0) add("$d gün")
        if (h > 0) add("$h sa")
        if (m > 0 && d == 0L) add("$m dk")
    }
    return (if (parts.isEmpty()) "1 dakikadan az" else parts.joinToString(" ")) + " sonra çalacak"
}

data class City(val name: String, val zone: String)

val CITIES = listOf(
    City("İstanbul", "Europe/Istanbul"), City("Londra", "Europe/London"), City("Paris", "Europe/Paris"),
    City("Berlin", "Europe/Berlin"), City("Amsterdam", "Europe/Amsterdam"), City("Roma", "Europe/Rome"),
    City("Madrid", "Europe/Madrid"), City("Viyana", "Europe/Vienna"), City("Atina", "Europe/Athens"),
    City("Moskova", "Europe/Moscow"), City("Kiev", "Europe/Kyiv"), City("Bakü", "Asia/Baku"),
    City("Tiflis", "Asia/Tbilisi"), City("Lefkoşa", "Asia/Nicosia"), City("Dubai", "Asia/Dubai"),
    City("Riyad", "Asia/Riyadh"), City("Doha", "Asia/Qatar"), City("Tahran", "Asia/Tehran"),
    City("Kahire", "Africa/Cairo"), City("Taşkent", "Asia/Tashkent"), City("Almatı", "Asia/Almaty"),
    City("Yeni Delhi", "Asia/Kolkata"), City("Bangkok", "Asia/Bangkok"), City("Singapur", "Asia/Singapore"),
    City("Pekin", "Asia/Shanghai"), City("Hong Kong", "Asia/Hong_Kong"), City("Seul", "Asia/Seoul"),
    City("Tokyo", "Asia/Tokyo"), City("Sidney", "Australia/Sydney"), City("Auckland", "Pacific/Auckland"),
    City("New York", "America/New_York"), City("Washington", "America/New_York"), City("Chicago", "America/Chicago"),
    City("Denver", "America/Denver"), City("Los Angeles", "America/Los_Angeles"), City("Toronto", "America/Toronto"),
    City("Meksiko", "America/Mexico_City"), City("São Paulo", "America/Sao_Paulo"), City("Buenos Aires", "America/Argentina/Buenos_Aires"),
    City("Johannesburg", "Africa/Johannesburg"), City("Lagos", "Africa/Lagos"), City("Honolulu", "Pacific/Honolulu")
)

fun offsetText(zone: String, now: ZonedDateTime = ZonedDateTime.now()): String {
    val there = now.withZoneSameInstant(ZoneId.of(zone))
    val diffMin = (there.offset.totalSeconds - now.offset.totalSeconds) / 60
    val day = when (there.toLocalDate().compareTo(now.toLocalDate())) { 0 -> "Bugün"; in 1..Int.MAX_VALUE -> "Yarın"; else -> "Dün" }
    if (diffMin == 0) return "$day, +0 sa"
    val sign = if (diffMin > 0) "+" else "−"
    val a = kotlin.math.abs(diffMin)
    return "$day, $sign${a / 60}" + (if (a % 60 != 0) ",5" else "") + " sa"
}

/** Kalıcı veri: SharedPreferences içinde JSON. */
object Store {
    private fun p(c: Context) = c.getSharedPreferences("saat", Context.MODE_PRIVATE)

    @Synchronized
    fun alarms(c: Context): List<Alarm> = runCatching {
        val a = JSONArray(p(c).getString("alarms", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val d = o.optJSONArray("days")
            Alarm(
                o.getInt("id"), o.getInt("hour"), o.getInt("minute"),
                d?.let { arr -> (0 until arr.length()).map { arr.getInt(it) }.toSet() } ?: emptySet(),
                o.optString("label"), o.optBoolean("enabled", true), o.optString("sound"),
                o.optBoolean("vibrate", true), o.optBoolean("snooze", true), o.optInt("snoozeMin", 9), o.optLong("snoozeUntil", 0L)
            )
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun saveAlarms(c: Context, list: List<Alarm>) {
        val a = JSONArray(list.sortedWith(compareBy({ it.hour }, { it.minute })).map { x ->
            JSONObject().put("id", x.id).put("hour", x.hour).put("minute", x.minute).put("days", JSONArray(x.days.sorted()))
                .put("label", x.label).put("enabled", x.enabled).put("sound", x.sound).put("vibrate", x.vibrate)
                .put("snooze", x.snooze).put("snoozeMin", x.snoozeMin).put("snoozeUntil", x.snoozeUntil)
        })
        p(c).edit().putString("alarms", a.toString()).commit()
        Scheduler.rescheduleAll(c)
        refreshWidgets(c)
    }

    fun upsert(c: Context, a: Alarm) {
        val list = alarms(c)
        saveAlarms(c, if (list.any { it.id == a.id }) list.map { if (it.id == a.id) a else it } else list + a)
    }

    fun newId(c: Context): Int = ((alarms(c).maxOfOrNull { it.id } ?: 0) + 1).coerceAtLeast(1)

    fun zones(c: Context): List<String> = runCatching {
        val a = JSONArray(p(c).getString("zones", null) ?: return listOf("Europe/Istanbul", "Europe/London", "America/New_York", "Asia/Tokyo"))
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    fun saveZones(c: Context, z: List<String>) { p(c).edit().putString("zones", JSONArray(z).toString()).apply(); refreshWidgets(c) }

    // ---- Zamanlayıcı ----
    /** endAt > 0: çalışıyor (epoch ms). paused > 0: duraklatılmış kalan süre (ms). total: ayarlanan süre. */
    data class TimerState(val endAt: Long, val paused: Long, val total: Long, val sound: String) {
        val running get() = endAt > 0
        val active get() = endAt > 0 || paused > 0
        fun remaining(now: Long = System.currentTimeMillis()) = if (endAt > 0) (endAt - now).coerceAtLeast(0) else paused
    }

    fun timer(c: Context) = p(c).let { TimerState(it.getLong("t_end", 0), it.getLong("t_paused", 0), it.getLong("t_total", 0), it.getString("t_sound", "") ?: "") }
    fun saveTimer(c: Context, t: TimerState) {
        p(c).edit().putLong("t_end", t.endAt).putLong("t_paused", t.paused).putLong("t_total", t.total).putString("t_sound", t.sound).commit()
    }
    fun lastTimer(c: Context): Long = p(c).getLong("t_last", 5 * 60_000L)
    fun setLastTimer(c: Context, ms: Long) = p(c).edit().putLong("t_last", ms).apply()

    // ---- Kronometre (elapsedRealtime tabanlı) ----
    data class Watch(val startedAt: Long, val acc: Long, val laps: List<Long>) {
        val running get() = startedAt > 0
        fun elapsed(nowRt: Long = android.os.SystemClock.elapsedRealtime()) = acc + if (startedAt > 0) nowRt - startedAt else 0
    }

    fun watch(c: Context): Watch = p(c).let {
        val laps = runCatching { JSONArray(it.getString("w_laps", "[]")).let { a -> (0 until a.length()).map { i -> a.getLong(i) } } }.getOrDefault(emptyList())
        Watch(it.getLong("w_start", 0), it.getLong("w_acc", 0), laps)
    }
    fun saveWatch(c: Context, w: Watch) {
        p(c).edit().putLong("w_start", w.startedAt).putLong("w_acc", w.acc).putString("w_laps", JSONArray(w.laps).toString()).apply()
    }

    // ---- Görünüm: 0 sistem, 1 açık, 2 koyu ----
    fun look(c: Context) = p(c).getInt("look", 0)
    fun setLook(c: Context, v: Int) = p(c).edit().putInt("look", v).apply()
    fun crescendo(c: Context) = p(c).getBoolean("crescendo", true)
    fun setCrescendo(c: Context, v: Boolean) = p(c).edit().putBoolean("crescendo", v).apply()
}

fun fmtWatch(ms: Long): String {
    val cs = (ms / 10) % 100; val s = (ms / 1000) % 60; val m = (ms / 60000) % 60; val h = ms / 3600000
    return if (h > 0) "%d:%02d:%02d,%02d".format(h, m, s, cs) else "%02d:%02d,%02d".format(m, s, cs)
}

fun fmtTimer(ms: Long): String {
    val t = (ms + 999) / 1000
    val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

fun today(): LocalDate = LocalDate.now()
