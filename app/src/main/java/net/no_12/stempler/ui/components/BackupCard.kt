package net.no_12.stempler.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.ui.screens.BackupUiState
import net.no_12.stempler.ui.screens.BackupViewModel
import net.no_12.stempler.ui.screens.PendingImport

/** Lets the user choose the files. */
@Composable
fun BackupSection(viewModel: BackupViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // With a more specific type Android could change the extension of the file
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let(viewModel::export)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::open)
    }
    BackupCard(
        state = state,
        onExport = { exporter.launch(viewModel.suggestedFileName()) },
        onImport = { importer.launch(arrayOf("*/*")) },
        onConfirmImport = viewModel::confirmImport,
        onCancelImport = viewModel::cancelImport
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupCard(
    state: BackupUiState,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit
) {
    AppCard(modifier = Modifier.testTag("backup_card"), title = "Datensicherung", icon = Icons.Default.Save) {
        HintText("Speichert alle Daten in einer SQL-Datei, die auch ohne die App lesbar ist. Sie ist nicht verschlüsselt und enthält auch Krankheitstage, Notizen und Standorte.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onExport, Modifier.testTag("export_button"), enabled = !state.isBusy) { Text("Exportieren") }
            OutlinedButton(onImport, Modifier.testTag("import_button"), enabled = !state.isBusy) { Text("Importieren") }
        }
    }
    state.pendingImport?.let { ImportDialog(it, onConfirmImport, onCancelImport) }
}

@Composable
private fun ImportDialog(pending: PendingImport, onConfirm: () -> Unit, onDismiss: () -> Unit) = AppDialog(
    title = "Alle Daten ersetzen?",
    onDismiss = onDismiss,
    confirmText = "Ersetzen",
    onConfirm = onConfirm,
    isDestructive = true,
    confirmTestTag = "confirm_import",
    dismissTestTag = "cancel_import"
) {
    Text("Inhalt der Datei:\n${pending.summary}", modifier = Modifier.testTag("import_summary"))
    if (pending.warnings.isNotEmpty()) {
        ErrorText("Auffällig:\n" + pending.warnings.joinToString("\n"), modifier = Modifier.testTag("import_warnings"))
    }
    Text("Die Daten in der App (Arbeitszeiten: ${pending.replacedSessions}) und alle Einstellungen werden damit ersetzt. Das lässt sich nicht rückgängig machen.")
}
