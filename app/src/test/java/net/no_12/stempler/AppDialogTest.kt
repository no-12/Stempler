package net.no_12.stempler

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.ui.components.AppDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w360dp-h400dp")
class AppDialogTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `buttons stay visible while the content scrolls`() {
        compose.setContent {
            AppDialog("Titel", onDismiss = {}, confirmText = "OK") {
                Spacer(Modifier.height(2000.dp))
                Text("Ende")
            }
        }
        fun assertButtons() = listOf("confirm_dialog", "dismiss_dialog").forEach { compose.onNodeWithTag(it).assertIsDisplayed() }
        assertButtons()
        compose.onNodeWithText("Ende").assertIsNotDisplayed()
        compose.onNodeWithText("Ende").performScrollTo().assertIsDisplayed()
        assertButtons()
    }

    /** Other dialogs could cut off or hide their buttons. */
    @Test
    fun `all dialogs use the shared ones`() =
        assertOnlyUsedIn("(Basic)?(AlertDialog|Dialog|DatePickerDialog|TimePickerDialog|ModalBottomSheet)", "AppDialog.kt")

    /** Only the stamp card of the time tracking screen is meant to stand out. */
    @Test
    fun `all cards use the shared one`() = assertOnlyUsedIn("(Elevated|Outlined)?Card", "AppElements.kt", "TimeTrackingScreen.kt")

    private fun assertOnlyUsedIn(composable: String, vararg files: String) {
        val sources = File("src/main/java").walk().filter { it.extension == "kt" }.toList()
        val usage = Regex("""\b$composable\(""")
        assertEquals(files.toList(), sources.filter { usage.containsMatchIn(it.readText()) }.map { it.name }.sorted())
    }
}
