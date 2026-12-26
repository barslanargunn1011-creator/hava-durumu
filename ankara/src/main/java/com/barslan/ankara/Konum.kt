package com.barslan.ankara

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

val KIZILAY = Nokta(39.9208, 32.8541)

object Konum {
    fun izin(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun tamIzin(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun al(c: Context): Nokta? = bul(c)?.also { if (it.metre(KIZILAY) < 90_000) Depo.sonKonumYap(it) }

    @SuppressLint("MissingPermission")
    private suspend fun bul(c: Context): Nokta? {
        if (!izin(c)) return null
        val lm = c.getSystemService(LocationManager::class.java)
        val kaynak = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        val son = kaynak.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (son != null && System.currentTimeMillis() - son.time < 60_000) return son.nokta()
        val sirali = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter { it in kaynak }
        for (k in sirali) {
            val l = withTimeoutOrNull(6_000) {
                suspendCancellableCoroutine<Location?> { s ->
                    val iptal = CancellationSignal()
                    s.invokeOnCancellation { iptal.cancel() }
                    runCatching {
                        LocationManagerCompat.getCurrentLocation(lm, k, iptal, ContextCompat.getMainExecutor(c)) { x: Location? -> if (s.isActive) s.resume(x) }
                    }.onFailure { if (s.isActive) s.resume(null) }
                }
            }
            if (l != null) return l.nokta()
        }
        return son?.nokta()
    }

    /** Telefonun adres servisi, Ankara ile sınırlı. */
    @Suppress("DEPRECATION")
    suspend fun adresAra(c: Context, q: String): List<Yer> = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext emptyList()
        runCatching {
            Geocoder(c, java.util.Locale("tr", "TR")).getFromLocationName(if (q.contains("ankara", true)) q else "$q, Ankara", 6, 39.0, 31.0, 40.8, 33.9)
        }.getOrNull().orEmpty().filter { it.hasLatitude() && it.hasLongitude() }.map { a ->
            val adres = a.getAddressLine(0) ?: q
            val ad = a.featureName?.takeIf { f -> f.any { it.isLetter() } && !adres.startsWith(f) }?.let { "$it, $adres" } ?: adres
            Yer(ad.removeSuffix(", Türkiye"), Nokta(a.latitude, a.longitude))
        }.distinctBy { it.ad }
    }

    @Suppress("DEPRECATION")
    suspend fun adi(c: Context, n: Nokta): String = withContext(Dispatchers.IO) {
        runCatching { Geocoder(c, java.util.Locale("tr", "TR")).getFromLocation(n.lat, n.lng, 1)?.firstOrNull() }.getOrNull()
            ?.let { a -> listOfNotNull(a.thoroughfare ?: a.featureName, a.subLocality ?: a.subAdminArea).joinToString(", ") }?.takeIf { it.isNotBlank() } ?: "Haritadan seçilen yer"
    }
}

fun Location.nokta() = Nokta(latitude, longitude)
