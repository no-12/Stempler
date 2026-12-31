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

/** Why a location is suggested. */
enum class SuggestionBasis {
    /** The device is at this location. */
    POSITION,

    /** The usual workplace, because the position is unknown or no saved location is nearby. */
    DEFAULT,

    /** The usual workplace, because the app must not determine the position. */
    NO_PERMISSION
}

data class PlaceSuggestion(val locationId: Long, val basis: SuggestionBasis)

/** Suggests the location the user is at, based on the position of the device. */
class PlaceSuggester(
    private val locationHelper: LocationHelper,
    private val repository: WorkRepository,
    private val scope: CoroutineScope
) {
    private val _suggestion = MutableStateFlow<PlaceSuggestion?>(null)
    val suggestion: StateFlow<PlaceSuggestion?> = _suggestion.asStateFlow()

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
            if (locations.none { it.id == _suggestion.value?.locationId }) {
                _suggestion.value = defaultSuggestion(locations)
            }
            val nearby = determinePosition()?.let { LocationHelper.nearbyLocation(locations, it) }
            _suggestion.value = nearby?.let { PlaceSuggestion(it.id, SuggestionBasis.POSITION) }
                ?: defaultSuggestion(locations)
        }
    }

    private fun defaultSuggestion(locations: List<WorkLocation>) = PlaceSuggestion(
        LocationHelper.suggestLocation(locations, position = null).id,
        if (locationHelper.hasPermission) SuggestionBasis.DEFAULT else SuggestionBasis.NO_PERMISSION
    )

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
