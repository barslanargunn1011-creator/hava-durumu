package com.barslan.reklamengel

/** Pi-hole panelindeki gibi sayaçlar ve son sorgular (bellekte). */
object Stats {
    class Entry(val time: Long, val domain: String, val blocked: Boolean)
    class Snap(val total: Long, val blocked: Long, val log: List<Entry>, val topBlocked: List<Pair<String, Int>>, val topAllowed: List<Pair<String, Int>>)

    private val log = ArrayDeque<Entry>()
    private val bCount = HashMap<String, Int>()
    private val aCount = HashMap<String, Int>()
    private var total = 0L
    private var blocked = 0L

    @Synchronized fun add(domain: String, isBlocked: Boolean) {
        total++
        if (isBlocked) blocked++
        log.addFirst(Entry(System.currentTimeMillis(), domain, isBlocked))
        if (log.size > 1000) log.removeLast()
        val m = if (isBlocked) bCount else aCount
        if (m.size > 20_000) m.clear()
        m[domain] = (m[domain] ?: 0) + 1
    }

    @Synchronized fun snap() = Snap(total, blocked, log.toList(), top(bCount), top(aCount))

    private fun top(m: Map<String, Int>) = m.entries.sortedByDescending { it.value }.take(8).map { it.key to it.value }
}
