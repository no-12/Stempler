package net.no_12.stempler.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import net.no_12.stempler.data.model.WorkLocation
import kotlin.coroutines.resume

class LocationHelper(private val context: Context) {

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    val hasPermission: Boolean get() = context.hasLocationPermission()

    /** Newest known position that is not older than [MAX_AGE_MILLIS], a precise one if possible. */
    @SuppressLint("MissingPermission")
    private fun recentLocation(): Location? {
        if (!context.hasLocationPermission()) return null
        return locationManager?.getProviders(true).orEmpty()
            .mapNotNull {
                try {
                    locationManager?.getLastKnownLocation(it)
                } catch (e: SecurityException) {
                    null
                }
            }
            .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos <= MAX_AGE_MILLIS * 1_000_000 }
            .maxWithOrNull(compareBy({ it.isPrecise }, { it.elapsedRealtimeNanos }))
    }

    /**
     * Newly determined position. After [REQUEST_TIMEOUT_MILLIS] at the latest the best one there is or null.
     * A precise recent one is better than a new one that is not, e.g. just after entering a building, see [isPrecise].
     */
    suspend fun currentLocation(): Location? {
        if (!context.hasLocationPermission()) return null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (context.isGranted(android.Manifest.permission.ACCESS_FINE_LOCATION)) add(LocationManager.GPS_PROVIDER)
        }
        val enabled = locationManager?.getProviders(true).orEmpty()
        // All at once, so that one without reception does not use up the time of the others
        var best: Location? = null
        val precise = withTimeoutOrNull(REQUEST_TIMEOUT_MILLIS) {
            channelFlow {
                providers.filter { it in enabled }.forEach { launch { requestLocation(it)?.let { position -> send(position) } } }
            }.firstOrNull { position ->
                best = listOfNotNull(best, position).minBy { it.accuracy }
                position.isPrecise
            }
        }
        if (precise != null) return precise
        val recent = recentLocation()
        return recent?.takeIf { it.isPrecise } ?: best ?: recent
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
        private const val REQUEST_TIMEOUT_MILLIS = 10_000L

        /** Radius around a saved location in which the user counts as being there. */
        private const val MAX_DISTANCE_METERS = 500f

        /** With a larger uncertainty, e.g. from a cell tower, the user could be somewhere else entirely. */
        private const val MAX_ACCURACY_METERS = 500f

        /** Whether the position is good enough to recognize a location. */
        val Location.isPrecise: Boolean get() = accuracy <= MAX_ACCURACY_METERS

        /** The closest saved location near [position], or null if there is none. */
        fun nearbyLocation(locations: List<WorkLocation>, position: Location): WorkLocation? =
            locations.mapNotNull { location ->
                val latitude = location.latitude ?: return@mapNotNull null
                val longitude = location.longitude ?: return@mapNotNull null
                val distance = FloatArray(1)
                Location.distanceBetween(position.latitude, position.longitude, latitude, longitude, distance)
                location to distance[0]
            }
                .filter { (_, distance) -> distance <= MAX_DISTANCE_METERS + position.accuracy }
                .minByOrNull { (_, distance) -> distance }
                ?.first
    }
}
