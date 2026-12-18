package com.barslan.notlar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Sesli not: konuştukça metne döker (canlı ara sonuçlarla). Konuşma arasında susunca
 * tanıyıcı kendini yeniden başlatır; "Durdur" denene kadar dinlemeye devam eder.
 */
class Dictation(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onStop: (String?) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    var active = false
        private set

    private val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

    fun start(): Boolean {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return false
        active = true
        listen()
        return true
    }

    private fun listen() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
                }
                override fun onResults(results: Bundle?) {
                    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onFinal)
                    if (active) listen()
                }
                override fun onError(error: Int) {
                    val quiet = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    if (active && quiet) listen()
                    else if (active) stop(
                        when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon izni gerekiyor."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Ses tanıma için internet ya da çevrimdışı Türkçe dil paketi gerekiyor."
                            else -> null
                        }
                    )
                }
            })
            startListening(intent)
        }
    }

    fun stop(message: String? = null) {
        if (!active && recognizer == null) return
        active = false
        runCatching { recognizer?.stopListening(); recognizer?.destroy() }
        recognizer = null
        onStop(message)
    }
}
