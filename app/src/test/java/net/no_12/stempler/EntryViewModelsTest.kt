package net.no_12.stempler

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.ui.Message
import net.no_12.stempler.ui.Notifier
import net.no_12.stempler.ui.components.EntrySelection
import net.no_12.stempler.ui.screens.EntryEditViewModel
import net.no_12.stempler.ui.screens.HistoryViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EntryViewModelsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkDatabase::class.java).build()
    private val repository = testRepository(db)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val notifier = Notifier(context)
    private val history = HistoryViewModel(repository, notifier)
    private val edit = EntryEditViewModel(repository, notifier)
    private val messages = mutableListOf<Message>()

    @Before
    fun setUp() {
        runBlocking { repository.ensureDefaultLocationsAndProfile() }
        scope.launch { notifier.messages.collect { messages += it } }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun sessions() = runBlocking { repository.allSessions.first() }
    private fun absences() = runBlocking { repository.allAbsences.first() }

    private fun messageOf(action: () -> Unit): Message {
        messages.clear()
        action()
        waitUntil { messages.isNotEmpty() }
        return messages.single()
    }

    @Test
    fun `a session is added, changed and deleted with a way back`() {
        val new = WorkSession(date = "2026-06-01", startTimeMillis = 0, endTimeMillis = 3_600_000)
        assertEquals("Arbeitszeit manuell nachgetragen", messageOf { history.addSession(new) }.text)
        val session = sessions().single()
        assertEquals("Eintrag aktualisiert", messageOf { edit.actions.onUpdateSession(session, session.copy(notes = "Kunde")) }.text)
        assertEquals("Kunde", sessions().single().notes)
        val moved = session.copy(date = "2026-06-02", startTimeMillis = 7_200_000, endTimeMillis = 10_800_000)
        messageOf { edit.actions.onUpdateSession(session, moved) }
        assertEquals(moved.copy(notes = "Kunde"), sessions().single())

        val deleted = messageOf { edit.actions.onDeleteSession(session.id) }
        assertEquals("Eintrag gelöscht", deleted.text)
        assertTrue(sessions().isEmpty())
        assertTrue(runBlocking { deleted.undo!!() })
        assertEquals("Kunde", sessions().single().notes)
    }

    @Test
    fun `adding absences tells how many days were free for them`() {
        // Friday to Tuesday
        val input = AbsenceInput("2026-06-05", "2026-06-09", AbsenceType.URLAUB, isHalfDay = false, notes = "")
        assertEquals("Urlaub für 3 Tage eingetragen", messageOf { history.addAbsences(input) }.text)
        assertEquals("Urlaub für 1 Tag eingetragen", messageOf { history.addAbsences(input.copy(to = "2026-06-10")) }.text)
        assertEquals("Nichts eingetragen: Dort ist frei oder schon Urlaub eingetragen", messageOf { history.addAbsences(input) }.text)

        val absence = absences().first()
        assertEquals("Abwesenheit aktualisiert", messageOf { edit.actions.onUpdateAbsence(absence.copy(notes = "Meer")) }.text)
        assertEquals("Meer", absences().first().notes)
        assertEquals("Abwesenheit gelöscht", messageOf { edit.actions.onDeleteAbsence(absence.id) }.text)
        assertEquals(3, absences().size)
        val rest = EntrySelection(absenceIds = absences().map { it.id }.toSet())
        assertEquals("Gelöscht: 3 Abwesenheiten", messageOf { edit.deleteEntries(rest) }.text)
        assertTrue(absences().isEmpty())
    }
}
