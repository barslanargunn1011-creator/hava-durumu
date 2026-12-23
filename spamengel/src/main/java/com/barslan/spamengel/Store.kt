package com.barslan.spamengel

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject

/** Arayüzün yenilenmesi için sayaç. */
val changes = mutableIntStateOf(0)

enum class RuleList(val label: String, val hint: String) {
    IZINLI("İzinli", "Bu kurallara uyan mesajlar asla filtrelenmez."),
    ENGELLI("Engelli", "Bu kurallara uyan mesajlar doğrudan Spam'e gider."),
    ISLEM("İşlem", "Bu kurallara uyanlar İşlem olarak sınıflanır."),
    PROMOSYON("Promosyon", "Bu kurallara uyanlar Promosyon olarak sınıflanır.")
}
enum class Target(val label: String) { GONDEREN("Gönderen"), ICERIK("İçerik"), HER_IKISI("Gönderen veya içerik") }
enum class Mode(val label: String) { ICERIR("İçerir"), BASLAR("İle başlar"), BITER("İle biter"), ESIT("Tam eşit"), REGEX("Düzenli ifade (regex)") }

data class Rule(
    val id: Long, val list: RuleList, val target: Target, val mode: Mode, val value: String,
    val caseSensitive: Boolean = false, val hits: Int = 0
) {
    fun matches(sender: String, body: String): Boolean = when (target) {
        Target.GONDEREN -> test(sender)
        Target.ICERIK -> test(body)
        Target.HER_IKISI -> test(sender) || test(body)
    }
    private fun test(text: String): Boolean {
        if (value.isEmpty()) return false
        if (mode == Mode.REGEX) return runCatching {
            Regex(value, if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)).containsMatchIn(text)
        }.getOrDefault(false)
        val a = if (caseSensitive) text else Engine.norm(text)
        val b = if (caseSensitive) value else Engine.norm(value)
        val an = if (target != Target.ICERIK) a.filter { !it.isWhitespace() } else a
        val bn = if (target != Target.ICERIK) b.filter { !it.isWhitespace() } else b
        return when (mode) {
            Mode.ICERIR -> bn in an
            Mode.BASLAR -> an.startsWith(bn)
            Mode.BITER -> an.endsWith(bn)
            Mode.ESIT -> an == bn
            Mode.REGEX -> false
        }
    }
    fun describe() = "${target.label} ${mode.label.lowercase()} \"$value\""
    fun json() = JSONObject().put("id", id).put("list", list.name).put("target", target.name).put("mode", mode.name)
        .put("value", value).put("cs", caseSensitive)
    companion object {
        fun from(o: JSONObject) = Rule(
            o.optLong("id", System.nanoTime()), RuleList.valueOf(o.getString("list")), Target.valueOf(o.optString("target", "ICERIK")),
            Mode.valueOf(o.optString("mode", "ICERIR")), o.getString("value"), o.optBoolean("cs", false)
        )
    }
}

data class LogEntry(val time: Long, val sender: String, val body: String, val cat: Cat, val reason: String, val source: String)

object Store {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("spamengel", Context.MODE_PRIVATE)
    private fun bool(c: Context, k: String, d: Boolean) = p(c).getBoolean(k, d)
    private fun set(c: Context, k: String, v: Boolean) { p(c).edit().putBoolean(k, v).apply(); changes.intValue++ }

    fun enabled(c: Context) = bool(c, "enabled", true);       fun setEnabled(c: Context, v: Boolean) = set(c, "enabled", v)
    fun smart(c: Context) = bool(c, "smart", true);           fun setSmart(c: Context, v: Boolean) = set(c, "smart", v)
    fun proactive(c: Context) = bool(c, "proactive", true);   fun setProactive(c: Context, v: Boolean) = set(c, "proactive", v)
    fun blockPromo(c: Context) = bool(c, "blockPromo", false); fun setBlockPromo(c: Context, v: Boolean) = set(c, "blockPromo", v)
    fun skipContacts(c: Context) = bool(c, "skipContacts", true); fun setSkipContacts(c: Context, v: Boolean) = set(c, "skipContacts", v)
    fun silenceOthers(c: Context) = bool(c, "silence", true);  fun setSilenceOthers(c: Context, v: Boolean) = set(c, "silence", v)

    // ---- Saldırı Altındayım ----
    fun attackUntil(c: Context) = p(c).getLong("attack", 0L)
    fun attackActive(c: Context) = attackUntil(c) > System.currentTimeMillis()
    fun setAttack(c: Context, hours: Int) {
        p(c).edit().putLong("attack", if (hours <= 0) 0L else System.currentTimeMillis() + hours * 3_600_000L).apply(); changes.intValue++
    }

    // ---- Zaman çizelgesi ----
    fun scheduleOn(c: Context) = bool(c, "sched", false); fun setScheduleOn(c: Context, v: Boolean) = set(c, "sched", v)
    fun scheduleStart(c: Context) = p(c).getInt("schedStart", 22 * 60)
    fun scheduleEnd(c: Context) = p(c).getInt("schedEnd", 8 * 60)
    fun scheduleDays(c: Context): Set<Int> = p(c).getString("schedDays", "0123456")!!.mapNotNull { it.digitToIntOrNull() }.toSet()
    fun setSchedule(c: Context, start: Int, end: Int, days: Set<Int>) {
        p(c).edit().putInt("schedStart", start).putInt("schedEnd", end).putString("schedDays", days.sorted().joinToString("")).apply()
        changes.intValue++
    }

