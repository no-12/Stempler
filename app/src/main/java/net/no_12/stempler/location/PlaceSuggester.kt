package net.no_12.stempler.location

import android.location.Location
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.Coordinates
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.LocationHelper.Companion.isPrecise

sealed interface DevicePlace {
    data class Known(val location: WorkLocation) : DevicePlace

    enum class Unknown(val reason: String) : DevicePlace {
        NOT_NEARBY("Kein Arbeitsort in der Nähe"),
        NO_POSITION("Standort nicht bestimmbar"),
        IMPRECISE("Standort zu ungenau"),
        NO_PERMISSION("Standort nicht freigegeben");

        val isUndetermined: Boolean get() = this == NO_POSITION || this == IMPRECISE
    }
}

class PlaceSuggester(
    private val locationHelper: LocationHelper,
    private val repository: WorkRepository,
    private val scope: CoroutineScope
) {
    private val _suggestion = MutableStateFlow<DevicePlace?>(null)

    /** Null until the position was determined once. */
    val suggestion: StateFlow<DevicePlace?> = _suggestion.asStateFlow()

    private val _deviceCoordinates = MutableStateFlow<Coordinates?>(null)
    val deviceCoordinates: StateFlow<Coordinates?> = _deviceCoordinates.asStateFlow()

    private var refreshJob: Job? = null
    private var determinedAt = 0L

    fun refresh() {
        refreshJob?.cancel()
        if (SystemClock.elapsedRealtime() - determinedAt > MAX_AGE_MILLIS) _suggestion.value = null
        refreshJob = scope.launch { findPlace() }
    }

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

    suspend fun locateDevice(): Coordinates? = determinePosition()?.let { Coordinates(it.latitude, it.longitude) }

    private suspend fun determinePosition(): Location? =
        locationHelper.currentLocation()?.also { _deviceCoordinates.value = Coordinates(it.latitude, it.longitude) }

    private companion object {
        const val MAX_AGE_MILLIS = 2 * 60_000L
    }
}
