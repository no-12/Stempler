package net.no_12.stempler.ui.theme

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Hell"),
    DARK("Dunkel")
}

/** @property showPlaceWarnings whether an unknown location stands out as something to complete */
data class Appearance(val themeMode: ThemeMode = ThemeMode.SYSTEM, val showPlaceWarnings: Boolean = true)

/** See [Appearance.showPlaceWarnings]. Set once for the whole app, like the colors. */
val LocalShowPlaceWarnings = staticCompositionLocalOf { true }

/** Belongs to the device, not to the recorded data. Preferences are available before the first frame is drawn. */
class AppearanceSettings(context: Context) {

    private val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    private val _appearance = MutableStateFlow(
        Appearance(
            themeMode = ThemeMode.entries.firstOrNull { it.name == preferences.getString(THEME_MODE, null) } ?: ThemeMode.SYSTEM,
            showPlaceWarnings = preferences.getBoolean(PLACE_WARNINGS, true)
        )
    )
    val appearance: StateFlow<Appearance> = _appearance.asStateFlow()

    fun set(appearance: Appearance) {
        preferences.edit()
            .putString(THEME_MODE, appearance.themeMode.name)
            .putBoolean(PLACE_WARNINGS, appearance.showPlaceWarnings)
            .apply()
        _appearance.value = appearance
    }

    private companion object {
        const val THEME_MODE = "theme_mode"
        const val PLACE_WARNINGS = "place_warnings"
    }
}
