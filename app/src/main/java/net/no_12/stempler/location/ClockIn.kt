package net.no_12.stempler.location

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.UNKNOWN_PLACE
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.repository.StartedWork
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.data.repository.messageAt
import net.no_12.stempler.data.repository.shortenedMessages

/**
 * Adds the location to work that was just started. Clocking in itself never waits for the position,
 * so the start time is exact and nothing is lost if the app is closed meanwhile.
 */
class ClockIn(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val scope: CoroutineScope
) {
    private val _locating = MutableStateFlow<Set<Long>>(emptySet())

    /** Ids of the sessions whose location is still being determined. */
    val locating: StateFlow<Set<Long>> = _locating.asStateFlow()

    /**
     * Finishes even if the caller is gone, for example because the app was closed right after a tag scan.
     *
     * @param shown the location the user saw as recognized when clocking in. It counts if the position
     *   cannot be determined again, for example inside the building.
     * @return tells the user where they clocked in. If they clocked out meanwhile, that message with the button
     *   to undo it must not be replaced, so only what happened to other entries is told, or null if there is nothing.
     */
    suspend fun locate(work: StartedWork, transportation: Transport?, shown: WorkLocation? = null): String? {
        val id = work.session.id
        _locating.update { it + id }
        val message = scope.async {
            try {
                addPlace(work, transportation, shown)
            } finally {
                _locating.update { it - id }
            }
        }.await()
        return if (repository.isRunning(id)) message else work.shortenedMessages().trimStart().ifEmpty { null }
    }

    private suspend fun addPlace(work: StartedWork, transportation: Transport?, shown: WorkLocation?): String {
        val location = when (val place = placeSuggester.findPlace()) {
            is DevicePlace.Known -> place.location
            is DevicePlace.Unknown -> shown.takeIf { place.isUndetermined }
                ?: return "Eingestempelt, $UNKNOWN_PLACE: ${place.reason}" + work.shortenedMessages()
        }
        val session = repository.assignLocation(work.session.id, location, transportation)
            // The user was faster and knows the location
            ?: return "Eingestempelt" + work.shortenedMessages()
        return work.messageAt(location, session.transportation)
    }
}
