package com.example.location

import android.location.Location
import com.example.data.model.WorkLocation
import com.example.data.repository.WorkRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Suggests the location the user is at, based on the position of the device. */
class PlaceSuggester(
    private val locationHelper: LocationHelper,
    private val repository: WorkRepository,
    private val scope: CoroutineScope
) {
    private val _suggestedLocationId = MutableStateFlow<Long?>(null)
    val suggestedLocationId: StateFlow<Long?> = _suggestedLocationId.asStateFlow()

    /** Last determined position (latitude, longitude). */
    private val _deviceCoordinates = MutableStateFlow<Pair<Double, Double>?>(null)
    val deviceCoordinates: StateFlow<Pair<Double, Double>?> = _deviceCoordinates.asStateFlow()

    private var refreshJob: Job? = null

    /** Does not wait for the position. A newer call replaces one that is still running. */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val locations = repository.getActiveLocations()
            // Determining the position can take a while, never suggest a deleted location meanwhile
            if (locations.none { it.id == _suggestedLocationId.value }) {
                _suggestedLocationId.value = LocationHelper.suggestLocation(locations, null).id
            }
            _suggestedLocationId.value = LocationHelper.suggestLocation(locations, determinePosition()).id
        }
    }

    /** Current position as latitude and longitude, or null if it cannot be determined. May take several seconds. */
    suspend fun locateDevice(): Pair<Double, Double>? = determinePosition()?.let { it.latitude to it.longitude }

    /** The active location at the current position, or null if it cannot be determined. May take several seconds. */
    suspend fun suggestAtDevice(): WorkLocation? =
        determinePosition()?.let { LocationHelper.suggestLocation(repository.getActiveLocations(), it) }

    private suspend fun determinePosition(): Location? =
        locationHelper.currentLocation()?.also { _deviceCoordinates.value = it.latitude to it.longitude }

    /** Uses only a position that is already known and returns immediately. */
    fun suggestNow(locations: List<WorkLocation>): WorkLocation =
        LocationHelper.suggestLocation(locations, locationHelper.recentLocation())
}
