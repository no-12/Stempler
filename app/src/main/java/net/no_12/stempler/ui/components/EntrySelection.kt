package net.no_12.stempler.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkSession
import java.io.Serializable

/** Entries of the calendar that are marked to be deleted together. */
data class EntrySelection(
    val sessionIds: Set<Long> = emptySet(),
    val absenceIds: Set<Long> = emptySet()
) : Serializable {
    val count get() = sessionIds.size + absenceIds.size

    /** E.g. "1 Arbeitszeit und 2 Abwesenheiten". */
    val label: String
        get() = listOfNotNull(
            counted(sessionIds.size, "Arbeitszeit", "Arbeitszeiten"),
            counted(absenceIds.size, "Abwesenheit", "Abwesenheiten")
        ).joinToString(" und ")

    fun toggle(session: WorkSession) = copy(sessionIds = sessionIds.toggled(session.id))

    fun toggle(absence: Absence) = copy(absenceIds = absenceIds.toggled(absence.id))

    /** Without entries that do not exist anymore. */
    fun existing(sessions: List<WorkSession>, absences: List<Absence>) = EntrySelection(
        sessionIds intersect sessions.map { it.id }.toSet(),
        absenceIds intersect absences.map { it.id }.toSet()
    )

    private fun Set<Long>.toggled(id: Long) = if (id in this) this - id else this + id

    private fun counted(count: Int, one: String, many: String) =
        if (count == 0) null else "$count ${if (count == 1) one else many}"
}

/**
 * How a card takes part in a selection.
 *
 * @property isActive whether entries are being selected. Then a tap is enough, otherwise a long press starts it.
 */
data class CardSelection(val isActive: Boolean, val isSelected: Boolean, val onToggle: () -> Unit)

@Composable
internal fun Modifier.selectableCard(selection: CardSelection): Modifier {
    val onToggle by rememberUpdatedState(selection.onToggle)
    return if (selection.isActive) toggleable(selection.isSelected) { onToggle() }
    else pointerInput(Unit) { detectTapGestures(onLongPress = { onToggle() }) }
        .semantics { onLongClick("Auswählen") { onToggle(); true } }
}

@Composable
fun SelectionBar(selection: EntrySelection, onDelete: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth().testTag("selection_bar"), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel, modifier = Modifier.testTag("cancel_selection")) {
            Icon(Icons.Default.Close, contentDescription = "Auswahl beenden")
        }
        Text(
            if (selection.count == 0) "Einträge antippen" else "${selection.count} ausgewählt",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f).testTag("selection_count")
        )
        TextButton(
            onClick = onDelete,
            enabled = selection.count > 0,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("delete_selection")
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Löschen")
        }
    }
}

@Composable
fun DeleteSelectionDialog(selection: EntrySelection, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AppDialog(
        title = "Einträge löschen",
        onDismiss = onDismiss,
        confirmText = "Löschen",
        onConfirm = onConfirm,
        isDestructive = true,
        confirmTestTag = "confirm_delete_selection"
    ) {
        Text("${selection.label} unwiderruflich löschen?")
    }
}
