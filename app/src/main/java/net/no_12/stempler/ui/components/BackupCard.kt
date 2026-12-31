package net.no_12.stempler.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.data.backup.AutoBackup
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.backup.BackupFolder
import net.no_12.stempler.ui.screens.BackupUiState
import net.no_12.stempler.ui.screens.BackupViewModel
import net.no_12.stempler.ui.screens.PendingImport
import net.no_12.stempler.util.TimeUtils

/** Lets the user choose the files and the folder. */
@Composable
fun BackupSection(viewModel: BackupViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // With a more specific type Android could change the extension of the file
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let(viewModel::export)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.open(it) }
    }
    val newFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::enableAutoBackup)
    }
    val otherFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::changeFolder)
    }
    BackupCard(
        state = state,
        onExport = { password ->
            viewModel.choosePassword(password)
            exporter.launch(viewModel.suggestedFileName(isEncrypted = password != null))
        },
        onImport = { importer.launch(arrayOf("*/*")) },
        onPassword = viewModel::unlock,
        onConfirmImport = viewModel::confirmImport,
        onCancelImport = viewModel::cancelImport,
        autoBackupActions = AutoBackupActions(
            onEnable = { password ->
                viewModel.choosePassword(password)
                newFolder.launch(null)
            },
            onDisable = viewModel::disableAutoBackup,
            onRun = viewModel::backUpNow,
            onChangeFolder = { otherFolder.launch(null) },
            onChangePassword = viewModel::changePassword,
            onChangeMaxCopies = viewModel::changeMaxCopies
        )
    )
}

