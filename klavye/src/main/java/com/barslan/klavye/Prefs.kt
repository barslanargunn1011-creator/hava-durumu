package com.barslan.klavye

import android.content.Context

/** Klavye ayarları (ayarlar ekranı ile klavye aynı yerden okur). */
data class Settings(
    val glide: Boolean = true,
    val autocorrect: Boolean = true,
    val numberRow: Boolean = false,
    val vibrate: Boolean = true,
    val popup: Boolean = true,
    val autocap: Boolean = true,
    val doubleSpace: Boolean = true,
    val theme: Int = 0,          // 0 sistem, 1 açık, 2 koyu
    val height: Float = 1f
)

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("klavye", Context.MODE_PRIVATE)

    fun load(c: Context): Settings = p(c).let {
        Settings(
            it.getBoolean("glide", true), it.getBoolean("autocorrect", true), it.getBoolean("numberRow", false),
            it.getBoolean("vibrate", true), it.getBoolean("popup", true), it.getBoolean("autocap", true),
            it.getBoolean("doubleSpace", true), it.getInt("theme", 0), it.getFloat("height", 1f)
        )
    }

    fun save(c: Context, s: Settings) {
        p(c).edit().putBoolean("glide", s.glide).putBoolean("autocorrect", s.autocorrect).putBoolean("numberRow", s.numberRow)
            .putBoolean("vibrate", s.vibrate).putBoolean("popup", s.popup).putBoolean("autocap", s.autocap)
            .putBoolean("doubleSpace", s.doubleSpace).putInt("theme", s.theme).putFloat("height", s.height).apply()
    }

    fun strings(c: Context, key: String): List<String> =
        p(c).getString(key, null)?.split('\u0001')?.filter { it.isNotEmpty() } ?: emptyList()

    fun putStrings(c: Context, key: String, list: List<String>) {
        p(c).edit().putString(key, list.joinToString("\u0001")).apply()
    }
}
