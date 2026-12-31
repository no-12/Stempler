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
import net.no_12.stempler.data.repository.messageAt
import net.no_12.stempler.data.repository.movedMessages
import net.no_12.stempler.location.ClockIn
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.nfc.TagScanFilter
import net.no_12.stempler.util.TimeUtils

/** What concerns the whole app and not only one tab: start, theme, messages and scanned tags. */
class MainViewModel(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val clockIn: ClockIn,
    private val tagReader: TagReader,
    private val notifier: Notifier,
    val appearance: StateFlow<Appearance>,
    private val backUp: suspend () -> Unit,
    setTagScanEnabled: (Boolean) -> Unit
) : ViewModel() {

    val messages: Flow<Message> = notifier.messages

    /** Whether the app wants to receive tags while it is in the foreground. */
    val isNfcNeeded: StateFlow<Boolean> = combine(
        repository.hasRegisteredTag.onStart { emit(false) },
        tagReader.reading
    ) { hasTag, reading ->
        hasTag || reading.target != null
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun undo(message: Message) {
        viewModelScope.launch {
            if (message.undo?.invoke() == false) notifier.show("Rückgängig machen ist nicht mehr möglich")
        }
    }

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
            backUp()
        }
    }

    /** Handles a scanned NFC tag: reads it for the settings or stamps. */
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
            notifier.show("NFC-Chip gespeichert")
        }
    }

    private suspend fun stamp(tagUid: String) {
        val result = repository.handleTagScan(tagUid)
        if (result != TagScanResult.UnknownTag) notifier.vibrate()
        val message = when (result) {
            TagScanResult.UnknownTag -> return
            is TagScanResult.Started -> clockedIn(result) ?: return
            TagScanResult.Resumed -> "Pause beendet"
            is TagScanResult.Stopped -> "Ausgestempelt und Feierabend!" + result.work.movedMessages()
        }
        notifier.show(
            "NFC-Chip erkannt: $tagUid\n$message",
            undo = (result as? TagScanResult.Stopped)?.let { { repository.undoStop(it.work) } }
        )
    }

    /** Without a fixed location of the tag this may take several seconds. Null if there is nothing to tell anymore. */
    private suspend fun clockedIn(result: TagScanResult.Started): String? {
        val message = result.location?.let(result.work::messageAt)
            ?: clockIn.locate(result.work, repository.getProfileDirect().defaultTransportation)
            ?: return null
        return message + result.forgotten
            ?.let { "\nAusstempeln vergessen: Bitte das Ende vom ${TimeUtils.formatShortDate(it.date)} prüfen" }.orEmpty()
    }
}
