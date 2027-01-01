package net.no_12.stempler.ui.components

import net.no_12.stempler.ui.SettingsPage
import net.no_12.stempler.ui.LocalOpenSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.UNKNOWN_PLACE
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.TimeUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarningCard(testTag: String, title: String, text: String, buttons: @Composable RowScope.() -> Unit = {}) = AppCard(
    modifier = Modifier.testTag(testTag),
    title = title,
    icon = Icons.Default.Warning,
    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
}

@Composable
fun WarningIcon(size: Dp, modifier: Modifier = Modifier) = Icon(
    Icons.Default.Warning,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.error,
    modifier = modifier.size(size)
)

@Composable
fun UnknownPlace(
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    text: String = UNKNOWN_PLACE
) {
    val isWarning = LocalShowPlaceWarnings.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        if (isWarning) WarningIcon(16.dp)
        Text(
            text,
            style = style,
            fontWeight = if (isWarning) FontWeight.Bold else null,
            color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun BackupWarningCard(failure: String) {
    val openSettings = LocalOpenSettings.current
    WarningCard(testTag = "backup_warning_card", title = "Seit Tagen keine Sicherung", text = failure) {
        Button(onClick = { openSettings(SettingsPage.BACKUP) }, modifier = Modifier.testTag("open_backup")) { Text("Zur Datensicherung") }
    }
}

@Composable
fun UnknownPlaceCard(sessions: List<WorkSession>, onChoose: (WorkSession) -> Unit) {
    val oldest = sessions.first()
    val since = "${TimeUtils.formatDate(oldest.startTimeMillis)}, ${TimeUtils.formatTime(oldest.startTimeMillis)} Uhr"
    WarningCard(
        testTag = "unknown_place_card",
        title = UNKNOWN_PLACE,
        text = if (sessions.size == 1) "Eintrag vom $since" else "${sessions.size} Einträge ohne Arbeitsort, der älteste vom $since"
    ) {
        Button(onClick = { onChoose(oldest) }, modifier = Modifier.testTag("choose_unknown_place")) { Text("Ort wählen") }
    }
}
