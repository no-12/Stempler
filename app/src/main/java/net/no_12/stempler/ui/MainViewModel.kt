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
import net.no_12.stempler.R
import net.no_12.stempler.data.repository.TagScanResult
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.location.PlaceSuggester
import net.no_12.stempler.nfc.TagScanFilter
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.util.TimeUtils

class MainViewModel(
    private val repository: WorkRepository,
    private val placeSuggester: PlaceSuggester,
    private val clockIn: ClockIn,
    private val tagReader: TagReader,
    private val notifier: Notifier,
    val appearance: StateFlow<Appearance>,
    private val backUp: suspend () -> Unit,
    private val refreshNotification: suspend () -> Unit,
    setTagScanEnabled: (Boolean) -> Unit
) : ViewModel() {

    val messages: Flow<Message> = notifier.messages

    val isNfcNeeded: StateFlow<Boolean> = combine(
        repository.hasRegisteredTag.onStart { emit(false) },
        tagReader.reading
    ) { hasTag, reading ->
        hasTag || reading.target != null
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun undo(message: Message) {
        viewModelScope.launch {
            if (message.undo?.invoke() == false) notifier.show(textOf(R.string.undo_impossible))
        }
    }

    private val tagScanFilter = TagScanFilter()

    private val setup = viewModelScope.launch { repository.ensureDefaultLocationsAndProfile() }

    init {
        viewModelScope.launch {
            repository.hasRegisteredTag.collect { setTagScanEnabled(it) }
        }
    }

    fun onAppOpened() {
        viewModelScope.launch {
            setup.join()
            placeSuggester.refresh()
            refreshNotification()
            backUp()
        }
    }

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
            notifier.show(textOf(R.string.tag_saved))
        }
    }

    private suspend fun stamp(tagUid: String) {
        val result = repository.handleTagScan(tagUid)
        if (result != TagScanResult.UnknownTag) notifier.vibrate()
        val message = when (result) {
            TagScanResult.UnknownTag -> return
            is TagScanResult.Started -> clockedIn(result) ?: return
            TagScanResult.Resumed -> textOf(R.string.pause_ended_short)
            is TagScanResult.Stopped -> textOf(R.string.clocked_out).withLines(result.work.movedMessages())
        }
        notifier.show(
            message,
            undo = (result as? TagScanResult.Stopped)?.let { { repository.undoStop(it.work) } }
        )
    }

    private suspend fun clockedIn(result: TagScanResult.Started): UiText? {
        val message = result.location?.let(result.work::messageAt)
            ?: clockIn.locate(result.work, repository.ensureDefaultLocationsAndProfile().defaultTransportation)
            ?: return null
        val forgotten = result.forgotten?.let { textOf(R.string.forgotten_check_end, TimeUtils.formatShortDate(it.date)) }
        return message.withLines(listOfNotNull(forgotten))
    }
}
