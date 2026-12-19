package com.barslan.mesajlar

import android.content.Context
import android.net.Uri
import android.os.Bundle

/**
 * Spam Engel uygulaması kuruluysa her mesaj ona sorulur (iOS'taki SMS filtre uzantısı gibi).
 * Kurulu değilse null döner ve Mesajlar'ın kendi filtresi çalışır.
 */
object SpamEngel {
    private val URI = Uri.parse("content://com.barslan.spamengel.filter")
    private val cache = HashMap<String, Pair<Long, Boolean?>>()

    fun blocked(c: Context, address: String, body: String, log: Boolean = false): Boolean? {
        val k = address + "|" + body.hashCode()
        val now = System.currentTimeMillis()
        if (!log) cache[k]?.let { if (now - it.first < 30_000) return it.second }
        val r = runCatching {
            c.contentResolver.call(URI, "classify", null, Bundle().apply {
                putString("sender", address); putString("body", body); putBoolean("log", log)
            })?.getBoolean("blocked")
        }.getOrNull()
        cache[k] = now to r
        return r
    }
}
