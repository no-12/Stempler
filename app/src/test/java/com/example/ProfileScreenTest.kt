package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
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

    @Test
    fun `selected federal state is saved with the profile`() {
        var saved: UserProfile? = null
        compose.setContent {
            ProfileScreen(
                profile = UserProfile(),
                locations = emptyList(),
                currentDeviceCoords = null,
                onSaveProfile = { saved = it },
                onAddLocation = { _, _ -> },
                onAssignGpsLocation = {},
                onUpdateLocationCoordinates = { _, _, _ -> },
                onDeleteLocation = {}
            )
        }
        val list = compose.onNodeWithTag("profile_screen")
        list.performScrollToNode(hasTestTag("profile_federal_state_dropdown"))
        compose.onNodeWithTag("profile_federal_state_dropdown").performScrollTo().performClick()
        compose.onNodeWithTag("federal_state_BY").performScrollTo().performClick()
        list.performScrollToNode(hasTestTag("save_profile_button"))
        compose.onNodeWithTag("save_profile_button").performClick()

        assertEquals(FederalState.BY, saved?.federalState)
    }
}
