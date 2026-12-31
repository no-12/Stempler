package net.no_12.stempler.location

import android.location.Location
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.LocationHelper.Companion.isPrecise

/** Where the user is, according to the position of the device. The app never guesses. */
sealed interface DevicePlace {
    data class Known(val location: WorkLocation) : DevicePlace

    enum class Unknown(val reason: String) : DevicePlace {
        NOT_NEARBY("Kein Arbeitsort in der Nähe"),
        NO_POSITION("Standort nicht bestimmbar"),
        IMPRECISE("Standort zu ungenau"),
        NO_PERMISSION("Standort nicht freigegeben");

        /** Whether the user can still be at a location that was recognized before. */
        val isUndetermined: Boolean get() = this == NO_POSITION || this == IMPRECISE
    }
}

/** Finds out at which location the user is. */
class PlaceSuggester(
    private val locationHelper: LocationHelper,
    private val repository: WorkRepository,
    private val scope: CoroutineScope
) {
    private val _suggestion = MutableStateFlow<DevicePlace?>(null)

    /** Null until the position was determined for the first time. */
    val suggestion: StateFlow<DevicePlace?> = _suggestion.asStateFlow()

    /** Last determined position (latitude, longitude). */
    private val _deviceCoordinates = MutableStateFlow<Pair<Double, Double>?>(null)
    val deviceCoordinates: StateFlow<Pair<Double, Double>?> = _deviceCoordinates.asStateFlow()

    private var refreshJob: Job? = null
    private var determinedAt = 0L

    /** Does not wait for the position. A newer call replaces one that is still running. */
    fun refresh() {
        refreshJob?.cancel()
        // The user may be somewhere else by now
        if (SystemClock.elapsedRealtime() - determinedAt > MAX_AGE_MILLIS) _suggestion.value = null
        refreshJob = scope.launch { findPlace() }
    }

    /** Determines the position and compares it with the active locations. May take several seconds. */
    suspend fun findPlace(): DevicePlace {
        val position = determinePosition()
        val place = when {
            position != null && !position.isPrecise -> DevicePlace.Unknown.IMPRECISE
            position != null -> LocationHelper.nearbyLocation(repository.getActiveLocations(), position)
                ?.let(DevicePlace::Known) ?: DevicePlace.Unknown.NOT_NEARBY
            locationHelper.hasPermission -> DevicePlace.Unknown.NO_POSITION
            else -> DevicePlace.Unknown.NO_PERMISSION
        }
        _suggestion.value = place
        determinedAt = SystemClock.elapsedRealtime()
        return place
    }

    /** Current position as latitude and longitude, or null if it cannot be determined. May take several seconds. */
    suspend fun locateDevice(): Pair<Double, Double>? = determinePosition()?.let { it.latitude to it.longitude }

    private suspend fun determinePosition(): Location? =
        locationHelper.currentLocation()?.also { _deviceCoordinates.value = it.latitude to it.longitude }

    private companion object {
        const val MAX_AGE_MILLIS = 2 * 60_000L
    }
}