/** The passwords are null if the user does not want one. */
class AutoBackupActions(
    val onEnable: (String?) -> Unit,
    val onDisable: () -> Unit,
    val onRun: () -> Unit,
    val onChangeFolder: () -> Unit,
    val onChangePassword: (String?) -> Unit,
    val onChangeMaxCopies: (Int) -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupCard(
    state: BackupUiState,
    onExport: (String?) -> Unit,
    onImport: () -> Unit,
    onPassword: (String) -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
    autoBackupActions: AutoBackupActions
) {
    var isExporting by rememberSaveable { mutableStateOf(false) }
    AppCard(modifier = Modifier.testTag("backup_card"), title = "Datensicherung", icon = Icons.Default.Save) {
        HintText("Speichert alle Daten in einer SQL-Datei, die auch ohne die App lesbar ist. Auf Wunsch wird sie mit einem Passwort verschlüsselt.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ isExporting = true }, Modifier.testTag("export_button"), enabled = !state.isBusy) { Text("Exportieren") }
            OutlinedButton(onImport, Modifier.testTag("import_button"), enabled = !state.isBusy) { Text("Importieren") }
        }
        HorizontalDivider()
        AutoBackupSettings(state.autoBackup, state.isBusy, autoBackupActions)
    }
    if (isExporting) {
        ChoosePasswordDialog(
            title = "Daten exportieren",
            text = "Als Nächstes wählst du, wo die Datei gespeichert wird.",
            confirmText = "Weiter",
            onConfirm = { isExporting = false; onExport(it) },
            onDismiss = { isExporting = false }
        )
    }
    state.passwordRequest?.let { EnterPasswordDialog(it.isWrong, onPassword, onCancelImport) }
    state.pendingImport?.let { ImportDialog(it, onConfirmImport, onCancelImport) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoBackupSettings(state: AutoBackupState, isBusy: Boolean, actions: AutoBackupActions) {
    var isEnabling by rememberSaveable { mutableStateOf(false) }
    var isChangingPassword by rememberSaveable { mutableStateOf(false) }
    var isChangingCount by rememberSaveable { mutableStateOf(false) }
    SwitchRow(
        title = "Täglich sichern",
        isChecked = state.isEnabled,
        onChange = { if (it) isEnabling = true else actions.onDisable() },
        testTag = "auto_backup_switch",
        hint = "Behält die letzten Stände in einem Ordner deiner Wahl",
        isEnabled = !isBusy
    )
    if (state.isEnabled) {
        state.failure?.let { ErrorText("Sicherung fehlgeschlagen: $it", modifier = Modifier.testTag("auto_backup_failure")) }
        HintText(statusOf(state), modifier = Modifier.testTag("auto_backup_status"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(actions.onRun, Modifier.testTag("back_up_now"), enabled = !isBusy) { Text("Jetzt sichern") }
            OutlinedButton(actions.onChangeFolder, Modifier.testTag("change_backup_folder"), enabled = !isBusy) { Text("Ordner ändern") }
            OutlinedButton({ isChangingPassword = true }, Modifier.testTag("change_backup_password"), enabled = !isBusy) { Text("Passwort ändern") }
            OutlinedButton({ isChangingCount = true }, Modifier.testTag("change_max_copies"), enabled = !isBusy) { Text("Anzahl ändern") }
        }
    }
    if (isEnabling) {
        ChoosePasswordDialog(
            title = "Täglich sichern",
            text = "Als Nächstes wählst du einen Ordner. Er liegt auf dem Handy und schützt nicht, wenn es verloren geht. Gleiche ihn dafür mit einer Cloud ab.",
            confirmText = "Ordner wählen",
            onConfirm = { isEnabling = false; actions.onEnable(it) },
            onDismiss = { isEnabling = false }
        )
    }
    if (isChangingPassword) {
        ChoosePasswordDialog(
            title = "Passwort ändern",
            text = "Gilt für neue Sicherungen. Vorhandene behalten ihr bisheriges Passwort.",
            confirmText = "Speichern",
            onConfirm = { isChangingPassword = false; actions.onChangePassword(it) },
            onDismiss = { isChangingPassword = false }
        )
    }
    if (isChangingCount) {
        MaxCopiesDialog(
            state,
            onConfirm = { isChangingCount = false; actions.onChangeMaxCopies(it) },
            onDismiss = { isChangingCount = false }
        )
    }
}

/** Only copies on different days with changed data count, so the number of days can be larger. */
@Composable
private fun MaxCopiesDialog(state: AutoBackupState, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(state.maxCopies.toString()) }
    val count = text.toIntOrNull()?.takeIf { it in AutoBackup.MAX_COPIES_RANGE }
    val deleted = if (count == null) 0 else (state.copies.size - count).coerceAtLeast(0)
    AppDialog(
        title = "Anzahl der Stände",
        onDismiss = onDismiss,
        confirmText = "Speichern",
        onConfirm = { count?.let(onConfirm) },
        confirmEnabled = count != null,
        isDestructive = deleted > 0,
        confirmTestTag = "confirm_max_copies"
    ) {
        Text("Je Tag mit Änderungen entsteht ein Stand. Gibt es mehr als hier erlaubt, wird der älteste gelöscht.")
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Stände behalten") },
            singleLine = true,
            isError = count == null,
            supportingText = { Text("${AutoBackup.MAX_COPIES_RANGE.first} bis ${AutoBackup.MAX_COPIES_RANGE.last}") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("max_copies_input")
        )
        if (deleted > 0) ErrorText("Älteste Stände, die gelöscht werden: $deleted", modifier = Modifier.testTag("deleted_copies"))
    }
}

private fun statusOf(state: AutoBackupState): String = listOfNotNull(
    "Zuletzt gesichert: " + (state.lastSuccess?.let { "${TimeUtils.formatDate(it)}, ${TimeUtils.formatTime(it)} Uhr" } ?: "noch nie"),
    "Vorhandene Stände: ${state.copies.size} von höchstens ${state.maxCopies}",
    state.folder?.let { "Ordner: ${BackupFolder.nameOf(Uri.parse(it))}" },
    if (state.protectedPassword == null) "Ohne Passwort, für jeden mit Zugriff lesbar" else "Mit Passwort verschlüsselt"
).joinToString("\n")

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
