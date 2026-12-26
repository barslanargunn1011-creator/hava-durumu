package com.expressive.keyboard

import android.content.Context

/** Özgün projedeki Rusça/İngilizce dil modeli bu sürümde yok; tahminler kelime çiftleri ve üçlülerinden gelir. */
object NeuralLM {
    fun isReady(): Boolean = false
    fun trimMemory(aggressive: Boolean = false) = Unit
    fun supports(lang: KeyboardLanguage): Boolean = false
    fun ensureLoaded(context: Context) = Unit
    fun predictNext(contextText: String, lang: KeyboardLanguage, limit: Int = 5): List<Pair<String, Float>> = emptyList()
    fun contextScorer(contextText: String, lang: KeyboardLanguage, cachedOnly: Boolean = false): ((String) -> Float)? = null
}
