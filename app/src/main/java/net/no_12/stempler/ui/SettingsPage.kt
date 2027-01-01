package net.no_12.stempler.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import net.no_12.stempler.R

enum class SettingsPage(@param:StringRes val title: Int, val icon: ImageVector) {
    WORKING_TIME(R.string.working_time_and_vacation, Icons.Default.Schedule),
    PLACES(R.string.places_and_commute, Icons.Default.LocationOn),
    BACKUP(R.string.backup, Icons.Default.Save)
}

/** For hints in other tabs, so that they lead to where the user can act on them. */
val LocalOpenSettings = staticCompositionLocalOf<(SettingsPage) -> Unit> { {} }
