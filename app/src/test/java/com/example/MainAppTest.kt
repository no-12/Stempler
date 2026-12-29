package com.example

import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.example.util.NfcScanComponent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class MainAppTest {

    @get:Rule(order = 0)
    val freshDatabase = FreshDatabaseRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun barHeight() = compose.onNodeWithTag("main_top_bar").getUnclippedBoundsInRoot().let { it.bottom - it.top }

    @Test
    fun `title bar hides while scrolling down on every tab and returns`() {
        val full = barHeight()
        assertTrue(full >= 56.dp)

        listOf("timer", "history", "stats", "profile").forEach { tab ->
            compose.onNodeWithTag("nav_item_$tab").performClick()
            compose.waitForIdle()
            assertEquals("$tab starts with the title", full, barHeight())

            compose.onNodeWithTag("main_app_scaffold").performTouchInput { swipeUp(centerY, centerY - 200.dp.toPx()) }
            compose.waitForIdle()
            assertEquals("$tab hides the title", full - 64.dp, barHeight())

            if (tab == "stats") {
                compose.onNodeWithTag("main_app_scaffold").performTouchInput { swipeDown(centerY, centerY + 200.dp.toPx()) }
                compose.waitForIdle()
                assertEquals("$tab shows the title again", full, barHeight())
            }
        }
    }

    @Test
    fun `android only offers tags to the app if one is registered`() {
        val component = ComponentName(compose.activity, NfcScanComponent.ALIAS)
        // Generous: includes the cold start of the app and its database
        fun waitForState(expected: Int) = compose.waitUntil(20_000) {
            compose.activity.packageManager.getComponentEnabledSetting(component) == expected
        }
        // The alias from the manifest exists
        compose.activity.packageManager.getActivityInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
        waitForState(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)

        compose.onNodeWithTag("nav_item_profile").performClick()
        listOf("04:5B" to PackageManager.COMPONENT_ENABLED_STATE_ENABLED, "" to PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            .forEach { (uid, state) ->
                compose.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag("registered_tag_uid_input"))
                compose.onNodeWithTag("registered_tag_uid_input").performTextReplacement(uid)
                compose.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag("save_profile_button"))
                // The message about the previous save may cover the button
                compose.onNodeWithTag("save_profile_button").performSemanticsAction(SemanticsActions.OnClick)
                waitForState(state)
            }
    }
}