    // ---- Kurallar ----
    fun rules(c: Context): List<Rule> = runCatching {
        val a = JSONArray(p(c).getString("rules", "[]"))
        (0 until a.length()).mapNotNull { i -> runCatching { Rule.from(a.getJSONObject(i)) }.getOrNull() }
    }.getOrDefault(emptyList())
    fun saveRules(c: Context, list: List<Rule>) {
        p(c).edit().putString("rules", JSONArray().apply { list.forEach { put(it.json()) } }.toString()).apply(); changes.intValue++
    }
    fun addRule(c: Context, r: Rule) = saveRules(c, rules(c).filter { it.id != r.id } + r)
    fun removeRule(c: Context, id: Long) = saveRules(c, rules(c).filter { it.id != id })

    // ---- Engellenenler günlüğü ----
    private const val LOG_MAX = 500
    fun log(c: Context): List<LogEntry> = runCatching {
        val a = JSONArray(p(c).getString("log", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            LogEntry(o.getLong("t"), o.getString("s"), o.getString("b"), Cat.valueOf(o.getString("c")), o.optString("r"), o.optString("src"))
        }
    }.getOrDefault(emptyList())
    @Synchronized fun addLog(c: Context, e: LogEntry) {
        val list = log(c)
        // Aynı mesaj kısa sürede tekrar gelirse (bildirim güncellemesi) ikinci kez yazma
        if (list.firstOrNull()?.let { it.sender == e.sender && it.body == e.body && e.time - it.time < 120_000 } == true) return
        val all = (listOf(e) + list).take(LOG_MAX)
        val a = JSONArray()
        all.forEach { a.put(JSONObject().put("t", it.time).put("s", it.sender).put("b", it.body).put("c", it.cat.name).put("r", it.reason).put("src", it.source)) }
        val today = java.time.LocalDate.now().toString()
        val count = if (p(c).getString("statDay", "") == today) p(c).getInt("statToday", 0) + 1 else 1
        p(c).edit().putString("log", a.toString()).putString("statDay", today).putInt("statToday", count)
            .putInt("statTotal", p(c).getInt("statTotal", 0) + 1).apply()
        changes.intValue++
        SpamWidget.refresh(c)
    }
    fun clearLog(c: Context) { p(c).edit().putString("log", "[]").apply(); changes.intValue++ }
    fun removeLog(c: Context, e: LogEntry) {
        val a = JSONArray()
        log(c).filter { it != e }.forEach { a.put(JSONObject().put("t", it.time).put("s", it.sender).put("b", it.body).put("c", it.cat.name).put("r", it.reason).put("src", it.source)) }
        p(c).edit().putString("log", a.toString()).apply(); changes.intValue++
    }
    fun statToday(c: Context) = if (p(c).getString("statDay", "") == java.time.LocalDate.now().toString()) p(c).getInt("statToday", 0) else 0
    fun statTotal(c: Context) = p(c).getInt("statTotal", 0)
    fun resetStats(c: Context) {
        p(c).edit().putInt("statToday", 0).putInt("statTotal", 0).putString("statDay", "").apply()
        changes.intValue++
        SpamWidget.refresh(c)
    }
    fun dailyOn(c: Context) = p(c).getBoolean("daily", true)
    fun setDailyOn(c: Context, v: Boolean) {
        set(c, "daily", v)
        if (v) SpamDaily.ensure(c) else SpamDaily.cancel(c)
    }

    // ---- Yedek (iCloud eşitleme yerine JSON dosyası) ----
    fun export(c: Context): String = JSONObject()
        .put("app", "spamengel").put("v", 1)
        .put("rules", JSONArray().apply { rules(c).forEach { put(it.json()) } })
        .put("settings", JSONObject().put("smart", smart(c)).put("proactive", proactive(c)).put("blockPromo", blockPromo(c))
            .put("skipContacts", skipContacts(c)).put("sched", scheduleOn(c)).put("schedStart", scheduleStart(c))
            .put("schedEnd", scheduleEnd(c)).put("schedDays", scheduleDays(c).sorted().joinToString("")))
        .toString(2)

    fun import(c: Context, text: String): Int {
        val o = JSONObject(text)
        val a = o.getJSONArray("rules")
        val incoming = (0 until a.length()).mapNotNull { runCatching { Rule.from(a.getJSONObject(it)) }.getOrNull() }
        val existing = rules(c)
        val merged = existing + incoming.filter { n -> existing.none { it.list == n.list && it.target == n.target && it.mode == n.mode && it.value == n.value } }
        saveRules(c, merged)
        o.optJSONObject("settings")?.let { s ->
            p(c).edit().putBoolean("smart", s.optBoolean("smart", true)).putBoolean("proactive", s.optBoolean("proactive", true))
                .putBoolean("blockPromo", s.optBoolean("blockPromo", false)).putBoolean("skipContacts", s.optBoolean("skipContacts", true))
                .putBoolean("sched", s.optBoolean("sched", false)).putInt("schedStart", s.optInt("schedStart", 22 * 60))
                .putInt("schedEnd", s.optInt("schedEnd", 8 * 60)).putString("schedDays", s.optString("schedDays", "0123456")).apply()
        }
        changes.intValue++
        return merged.size - existing.size
    }
}
