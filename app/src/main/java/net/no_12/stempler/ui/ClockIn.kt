package net.no_12.stempler.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.repository.StartedWork
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.DevicePlace
import net.no_12.stempler.location.PlaceSuggester

/** Clocking in never waits for the position, so the start time is exact. */
class ClockIn(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val scope: CoroutineScope
) {
    private val _locating = MutableStateFlow<Set<Long>>(emptySet())

    val locating: StateFlow<Set<Long>> = _locating.asStateFlow()

    /**
     * Finishes even if the caller is gone. Null if there is nothing to tell, because the user clocked out meanwhile.
     *
     * @param shown location the user saw when clocking in, used if the position cannot be determined again
     */
    suspend fun locate(work: StartedWork, transportation: Transport?, shown: WorkLocation? = null): UiText? {
        val id = work.session.id
        _locating.update { it + id }
        val message = scope.async {
            try {
                addPlace(work, transportation, shown)
            } finally {
                _locating.update { it - id }
            }
        }.await()
        return if (repository.isRunning(id)) message else work.shortenedMessages().takeIf { it.isNotEmpty() }?.joined("\n")
    }

    private suspend fun addPlace(work: StartedWork, transportation: Transport?, shown: WorkLocation?): UiText {
        val location = when (val place = placeSuggester.findPlace()) {
            is DevicePlace.Known -> place.location
            is DevicePlace.Unknown -> shown.takeIf { place.isUndetermined }
                ?: return textOf(R.string.clocked_in_unknown_place, place.reason).withLines(work.shortenedMessages())
        }
        val session = repository.assignLocation(work.session.id, location, transportation)
            ?: return textOf(R.string.clocked_in).withLines(work.shortenedMessages())
        return work.messageAt(location, session.transportation)
    }
}
