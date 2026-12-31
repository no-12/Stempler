package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.commuteDistance
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.workedTime

/** Instead of the location while the position is being determined. */
const val LOCATING_TEXT = "Standort wird bestimmt …"

/**
 * Shared card component for displaying and editing recorded work sessions.
 * Used identically in both the punch clock view (Stempeluhr) and the calendar view (Kalender).
 *
 * @param isLocating whether an unknown location is about to be found
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkSessionCard(
    session: WorkSession,
    locations: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    roundingMode: RoundingMode,
    onEdit: (WorkSession) -> Unit,
    onDelete: (WorkSession) -> Unit,
    modifier: Modifier = Modifier,
    selection: CardSelection? = null,
    isLocating: Boolean = false
) {
    val workedTime = session.workedTime(roundingMode)

    AppCard(modifier = modifier.testTag("session_card_${session.id}"), isCompact = true, selection = selection) {
        Row(
            // As high as with the buttons, which are missing while selecting
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                if (session.locationId == null && !isLocating) {
                    UnknownPlace()
                } else {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp).align(Alignment.CenterVertically)
                    )
                    Text(
                        text = if (session.locationId == null) LOCATING_TEXT
                        else locations.firstOrNull { it.id == session.locationId }?.name.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                val distanceText = locations.commuteDistance(session, roadDistances)
                    ?.takeIf { session.commuteTrips != CommuteTrips.NONE }?.text
                listOfNotNull(distanceText, session.commuteTrips?.label).forEach {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) {
                        Text(text = it, fontSize = 10.sp)
                    }
                }
                session.transportation?.let { transport ->
                    Badge(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) {
                        Text(text = transport.label, fontSize = 10.sp)
                    }
                }
                if (session.isEndEstimated) {
                    Badge(modifier = Modifier.align(Alignment.CenterVertically)) {
                        Text("Ende geschätzt", fontSize = 10.sp)
                    }
                }
                if (session.triggeredByTagUid != null) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) {
                        Text("RFID", fontSize = 10.sp)
                    }
                }
            }

            if (selection?.isActive != true) Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onEdit(session) },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("edit_session_btn_${session.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Bearbeiten",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onDelete(session) },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("delete_session_btn_${session.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Löschen",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                val startFormatted = TimeUtils.formatTime(session.startTimeMillis)
                val endFormatted = session.endTimeMillis?.let { TimeUtils.formatTime(it) } ?: "läuft..."
                Text(
                    text = "Zeit: $startFormatted – $endFormatted",
                    style = MaterialTheme.typography.bodyMedium
                )
                HintText("Pause: ${session.pauseDurationMinutes} Min.")
                if (session.notes.isNotBlank()) {
                    Text(
                        text = "Notiz: ${session.notes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = TimeUtils.formatDuration(workedTime.netMinutes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Gerundet: ${TimeUtils.formatDecimalHours(workedTime.roundedHours)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
