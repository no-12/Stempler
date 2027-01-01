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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.R
import net.no_12.stempler.data.backup.AutoBackup
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.backup.BackupFolder
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.joined
import net.no_12.stempler.ui.screens.BackupUiState
import net.no_12.stempler.ui.screens.BackupViewModel
import net.no_12.stempler.ui.screens.PendingImport
import net.no_12.stempler.ui.text
import net.no_12.stempler.util.TimeUtils

@Composable
fun BackupSection(viewModel: BackupViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // A more specific type could change the extension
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
    AppCard(modifier = Modifier.testTag("backup_card"), title = stringResource(R.string.backup), icon = Icons.Default.Save) {
        HintText(stringResource(R.string.backup_hint))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ isExporting = true }, Modifier.testTag("export_button"), enabled = !state.isBusy) { Text(stringResource(R.string.export_data)) }
            OutlinedButton(onImport, Modifier.testTag("import_button"), enabled = !state.isBusy) { Text(stringResource(R.string.import_data)) }
        }
        HorizontalDivider()
        AutoBackupSettings(state.autoBackup, state.isBusy, autoBackupActions)
    }
    if (isExporting) {
        ChoosePasswordDialog(
            title = stringResource(R.string.export_title),
            text = stringResource(R.string.export_text),
            confirmText = stringResource(R.string.next),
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
        title = stringResource(R.string.backup_daily),
        isChecked = state.isEnabled,
        onChange = { if (it) isEnabling = true else actions.onDisable() },
        testTag = "auto_backup_switch",
        hint = stringResource(R.string.backup_daily_hint),
        isEnabled = !isBusy
    )
    if (state.isEnabled) {
        state.failure?.let { ErrorText(stringResource(R.string.backup_failed, it.text.asString()), modifier = Modifier.testTag("auto_backup_failure")) }
        HintText(statusOf(state), modifier = Modifier.testTag("auto_backup_status"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(actions.onRun, Modifier.testTag("back_up_now"), enabled = !isBusy) { Text(stringResource(R.string.backup_now)) }
            OutlinedButton(actions.onChangeFolder, Modifier.testTag("change_backup_folder"), enabled = !isBusy) { Text(stringResource(R.string.backup_change_folder)) }
            OutlinedButton({ isChangingPassword = true }, Modifier.testTag("change_backup_password"), enabled = !isBusy) { Text(stringResource(R.string.backup_change_password)) }
            OutlinedButton({ isChangingCount = true }, Modifier.testTag("change_max_copies"), enabled = !isBusy) { Text(stringResource(R.string.backup_change_count)) }
        }
    }
    if (isEnabling) {
        ChoosePasswordDialog(
            title = stringResource(R.string.backup_daily),
            text = stringResource(R.string.backup_daily_text),
            confirmText = stringResource(R.string.backup_choose_folder),
            onConfirm = { isEnabling = false; actions.onEnable(it) },
            onDismiss = { isEnabling = false }
        )
    }
    if (isChangingPassword) {
        ChoosePasswordDialog(
            title = stringResource(R.string.backup_change_password),
            text = stringResource(R.string.backup_password_text),
            confirmText = stringResource(R.string.save),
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

/** Unchanged days have no copy, so these can cover more days. */
@Composable
private fun MaxCopiesDialog(state: AutoBackupState, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(state.maxCopies.toString()) }
    val count = text.toIntOrNull()?.takeIf { it in AutoBackup.MAX_COPIES_RANGE }
    val deleted = if (count == null) 0 else (state.copies.size - count).coerceAtLeast(0)
    AppDialog(
        title = stringResource(R.string.backup_count_title),
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = { count?.let(onConfirm) },
        confirmEnabled = count != null,
        isDestructive = deleted > 0,
        confirmTestTag = "confirm_max_copies"
    ) {
        Text(stringResource(R.string.backup_count_text))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.backup_count_label)) },
            singleLine = true,
            isError = count == null,
            supportingText = { Text(stringResource(R.string.backup_count_range, AutoBackup.MAX_COPIES_RANGE.first, AutoBackup.MAX_COPIES_RANGE.last)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("max_copies_input")
        )
        if (deleted > 0) ErrorText(stringResource(R.string.backup_count_deleted, deleted), modifier = Modifier.testTag("deleted_copies"))
    }
}

@Composable
private fun statusOf(state: AutoBackupState): String = listOfNotNull(
    state.lastSuccess?.let { stringResource(R.string.backup_status_last, TimeUtils.formatDateAndTime(it)) }
        ?: stringResource(R.string.backup_status_never),
    stringResource(R.string.backup_status_count, state.copies.size, state.maxCopies),
    state.folder?.let { stringResource(R.string.backup_status_folder, BackupFolder.nameOf(Uri.parse(it))) },
    if (state.protectedPassword == null) stringResource(R.string.backup_status_readable) else stringResource(R.string.backup_status_encrypted)
).joinToString("\n")

@Composable
private fun ImportDialog(pending: PendingImport, onConfirm: () -> Unit, onDismiss: () -> Unit) = AppDialog(
    title = stringResource(R.string.import_title),
    onDismiss = onDismiss,
    confirmText = stringResource(R.string.import_confirm),
    onConfirm = onConfirm,
    isDestructive = true,
    confirmTestTag = "confirm_import",
    dismissTestTag = "cancel_import"
) {
    Text(stringResource(R.string.import_content, pending.summary.asString()), modifier = Modifier.testTag("import_summary"))
    if (pending.warnings.isNotEmpty()) {
        ErrorText(stringResource(R.string.import_warnings, pending.warnings.joined("\n").asString()), modifier = Modifier.testTag("import_warnings"))
    }
    Text(stringResource(R.string.import_warning, pending.replacedSessions))
}
