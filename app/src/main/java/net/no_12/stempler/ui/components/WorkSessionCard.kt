package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.no_12.stempler.R
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.WorkedTime
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.label
import net.no_12.stempler.util.TimeUtils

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
        selection = selection,
        showOpenIcon = true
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
                    text = if (session.locationId == null) stringResource(R.string.locating)
                    else locations.firstOrNull { it.id == session.locationId }?.name.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                val end = session.endTimeMillis?.let { TimeUtils.formatTime(it) } ?: stringResource(R.string.session_running)
                Text("${TimeUtils.formatTime(session.startTimeMillis)} – $end", style = MaterialTheme.typography.bodyMedium)
                val details = listOfNotNull(
                    session.transportation?.label?.asString(),
                    session.commuteTrips?.label?.asString(),
                    stringResource(R.string.session_pause, TimeUtils.formatPause(session.pauseDurationSeconds)).takeIf { session.pauseDurationSeconds > 0 }
                )
                if (details.isNotEmpty()) HintText(details.joinToString(" • "))
                if (session.isEndEstimated) ErrorText(stringResource(R.string.end_estimated))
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
                    HintText(stringResource(R.string.rounded, TimeUtils.formatDuration(workedTime.roundedMinutes)))
                }
            }
        }
    }
}
