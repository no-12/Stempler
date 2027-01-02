package net.no_12.stempler

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import android.content.Intent
import android.nfc.NfcAdapter
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w411dp-h891dp")
class NfcStartTest {

    @get:Rule(order = 0)
    val freshDatabase = FreshDatabaseRule()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<StemplerApp>()
    private lateinit var repository: WorkRepository

    @Before
    fun registerTag() = runBlocking {
        repository = app.container.repository
        repository.updateProfile { it.copy(registeredTagUid = "04:5B") }
    }

    private fun startByTag() = ActivityScenario.launch<MainActivity>(
        Intent(app, MainActivity::class.java)
            .setAction(NfcAdapter.ACTION_TAG_DISCOVERED)
            .putExtra(NfcAdapter.EXTRA_ID, byteArrayOf(0x04, 0x5B))
    )

    private fun waitForText(text: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `the message about clocking in is shown`() {
        startByTag().use { waitForText("Eingestempelt, Arbeitsort unbekannt: Standort nicht freigegeben") }
    }

    @Test
    fun `a forgotten clock-out is reported and can be confirmed`() {
        val start = System.currentTimeMillis() - 24 * 3_600_000L
        runBlocking {
            val office = repository.getActiveLocations().single { !it.isHome }
            repository.insertManualSession(WorkSession(date = "2026-06-01", startTimeMillis = start, locationId = office.id))
        }
        startByTag().use {
            waitForText("Bitte das Ende vom 01.06.26 prüfen")
            // The message can be faster than the list
            compose.waitUntil(20_000) {
                runCatching {
                    compose.onNodeWithTag("time_tracking_screen").performScrollToNode(hasTestTag("estimated_end_card_1"))
                }.isSuccess
            }
            compose.onNodeWithText("Geschätztes Ende", substring = true).assertExists()
            compose.onNodeWithTag("confirm_estimated_end_1").performScrollTo().performClick()
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("estimated_end_card_1").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("time_tracking_screen").performScrollToIndex(0)
            waitForText("Arbeit läuft: Arbeitsort unbekannt")
        }
    }
}
