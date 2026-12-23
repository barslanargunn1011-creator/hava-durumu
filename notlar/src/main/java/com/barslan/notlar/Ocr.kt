package com.barslan.notlar

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Seçilen görseldeki yazıyı cihaz içinde okur (ML Kit, internet gerekmez). Okunamazsa boş döner. */
suspend fun recognizeText(context: Context, uri: Uri): String = suspendCancellableCoroutine { cont ->
    try {
        val image = InputImage.fromFilePath(context, uri)
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image)
            .addOnSuccessListener { if (cont.isActive) cont.resume(it.text) }
            .addOnFailureListener { if (cont.isActive) cont.resume("") }
    } catch (e: Exception) {
        if (cont.isActive) cont.resume("")
    }
}
