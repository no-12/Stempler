package net.no_12.stempler

import android.net.Uri
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.screens.BackupViewModel
import net.no_12.stempler.domain.SessionInput
import java.io.File

/** Import in the settings, except for the file dialogs of Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w411dp-h891dp")
class BackupImportTest {

    @get:Rule(order = 0)
    val freshDatabase = FreshDatabaseRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val repository by lazy { (compose.activity.application as StemplerApp).container.repository }
    private val viewModel get() = ViewModelProvider(compose.activity)[BackupViewModel::class.java]

    /** The file dialog of Android has already created the file when the app gets it. */
    private val uri by lazy { Uri.fromFile(File(compose.activity.cacheDir, "stempler.sql").apply { createNewFile() }) }

    private fun waitFor(tag: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForText(text: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun dates() = runBlocking { repository.allSessions.first() }.map { it.date }.sorted()

    private fun add(date: String) = runBlocking {
        val office = repository.getActiveLocations().first { !it.isHome }
        val session: WorkSession = SessionInput(date, "08:00", null, "12:00", "0").toSession(office.id)
        repository.insertManualSession(session)
    }

    private fun export(password: String?) = compose.runOnUiThread {
        viewModel.choosePassword(password)
        viewModel.export(uri)
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp") // otherwise text fields in dialogs never settle in Robolectric
    fun `an encrypted file asks for its password`() {
        add("2026-06-01")
        compose.onNodeWithTag("nav_item_profile").performClick()
        waitFor("profile_screen")
        compose.onNodeWithTag("settings_BACKUP").performClick()
        compose.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag("backup_card"))
        export("ein langes Passwort")
        waitForText("Daten verschlüsselt exportiert")

        compose.runOnUiThread { viewModel.open(uri) }
        waitFor("password")
        compose.onNodeWithTag("password").performTextInput("falsches Passwort")
        compose.onNodeWithTag("confirm_password").performClick()
        waitForText("Passwort falsch oder Datei beschädigt")
        compose.onNodeWithTag("password").performTextInput("ein langes Passwort")
        compose.onNodeWithTag("confirm_password").performClick()
        waitFor("import_summary")
        compose.onNodeWithTag("import_summary").assertTextContains("Arbeitszeiten: 1", substring = true)
    }

    @Test
    fun `data is only replaced after the user confirmed`() {
        add("2026-06-01")
        add("2026-06-02")
        compose.onNodeWithTag("nav_item_profile").performClick()
        waitFor("profile_screen")
        compose.onNodeWithTag("settings_BACKUP").performClick()
        compose.onNodeWithTag("profile_screen").performScrollToNode(hasTestTag("backup_card"))
        // Android ended the app while the file was chosen
        compose.runOnUiThread { viewModel.export(uri) }
        waitForText("Das wurde unterbrochen")
        export(null)
        waitForText("Daten exportiert")
        add("2026-06-03")

        compose.runOnUiThread { viewModel.open(uri) }
        waitFor("import_summary")
        compose.activityRule.scenario.recreate()
        waitFor("import_summary")
        compose.onNodeWithTag("import_summary").assertTextContains("Arbeitszeiten: 2 (01.06.26 bis 02.06.26)", substring = true)
        compose.onAllNodesWithText("Arbeitszeiten: 3", substring = true).fetchSemanticsNodes().single()
        compose.onNodeWithTag("cancel_import").performClick()
        compose.waitForIdle()
        assertEquals(3, dates().size)

        compose.runOnUiThread { viewModel.open(uri) }
        waitFor("confirm_import")
        compose.onNodeWithTag("confirm_import").performClick()
        compose.waitUntil(20_000) { dates() == listOf("2026-06-01", "2026-06-02") }

        File(uri.path!!).writeText("Hallo")
        compose.runOnUiThread { viewModel.open(uri) }
        waitForText("Import nicht möglich: Das ist keine Sicherung von Stempler.")
    }
}
