package net.no_12.stempler.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import net.no_12.stempler.R

/** Asks for the permission only when the switch is turned on. Without it the switch is off. */
@Composable
fun WorkNotificationCard(isOn: Boolean, onChange: (Boolean) -> Unit, onDenied: () -> Unit) {
    val manager = NotificationManagerCompat.from(LocalContext.current)
    var isAllowed by remember { mutableStateOf(manager.areNotificationsEnabled()) }
    // The user may come back from the Android settings
    LifecycleResumeEffect(Unit) {
        isAllowed = manager.areNotificationsEnabled()
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        isAllowed = isGranted
        if (isGranted) onChange(true) else onDenied()
    }

    AppCard(title = stringResource(R.string.nav_timer)) {
        SwitchRow(
            title = stringResource(R.string.work_notification),
            isChecked = isOn && isAllowed,
            onChange = { wanted ->
                when {
                    !wanted || isAllowed -> onChange(wanted)
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else -> onDenied()
                }
            },
            testTag = "work_notification_switch",
            hint = stringResource(R.string.work_notification_hint)
        )
    }
}
