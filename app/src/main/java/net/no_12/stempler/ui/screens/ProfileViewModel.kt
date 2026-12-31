package net.no_12.stempler.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.TagReader
import net.no_12.stempler.ui.TagReading
import net.no_12.stempler.ui.TagTarget
import net.no_12.stempler.ui.asScreenState
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.ui.theme.AppearanceSettings
import net.no_12.stempler.ui.today
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule

/** @property deviceCoordinates last known position (latitude, longitude) */
data class ProfileUiState(
    val today: String,
    val profile: UserProfile,
    val schedule: WorkSchedule,
    val vacationAccounts: VacationAccounts,
    val locations: List<WorkLocation> = emptyList(),
    val roadDistances: List<RoadDistance> = emptyList(),
    val deviceCoordinates: Pair<Double, Double>? = null,
    val tagReading: TagReading = TagReading(),
    val appearance: Appearance = Appearance()
)

class ProfileViewModel(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val tagReader: TagReader,
    private val notifier: Notifier,
    private val appearanceSettings: AppearanceSettings
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState?> = combine(
        combine(
            today, repository.profile, repository.schedule, repository.vacationAccounts(today), repository.allLocations
        ) { today, profile, schedule, accounts, locations ->
            ProfileUiState(today, profile, schedule, accounts, locations)
        },
        repository.roadDistances,
        placeSuggester.deviceCoordinates,
        tagReader.reading,
        appearanceSettings.appearance
    ) { state, roadDistances, deviceCoordinates, tagReading, appearance ->
        state.copy(
            roadDistances = roadDistances,
            deviceCoordinates = deviceCoordinates,
            tagReading = tagReading,
            appearance = appearance
        )
    }.asScreenState(viewModelScope)

    fun setAppearance(appearance: Appearance) = appearanceSettings.set(appearance)

    fun setDefaultTransportation(transportation: Transport) {
        viewModelScope.launch { repository.updateProfile { it.copy(defaultTransportation = transportation) } }
    }

    // --- Tags ---

    /** Returns why no tag can be read, or null. */
    fun startReadingTag(target: TagTarget): String? {
        val problem = tagReader.start(target)
        // The dialog of a location shows the problem itself
        if (problem != null && target == TagTarget.AnyPlace) viewModelScope.launch { notifier.show(problem) }
        return problem
    }

    fun stopReadingTag() = tagReader.stop()

    /** Removes the tag without a fixed place. */
    fun removeTag() {
        viewModelScope.launch {
            repository.updateProfile { it.copy(registeredTagUid = "") }
            notifier.show("NFC-Chip entfernt")
        }
    }

    // --- Working time and vacation ---

    fun savePeriod(period: WorkPeriod) {
        viewModelScope.launch {
            notifier.show(
                if (repository.savePeriod(period)) "Arbeitszeit gespeichert"
                else "An diesem Tag beginnt schon ein anderer Zeitraum"
            )
        }
    }

    fun deletePeriod(period: WorkPeriod) {
        viewModelScope.launch {
            if (repository.deletePeriod(period)) notifier.show("Zeitraum gelöscht")
        }
    }

    fun saveVacationAdjustment(year: Int, days: Double) {
        viewModelScope.launch {
            repository.saveVacationAdjustment(year, days)
            notifier.show("Zusatztage für $year gespeichert")
        }
    }

    // --- Locations ---

    suspend fun locateDevice(): Pair<Double, Double>? = placeSuggester.locateDevice()

    fun saveLocation(location: WorkLocation, roadKm: Map<Long, Double?>) {
        viewModelScope.launch {
            val isSaved = repository.saveLocation(location, roadKm)
            if (isSaved) placeSuggester.refresh()
            notifier.show(
                if (isSaved) "Arbeitsort '${location.name}' gespeichert" else "Arbeitsort '${location.name}' gibt es bereits"
            )
        }
    }

    fun deleteLocation(location: WorkLocation) {
        viewModelScope.launch {
            val active = repository.getActiveLocations()
            if (location.isHome) {
                notifier.show("Das Zuhause wird für die Entfernungen gebraucht und lässt sich nur ersetzen.")
                return@launch
            }
            if (active.size <= 1) {
                notifier.show("Mindestens ein Arbeitsort muss erhalten bleiben.")
                return@launch
            }
            val isArchived = repository.deleteLocation(location)
            placeSuggester.refresh()
            notifier.show(
                if (isArchived) "'${location.name}' archiviert, vorhandene Einträge behalten den Ort"
                else "Arbeitsort '${location.name}' entfernt"
            )
        }
    }

    fun restoreLocation(location: WorkLocation) {
        viewModelScope.launch {
            val isRestored = repository.restoreLocation(location)
            if (isRestored) placeSuggester.refresh()
            notifier.show(
                when {
                    !isRestored -> "Arbeitsort '${location.name}' gibt es bereits"
                    location.isHome -> "'${location.name}' ist wieder dein Zuhause"
                    else -> "'${location.name}' ist wieder auswählbar"
                }
            )
        }
    }
}
