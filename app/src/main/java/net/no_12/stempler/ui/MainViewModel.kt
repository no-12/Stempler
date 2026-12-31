package net.no_12.stempler.ui

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.no_12.stempler.data.repository.TagScanResult
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.data.repository.shortenedMessages
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.theme.ThemeMode
import net.no_12.stempler.nfc.TagScanFilter
import net.no_12.stempler.util.TimeUtils

/** What concerns the whole app and not only one tab: start, theme, messages and scanned tags. */
class MainViewModel(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val tagReader: TagReader,
    private val notifier: Notifier,
    val themeMode: StateFlow<ThemeMode>,
    setTagScanEnabled: (Boolean) -> Unit
) : ViewModel() {

    val messages: Flow<String> = notifier.messages

    /** Whether the app wants to receive tags while it is in the foreground. */
    val isNfcNeeded: StateFlow<Boolean> = combine(
        repository.hasRegisteredTag.onStart { emit(false) },
        tagReader.reading
    ) { hasTag, reading ->
        hasTag || reading.target != null
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val tagScanFilter = TagScanFilter()

    private val setup = viewModelScope.launch { repository.ensureDefaultLocationsAndProfile() }

    init {
        viewModelScope.launch {
            repository.hasRegisteredTag.collect { setTagScanEnabled(it) }
        }
    }

    /** The user may be somewhere else than the last time, even if the app was not closed. */
    fun onAppOpened() {
        viewModelScope.launch {
            setup.join()
            placeSuggester.refresh()
        }
    }

    /** Handles a scanned RFID / NFC tag: reads it for the settings or stamps. */
    fun handleTagScan(tagUid: String) {
        if (tagScanFilter.isRepeated(tagUid, SystemClock.elapsedRealtime())) return

        val target = tagReader.take(tagUid)
        if (target == null) {
            viewModelScope.launch { stamp(tagUid) }
            return
        }
        notifier.vibrate()
        if (target == TagTarget.AnyPlace) viewModelScope.launch {
            repository.updateProfile { it.copy(registeredTagUid = tagUid) }
            notifier.show("Tag gespeichert")
        }
    }

    private suspend fun stamp(tagUid: String) {
        val result = repository.handleTagScan(tagUid, placeSuggester::suggestNow)
        val message = when (result) {
            is TagScanResult.Started ->
                "RFID-Tag erkannt: $tagUid\nEingestempelt: ${result.location.nameWith(result.work.session.transportation)}" +
                    result.work.shortenedMessages() +
                    result.forgotten?.let { "\nAusstempeln vergessen: Bitte das Ende vom ${TimeUtils.formatShortDate(it.date)} prüfen" }.orEmpty()
            TagScanResult.Resumed -> "RFID-Tag erkannt: $tagUid\nPause beendet"
            TagScanResult.Stopped -> "RFID-Tag erkannt: $tagUid\nAusgestempelt und Feierabend!"
            TagScanResult.UnknownTag -> return
        }
        notifier.vibrate()
        notifier.show(message)

        // The stamp must not wait for the position, so an unknown one is looked up afterwards
        if (result is TagScanResult.Started && !result.isPlaceFixedByTag) {
            val place = placeSuggester.suggestAtDevice() ?: return
            if (repository.correctLocation(result.work.session, place)) {
                notifier.show("Arbeitsort per Standort angepasst: ${place.name}")
            }
        }
    }
}
