package com.barslan.notlar

import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlin.math.abs

/** Yalnızca parmak izi ile doğrulama. Parmak izi kayıtlı değilse ya da kullanılamıyorsa hiçbir şey açılmaz. */
fun askFingerprint(activity: FragmentActivity, onOk: () -> Unit) {
    val auth = BiometricManager.Authenticators.BIOMETRIC_STRONG
    if (BiometricManager.from(activity).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
        Toast.makeText(activity, "Parmak izi kayıtlı değil ya da kullanılamıyor", Toast.LENGTH_SHORT).show()
        return
    }
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onOk()
        }
    }
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("Gizli notlar")
            .setSubtitle("Parmak izinle aç")
            .setAllowedAuthenticators(auth)
            .setNegativeButtonText("İptal")
            .build()
    )
}

/**
 * Liste en üstteyken parmak aşağı çekilirse [onPull] bir kez çalışır. Dokunuşu tüketmez, liste normal kayar.
 * [atTop] dokunuş başında okunur.
 */
internal fun Modifier.pullDown(atTop: () -> Boolean, onPull: () -> Unit): Modifier = pointerInput(Unit) {
    val threshold = 120.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val startedAtTop = atTop()
        var fired = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val dy = change.position.y - down.position.y
            val dx = change.position.x - down.position.x
            if (startedAtTop && !fired && dy > threshold && abs(dx) < dy / 2f) {
                fired = true
                onPull()
            }
        }
    }
}
