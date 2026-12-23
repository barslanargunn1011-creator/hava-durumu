package com.barslan.reklamengel

import android.content.Context

/**
 * Pi-hole panelindeki gibi sayaçlar ve son sorgular (bellekte).
 * Engellenen sayılar (bugün / toplam) ayrıca kalıcı tutulur; widget ve günlük özet bunları kullanır.
 */
object Stats {
    class Entry(val time: Long, val domain: String, val blocked: Boolean)
    class Snap(val total: Long, val blocked: Long, val log: List<Entry>, val topBlocked: List<Pair<String, Int>>, val topAllowed: List<Pair<String, Int>>)

    private val log = ArrayDeque<Entry>()
    private val bCount = HashMap<String, Int>()
    private val aCount = HashMap<String, Int>()
    private var total = 0L
    private var blocked = 0L
    private var ctx: Context? = null
    private var lastRefresh = 0L

    private fun p(c: Context) = c.getSharedPreferences("reklam_stats", Context.MODE_PRIVATE)

    /** Uygulama başlarken bir kez çağrılır. */
    fun init(c: Context) { ctx = c.applicationContext }

    @Synchronized fun add(domain: String, isBlocked: Boolean) {
        total++
        if (isBlocked) blocked++
        log.addFirst(Entry(System.currentTimeMillis(), domain, isBlocked))
        if (log.size > 1000) log.removeLast()
        val m = if (isBlocked) bCount else aCount
        if (m.size > 20_000) m.clear()
        m[domain] = (m[domain] ?: 0) + 1
        val c = ctx ?: return
        if (isBlocked) bump(c)
        val now = System.currentTimeMillis()
        if (now - lastRefresh > 3000) {
            lastRefresh = now
            ReklamWidget.refresh(c)
        }
    }

    private fun bump(c: Context) {
        val today = java.time.LocalDate.now().toString()
        val pr = p(c)
        val todayCount = if (pr.getString("day", "") == today) pr.getInt("today", 0) + 1 else 1
        pr.edit().putString("day", today).putInt("today", todayCount).putLong("all", pr.getLong("all", 0L) + 1).apply()
    }

    /** Bugün engellenen reklam sayısı. */
    fun blockedToday(c: Context): Int =
        if (p(c).getString("day", "") == java.time.LocalDate.now().toString()) p(c).getInt("today", 0) else 0

    /** Toplam engellenen reklam sayısı (sıfırlanana kadar). */
    fun blockedAll(c: Context): Long = p(c).getLong("all", 0L)

    @Synchronized fun snap() = Snap(total, blocked, log.toList(), top(bCount), top(aCount))

    /** Tüm sayaçları ve kalıcı değerleri sıfırlar. */
    @Synchronized fun reset() {
        log.clear(); bCount.clear(); aCount.clear()
        total = 0L; blocked = 0L
        ctx?.let { p(it).edit().remove("day").remove("today").remove("all").apply(); ReklamWidget.refresh(it) }
    }

    private fun top(m: Map<String, Int>) = m.entries.sortedByDescending { it.value }.take(8).map { it.key to it.value }
}
