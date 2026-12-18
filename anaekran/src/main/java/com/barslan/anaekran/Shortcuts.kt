package com.barslan.anaekran

import android.content.Context

/**
 * Ana ekran rafındaki uygulamaların sırası ve gizlenenler.
 * Canlı TV kutusu bu düzenden etkilenmez; yalnızca raftaki uygulamalar taşınır/gizlenir.
 */
object Shortcuts {
    private const val PREFS = "ana_ekran"
    private const val KEY_ORDER = "dock_order"
    private const val KEY_HIDDEN = "dock_hidden"

    /** Başa taşıma komutu. */
    const val TO_FRONT = Int.MIN_VALUE

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun list(raw: String?): List<String> = raw.orEmpty().split(',').filter { it.isNotBlank() }

    fun hidden(c: Context): Set<String> = list(prefs(c).getString(KEY_HIDDEN, "")).toSet()

    /** Kayıtlı sıraya göre dizer, gizlenenleri çıkarır. Sırası kayıtlı olmayanlar sonda, kendi sırasıyla kalır. */
    fun arrange(c: Context, apps: List<LaunchApp>): List<LaunchApp> {
        val hide = hidden(c)
        val rank = list(prefs(c).getString(KEY_ORDER, "")).withIndex().associate { it.value to it.index }
        return apps.filter { it.packageName !in hide }.sortedBy { rank[it.packageName] ?: Int.MAX_VALUE }
    }

    /** Raftaki görünen sırada bir uygulamayı taşır. delta -1 sola, +1 sağa, TO_FRONT başa. */
    fun move(c: Context, shown: List<LaunchApp>, pkg: String, delta: Int) {
        val order = shown.map { it.packageName }.toMutableList()
        val from = order.indexOf(pkg)
        if (from < 0) return
        val to = if (delta == TO_FRONT) 0 else (from + delta).coerceIn(0, order.lastIndex)
        order.removeAt(from)
        order.add(to, pkg)
        prefs(c).edit().putString(KEY_ORDER, order.joinToString(",")).apply()
    }

    fun hide(c: Context, pkg: String) {
        prefs(c).edit().putString(KEY_HIDDEN, (hidden(c) + pkg).joinToString(",")).apply()
    }

    fun unhide(c: Context, pkg: String) {
        prefs(c).edit().putString(KEY_HIDDEN, (hidden(c) - pkg).joinToString(",")).apply()
    }
}
