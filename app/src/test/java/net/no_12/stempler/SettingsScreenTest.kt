package net.no_12.stempler

import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.VacationAdjustment
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.ui.TagReading
import net.no_12.stempler.ui.TagTarget
import net.no_12.stempler.ui.screens.SettingsScreen
import net.no_12.stempler.ui.screens.SettingsUiState
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var profile by mutableStateOf(UserProfile())
    private var schedule by mutableStateOf(WorkSchedule())
    private var savedPeriod: WorkPeriod? = null
    private var deletedPeriod: WorkPeriod? = null
    private var adjustments by mutableStateOf(emptyList<VacationAdjustment>())
    private var locations by mutableStateOf(emptyList<WorkLocation>())
    private var usedLocationIds by mutableStateOf(emptySet<Long>())
    private var tagReading by mutableStateOf(TagReading())
    private var appearance by mutableStateOf(Appearance())
    private var savedLocation: WorkLocation? = null
    private var roadDistances = emptyList<RoadDistance>()
    private var savedRoadKm: Map<Long, Double?>? = null
    private var deletedLocation: WorkLocation? = null

    private val screen = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private fun showSettings(page: String?) {
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides screen) { Settings() }
        }
        page?.let { compose.onNodeWithTag("settings_$it").performClick() }
        compose.waitForIdle()
    }

    @Composable
    private fun Settings() {
        SettingsScreen(
            SettingsUiState(
                today = "2026-12-29",
                profile = profile,
                schedule = schedule,
                vacationAccounts = VacationAccounts(schedule, adjustments, emptyList(), null, "2026-12-29"),
                locations = locations,
                usedLocationIds = usedLocationIds,
                roadDistances = roadDistances,
                tagReading = tagReading,
                appearance = appearance
            ),
            onAppearanceChange = { appearance = it },
            onNotificationsDenied = {},
            onSavePeriod = { period, extraDays ->
                savedPeriod = period
                adjustments = adjustments.filter { it.periodId != period.id } + extraDays!!.map { VacationAdjustment(period.id, it.key, it.value) }
            },
            onDeletePeriod = { deletedPeriod = it },
            onDefaultTransportationChange = { profile = profile.copy(defaultTransportation = it) },
            onRemoveTag = { profile = profile.copy(registeredTagUid = "") },
            onLocateDevice = { null },
            onSaveLocation = { location, roadKm ->
                savedLocation = location
                savedRoadKm = roadKm
            },
            onDeleteLocation = { deletedLocation = it },
            onRestoreLocation = { locations = listOf(it.copy(isArchived = false)) },
            onStartReadingTag = {
                tagReading = TagReading(it)
                null
            },
            onStopReadingTag = { tagReading = TagReading() }
        )
    }

    private fun scrollTo(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag).performScrollTo()
    }

    private val full = WorkPeriod(id = 1)
    private val part = WorkPeriod(id = 2, validFrom = "2026-07-01", dailyTargetHours = 6.0, yearlyVacationAllowance = 24)

    /** Open from the start if something is entered there. */
    private fun showMore() {
        if (compose.onAllNodesWithTag("period_paid_out").fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("period_more").performScrollTo().performClick()
        }
    }

    @Test
    fun `reading a tag ends in the background`() {
        showSettings("PLACES")
        tagReading = TagReading(TagTarget.AnyPlace)
        compose.runOnIdle { screen.lifecycle.currentState = Lifecycle.State.STARTED }
        assertEquals(TagTarget.AnyPlace, compose.runOnIdle { tagReading.target })
        compose.runOnIdle { screen.lifecycle.currentState = Lifecycle.State.CREATED }
        assertEquals(TagReading(), compose.runOnIdle { tagReading })
    }

    @Test
    fun `transport is saved at once`() {
        showSettings("PLACES")
        scrollTo("default_transport_BICYCLE").performClick()
        assertEquals(Transport.BICYCLE, profile.defaultTransportation)
    }

    @Test
    fun `new period starts today with the latest settings`() {
        schedule = WorkSchedule(listOf(full, part))
        locations = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"), WorkLocation(3, "Alt", isArchived = true))
        showSettings("WORKING_TIME")
        scrollTo("add_period_button").performClick()
        compose.onNodeWithTag("period_hours").performScrollTo().performTextReplacement("acht")
        compose.onNodeWithTag("save_period").assertIsNotEnabled()
        compose.onNodeWithTag("period_hours").performScrollTo().performTextReplacement("7,5")
        compose.onNodeWithTag("period_rounding").performScrollTo().performClick()
        compose.onNodeWithTag("rounding_THIRTY_MIN").performScrollTo().performClick()
        compose.onNodeWithTag("period_primary_workplace").performScrollTo().performClick()
        compose.onNodeWithTag("primary_workplace_1").assertDoesNotExist()
        compose.onNodeWithTag("primary_workplace_3").assertTextEquals("Alt (archiviert)")
        compose.onNodeWithTag("primary_workplace_2").performClick()
        compose.onNodeWithTag("period_day_5").performScrollTo().performClick()
        compose.onNodeWithTag("period_federal_state").performScrollTo().performClick()
        compose.onNodeWithTag("federal_state_BY").performScrollTo().performClick()
        compose.onNodeWithTag("period_leftover_date").performScrollTo().performClick()
        compose.onNodeWithTag("confirm_date_picker").performClick()
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(
            WorkPeriod(0, "2026-12-29", 7.5, "1,2,3,4", RoundingMode.THIRTY_MIN, FederalState.BY, 24, primaryWorkplaceId = 2),
            savedPeriod
        )
    }

    @Test
    fun `the rule for leftover vacation can be changed`() {
        schedule = WorkSchedule(listOf(full))
        showSettings("WORKING_TIME")

        scrollTo("period_1").performClick()
        compose.onNodeWithTag("period_leftover").performScrollTo().performClick()
        compose.onNodeWithTag("leftover_never").performClick()
        compose.onNodeWithTag("period_leftover_date").assertDoesNotExist()
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(full.copy(leftoverExpiry = null), savedPeriod)
    }

    @Test
    fun `a period can have a name and start at a new employer`() {
        schedule = WorkSchedule(listOf(full.copy(name = "Alt GmbH", leftoverExpiry = null), part.copy(leftoverExpiry = null)))
        showSettings("WORKING_TIME")
        scrollTo("period_1").performClick()
        showMore()
        compose.onNodeWithTag("period_new_employer").assertDoesNotExist()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithText("Alt GmbH, bis 30.06.26").assertExists()

        scrollTo("period_2").performClick()
        showMore()
        compose.onNodeWithTag("period_name").performScrollTo().performTextReplacement(" Neu AG ")
        compose.onNodeWithTag("period_new_employer").performScrollTo().performClick()
        compose.onNodeWithTag("save_period").performClick()
        val saved = checkNotNull(savedPeriod)
        assertEquals("Neu AG" to true, saved.name to saved.isNewEmployer)
    }

    @Test
    fun `a period can end before the next one`() {
        val ended = full.copy(validUntil = "2026-05-31")
        schedule = WorkSchedule(listOf(ended, part))
        showSettings("WORKING_TIME")
        compose.onNodeWithText("Bis 31.05.26").assertExists()
        scrollTo("delete_period_2").performClick()
        compose.onNodeWithText("Nach dem 31.05.26 gibt es dann kein Soll", substring = true).assertExists()
        compose.onNodeWithText("Abbrechen").performClick()

        scrollTo("period_1").performClick()
        showMore()
        compose.onNodeWithTag("period_clear_end").performScrollTo().performClick()
        compose.onNodeWithTag("period_clear_end").assertDoesNotExist()
        // Suggests today, when the second period has already started
        compose.onNodeWithTag("period_valid_until").performScrollTo().performClick()
        compose.onNodeWithTag("confirm_date_picker").performClick()
        compose.onNodeWithTag("period_end_error").performScrollTo().assertTextEquals("Am 01.07.26 beginnt schon der nächste Zeitraum")
        compose.onNodeWithTag("save_period").assertIsNotEnabled()
        compose.onNodeWithText("Abbrechen").performClick()

        scrollTo("period_2").performClick()
        showMore()
        compose.onNodeWithTag("period_valid_until").performScrollTo().performClick()
        compose.onNodeWithTag("confirm_date_picker").performClick()
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(part.copy(validUntil = "2026-12-29"), savedPeriod)
    }

    @Test
    fun `overtime paid out is entered in the period`() {
        schedule = WorkSchedule(listOf(full, part))
        showSettings("WORKING_TIME")
        scrollTo("period_2").performClick()
        showMore()
        compose.onNodeWithTag("period_paid_out").performScrollTo().performTextReplacement("-5")
        compose.onNodeWithTag("save_period").assertIsNotEnabled()
        compose.onNodeWithTag("period_paid_out").performScrollTo().performTextReplacement("12,5")
        compose.onNodeWithTag("save_period").performClick()
        val saved = part.copy(paidOutHours = 12.5)
        assertEquals(saved, savedPeriod)

        schedule = WorkSchedule(listOf(full, saved))
        scrollTo("period_2")
        compose.onNodeWithText("Ausgezahlt: 12h 30m", substring = true).assertExists()
        scrollTo("add_period_button").performClick()
        showMore()
        compose.onNodeWithTag("period_paid_out").performScrollTo().assert(hasText("12,5").not())
        compose.onNodeWithText("Abbrechen").performClick()

        scrollTo("period_2").performClick()
        showMore()
        compose.onNodeWithTag("period_paid_out").performScrollTo().performTextReplacement("")
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(part, savedPeriod)
    }

    @Test
    fun `two periods cannot start on the same day and any but the last can be deleted`() {
        schedule = WorkSchedule(listOf(full, part.copy(validFrom = "2026-12-29")))
        showSettings("WORKING_TIME")
        scrollTo("add_period_button").performClick()
        compose.onNodeWithTag("period_date_error").assertExists()
        compose.onNodeWithTag("save_period").assertIsNotEnabled()
        compose.onNodeWithText("Abbrechen").performClick()

        scrollTo("delete_period_1").performClick()
        compose.onNodeWithTag("confirm_delete_period").performClick()
        assertEquals(full, deletedPeriod)
    }

    @Test
    fun `vacation is corrected in the period for its years`() {
        schedule = WorkSchedule(listOf(full, part))
        showSettings("WORKING_TIME")

        scrollTo("period_2").performClick()
        showMore()
        compose.onNodeWithTag("period_add_extra").performScrollTo().performClick()
        listOf(2025, 2028).forEach { compose.onNodeWithTag("extra_year_$it").assertDoesNotExist() }
        compose.onNodeWithTag("extra_year_2026").assertExists()
        compose.onNodeWithTag("extra_year_2027").performClick()
        compose.onNodeWithTag("period_extra_2027").performScrollTo().performTextReplacement("-")
        compose.onNodeWithTag("save_period").assertIsNotEnabled()
        compose.onNodeWithTag("period_extra_2027").performScrollTo().performTextReplacement("+2,5")
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(part, savedPeriod)
        assertEquals(listOf(VacationAdjustment(2, 2027, 2.5)), adjustments)

        scrollTo("delete_period_2").performClick()
        compose.onNodeWithText("Eingetragene Urlaubskorrekturen gehen verloren.", substring = true).assertExists()
        compose.onNodeWithText("Abbrechen").performClick()

        scrollTo("period_2").performClick()
        compose.onNodeWithTag("remove_extra_2027").performScrollTo().performClick()
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(emptyList<VacationAdjustment>(), adjustments)
    }

    @Test
    fun `a correction outside of the period is marked`() {
        schedule = WorkSchedule(listOf(full, part))
        adjustments = listOf(VacationAdjustment(1, 2027, 5.0))
        showSettings("WORKING_TIME")
        scrollTo("period_1").performClick()
        compose.onNodeWithTag("period_extra_2027").performScrollTo().assert(hasText("zählt deshalb nicht", substring = true))
    }

    @Test
    fun `tag without a fixed place is read, cancelled and removed`() {
        showSettings("PLACES")
        scrollTo("learn_tag_button").performClick()
        assertEquals(TagTarget.AnyPlace, tagReading.target)
        compose.onNodeWithTag("tag_without_place").assertTextEquals("Chip ans Handy halten …")
        compose.onNodeWithTag("learn_tag_button").performClick()
        assertEquals(null, tagReading.target)
        compose.onNodeWithTag("remove_tag_button").assertDoesNotExist()

        profile = UserProfile(registeredTagUid = "04:5B:3A")
        compose.onNodeWithTag("tag_without_place").assertTextEquals("04:5B:3A")
        scrollTo("remove_tag_button").performClick()
        compose.onNodeWithTag("tag_without_place").assertTextEquals("Kein Chip")
    }

    @Test
    fun `tapping a location edits all of its settings`() {
        val office = WorkLocation(5, "Office", 50.1, 8.0, tagUid = "AA:BB")
        locations = listOf(WorkLocation(4, "Home", 50.0, 8.0, isHome = true, tagUid = "CC"), office, WorkLocation(6, "Kunde", address = "Hauptstraße 1, Bonn"))
        showSettings("PLACES")
        compose.onNodeWithText("11,1 km Luftlinie von Zuhause").assertExists()
        compose.onNodeWithText("Hauptstraße 1, Bonn").assertExists()
        scrollTo("location_5").performClick()
        compose.onNodeWithTag("location_name").performTextReplacement("home")
        compose.onNodeWithTag("save_location").assertIsNotEnabled()
        compose.onNodeWithTag("location_name").performTextReplacement(" Zentrale ")
        compose.onNodeWithTag("location_address").performScrollTo().performTextReplacement(" Straße 1 ")

        compose.onNodeWithTag("location_tag").assertTextEquals("AA:BB")
        compose.onNodeWithTag("location_read_tag").performScrollTo().performClick()
        assertEquals(TagTarget.EditedLocation, tagReading.target)
        compose.onNodeWithTag("location_tag").assertTextEquals("Chip ans Handy halten …")
        tagReading = TagReading(uidForLocation = "CC")
        compose.onNodeWithTag("location_tag").assertTextEquals("CC")
        compose.onNodeWithText("Gehört bisher zu 'Home'", substring = true).assertExists()
        assertEquals(null, savedLocation)
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(office.copy(name = "Zentrale", tagUid = "CC", address = "Straße 1"), savedLocation)
        compose.onNodeWithTag("location_name").assertDoesNotExist()
    }

    @Test
    fun `new location can be a home and get no tag`() {
        locations = listOf(WorkLocation(5, "Office", tagUid = "AA:BB"))
        showSettings("PLACES")
        scrollTo("add_location_button").performClick()
        compose.onNodeWithTag("save_location").assertIsNotEnabled()
        compose.onNodeWithTag("location_name").performTextReplacement("Neue Wohnung")
        compose.onNodeWithTag("location_home").performScrollTo().performClick()
        compose.onNodeWithTag("location_read_tag").performScrollTo().performClick()
        compose.onNodeWithTag("location_read_tag").performClick()
        assertEquals(null, tagReading.target)
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(WorkLocation(name = "Neue Wohnung", isHome = true), savedLocation)

        scrollTo("location_5").performClick()
        compose.onNodeWithTag("location_remove_tag").performScrollTo().performClick()
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(WorkLocation(5, "Office"), savedLocation)
    }

    @Test
    fun `new home replaces the current one`() {
        locations = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"))
        showSettings("PLACES")
        scrollTo("add_location_button").performClick()
        compose.onNodeWithTag("location_name").performTextReplacement("Home")
        compose.onNodeWithTag("save_location").assertIsNotEnabled()
        compose.onNodeWithTag("location_replaces_home").assertDoesNotExist()
        compose.onNodeWithTag("location_home").performScrollTo().performClick()
        compose.onNodeWithTag("location_replaces_home").assertExists()
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(WorkLocation(name = "Home", isHome = true), savedLocation)
    }

    @Test
    fun `location is deleted after a confirmation and an archived one restored`() {
        val office = WorkLocation(2, "Office")
        locations = listOf(WorkLocation(1, "Home", isHome = true), office)
        showSettings("PLACES")
        compose.onNodeWithTag("toggle_archived_locations").assertDoesNotExist()
        compose.onNodeWithTag("delete_location_1").assertDoesNotExist()
        scrollTo("delete_location_2").performClick()
        assertEquals(null, deletedLocation)
        compose.onNodeWithTag("confirm_delete_location").performClick()
        assertEquals(office, deletedLocation)

        locations = listOf(office.copy(isArchived = true))
        compose.onNodeWithTag("location_2").assertDoesNotExist()
        scrollTo("toggle_archived_locations").performClick()
        scrollTo("location_2").performClick()
        compose.onNodeWithTag("location_read_tag").assertDoesNotExist()
        compose.onNodeWithTag("location_name").performTextReplacement("Altbau")
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(office.copy(name = "Altbau", isArchived = true), savedLocation)
        scrollTo("restore_location_2").performClick()
        compose.onNodeWithTag("location_2").assertExists()
    }

    @Test
    fun `a location with entries is archived instead of deleted`() {
        val office = WorkLocation(2, "Office")
        locations = listOf(WorkLocation(1, "Home", isHome = true), office, WorkLocation(3, "Customer"))
        usedLocationIds = setOf(1, 2)
        showSettings("PLACES")
        compose.onNodeWithTag("archive_location_1").assertDoesNotExist()
        compose.onNodeWithTag("delete_location_2").assertDoesNotExist()
        compose.onNodeWithTag("archive_location_3").assertDoesNotExist()
        scrollTo("delete_location_3").assertExists()
        scrollTo("archive_location_2").performClick()
        compose.onNodeWithText("Arbeitsort archivieren?").assertExists()
        compose.onNodeWithTag("confirm_archive_location").performClick()
        assertEquals(office, deletedLocation)
    }

    @Test
    fun `road distances are entered per home`() {
        locations = listOf(
            WorkLocation(1, "Alt", 50.0, 8.0, isHome = true, isArchived = true),
            WorkLocation(2, "Home", 50.05, 8.0, isHome = true),
            WorkLocation(3, "Office", 50.1, 8.0)
        )
        roadDistances = listOf(RoadDistance(homeId = 1, locationId = 3, km = 14.5))
        showSettings("PLACES")
        scrollTo("location_3")
        compose.onNodeWithText("5,6 km Luftlinie von Zuhause").assertExists()
        compose.onNodeWithTag("location_3").performClick()
        compose.onNodeWithText("14,5").assertExists()
        compose.onNodeWithTag("road_km_2").performScrollTo().performTextReplacement("x")
        compose.onNodeWithTag("save_location").assertIsNotEnabled()
        compose.onNodeWithTag("road_km_2").performTextReplacement("5")
        compose.onNodeWithText("Kürzer als die 5,6 km Luftlinie, bitte prüfen").assertExists()
        compose.onNodeWithTag("road_km_2").performTextReplacement("7,25")
        compose.onNodeWithTag("road_km_1").performScrollTo().performTextReplacement("")
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(mapOf(1L to null, 2L to 7.25), savedRoadKm)

        scrollTo("location_2").performClick()
        compose.onNodeWithTag("road_km_2").assertDoesNotExist()
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(emptyMap<Long, Double?>(), savedRoadKm)
    }

    @Test
    fun `target hours are not rounded when something else is corrected`() {
        val exact = WorkPeriod(1, dailyTargetHours = 7.6667)
        schedule = WorkSchedule(listOf(exact))
        showSettings("WORKING_TIME")
        scrollTo("period_1").performClick()
        compose.onNodeWithTag("period_vacation").performScrollTo().performTextReplacement("28")
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(exact.copy(yearlyVacationAllowance = 28), savedPeriod)
    }

    @Test
    fun `the notification can only be switched on if android allows it`() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(NotificationManager::class.java)
        showSettings(null)
        scrollTo("work_notification_switch").assertIsOff().performClick()
        assertEquals(Appearance(showWorkNotification = true), appearance)
        compose.onNodeWithTag("work_notification_switch").assertIsOn().performClick()
        assertEquals(Appearance(), appearance)

        shadowOf(manager).setNotificationsEnabled(false)
        compose.onNodeWithTag("settings_PLACES").performClick()
        compose.onNodeWithTag("settings_back").performClick()
        scrollTo("work_notification_switch").performClick()
        assertEquals(Appearance(), appearance)
        appearance = Appearance(showWorkNotification = true)
        compose.onNodeWithTag("work_notification_switch").assertIsOff()
    }

    @Test
    fun `warnings about unknown locations can be switched off`() {
        appearance = Appearance(ThemeMode.DARK)
        showSettings("PLACES")
        compose.onNode(hasTestTag("place_warnings_switch") and hasAnyAncestor(hasTestTag("locations_card"))).assertExists()
        scrollTo("place_warnings_switch").performClick()
        assertEquals(Appearance(ThemeMode.DARK, showPlaceWarnings = false), appearance)
        compose.onNodeWithTag("settings_back").performClick()
        scrollTo("theme_LIGHT").performClick()
        assertEquals(Appearance(ThemeMode.LIGHT, showPlaceWarnings = false), appearance)
    }

    @Test
    fun `the start page sums up the settings and leaving a page stops reading a tag`() {
        locations = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"), WorkLocation(3, "Alt", isArchived = true))
        showSettings(null)
        compose.onNodeWithText("8 Std. / Tag, Mo–Fr • 30 Urlaubstage").assertExists()
        compose.onNodeWithText("Home, Office").assertExists()
        compose.onNodeWithTag("locations_card").assertDoesNotExist()
        compose.onNodeWithTag("settings_back").assertDoesNotExist()

        compose.onNodeWithTag("settings_PLACES").performClick()
        scrollTo("learn_tag_button").performClick()
        assertEquals(TagTarget.AnyPlace, tagReading.target)
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("settings_PLACES").assertExists()
        assertEquals(TagReading(), tagReading)
    }
}
