package net.no_12.stempler.ui.components

import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import net.no_12.stempler.R

// All dialogs use this file, so that their buttons always stay visible.

/** True once any of [values] differs from what it was at first. They must have a stable string representation. */
@Composable
fun hasChanged(vararg values: Any?): Boolean {
    val current = values.joinToString("\u0000")
    val initial = rememberSaveable { current }
    return current != initial
}

/** Going back or tapping beside a dialog happens by mistake, so entered data is only discarded after asking. */
@Composable
private fun rememberGuardedDismiss(hasChanges: Boolean, onDismiss: () -> Unit): () -> Unit {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    if (isAsking) AppDialog(
        title = stringResource(R.string.discard_title),
        onDismiss = { isAsking = false },
        confirmText = stringResource(R.string.discard),
        onConfirm = onDismiss,
        isDestructive = true,
        confirmTestTag = "discard_changes",
        dismissText = stringResource(R.string.keep_editing),
        dismissTestTag = "keep_editing"
    ) {
        Text(stringResource(R.string.discard_text))
    }
    return { if (hasChanges) isAsking = true else onDismiss() }
}

/**
 * @param confirmText null if the content itself confirms
 * @param hasChanges asks before closing the dialog by accident, see [hasChanged]
 */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String? = null,
    onConfirm: () -> Unit = {},
    confirmEnabled: Boolean = true,
    isDestructive: Boolean = false,
    confirmTestTag: String = "confirm_dialog",
    dismissText: String = stringResource(R.string.cancel),
    dismissTestTag: String = "dismiss_dialog",
    onDelete: (() -> Unit)? = null,
    hasChanges: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = rememberGuardedDismiss(hasChanges, onDismiss),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                if (onDelete != null) IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_entry")) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        },
        confirmButton = {
            if (confirmText != null) ConfirmButton(confirmText, onConfirm, confirmEnabled, isDestructive, confirmTestTag)
        },
        dismissButton = { DismissButton(dismissText, onDismiss, dismissTestTag) }
    )
}

@Composable
fun FullSizeDialog(onDismiss: () -> Unit, hasChanges: Boolean = false, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = rememberGuardedDismiss(hasChanges, onDismiss), properties = DialogProperties(decorFitsSystemWindows = false)) {
        WideDialogWindow()
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)) { content() }
    }
}

/** A page of its own for forms that are too long for an [AppDialog]. */
@Composable
fun FullSizeForm(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean,
    confirmTestTag: String,
    hasChanges: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    FullSizeDialog(onDismiss, hasChanges) {
        FullSizeDialogContent(title, onDismiss, confirmText, onConfirm, confirmEnabled, confirmTestTag, "dismiss_dialog") {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
fun FullSizeDialogContent(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean,
    confirmTestTag: String,
    dismissTestTag: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f).clipToBounds(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                content()
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                DismissButton(stringResource(R.string.cancel), onDismiss, dismissTestTag)
                ConfirmButton(confirmText, onConfirm, confirmEnabled, isDestructive = false, confirmTestTag)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(state: DatePickerState, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { ConfirmButton(stringResource(R.string.ok), onConfirm, enabled = true, isDestructive = false, "confirm_date_picker") },
        dismissButton = { DismissButton(stringResource(R.string.cancel), onDismiss, "dismiss_date_picker") },
        modifier = Modifier.fillMaxWidth().wrapContentWidth(),
        properties = DialogProperties()
    ) {
        WideDialogWindow(WindowManager.LayoutParams.WRAP_CONTENT)
        DatePicker(state = state, modifier = Modifier.verticalScroll(rememberScrollState()))
    }
}

@Composable
private fun ConfirmButton(text: String, onClick: () -> Unit, enabled: Boolean, isDestructive: Boolean, testTag: String) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = if (isDestructive) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            )
        } else ButtonDefaults.buttonColors(),
        modifier = Modifier.testTag(testTag)
    ) { Text(text) }
}

@Composable
private fun DismissButton(text: String, onClick: () -> Unit, testTag: String) {
    TextButton(onClick = onClick, modifier = Modifier.testTag(testTag)) { Text(text) }
}

/**
 * The dialog must keep `usePlatformDefaultWidth = true`: otherwise Compose measures it with the size of the display
 * and the system bars cut off the buttons.
 */
@Composable
private fun WideDialogWindow(height: Int = WindowManager.LayoutParams.MATCH_PARENT) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(window, height) {
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, height)
        onDispose { }
    }
}
