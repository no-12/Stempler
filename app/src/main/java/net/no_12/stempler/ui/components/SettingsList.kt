package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Card of the profile with a list of [SettingsRow]s, shared so that all lists look the same. */
@Composable
fun SettingsListCard(
    title: String,
    hint: String,
    onAdd: () -> Unit,
    testTag: String,
    addTestTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    AppCard(
        modifier = Modifier.testTag(testTag),
        title = title,
        actions = {
            FilledTonalButton(
                onClick = onAdd,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag(addTestTag)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Neu")
            }
        }
    ) {
        HintText(hint)
        content()
    }
}

/** Leads from the start page of the settings to one of its pages. */
@Composable
fun SettingsPageCard(title: String, icon: ImageVector, summary: String, onOpen: () -> Unit, testTag: String) {
    AppCard(modifier = Modifier.testTag(testTag), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                HintText(summary)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Tapping the row edits the entry. [badge] also highlights it, [action] is shown at the end. */
@Composable
fun SettingsRow(
    title: String,
    badge: String?,
    summary: String,
    details: String?,
    onEdit: () -> Unit,
    testTag: String,
    warning: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(12.dp),
        color = if (badge != null) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badge != null) {
                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                            Text(badge, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
                Text(summary, style = MaterialTheme.typography.bodyMedium)
                details?.let { HintText(it) }
                warning?.let { ErrorText(it) }
            }
            action?.invoke()
        }
    }
}

@Composable
fun DeleteButton(description: String, onClick: () -> Unit, testTag: String) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Icon(
            Icons.Default.Delete,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun DeleteSettingDialog(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit, confirmTestTag: String) {
    AppDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = "Löschen",
        onConfirm = onConfirm,
        isDestructive = true,
        confirmTestTag = confirmTestTag
    ) {
        Text(text)
    }
}
