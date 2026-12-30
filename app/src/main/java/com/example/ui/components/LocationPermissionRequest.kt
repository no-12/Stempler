package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.location.LOCATION_PERMISSIONS
import com.example.location.hasLocationPermission

/** Returns an action that calls [onGranted], after asking for the permission if it is missing. */
@Composable
fun rememberWithLocationPermission(onGranted: () -> Unit, onDenied: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) onGranted() else onDenied()
    }
    return { if (context.hasLocationPermission()) onGranted() else launcher.launch(LOCATION_PERMISSIONS) }
}
