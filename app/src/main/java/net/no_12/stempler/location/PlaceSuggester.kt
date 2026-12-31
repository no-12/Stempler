package net.no_12.stempler.location

import android.location.Location
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.repository.WorkRepository

/** Where the user is, according to the position of the device. The app never guesses. */
sealed interface DevicePlace {
    data class Known(val location: WorkLocation) : DevicePlace

    enum class Unknown(val reason: String) : DevicePlace {
        NOT_NEARBY("Kein Arbeitsort in der Nähe"),
        NO_POSITION("Standort nicht bestimmbar"),
        NO_PERMISSION("Standort nicht freigegeben")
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

    /** Does not wait for the position. A newer call replaces one that is still running. */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch { findPlace() }
    }

    /** Determines the position and compares it with the active locations. May take several seconds. */
    suspend fun findPlace(): DevicePlace {
        val position = determinePosition()
        val place = when {
            position != null -> LocationHelper.nearbyLocation(repository.getActiveLocations(), position)
                ?.let(DevicePlace::Known) ?: DevicePlace.Unknown.NOT_NEARBY
            locationHelper.hasPermission -> DevicePlace.Unknown.NO_POSITION
            else -> DevicePlace.Unknown.NO_PERMISSION
        }
        _suggestion.value = place
        return place
    }

    /** Current position as latitude and longitude, or null if it cannot be determined. May take several seconds. */
    suspend fun locateDevice(): Pair<Double, Double>? = determinePosition()?.let { it.latitude to it.longitude }

    private suspend fun determinePosition(): Location? =
        locationHelper.currentLocation()?.also { _deviceCoordinates.value = it.latitude to it.longitude }
}
