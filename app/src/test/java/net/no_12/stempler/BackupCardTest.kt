package net.no_12.stempler

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import net.no_12.stempler.data.backup.AutoBackupFailure
import net.no_12.stempler.data.backup.AutoBackupState
import net.no_12.stempler.data.backup.BackupCopy
import net.no_12.stempler.ui.components.AutoBackupActions
import net.no_12.stempler.ui.components.BackupCard
import net.no_12.stempler.ui.screens.BackupUiState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w320dp-h470dp") // text fields in dialogs never settle otherwise
class BackupCardTest {

    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(BackupUiState())
    private val calls = mutableListOf<String>()

    @Before
    fun setUp() = compose.setContent {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            BackupCard(
                state, onExport = { calls += "export $it" }, onImport = {}, onPassword = {}, onConfirmImport = {}, onCancelImport = {},
                AutoBackupActions(
                    onEnable = { calls += "enable $it" }, onDisable = { calls += "disable" }, onRun = { calls += "run" },
                    onChangeFolder = { calls += "folder" }, onChangePassword = { calls += "password $it" }, onChangeMaxCopies = { calls += "keep $it" }
                )
            )
        }
    }

    private fun clickInCard(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()
    private fun click(tag: String) = compose.onNodeWithTag(tag).performClick()

    @Test
    fun `an export has a password only on request`() {
        clickInCard("export_button")
        click("confirm_password_choice")
        clickInCard("export_button")
        click("use_password")
        compose.onNodeWithTag("confirm_password_choice").assertIsNotEnabled()
        compose.onNodeWithTag("new_password").performScrollTo().performTextInput("zu kurz")
        compose.onNodeWithTag("repeat_password").performScrollTo().performTextInput("zu kurz")
        compose.onNodeWithTag("confirm_password_choice").assertIsNotEnabled()
        compose.onNodeWithTag("new_password").performScrollTo().performTextInput(", jetzt nicht")
        compose.onNodeWithTag("confirm_password_choice").assertIsNotEnabled()
        compose.onNodeWithTag("repeat_password").performScrollTo().performTextInput(", jetzt nicht")
        compose.onNodeWithTag("confirm_password_choice").assertIsEnabled()
        click("confirm_password_choice")
        assertEquals("export null", calls.first())
        assertEquals("zu kurz, jetzt nicht".toSet(), calls.last().removePrefix("export ").toSet())
    }

    @Test
    fun `the automatic backup is switched on and off`() {
        clickInCard("auto_backup_switch")
        click("confirm_password_choice")
        assertEquals(listOf("enable null"), calls)

        state = BackupUiState(
            autoBackup = AutoBackupState(
                isEnabled = true, folder = "content://a/tree/primary%3ADokumente%2FStempler", failure = AutoBackupFailure.FOLDER_UNREACHABLE
            )
        )
        compose.onNodeWithTag("auto_backup_status").assertTextContains("Zuletzt gesichert: noch nie", substring = true)
        compose.onNodeWithTag("auto_backup_status").assertTextContains("Ordner: Dokumente/Stempler", substring = true)
        compose.onNodeWithTag("auto_backup_failure").assertTextContains("Der Ordner ist nicht erreichbar.", substring = true)
        clickInCard("back_up_now")
        clickInCard("change_backup_folder")
        clickInCard("change_backup_password")
        click("confirm_password_choice")
        clickInCard("auto_backup_switch")
        assertEquals(listOf("enable null", "run", "folder", "password null", "disable"), calls)
    }

    @Test
    fun `the number of copies is checked and deleting is announced`() {
        val copies = List(7) { BackupCopy("$it", "2026-06-0${7 - it}") }
        state = BackupUiState(autoBackup = AutoBackupState(isEnabled = true, copies = copies))
        clickInCard("change_max_copies")
        fun enter(text: String) = compose.onNodeWithTag("max_copies_input").performTextReplacement(text)
        for (invalid in listOf("", "0", "366", "x")) {
            enter(invalid)
            compose.onNodeWithTag("confirm_max_copies").assertIsNotEnabled()
        }
        enter("30")
        compose.onNodeWithTag("deleted_copies").assertDoesNotExist()
        enter("5")
        compose.onNodeWithTag("deleted_copies").assertTextContains("2", substring = true)
        click("confirm_max_copies")
        assertEquals(listOf("keep 5"), calls)
    }
}
