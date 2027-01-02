package net.no_12.stempler

import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.view.WindowCompat
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.nfc.NfcScanComponent
import net.no_12.stempler.ui.theme.AppearanceSettings
import net.no_12.stempler.ui.theme.ThemeMode
import net.no_12.stempler.ui.title
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.toMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Robolectric never settles text fields in dialogs on wider screens. */
private const val NARROW = "w320dp-h470dp"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class MainAppTest {

    private companion object {
        val SCREEN_TAGS = mapOf(
            "timer" to "time_tracking_screen",
            "history" to "history_screen",
            "stats" to "statistics_screen",
            "settings" to "settings_screen"
        )
    }

    @get:Rule(order = 0)
    val freshDatabase = FreshDatabaseRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun isWeekShown() = compose.onAllNodesWithText("KW ", substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun open(tab: String) {
        compose.onNodeWithTag("nav_item_$tab").performClick()
        waitFor(SCREEN_TAGS.getValue(tab))
    }

    @Test
    fun `theme is changed in the settings and kept`() {
        fun isDark() = !WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView)
            .isAppearanceLightStatusBars
        fun select(mode: ThemeMode) {
            compose.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("appearance_card"))
            compose.onNodeWithTag("theme_${mode.name}").performClick().assertIsSelected()
        }
        assertFalse(isDark())
        RuntimeEnvironment.setQualifiers("+night")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertTrue(isDark())
        RuntimeEnvironment.setQualifiers("+notnight")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertFalse(isDark())

        open("settings")

        select(ThemeMode.DARK)
        assertTrue(isDark())
        assertEquals(ThemeMode.DARK, AppearanceSettings(compose.activity).appearance.value.themeMode)
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertTrue(isDark())

        open("settings")
        select(ThemeMode.LIGHT)
        assertFalse(isDark())
    }

    @Test
    fun `tab names fit, with a large font in two lines`() {
        for (scale in listOf(1f, 1.5f, 2f)) {
            RuntimeEnvironment.setFontScale(scale)
            compose.activityRule.scenario.recreate()
            compose.waitForIdle()
            for (tab in SCREEN_TAGS.keys) {
                val layouts = mutableListOf<TextLayoutResult>()
                compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and hasAnyAncestor(hasTestTag("nav_item_$tab")), useUnmergedTree = true)
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertFalse("$tab at $scale", layouts.single().hasVisualOverflow)
                assertEquals(if (scale > 1.3f) 2 else 1, layouts.single().lineCount)
            }
        }
    }

    @Test
    fun `android only offers tags to the app if one is registered`() {
        val component = ComponentName(compose.activity, NfcScanComponent.ALIAS)
        fun waitForState(expected: Int) = compose.waitUntil(20_000) {
            compose.activity.packageManager.getComponentEnabledSetting(component) == expected
        }
        compose.activity.packageManager.getActivityInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
        waitForState(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)

        val repository = testRepository(WorkDatabase.getDatabase(compose.activity))
        listOf("04:5B" to PackageManager.COMPONENT_ENABLED_STATE_ENABLED, "" to PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            .forEach { (uid, state) ->
                runBlocking { repository.updateProfile { it.copy(registeredTagUid = uid) } }
                waitForState(state)
            }
    }

    @Test
    fun `every tab stays as it was left`() {
        open("history")
        val title = TimeUtils.formatMonth(Dates.monthOf(Dates.today()).minusMonths(1))
        compose.onNodeWithTag("calendar_previous").performClick()
        compose.onNodeWithTag("calendar_title").assertTextEquals(title)
        open("settings")
        compose.onNodeWithTag("settings_PLACES").performClick()
        open("history")
        compose.onNodeWithTag("calendar_title").assertTextEquals(title)
        open("settings")
        compose.onNodeWithTag("locations_card").assertExists()
    }

    @Test
    fun `hints lead to the settings they are about`() {
        waitFor("detection_hint")
        compose.onNodeWithTag("detection_hint").performClick()
        waitFor("locations_card")
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("settings_PLACES").assertExists()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp") // the warning is below the fold otherwise
    fun `an unknown place leads to its day in the calendar, whatever was shown there`() {
        val day = Dates.monthRange(Dates.monthOf(Dates.today()).minusMonths(2)).first
        val start = LocalDateTime.parse("${day}T08:00").toMillis()
        open("history")
        compose.onNodeWithTag("history_filter_ABSENCES").performClick()
        open("timer")
        runBlocking {
            testRepository(WorkDatabase.getDatabase(compose.activity)).insertManualSession(WorkSession(1, day, start, start + 3_600_000L))
        }
        waitFor("show_unknown_place")
        compose.onNodeWithTag("show_unknown_place").performScrollTo().performClick()
        waitFor("session_card_1")
        compose.onNodeWithTag("calendar_day_$day").assertIsSelected()
        compose.onNodeWithTag("session_card_1").assertIsDisplayed()
        compose.onNodeWithTag("history_filter_ALL").assertIsSelected()

        // The request is only followed once
        compose.onNodeWithTag("calendar_today").performClick()
        open("timer")
        open("history")
        compose.onNodeWithTag("calendar_day_${Dates.today()}").assertIsSelected()
    }

    private fun rotate() {
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    @Test
    @Config(qualifiers = NARROW)
    fun `tab and a form that is being filled in survive a rotation`() {
        open("history")
        compose.onNodeWithTag("history_add").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("add_session_item").performClick()
        compose.onNodeWithTag("manual_notes_input").performScrollTo().performTextReplacement("Kunde")
        rotate()
        compose.onNodeWithTag("manual_notes_input").performScrollTo().assertTextContains("Kunde")
        compose.onNodeWithTag("cancel_manual_session_button").performClick()
        compose.onNodeWithTag("nav_item_history").assertIsSelected()
    }

    @Test
    @Config(qualifiers = NARROW)
    fun `forms and map of the settings survive a rotation`() {
        open("settings")
        compose.onNodeWithTag("settings_PLACES").performClick()
        compose.onNodeWithTag("add_location_button").performClick()
        compose.onNodeWithTag("location_name").performTextReplacement("Kunde X")
        compose.onNodeWithTag("road_km_1").performScrollTo().performTextReplacement("23,4")
        compose.onNodeWithTag("location_set_position").performScrollTo().performClick()
        compose.onNodeWithTag("map_lat_input").performTextReplacement("50.5")
        compose.onNodeWithTag("map_lng_input").performTextReplacement("8.5")
        rotate()
        compose.onNodeWithTag("map_lat_input").assertTextContains("50.5")
        compose.onNodeWithTag("save_position").performClick()
        compose.onNodeWithTag("location_name").performScrollTo().assertTextContains("Kunde X")
        compose.onNodeWithTag("road_km_1").performScrollTo().assertTextContains("23,4")
        compose.onNodeWithTag("dismiss_dialog").performClick()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("settings_WORKING_TIME").performClick()
        compose.onNodeWithTag("add_period_button").performClick()
        compose.onNodeWithTag("period_hours").performScrollTo().performTextReplacement("7,25")
        compose.onNodeWithTag("period_day_5").performScrollTo().performClick()
        rotate()
        compose.onNodeWithTag("period_hours").performScrollTo().assertTextContains("7,25")
        compose.onNodeWithTag("period_day_5").performScrollTo().assertIsNotSelected()
    }

    @Test
    @Config(qualifiers = "de-w320dp-h891dp")
    fun `all tabs show the same data and changes reach every one of them`() {
        waitFor("time_tracking_screen")
        compose.onNodeWithTag("select_workplace_Büro").performScrollTo().performClick()
        compose.onNodeWithTag("start_work_button").performScrollTo().performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Arbeit läuft: Büro (🚗 Auto)").fetchSemanticsNodes().isNotEmpty() }

        open("history")
        waitFor("session_card_1")
        compose.onNodeWithTag("session_card_1").performScrollTo().performClick()
        compose.onNodeWithTag("delete_entry").performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("session_card_1").fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Rückgängig").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Rückgängig").performClick()
        waitFor("session_card_1")
        compose.onNodeWithTag("session_card_1").performScrollTo().performClick()
        compose.onNodeWithTag("delete_entry").performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("session_card_1").fetchSemanticsNodes().isEmpty() }

        open("stats")
        compose.onNodeWithTag("stats_WEEK").performClick()
        compose.waitUntil(20_000) { isWeekShown() }
        rotate()
        assertTrue(isWeekShown())
        open("timer")
        waitFor("start_work_button")
    }

    @Test
    fun `the overview leads back to the current period`() {
        open("stats")
        val today = Dates.today()
        (PeriodUnit.entries - PeriodUnit.EMPLOYMENT).forEach { unit ->
            compose.onNodeWithTag("stats_${unit.name}").performClick()
            fun waitForTitle(date: String) = compose.waitUntil(20_000) {
                compose.onAllNodes(hasTestTag("period_title") and hasText(unit.title(date, employment = null).string)).fetchSemanticsNodes().isNotEmpty()
            }
            waitForTitle(today)
            compose.onNodeWithTag("period_today").assertIsNotEnabled()
            var date = today
            repeat(2) {
                compose.onNodeWithTag("period_previous").performClick()
                date = unit.move(date, -1, today, WorkSchedule())
                waitForTitle(date)
            }
            compose.onNodeWithTag("period_today").assertIsEnabled().performClick()
            waitForTitle(today)
        }
        compose.onNodeWithTag("stats_EMPLOYMENT").performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("period_title") and hasText("Von Anfang an")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("period_previous").assertIsNotEnabled()
    }
}
