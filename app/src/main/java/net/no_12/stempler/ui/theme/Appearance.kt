package net.no_12.stempler.ui.theme

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.no_12.stempler.R

enum class ThemeMode(@param:StringRes val label: Int) {
    SYSTEM(R.string.theme_system),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark)
}

data class Appearance(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val showPlaceWarnings: Boolean = true,
    val showWorkNotification: Boolean = false
)

val LocalShowPlaceWarnings = staticCompositionLocalOf { true }

/** Preferences are available before the first frame is drawn. */
class AppearanceSettings(context: Context) {

    private val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    private val _appearance = MutableStateFlow(
        Appearance(
            themeMode = ThemeMode.entries.firstOrNull { it.name == preferences.getString(THEME_MODE, null) } ?: ThemeMode.SYSTEM,
            showPlaceWarnings = preferences.getBoolean(PLACE_WARNINGS, true),
            showWorkNotification = preferences.getBoolean(WORK_NOTIFICATION, false)
        )
    )
    val appearance: StateFlow<Appearance> = _appearance.asStateFlow()

    fun set(appearance: Appearance) {
        preferences.edit()
            .putString(THEME_MODE, appearance.themeMode.name)
            .putBoolean(PLACE_WARNINGS, appearance.showPlaceWarnings)
            .putBoolean(WORK_NOTIFICATION, appearance.showWorkNotification)
            .apply()
        _appearance.value = appearance
    }

    private companion object {
        const val THEME_MODE = "theme_mode"
        const val PLACE_WARNINGS = "place_warnings"
        const val WORK_NOTIFICATION = "work_notification"
    }
}
