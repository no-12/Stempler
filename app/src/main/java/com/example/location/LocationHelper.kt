package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.data.model.WorkLocation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class LocationHelper(private val context: Context) {

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    /** Approximate location is enough, users may refuse the precise one. */
    fun hasLocationPermission(): Boolean =
        isGranted(android.Manifest.permission.ACCESS_FINE_LOCATION) ||
            isGranted(android.Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Most accurate known position that is not older than [MAX_AGE_MILLIS]; returns immediately. */
    @SuppressLint("MissingPermission")
    fun recentLocation(): Location? {
        if (!hasLocationPermission()) return null
        return locationManager?.getProviders(true).orEmpty()
            .mapNotNull {
                try {
                    locationManager?.getLastKnownLocation(it)
                } catch (e: SecurityException) {
                    null
                }
            }
            .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos <= MAX_AGE_MILLIS * 1_000_000 }
            .minByOrNull { it.accuracy }
    }

    /** Recent position or, if there is none, a newly determined one. May take several seconds. */
    suspend fun currentLocation(): Location? {
        recentLocation()?.let { return it }
        if (!hasLocationPermission()) return null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (isGranted(android.Manifest.permission.ACCESS_FINE_LOCATION)) add(LocationManager.GPS_PROVIDER)
        }
        val enabled = locationManager?.getProviders(true).orEmpty()
        return providers.filter { it in enabled }.firstNotNullOfOrNull { provider ->
            withTimeoutOrNull(REQUEST_TIMEOUT_MILLIS) { requestLocation(provider) }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestLocation(provider: String): Location? {
        val manager = locationManager ?: return null
        return suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(
                    manager, provider, signal, ContextCompat.getMainExecutor(context)
                ) { location -> if (continuation.isActive) continuation.resume(location) }
            } catch (e: SecurityException) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    companion object {
        private const val MAX_AGE_MILLIS = 2 * 60_000L
        private const val REQUEST_TIMEOUT_MILLIS = 8_000L

        /** Radius around a saved location in which the user counts as being there. */
        private const val MAX_DISTANCE_METERS = 500f

        /**
         * Name of the closest saved location near [position]. Falls back to the first location that
         * is not home if the position is unknown or no saved location is nearby.
         */
        fun suggestWorkplace(locations: List<WorkLocation>, position: Location?): String {
            val nearest = position?.let {
                locations.mapNotNull { location ->
                    val latitude = location.latitude ?: return@mapNotNull null
                    val longitude = location.longitude ?: return@mapNotNull null
                    val distance = FloatArray(1)
                    Location.distanceBetween(it.latitude, it.longitude, latitude, longitude, distance)
                    location to distance[0]
                }
                    .filter { (_, distance) -> distance <= MAX_DISTANCE_METERS + it.accuracy }
                    .minByOrNull { (_, distance) -> distance }
                    ?.first
            }
            return (nearest ?: locations.firstOrNull { !it.isHome } ?: locations.firstOrNull())?.name ?: "Office"
        }
    }
}
