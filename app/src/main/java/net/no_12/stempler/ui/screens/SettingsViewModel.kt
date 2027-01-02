package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Coordinates
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.repository.DeletedLocation
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.TagReader
import net.no_12.stempler.ui.TagReading
import net.no_12.stempler.ui.TagTarget
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.asScreenState
import net.no_12.stempler.ui.textOf
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.ui.theme.AppearanceSettings
import net.no_12.stempler.ui.today

data class SettingsUiState(
    val today: String,
    val profile: UserProfile,
    val schedule: WorkSchedule,
    val vacationAccounts: VacationAccounts,
    val locations: List<WorkLocation> = emptyList(),
    val usedLocationIds: Set<Long> = emptySet(),
    val roadDistances: List<RoadDistance> = emptyList(),
    val deviceCoordinates: Coordinates? = null,
    val tagReading: TagReading = TagReading(),
    val appearance: Appearance = Appearance()
)

class SettingsViewModel(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val tagReader: TagReader,
    private val notifier: Notifier,
    private val appearanceSettings: AppearanceSettings
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState?> = combine(
        combine(
            today, repository.profile, repository.schedule, repository.vacationAccounts(today), repository.allLocations
        ) { today, profile, schedule, accounts, locations ->
            SettingsUiState(today, profile, schedule, accounts, locations)
        },
        combine(repository.usedLocationIds, repository.roadDistances, ::Pair),
        placeSuggester.deviceCoordinates,
        tagReader.reading,
        appearanceSettings.appearance
    ) { state, (usedLocationIds, roadDistances), deviceCoordinates, tagReading, appearance ->
        state.copy(
            usedLocationIds = usedLocationIds,
            roadDistances = roadDistances,
            deviceCoordinates = deviceCoordinates,
            tagReading = tagReading,
            appearance = appearance
        )
    }.asScreenState(viewModelScope)

    fun setAppearance(appearance: Appearance) = appearanceSettings.set(appearance)

    /** After two refusals only the Android settings help. */
    fun onNotificationsDenied() {
        viewModelScope.launch { notifier.show(textOf(R.string.notifications_refused)) }
    }

    fun setDefaultTransportation(transportation: Transport) {
        viewModelScope.launch { repository.updateProfile { it.copy(defaultTransportation = transportation) } }
    }

    fun startReadingTag(target: TagTarget): UiText? {
        val problem = tagReader.start(target)
        if (problem != null && target == TagTarget.AnyPlace) viewModelScope.launch { notifier.show(problem) }
        return problem
    }

    fun stopReadingTag() = tagReader.stop()

    fun removeTag() {
        viewModelScope.launch {
            repository.updateProfile { it.copy(registeredTagUid = "") }
            notifier.show(textOf(R.string.tag_removed))
        }
    }

    fun savePeriod(period: WorkPeriod, extraDays: Map<Int, Double>? = null) {
        viewModelScope.launch {
            notifier.show(
                if (repository.savePeriod(period, extraDays)) textOf(R.string.period_saved)
                else textOf(R.string.period_start_taken)
            )
        }
    }

    fun deletePeriod(period: WorkPeriod) {
        viewModelScope.launch {
            if (repository.deletePeriod(period)) notifier.show(textOf(R.string.period_deleted))
        }
    }

    suspend fun locateDevice(): Coordinates? = placeSuggester.locateDevice()

    fun saveLocation(location: WorkLocation, roadKm: Map<Long, Double?>) {
        viewModelScope.launch {
            val isSaved = repository.saveLocation(location, roadKm)
            if (isSaved) placeSuggester.refresh()
            notifier.show(
                if (isSaved) textOf(R.string.place_saved, location.name) else textOf(R.string.place_exists, location.name)
            )
        }
    }

    fun deleteLocation(location: WorkLocation) {
        viewModelScope.launch {
            val result = repository.deleteLocation(location)
            placeSuggester.refresh()
            notifier.show(
                when (result) {
                    DeletedLocation.REMOVED -> textOf(R.string.place_removed, location.name)
                    DeletedLocation.ARCHIVED -> textOf(R.string.place_archived, location.name)
                    DeletedLocation.KEPT_AS_HOME -> textOf(R.string.place_home_needed)
                    DeletedLocation.KEPT_AS_LAST -> textOf(R.string.place_last_needed)
                }
            )
        }
    }

    fun restoreLocation(location: WorkLocation) {
        viewModelScope.launch {
            val isRestored = repository.restoreLocation(location)
            if (isRestored) placeSuggester.refresh()
            notifier.show(
                when {
                    !isRestored -> textOf(R.string.place_exists, location.name)
                    location.isHome -> textOf(R.string.place_home_again, location.name)
                    else -> textOf(R.string.place_restored, location.name)
                }
            )
        }
    }
}
