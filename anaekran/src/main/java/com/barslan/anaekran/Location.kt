package com.barslan.anaekran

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
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// Hava Durumu uygulamasındaki konum bulma ile aynı mantık: önce GPS/ağ, sonra adres çözümü.
val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

fun hasLocationPermission(context: Context) = LOCATION_PERMISSIONS.any {
    context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
}

/** Cihazın konumunu bulur ve "İlçe, Mahalle" olarak adlandırır. */
suspend fun currentPlace(context: Context): Place? {
    val location = currentLocation(context) ?: return null
    return withContext(Dispatchers.IO) {
        @Suppress("DEPRECATION")
        val address = runCatching {
            Geocoder(context, Locale("tr", "TR"))
                .getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
        }.getOrNull()
        val name = listOfNotNull(address?.subAdminArea ?: address?.locality, address?.subLocality)
            .distinct().joinToString(", ")
        Place(
            name = name.ifEmpty { address?.adminArea ?: "Konumum" },
            region = address?.adminArea ?: "",
            lat = location.latitude,
            lon = location.longitude,
        )
    }
}

@SuppressLint("MissingPermission")
private suspend fun currentLocation(context: Context): Location? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = manager.getProviders(true)
    val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        .firstOrNull { it in providers }
    val fresh = provider?.let {
        withTimeoutOrNull(10000) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    LocationManagerCompat.getCurrentLocation(
                        manager, it, signal, ContextCompat.getMainExecutor(context)
                    ) { location -> cont.resume(location) }
                }.onFailure { cont.resume(null) }
            }
        }
    }
    return fresh ?: providers
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
}
