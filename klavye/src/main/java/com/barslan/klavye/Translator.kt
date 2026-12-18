package com.barslan.klavye

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions

/** Telefonda çalışan çeviri (ML Kit). Dil paketi ilk kullanımda bir kez indirilir. */
object Translator {
    val LANGS = listOf("tr" to "Türkçe", "en" to "İngilizce", "de" to "Almanca", "fr" to "Fransızca", "es" to "İspanyolca", "ar" to "Arapça", "ru" to "Rusça", "it" to "İtalyanca")
    private val clients = HashMap<String, com.google.mlkit.nl.translate.Translator>()

    fun name(code: String) = LANGS.firstOrNull { it.first == code }?.second ?: code

    fun translate(text: String, from: String, to: String, onStatus: (String) -> Unit, onDone: (String?) -> Unit) {
        if (text.isBlank()) { onDone(""); return }
        val client = clients.getOrPut("$from>$to") {
            Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build())
        }
        onStatus("Çevriliyor…")
        client.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                client.translate(text).addOnSuccessListener { onStatus(""); onDone(it) }
                    .addOnFailureListener { onStatus("Çevrilemedi."); onDone(null) }
            }
            .addOnFailureListener { onStatus("Dil paketi indirilemedi; ilk kullanımda internet gerekir."); onDone(null) }
    }
}
