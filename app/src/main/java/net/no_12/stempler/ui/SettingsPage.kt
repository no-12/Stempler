package net.no_12.stempler.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector

enum class SettingsPage(val title: String, val icon: ImageVector) {
    WORKING_TIME("Arbeitszeit & Urlaub", Icons.Default.Schedule),
    PLACES("Arbeitsorte & Arbeitsweg", Icons.Default.LocationOn),
    BACKUP("Datensicherung", Icons.Default.Save)
}

/** For hints in other tabs, so that they lead to where the user can act on them. */
val LocalOpenSettings = staticCompositionLocalOf<(SettingsPage) -> Unit> { {} }
