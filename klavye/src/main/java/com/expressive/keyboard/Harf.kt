package com.expressive.keyboard

/**
 * Türkçe (ve Azerice) büyük/küçük harf: i ↔ İ, ı ↔ I. Klavyenin o anki dili buradan okunur;
 * başka dillerde sıradan dönüşüm geçerlidir.
 */
internal object Harf {
    @Volatile var noktali = false
        private set

    fun dil(lang: KeyboardLanguage) { noktali = lang.id == "tr" || lang.id == "az" || lang.dict == "tr" || lang.dict == "az" }
}

internal fun String.buyut(): String = if (Harf.noktali) replace('i', 'İ').uppercase() else uppercase()
internal fun String.kucult(): String = if (Harf.noktali) replace('I', 'ı').replace('İ', 'i').lowercase() else lowercase()
internal fun Char.buyut(): String = if (Harf.noktali && this == 'i') "İ" else uppercase()
internal fun Char.kucuk(): Char = if (!Harf.noktali) lowercaseChar() else when (this) { 'I' -> 'ı'; 'İ' -> 'i'; else -> lowercaseChar() }
