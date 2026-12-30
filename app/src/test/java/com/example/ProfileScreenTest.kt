package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.Transport
import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.FederalState
import com.example.data.model.RoadDistance
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.ui.TagTarget
import com.example.ui.screens.ProfileScreen
import com.example.util.VacationAccounts
import com.example.util.WorkSchedule
import com.example.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var profile by mutableStateOf(UserProfile())
    private var schedule = WorkSchedule()
    private var savedPeriod: WorkPeriod? = null
    private var deletedPeriod: WorkPeriod? = null
    private var absences = emptyList<Absence>()
    private var firstYear: Int? = null
    private var adjustments by mutableStateOf(emptyMap<Int, Double>())
    private var locations by mutableStateOf(emptyList<WorkLocation>())
    private var learningTagFor by mutableStateOf<TagTarget?>(null)
    private var learnedTagUid by mutableStateOf<String?>(null)
    private var savedLocation: WorkLocation? = null
    private var roadDistances = emptyList<RoadDistance>()
    private var savedRoadKm: Map<Long, Double?>? = null
    private var deletedLocation: WorkLocation? = null

    private fun showProfile() = compose.setContent {
        ProfileScreen(
            profile = profile,
            themeMode = ThemeMode.SYSTEM,
            onThemeModeChange = {},
            schedule = schedule,
            vacationAccounts = VacationAccounts(schedule, adjustments, absences, firstYear, "2026-12-29"),
            today = "2026-12-29",
            onSavePeriod = { savedPeriod = it },
            onDeletePeriod = { deletedPeriod = it },
            onSaveVacationAdjustment = { year, days -> adjustments = mapOf(year to days) },
            locations = locations,
            roadDistances = roadDistances,
            currentDeviceCoords = null,
            onDefaultTransportationChange = { profile = profile.copy(defaultTransportation = it) },
            onRemoveTag = { profile = profile.copy(registeredTagUid = "") },
            onLocateDevice = { null },
            onSaveLocation = { location, roadKm ->
                savedLocation = location
                savedRoadKm = roadKm
            },
            onDeleteLocation = { deletedLocation = it },
            onRestoreLocation = { locations = listOf(it.copy(isArchived = false)) },
            learningTagFor = learningTagFor,
            learnedTagUid = learnedTagUid,
            onStartLearningTag = {
                learningTagFor = it
                null
            },
            onStopLearningTag = { learningTagFor = null },
            onLearnedTagShown = { learnedTagUid = null }
        )
    }

    private fun scrollTo(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag).performScrollTo()
    }

    private val full = WorkPeriod(id = 1)
    private val part = WorkPeriod(id = 2, validFrom = "2026-07-01", dailyTargetHours = 6.0, yearlyVacationAllowance = 24)

    @Test
    fun `transport is saved at once`() {
        showProfile()
        scrollTo("profile_transport_BICYCLE").performClick()
        assertEquals(Transport.BICYCLE, profile.defaultTransportation)
    }

    @Test
    fun `new period starts today with the latest settings`() {
        schedule = WorkSchedule(listOf(full, part))
        locations = listOf(WorkLocation(1, "Home", isHome = true), WorkLocation(2, "Office"), WorkLocation(3, "Alt", isArchived = true))
        showProfile()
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
    fun `leftover vacation is explained and its rule can be changed`() {
        schedule = WorkSchedule(listOf(full))
        absences = listOf(Absence(1, "2025-06-02", "2025-06-06", AbsenceType.URLAUB), Absence(2, "2026-02-02", "2026-02-06", AbsenceType.URLAUB))
        firstYear = 2025
        showProfile()
        scrollTo("vacation_breakdown").assertTextEquals("30 aus Arbeitszeit + 5 Resturlaub (20 am 31.03. verfallen)")
        compose.onNodeWithTag("vacation_year_next").performClick()
        compose.onNodeWithTag("vacation_breakdown").assertTextEquals("30 aus Arbeitszeit + 30 Resturlaub (voraussichtlich, bis 31.03.)")

        scrollTo("period_1").performClick()
        compose.onNodeWithTag("period_leftover").performScrollTo().performClick()
        compose.onNodeWithTag("leftover_never").performClick()
        compose.onNodeWithTag("period_leftover_date").assertDoesNotExist()
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(full.copy(leftoverExpiry = null), savedPeriod)
    }

    @Test
    fun `two periods cannot start on the same day and any but the last can be deleted`() {
        schedule = WorkSchedule(listOf(full, part.copy(validFrom = "2026-12-29")))
        showProfile()
        scrollTo("add_period_button").performClick()
        compose.onNodeWithTag("period_date_error").assertExists()
        compose.onNodeWithTag("save_period").assertIsNotEnabled()
        compose.onNodeWithText("Abbrechen").performClick()

        scrollTo("delete_period_1").performClick()
        compose.onNodeWithTag("confirm_delete_period").performClick()
        assertEquals(full, deletedPeriod)
    }

    @Test
    fun `vacation of a year can be corrected`() {
        schedule = WorkSchedule(listOf(full, part))
        showProfile()
        scrollTo("vacation_total").assertTextEquals("27 Tage")
        scrollTo("vacation_year_next").performClick()
        compose.onNodeWithTag("vacation_total").assertTextEquals("24 Tage")
        compose.onNodeWithTag("vacation_adjust").performClick()
        compose.onNodeWithTag("vacation_adjustment_input").performTextReplacement("+2,5")
        compose.onNodeWithTag("save_vacation_adjustment").performClick()
        assertEquals(mapOf(2027 to 2.5), adjustments)
        compose.onNodeWithTag("vacation_total").assertTextEquals("26,5 Tage")
        compose.onNodeWithTag("vacation_breakdown").assertTextEquals("24 aus Arbeitszeit + 2,5 Zusatztage")
    }

    @Test
    fun `tag without a fixed place is read, cancelled and removed`() {
        showProfile()
        scrollTo("learn_tag_button").performClick()
        assertEquals(TagTarget.AnyPlace, learningTagFor)
        compose.onNodeWithTag("profile_tag").assertTextEquals("Tag ans Handy halten …")
        compose.onNodeWithTag("learn_tag_button").performClick()
        assertEquals(null, learningTagFor)
        compose.onNodeWithTag("remove_tag_button").assertDoesNotExist()

        profile = UserProfile(registeredTagUid = "04:5B:3A")
        compose.onNodeWithTag("profile_tag").assertTextEquals("04:5B:3A")
        scrollTo("remove_tag_button").performClick()
        compose.onNodeWithTag("profile_tag").assertTextEquals("Kein Tag")
    }

    @Test
    fun `tapping a location edits all of its settings`() {
        val office = WorkLocation(5, "Office", 50.1, 8.0, tagUid = "AA:BB")
        locations = listOf(WorkLocation(4, "Home", 50.0, 8.0, isHome = true, tagUid = "CC"), office)
        showProfile()
        compose.onNodeWithText("11,1 km Luftlinie von Zuhause").assertExists()
        scrollTo("location_5").performClick()
        compose.onNodeWithTag("location_name").performTextReplacement("home")
        compose.onNodeWithTag("save_location").assertIsNotEnabled()
        compose.onNodeWithTag("location_name").performTextReplacement(" Zentrale ")

        compose.onNodeWithTag("location_tag").assertTextEquals("AA:BB")
        compose.onNodeWithTag("location_read_tag").performScrollTo().performClick()
        assertEquals(TagTarget.EditedLocation, learningTagFor)
        compose.onNodeWithTag("location_tag").assertTextEquals("Tag ans Handy halten …")
        learningTagFor = null
        learnedTagUid = "CC"
        compose.onNodeWithTag("location_tag").assertTextEquals("CC")
        compose.onNodeWithText("Gehört bisher zu 'Home'", substring = true).assertExists()
        assertEquals(null, savedLocation)
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(office.copy(name = "Zentrale", tagUid = "CC"), savedLocation)
        compose.onNodeWithTag("location_name").assertDoesNotExist()
    }

    @Test
    fun `new location can be a home and get no tag`() {
        locations = listOf(WorkLocation(5, "Office", tagUid = "AA:BB"))
        showProfile()
        scrollTo("add_location_button").performClick()
        compose.onNodeWithTag("save_location").assertIsNotEnabled()
        compose.onNodeWithTag("location_name").performTextReplacement("Neue Wohnung")
        compose.onNodeWithTag("location_home").performScrollTo().performClick()
        compose.onNodeWithTag("location_read_tag").performScrollTo().performClick()
        compose.onNodeWithTag("location_read_tag").performClick()
        assertEquals(null, learningTagFor)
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
        showProfile()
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
        showProfile()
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
    fun `road distances are entered per home`() {
        locations = listOf(
            WorkLocation(1, "Alt", 50.0, 8.0, isHome = true, isArchived = true),
            WorkLocation(2, "Home", 50.05, 8.0, isHome = true),
            WorkLocation(3, "Office", 50.1, 8.0)
        )
        roadDistances = listOf(RoadDistance(homeId = 1, locationId = 3, km = 14.5))
        showProfile()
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

        // The home itself has none
        scrollTo("location_2").performClick()
        compose.onNodeWithTag("road_km_2").assertDoesNotExist()
        compose.onNodeWithTag("save_location").performClick()
        assertEquals(emptyMap<Long, Double?>(), savedRoadKm)
    }

    @Test
    fun `target hours are not rounded when something else is corrected`() {
        val exact = WorkPeriod(1, dailyTargetHours = 7.6667)
        schedule = WorkSchedule(listOf(exact))
        showProfile()
        scrollTo("period_1").performClick()
        compose.onNodeWithTag("period_vacation").performScrollTo().performTextReplacement("28")
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(exact.copy(yearlyVacationAllowance = 28), savedPeriod)
    }
}
