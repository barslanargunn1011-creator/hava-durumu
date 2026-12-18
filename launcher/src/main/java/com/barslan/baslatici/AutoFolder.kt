package com.barslan.baslatici

import android.content.Context

/**
 * Uygulamaları ada göre klasörlere ayırır. Her klasör için en az 2 uygulama varsa oluşur.
 * Dock'taki ve zaten bir klasörde olan uygulamalara dokunmaz.
 */
object AutoFolder {
    private val RULES = listOf(
        "TV" to listOf(
            "tod", "prime video", "tv+", "s sport", "hbo", "puhu", "netflix", "disney", "exxen", "blutv", "gain", "youtube tv"
        ),
        "Google" to listOf(
            "google", "maps", "drive", "gmail", "photos", "fotoğraflar", "lens", "gemini", "takvim", "calendar",
            "chrome", "keep", "translate", "çeviri"
        ),
        "Araçlar" to listOf(
            "hesap makinesi", "calculator", "saat", "clock", "ses kaydı", "voice", "indir", "notlar", "notes",
            "facetime", "pusula", "compass", "tarayıcı", "scanner", "tarama", "dosyalar", "files", "navigator"
        ),
        "Alışveriş" to listOf(
            "trendyol", "hepsiburada", "hepsi", "uber", "yemeksepeti", "getir", "migros", "amazon", "a101", "bim", "carrefour"
        ),
        "Faturalar" to listOf(
            "vodafone", "turkcell", "türk telekom", "turknet", "pay", "başkent", "aski", "aski", "iski", "gaz", "elektrik", "fatura"
        )
    )

    fun run(ctx: Context): Int {
        val p = Prefs(ctx)
        val apps = Apps.list.value
        val existing = p.folders
        val taken = (existing.flatMap { it.apps } + p.dock).toMutableSet()
        val order = p.home.toMutableList()
        val created = mutableListOf<Folder>()

        for ((name, kws) in RULES) {
            val members = apps
                .filter { it.key !in taken && kws.any { k -> it.label.lowercase(TR).contains(k) } }
                .map { it.key }
                .distinct()
            if (members.size < 2) continue
            val id = System.currentTimeMillis().toString(36) + name.hashCode().toString(36)
            created += Folder(id, name, members, 1)
            taken += members
            val idx = order.indexOfFirst { it in members }
            order.removeAll { it in members }
            val key = "folder:$id"
            if (idx >= 0) order.add(idx.coerceAtMost(order.size), key) else order.add(key)
        }
        p.folders = existing + created
        p.home = order
        return created.sumOf { it.apps.size }
    }
}
