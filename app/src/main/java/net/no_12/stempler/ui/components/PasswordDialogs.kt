package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import net.no_12.stempler.data.backup.BackupCrypto

// Typed passwords are not kept when the device is rotated: Android would write them to the disk.

/** @param onConfirm receives null if the user does not want a password */
@Composable
fun ChoosePasswordDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var isProtected by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var repetition by remember { mutableStateOf("") }
    val isTooShort = password.length < BackupCrypto.MIN_PASSWORD_LENGTH
    AppDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = confirmText,
        onConfirm = { onConfirm(password.takeIf { isProtected }) },
        confirmEnabled = !isProtected || (!isTooShort && password == repetition),
        confirmTestTag = "confirm_password_choice"
    ) {
        Text(text)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
                .toggleable(isProtected, role = Role.Switch, onValueChange = { isProtected = it })
                .testTag("use_password")
        ) {
            Text("Mit Passwort schützen", modifier = Modifier.weight(1f))
            Switch(checked = isProtected, onCheckedChange = null)
        }
        if (isProtected) {
            PasswordField(
                password, { password = it }, "Passwort", "new_password",
                error = "Mindestens ${BackupCrypto.MIN_PASSWORD_LENGTH} Zeichen".takeIf { password.isNotEmpty() && isTooShort }
            )
            PasswordField(
                repetition, { repetition = it }, "Passwort wiederholen", "repeat_password",
                error = "Stimmt nicht überein".takeIf { repetition.isNotEmpty() && repetition != password }
            )
            ErrorText("Bewahre das Passwort sicher auf. Ohne es ist die Datei verloren, niemand kann sie wiederherstellen.")
        } else {
            HintText("Jeder mit Zugriff auf die Datei kann sie lesen, auch Krankheitstage, Notizen und Standorte.")
        }
    }
}

/** @param isWrong whether another password was tried before */
@Composable
fun EnterPasswordDialog(isWrong: Boolean, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AppDialog(
        title = "Datei ist verschlüsselt",
        onDismiss = onDismiss,
        confirmText = "Öffnen",
        onConfirm = { onConfirm(password) },
        confirmEnabled = password.isNotEmpty(),
        confirmTestTag = "confirm_password"
    ) {
        PasswordField(
            password, { password = it }, "Passwort", "password",
            error = "Passwort falsch oder Datei beschädigt".takeIf { isWrong && password.isEmpty() }
        )
    }
}

@Composable
private fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String, testTag: String, error: String?) {
    var isVisible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (isVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { isVisible = !isVisible }) {
                Icon(
                    if (isVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (isVisible) "Passwort verbergen" else "Passwort anzeigen"
                )
            }
        },
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    )
}
