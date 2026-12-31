package net.no_12.stempler.ui

import android.content.Context
import android.nfc.NfcAdapter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What a tag is being read for. */
sealed interface TagTarget {
    /** The tag in the profile; the position decides the workplace. */
    data object AnyPlace : TagTarget

    /** The location that is being edited in the profile. */
    data object EditedLocation : TagTarget
}

/**
 * @property target while set, the next scanned tag is only read for it and does not stamp
 * @property uidForLocation read for the edited location, only stored when the user saves it
 */
data class TagReading(val target: TagTarget? = null, val uidForLocation: String? = null)

/** Reads a new tag for the settings instead of stamping with it. */
class TagReader(private val context: Context) {
    private val _reading = MutableStateFlow(TagReading())
    val reading: StateFlow<TagReading> = _reading.asStateFlow()

    /** Returns why no tag can be read, or null. */
    fun start(target: TagTarget): String? {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        return when {
            adapter == null -> "Dieses Gerät unterstützt kein NFC"
            !adapter.isEnabled -> "Bitte zuerst NFC in den Android-Einstellungen einschalten"
            else -> {
                _reading.value = _reading.value.copy(target = target)
                null
            }
        }
    }

    /** Ends reading. A tag that was read for the edited location and not used yet is forgotten. */
    fun stop() {
        _reading.value = TagReading()
    }

    /** Takes a scanned tag if one is being read. Returns what for, or null if the tag should stamp. */
    fun take(tagUid: String): TagTarget? {
        val target = _reading.value.target
        if (target != null) {
            _reading.value = TagReading(uidForLocation = tagUid.takeIf { target == TagTarget.EditedLocation })
        }
        return target
    }
}
