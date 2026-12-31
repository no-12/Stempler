package net.no_12.stempler.ui

import android.content.Context
import android.nfc.NfcAdapter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface TagTarget {
    data object AnyPlace : TagTarget

    data object EditedLocation : TagTarget
}

/** @property target while set, the next tag is read for it and does not stamp */
data class TagReading(val target: TagTarget? = null, val uidForLocation: String? = null)

class TagReader(private val context: Context) {
    private val _reading = MutableStateFlow(TagReading())
    val reading: StateFlow<TagReading> = _reading.asStateFlow()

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

    fun stop() {
        _reading.value = TagReading()
    }

    fun take(tagUid: String): TagTarget? {
        val target = _reading.value.target
        if (target != null) {
            _reading.value = TagReading(uidForLocation = tagUid.takeIf { target == TagTarget.EditedLocation })
        }
        return target
    }
}
