package net.no_12.stempler.ui.components

import androidx.annotation.PluralsRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.Serializable
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.countedText
import net.no_12.stempler.ui.joined
import net.no_12.stempler.ui.textOf

data class EntrySelection(
    val sessionIds: Set<Long> = emptySet(),
    val absenceIds: Set<Long> = emptySet()
) : Serializable {
    val count get() = sessionIds.size + absenceIds.size

    val label: UiText
        get() = listOfNotNull(
            counted(R.plurals.sessions, sessionIds.size), counted(R.plurals.absences, absenceIds.size)
        ).let { if (it.size == 2) textOf(R.string.both, it[0], it[1]) else it.joined("") }

    fun toggle(session: WorkSession) = copy(sessionIds = sessionIds.toggled(session.id))

    fun toggle(absence: Absence) = copy(absenceIds = absenceIds.toggled(absence.id))

    fun existing(sessions: List<WorkSession>, absences: List<Absence>) = EntrySelection(
        sessionIds intersect sessions.map { it.id }.toSet(),
        absenceIds intersect absences.map { it.id }.toSet()
    )

    private fun Set<Long>.toggled(id: Long) = if (id in this) this - id else this + id

    private fun counted(@PluralsRes id: Int, count: Int): UiText? = if (count == 0) null else countedText(id, count)
}

data class CardSelection(val isActive: Boolean, val isSelected: Boolean, val onToggle: () -> Unit)

@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.selectableCard(
    selection: CardSelection,
    editLabel: String,
    selectLabel: String,
    onClick: (() -> Unit)?
): Modifier =
    if (selection.isActive) toggleable(selection.isSelected) { selection.onToggle() }
    else combinedClickable(
        onClickLabel = editLabel,
        onLongClickLabel = selectLabel,
        onLongClick = selection.onToggle,
        onClick = onClick ?: {}
    )

@Composable
fun SelectionBar(selection: EntrySelection, onDelete: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth().testTag("selection_bar"), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel, modifier = Modifier.testTag("cancel_selection")) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.selection_end))
        }
        Text(
            if (selection.count == 0) stringResource(R.string.selection_hint) else stringResource(R.string.selection_count, selection.count),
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
            Text(stringResource(R.string.delete))
        }
    }
}
