/*
 * Getting the device location and turning it into a place name (platform geocoder first,
 * then OpenStreetMap Nominatim).
 */
package io.github.lionblaze55.aquilo.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import io.github.lionblaze55.aquilo.data.services.PlaceSearch
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Location without Google Play Services, so the app stays fully FOSS. */
object LocationHelper {

    /** Whether the app may read the location (fine or coarse). */
    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Location providers to ask, best first, that are switched on. */
    private fun providers(lm: LocationManager): List<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER)) list += LocationManager.FUSED_PROVIDER
        list += LocationManager.NETWORK_PROVIDER
        list += LocationManager.GPS_PROVIDER
        return list.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    }

    /** The freshest location Android already has, without waiting, or null. */
    @SuppressLint("MissingPermission")
    fun lastKnown(ctx: Context): Location? {
        if (!hasPermission(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return lm.allProviders.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** Asks for a fresh location and waits up to [timeoutMs]; falls back to the last known one. */
    @SuppressLint("MissingPermission")
    suspend fun current(ctx: Context, timeoutMs: Long = 12_000): Location? {
        if (!hasPermission(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val last = lastKnown(ctx)
        if (last != null && Clock.nowMs() - last.time < 10 * 60_000) return last
        val provider = providers(lm).firstOrNull() ?: return last
        val fresh = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(ctx)) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    cont.invokeOnCancellation { lm.removeUpdates(listener) }
                    @Suppress("DEPRECATION")
                    lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            }
        }
        return fresh ?: last
    }

    /** Name the coordinates using the platform geocoder, falling back to OpenStreetMap Nominatim. */
    suspend fun reverse(ctx: Context, lat: Double, lon: Double): Place {
        val platform = withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext null
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(ctx, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { a ->
                    val name = a.locality ?: a.subAdminArea ?: a.subLocality ?: a.adminArea ?: return@let null
                    Place(Place.CURRENT_ID, name, a.adminArea.orEmpty(), a.countryName.orEmpty(),
                        a.countryCode.orEmpty(), lat, lon, isCurrent = true)
                }
            }.getOrNull()
        }
        return platform ?: PlaceSearch.nameOf(lat, lon)
            ?: Place(Place.CURRENT_ID, "My location", "", "", "", lat, lon, isCurrent = true)
    }
}
