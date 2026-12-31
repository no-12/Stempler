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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

// Every dialog of the app is built with this file, so that they all behave the same:
// the buttons are at the bottom and always visible, only the content scrolls or shrinks.

/**
 * Dialog with scrolling content.
 *
 * @param confirmText null if the content itself confirms, then there is only the button to dismiss
 * @param isDestructive whether confirming deletes something
 * @param onDelete for dialogs that edit something, shown as a button next to the title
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
    dismissText: String = "Abbrechen",
    dismissTestTag: String = "dismiss_dialog",
    onDelete: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                if (onDelete != null) IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_entry")) {
                    Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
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

/** Window for a [FullSizeDialogContent], as large as the space between system bars and keyboard. */
@Composable
fun FullSizeDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(decorFitsSystemWindows = false)) {
        WideDialogWindow()
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)) { content() }
    }
}

/** For content that does not scroll but adapts to the height with `Modifier.weight`. */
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
            // The buttons get their space first
            Column(modifier = Modifier.weight(1f).clipToBounds(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                content()
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                DismissButton("Abbrechen", onDismiss, dismissTestTag)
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
        confirmButton = { ConfirmButton("OK", onConfirm, enabled = true, isDestructive = false, "confirm_date_picker") },
        dismissButton = { DismissButton("Abbrechen", onDismiss, "dismiss_date_picker") },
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
 * Lets the window of a dialog use the whole width. The dialog must keep `usePlatformDefaultWidth = true`:
 * otherwise Compose measures it with the size of the display instead of its window. The window ends at the
 * system bars, so the lower part with the buttons would be cut off.
 */
@Composable
private fun WideDialogWindow(height: Int = WindowManager.LayoutParams.MATCH_PARENT) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(window, height) {
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, height)
        onDispose { }
    }
}
