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
import com.example.data.model.FederalState
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.ui.TagTarget
import com.example.ui.screens.ProfileScreen
import com.example.util.WorkSchedule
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

    private var saved: UserProfile? = null
    private var schedule = WorkSchedule()
    private var savedPeriod: WorkPeriod? = null
    private var deletedPeriod: WorkPeriod? = null
    private var adjustments by mutableStateOf(emptyMap<Int, Double>())
    private var locations by mutableStateOf(emptyList<WorkLocation>())
    private var learningTagFor by mutableStateOf<TagTarget?>(null)
    private var learnedTag by mutableStateOf<String?>(null)

    private fun showProfile() = compose.setContent {
        ProfileScreen(
            profile = UserProfile(),
            schedule = schedule,
            vacationAdjustments = adjustments,
            today = "2026-12-29",
            onSavePeriod = { savedPeriod = it },
            onDeletePeriod = { deletedPeriod = it },
            onSaveVacationAdjustment = { year, days -> adjustments = mapOf(year to days) },
            locations = locations,
            currentDeviceCoords = null,
            onSaveProfile = { saved = it },
            onAddLocation = { _, _, _ -> },
            onAssignGpsLocation = {},
            onUpdateLocationCoordinates = { _, _, _ -> },
            onRenameLocation = { location, name -> locations = listOf(location.copy(name = name)) },
            onDeleteLocation = {},
            onRestoreLocation = { locations = listOf(it.copy(isArchived = false)) },
            learningTagFor = learningTagFor,
            learnedTagUid = learnedTag,
            onStartLearningTag = {
                if (it == TagTarget.AnyPlace) learnedTag = "04:5B:3A" else learningTagFor = it
            },
            onRemoveTag = { locations = listOf(it.copy(tagUid = "")) },
            onStopLearningTag = { learningTagFor = null },
            onLearnedTagShown = { learnedTag = null }
        )
    }

    private fun scrollTo(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag).performScrollTo()
    }

    private val full = WorkPeriod(id = 1)
    private val part = WorkPeriod(id = 2, validFrom = "2026-07-01", dailyTargetHours = 6.0, yearlyVacationAllowance = 24)

    @Test
    fun `transport is saved with the profile`() {
        showProfile()
        scrollTo("profile_transport_Fahrrad").performClick()
        scrollTo("save_profile_button").performClick()
        assertEquals("Fahrrad", saved?.defaultTransportation)
    }

    @Test
    fun `new period starts today with the latest settings`() {
        schedule = WorkSchedule(listOf(full, part))
        showProfile()
        scrollTo("add_period_button").performClick()
        compose.onNodeWithTag("period_hours").performScrollTo().performTextReplacement("acht")
        compose.onNodeWithTag("save_period").assertIsNotEnabled()
        compose.onNodeWithTag("period_hours").performScrollTo().performTextReplacement("7,5")
        compose.onNodeWithTag("period_rounding").performScrollTo().performClick()
        compose.onNodeWithTag("rounding_THIRTY_MIN").performScrollTo().performClick()
        compose.onNodeWithTag("period_day_5").performScrollTo().performClick()
        compose.onNodeWithTag("period_federal_state").performScrollTo().performClick()
        compose.onNodeWithTag("federal_state_BY").performScrollTo().performClick()
        compose.onNodeWithTag("save_period").performClick()
        assertEquals(
            WorkPeriod(0, "2026-12-29", 7.5, "1,2,3,4", RoundingMode.THIRTY_MIN, FederalState.BY, 24),
            savedPeriod
        )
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
        scrollTo("vacation_next_year").performClick()
        compose.onNodeWithTag("vacation_total").assertTextEquals("24 Tage")
        compose.onNodeWithTag("vacation_adjust").performClick()
        compose.onNodeWithTag("vacation_adjustment_input").performTextReplacement("+2,5")
        compose.onNodeWithTag("save_vacation_adjustment").performClick()
        assertEquals(mapOf(2027 to 2.5), adjustments)
        compose.onNodeWithTag("vacation_total").assertTextEquals("26,5 Tage")
    }

    @Test
    fun `scanned tag is taken over and saved with the profile`() {
        showProfile()
        scrollTo("learn_tag_button").performClick()
        scrollTo("save_profile_button").performClick()
        assertEquals("04:5B:3A", saved?.registeredTagUid)
    }

    @Test
    fun `tag of a location can be read, cancelled and removed`() {
        locations = listOf(WorkLocation(5, "Office", tagUid = "AA:BB"))
        showProfile()
        scrollTo("location_tag_5").assertTextEquals("Tag AA:BB")
        compose.onNodeWithTag("learn_tag_btn_5").performClick()
        assertEquals(TagTarget.Location(5, "Office"), learningTagFor)
        compose.onNodeWithTag("location_tag_5").assertTextEquals("Tag ans Handy halten …")
        compose.onNodeWithTag("learn_tag_btn_5").performClick()
        assertEquals(null, learningTagFor)
        compose.onNodeWithTag("remove_tag_btn_5").performClick()
        compose.onNodeWithTag("location_tag_5").assertTextEquals("Kein Tag")
    }

    @Test
    fun `location is renamed and an archived one is restored`() {
        locations = listOf(WorkLocation(1, "Office"))
        showProfile()
        compose.onNodeWithTag("toggle_archived_locations").assertDoesNotExist()
        compose.onNodeWithTag("rename_loc_btn_1").performClick()
        compose.onNodeWithTag("confirm_rename_location").assertIsNotEnabled()
        compose.onNodeWithTag("rename_location_input").performTextReplacement("Zentrale")
        compose.onNodeWithTag("confirm_rename_location").performClick()
        assertEquals("Zentrale", locations.single().name)

        locations = listOf(WorkLocation(2, "Alt", isArchived = true))
        compose.onNodeWithTag("location_item_2").assertDoesNotExist()
        compose.onNodeWithTag("toggle_archived_locations").performClick()
        compose.onNodeWithTag("restore_loc_btn_2").performClick()
        compose.onNodeWithTag("location_item_2").assertExists()
    }
}
