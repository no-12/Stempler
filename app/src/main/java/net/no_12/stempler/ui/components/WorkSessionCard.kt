package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.WorkedTime

/** Instead of the location while the position is being determined. */
const val LOCATING_TEXT = "Standort wird bestimmt …"

/**
 * A recorded work session, looks the same in the punch clock and in the calendar. Tapping it opens the editor,
 * which shows everything else.
 *
 * @param workedTime passed in because the time of a running session changes although [session] stays the same
 * @param isLocating whether an unknown location is about to be found
 */
@Composable
fun WorkSessionCard(
    session: WorkSession,
    locations: List<WorkLocation>,
    workedTime: WorkedTime,
    onEdit: (WorkSession) -> Unit,
    modifier: Modifier = Modifier,
    selection: CardSelection? = null,
    isLocating: Boolean = false
) {
    AppCard(
        modifier = modifier.testTag("session_card_${session.id}"),
        isCompact = true,
        spacing = 4.dp,
        onClick = { onEdit(session) },
        selection = selection
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (session.locationId == null && !isLocating) {
                UnknownPlace(Modifier.weight(1f))
            } else {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (session.locationId == null) LOCATING_TEXT
                    else locations.firstOrNull { it.id == session.locationId }?.name.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
            if (selection?.isActive != true) EditMark()
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                val end = session.endTimeMillis?.let { TimeUtils.formatTime(it) } ?: "läuft …"
                Text("${TimeUtils.formatTime(session.startTimeMillis)} – $end", style = MaterialTheme.typography.bodyMedium)
                // Only what applies, so that most entries have a single line
                val details = listOfNotNull(
                    session.transportation?.label,
                    session.commuteTrips?.label,
                    "${TimeUtils.formatPause(session.pauseDurationSeconds)} Min. Pause".takeIf { session.pauseDurationSeconds > 0 }
                )
                if (details.isNotEmpty()) HintText(details.joinToString(" • "))
                if (session.isEndEstimated) ErrorText("Ende geschätzt")
                if (session.notes.isNotBlank()) Text(session.notes, style = MaterialTheme.typography.bodySmall)
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = TimeUtils.formatDuration(workedTime.netMinutes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("session_net_${session.id}")
                )
                if (workedTime.roundedMinutes != workedTime.netMinutes) {
                    HintText("Gerundet ${TimeUtils.formatDuration(workedTime.roundedMinutes)}")
                }
            }
        }
    }
}

/** Tells that a card can be tapped to edit it. */
@Composable
fun EditMark() = Icon(
    Icons.Default.Edit,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.size(18.dp)
)
