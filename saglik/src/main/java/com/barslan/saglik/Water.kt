package com.barslan.saglik

import android.content.Context
import java.time.LocalDate
import org.json.JSONObject

/** Su takibi: günlük bardak sayısı (1 bardak = 250 ml). */
object Water {
    private fun p(c: Context) = c.getSharedPreferences("saglik", Context.MODE_PRIVATE)
    fun days(c: Context): Map<LocalDate, Int> = runCatching {
        val o = JSONObject(p(c).getString("water", "{}")!!)
        o.keys().asSequence().associate { LocalDate.parse(it) to o.getInt(it) }
    }.getOrDefault(emptyMap())
    fun today(c: Context) = days(c)[LocalDate.now()] ?: 0
    fun add(c: Context, delta: Int) {
        val m = days(c).toMutableMap()
        val d = LocalDate.now()
        m[d] = ((m[d] ?: 0) + delta).coerceIn(0, 40)
        val o = JSONObject(); m.filterKeys { it.isAfter(d.minusDays(120)) }.forEach { (k, v) -> o.put(k.toString(), v) }
        p(c).edit().putString("water", o.toString()).apply()
        runCatching { Widgets.refresh(c) }
    }
    fun goal(c: Context) = p(c).getInt("waterGoal", 8)
    fun setGoal(c: Context, v: Int) { p(c).edit().putInt("waterGoal", v.coerceIn(1, 30)).apply(); runCatching { Widgets.refresh(c) } }
}
