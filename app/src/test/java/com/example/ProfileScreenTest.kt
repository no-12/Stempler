package com.example

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.FederalState
import com.example.data.model.UserProfile
import com.example.ui.screens.ProfileScreen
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

    private fun showProfile() = compose.setContent {
        ProfileScreen(
            profile = UserProfile(),
            locations = emptyList(),
            currentDeviceCoords = null,
            onSaveProfile = { saved = it },
            onAddLocation = { _, _, _ -> },
            onAssignGpsLocation = {},
            onUpdateLocationCoordinates = { _, _, _ -> },
            onDeleteLocation = {}
        )
    }

    private fun scrollTo(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag).performScrollTo()
    }

    @Test
    fun `selected federal state is saved with the profile`() {
        showProfile()
        scrollTo("profile_federal_state_dropdown").performClick()
        compose.onNodeWithTag("federal_state_BY").performScrollTo().performClick()
        scrollTo("save_profile_button").performClick()
        assertEquals(FederalState.BY, saved?.federalState)
    }

    @Test
    fun `hours with a comma are saved, invalid hours cannot be saved`() {
        showProfile()
        scrollTo("profile_daily_hours_input").performTextReplacement("acht")
        scrollTo("save_profile_button").assertIsNotEnabled()
        scrollTo("profile_daily_hours_input").performTextReplacement("7,5")
        scrollTo("save_profile_button").performClick()
        assertEquals(7.5, saved!!.dailyTargetHours, 0.0)
    }
}
