package com.barslan.eposta

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Bağlantılardaki izleme parametrelerini (utm_, fbclid, gclid...) çıkarır. */
object Gizlilik {
    private val izleyici = Regex("utm_.*|fbclid|gclid|mc_eid|mc_cid|igshid|yclid|_hsenc|_hsmi|msclkid", RegexOption.IGNORE_CASE)

    fun temizle(u: Uri): Uri {
        if (u.queryParameterNames.none { izleyici.matches(it) }) return u
        val b = u.buildUpon().clearQuery()
        for (ad in u.queryParameterNames) if (!izleyici.matches(ad)) for (v in u.getQueryParameters(ad)) b.appendQueryParameter(ad, v)
        return b.build()
    }
}

/** Uygulama kilidi: parmak izi veya ekran kilidi. */
object UygKilit {
    var kilitli by mutableStateOf(false)

    fun acik(c: Context) = c.getSharedPreferences("kilit", 0).getBoolean("on", false)
    fun ayarla(c: Context, on: Boolean) = c.getSharedPreferences("kilit", 0).edit().putBoolean("on", on).apply()

    private fun izinler(): Int = if (Build.VERSION.SDK_INT >= 30) BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        else BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun kullanilabilir(c: Context) = BiometricManager.from(c).canAuthenticate(izinler()) == BiometricManager.BIOMETRIC_SUCCESS

    fun ac(a: FragmentActivity, basarili: () -> Unit) {
        val bilgi = BiometricPrompt.PromptInfo.Builder().setTitle("E-posta kilidi").setAllowedAuthenticators(izinler()).apply {
            if (Build.VERSION.SDK_INT < 30) setNegativeButtonText("Vazgeç")
        }.build()
        BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { kilitli = false; basarili() }
        }).authenticate(bilgi)
    }
}
