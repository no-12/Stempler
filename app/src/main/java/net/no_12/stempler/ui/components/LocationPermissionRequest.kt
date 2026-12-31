package net.no_12.stempler.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import net.no_12.stempler.location.LOCATION_PERMISSIONS
import net.no_12.stempler.location.hasLocationPermission

/** Returns an action that calls [onGranted], after asking for the permission if it is missing. */
@Composable
fun rememberWithLocationPermission(onGranted: () -> Unit, onDenied: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) onGranted() else onDenied()
    }
    return { if (context.hasLocationPermission()) onGranted() else launcher.launch(LOCATION_PERMISSIONS) }
}
