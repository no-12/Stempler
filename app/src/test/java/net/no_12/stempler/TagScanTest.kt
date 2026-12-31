package net.no_12.stempler

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import net.no_12.stempler.domain.SessionInput
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.TagScanResult
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.data.repository.movedMessages
import net.no_12.stempler.data.repository.shortenedMessages
import net.no_12.stempler.domain.findOverlap
import net.no_12.stempler.util.localDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagScanTest {

    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        WorkDatabase::class.java
    ).build()
    private val repository = WorkRepository(db)

    @After
    fun tearDown() = db.close()

    private suspend fun registerTag() = repository.saveProfile(UserProfile(registeredTagUid = "04:5B"))
    private suspend fun scan(uid: String) = repository.handleTagScan(uid)
    private suspend fun sessions(): List<WorkSession> = repository.allSessions.first()

    @Test
    fun `second scan clocks out even if nothing observes the active session`() = runBlocking {
        registerTag()
        assertTrue(scan("04:5B") is TagScanResult.Started)
        assertTrue(scan("04:5B") is TagScanResult.Stopped)
        assertNotNull(sessions().single().endTimeMillis)
    }

    @Test
    fun `scan during a pause resumes work`() = runBlocking {
        registerTag()
        repository.startWork(locationId("Büro"))
        repository.pauseWork()
        assertEquals(TagScanResult.Resumed, scan("04:5B"))
        val session = sessions().single()
        assertNull(session.currentPauseStartMillis)
        assertNull(session.endTimeMillis)
    }

    @Test
    fun `buttons only change what the database says, not what the screen still shows`() = runBlocking {
        registerTag()
        assertNull(repository.pauseWork())
        assertNull(repository.stopWork())

        repository.startWork(locationId("Büro"))
        assertNull(repository.resumeWork())
        val paused = repository.pauseWork()
        assertNull(repository.pauseWork())
        assertEquals(paused, sessions().single())

        // The forgotten session was ended by a scan, which started a new one
        repository.stopWork()
        repository.insertManualSession(
            WorkSession(date = "2026-01-05", startTimeMillis = System.currentTimeMillis() - 20 * 3_600_000L, locationId = locationId("Büro"))
        )
        scan("04:5B")
        assertNull(repository.endForgottenWork())
        assertEquals(1, sessions().count { it.endTimeMillis == null })
    }

    @Test
    fun `a pause and a scan at the same moment do not overwrite each other`() = runBlocking {
        registerTag()
        repeat(20) {
            repository.startWork(locationId("Büro"))
            val pause = async(Dispatchers.IO) { repository.pauseWork() }
            val scan = async(Dispatchers.IO) { scan("04:5B") }
            val wasPaused = pause.await() != null
            val result = scan.await()
            assertTrue(if (wasPaused) result == TagScanResult.Resumed else result is TagScanResult.Stopped)
            assertNull(sessions().first().currentPauseStartMillis)
            assertEquals(wasPaused, repository.stopWork() != null)
        }
    }

    @Test
    fun `clocking out can be undone, also during a pause`() = runBlocking {
        registerTag()
        repository.startWork(locationId("Büro"))
        val running = sessions().single()
        assertTrue(repository.undoStop((scan("04:5B") as TagScanResult.Stopped).work))
        assertEquals(running, sessions().single())

        val paused = repository.pauseWork()
        val stopped = repository.stopWork()!!
        assertNull(sessions().single().currentPauseStartMillis)
        assertTrue(repository.undoStop(stopped))
        assertEquals(paused, sessions().single())
        // Only once
        assertFalse(repository.undoStop(stopped))

        // Not if it was edited or something else is running
        val again = repository.stopWork()!!
        repository.updateSession(again.after, again.after.copy(notes = "Kunde"))
        assertFalse(repository.undoStop(again))
        val last = repository.startWork(locationId("Büro")).let { repository.stopWork()!! }
        repository.startWork(locationId("Büro"))
        assertFalse(repository.undoStop(last))
        assertEquals(1, sessions().count { it.endTimeMillis == null })
    }

    @Test
    fun `clocking in during a recorded entry ends that entry`() = runBlocking {
        registerTag()
        val now = System.currentTimeMillis()
        suspend fun add(from: Long, to: Long, pause: Int = 0) = repository.insertManualSession(
            WorkSession(
                date = "2026-01-05", startTimeMillis = now + from * 60_000L, endTimeMillis = now + to * 60_000L,
                pauseDurationSeconds = pause * 60, locationId = locationId("Büro")
            )
        )
        val before = add(-60, -30)
        val covering = add(-20, 90, pause = 30)
        val later = add(100, 120)
        val others = sessions().filter { it.id != covering }

        val started = (scan("04:5B") as TagScanResult.Started).work
        assertEquals(listOf(covering), started.shortened.map { it.id })
        val shortened = sessions().single { it.id == covering }
        assertEquals(started.session.startTimeMillis, shortened.endTimeMillis)
        assertEquals(20 * 60, shortened.pauseDurationSeconds)
        assertEquals(setOf(before, later), others.map { it.id }.toSet())
        assertTrue(sessions().containsAll(others))
        assertTrue(started.shortenedMessages().startsWith("\nEintrag ab "))

        repository.stopWork()
        val next = repository.startWork(locationId("Büro"))!!
        assertTrue(next.shortened.isEmpty())
        assertEquals("", next.shortenedMessages())
    }

    @Test
    fun `only the registered tag stamps, regardless of notation`() = runBlocking {
        repository.saveProfile(UserProfile(registeredTagUid = "045b3a"))
        assertEquals(TagScanResult.UnknownTag, scan("AA:BB:CC"))
        assertTrue(sessions().isEmpty())
        assertFalse(repository.isRegisteredTag("AA:BB:CC"))
        assertTrue(repository.isRegisteredTag("04:5B:3A"))
        assertTrue(scan("04:5B:3A") is TagScanResult.Started)
    }

    @Test
    fun `without a registered tag every scan is ignored`() = runBlocking {
        listOf("", " ", ":").forEach {
            repository.saveProfile(UserProfile(registeredTagUid = it))
            assertEquals(TagScanResult.UnknownTag, scan("04:5B"))
        }
        assertTrue(sessions().isEmpty())

        // Also a session that was started by hand keeps running
        repository.startWork(locationId("Büro"))
        assertEquals(TagScanResult.UnknownTag, scan("04:5B"))
        assertNull(sessions().single().endTimeMillis)
    }

    private suspend fun location(name: String) = repository.getActiveLocations().single { it.name == name }
    private suspend fun locationId(name: String) = location(name).id
    private suspend fun assignTag(name: String, uid: String) = repository.saveLocation(location(name).copy(tagUid = uid))
    private suspend fun tags() = repository.getActiveLocations().associate { it.name to it.tagUid }

    @Test
    fun `tag of a location decides the workplace instead of the position`() = runBlocking {
        assignTag("Zuhause", "AA:BB")
        val started = scan("aabb") as TagScanResult.Started
        assertEquals("Zuhause", started.location?.name)
        assertEquals(locationId("Zuhause"), started.work.session.locationId)
        assertNull(started.work.session.transportation)

        // Without a tag in the profile other tags are unknown
        assertEquals(TagScanResult.UnknownTag, scan("04:5B"))

        // The tag of another location clocks out as well and keeps the workplace
        assignTag("Büro", "CC:DD")
        assertTrue(scan("CC:DD") is TagScanResult.Stopped)
        assertEquals(locationId("Zuhause"), sessions().single().locationId)
    }

    @Test
    fun `tag without a fixed place keeps working next to location tags`() = runBlocking {
        registerTag()
        assignTag("Zuhause", "AA:BB")
        val started = scan("04:5B") as TagScanResult.Started
        assertNull(started.location)
        assertNull(started.work.session.locationId)
    }

    @Test
    fun `a tag belongs to one location only`() = runBlocking {
        assignTag("Zuhause", "AA:BB")
        assignTag("Büro", "aabb")
        assertEquals(mapOf("Zuhause" to "", "Büro" to "aabb"), tags())
        assertTrue(repository.hasRegisteredTag.first())
        assignTag("Büro", "")
        assertFalse(repository.hasRegisteredTag.first())
        assertEquals(TagScanResult.UnknownTag, scan("AA:BB"))
    }

    @Test
    fun `work cannot be started twice`() = runBlocking {
        assertNotNull(repository.startWork(locationId("Büro")))
        assertNull(repository.startWork(locationId("Zuhause")))
        assertEquals(1, sessions().size)
    }

    @Test
    fun `the location is added once it is known, also after clocking out`() = runBlocking {
        registerTag()
        repeat(2) { scan("04:5B") }
        val ended = sessions().single()
        assertEquals(null to null, ended.locationId to ended.homeId)
        val expected = ended.copy(locationId = locationId("Büro"), homeId = locationId("Zuhause"), transportation = Transport.CAR)
        assertEquals(expected, repository.assignLocation(ended.id, location("Büro"), Transport.CAR))
        assertEquals(expected, sessions().single())
        // Now it has one
        assertNull(repository.assignLocation(ended.id, location("Zuhause"), null))
        assertEquals(expected, sessions().single())
    }

    @Test
    fun `home has no transport and a missing location or session is ignored`() = runBlocking {
        registerTag()
        scan("04:5B")
        val session = sessions().single()
        val office = location("Büro")
        repository.deleteLocation(office)
        assertNull(repository.assignLocation(session.id, office, Transport.CAR))
        assertNull(repository.assignLocation(99, location("Zuhause"), null))
        assertEquals(session, sessions().single())
        repository.assignLocation(session.id, location("Zuhause"), Transport.CAR)
        assertEquals(session.copy(locationId = locationId("Zuhause")), sessions().single())
    }

    @Test
    fun `what is edited while the location is determined and the location do not overwrite each other`() = runBlocking {
        registerTag()
        scan("04:5B")
        val shown = sessions().single()
        repository.assignLocation(shown.id, location("Büro"), Transport.CAR)
        repository.updateSession(shown, shown.copy(notes = "Kunde", homeId = locationId("Zuhause")))
        val both = sessions().single()
        assertEquals(listOf(locationId("Büro"), Transport.CAR, "Kunde"), listOf(both.locationId, both.transportation, both.notes))

        // The choice of the user wins, no matter which one is first
        repository.updateSession(shown, shown.copy(locationId = locationId("Zuhause")))
        assertEquals(locationId("Zuhause"), sessions().single().locationId)
    }

    @Test
    fun `saving an edited entry does not undo clocking out meanwhile`() = runBlocking {
        registerTag()
        scan("04:5B")
        val shown = sessions().single()
        assertTrue(scan("04:5B") is TagScanResult.Stopped)
        val end = sessions().single().endTimeMillis

        repository.updateSession(shown, shown.copy(notes = "Kunde"))
        assertNotNull(end)
        assertEquals(end, sessions().single().endTimeMillis)
        assertEquals("Kunde", sessions().single().notes)

        // What was changed counts, also an earlier end
        repository.updateSession(shown, shown.copy(endTimeMillis = end!! - 1))
        assertEquals(end - 1, sessions().single().endTimeMillis)
    }

    @Test
    fun `saving an entry that was deleted meanwhile does nothing`() = runBlocking {
        val session = repository.startWork(locationId("Büro"))!!.session
        repository.deleteSession(session.id)
        repository.updateSession(session, session.copy(notes = "Kunde"))
        assertTrue(sessions().isEmpty())
    }

    private val hour = 3_600_000L

    /** Clocked in [hours] ago. */
    private suspend fun workSince(hours: Long, change: (WorkSession) -> WorkSession = { it }): WorkSession {
        val now = System.currentTimeMillis()
        val session = change(
            WorkSession(date = "2026-06-01", startTimeMillis = now - hours * hour, pauseDurationSeconds = 30 * 60, locationId = locationId("Büro"))
        )
        repository.insertManualSession(session)
        return sessions().single()
    }

    @Test
    fun `scan after a forgotten clock-out starts a new session`() = runBlocking {
        registerTag()
        repository.savePeriod(WorkPeriod(id = 1, dailyTargetHours = 7.5))
        val old = workSince(hours = 24)
        val started = scan("04:5B") as TagScanResult.Started

        val ended = old.copy(endTimeMillis = old.startTimeMillis + 8 * hour, isEndEstimated = true)
        assertEquals(ended, started.forgotten)
        assertEquals(setOf(ended, started.work.session), sessions().toSet())

        // The new one ends as usual
        assertTrue(scan("04:5B") is TagScanResult.Stopped)
        assertTrue(sessions().none { it.endTimeMillis == null })

        // Confirming the end removes the mark
        repository.updateSession(ended, ended.copy(isEndEstimated = false))
        assertEquals(ended.copy(isEndEstimated = false), sessions().single { it.id == ended.id })
    }

    @Test
    fun `a forgotten pause is the end of work`() = runBlocking {
        registerTag()
        val old = workSince(hours = 20) { it.copy(currentPauseStartMillis = it.startTimeMillis + 5 * hour) }
        val forgotten = (scan("04:5B") as TagScanResult.Started).forgotten!!
        assertEquals(old.startTimeMillis + 5 * hour, forgotten.endTimeMillis)
        assertEquals(30 * 60, forgotten.pauseDurationSeconds)
        assertNull(forgotten.currentPauseStartMillis)
    }

    @Test
    fun `a long shift still ends with a scan`() = runBlocking {
        registerTag()
        workSince(hours = 15)
        assertTrue(scan("04:5B") is TagScanResult.Stopped)
        assertFalse(sessions().single().isEndEstimated)
    }

    private val now = System.currentTimeMillis()

    /** An entry from and to so many minutes from now. */
    private suspend fun add(from: Long, to: Long?): WorkSession {
        val id = repository.insertManualSession(
            WorkSession(
                date = localDateTime(now + from * 60_000L).toLocalDate().toString(), startTimeMillis = now + from * 60_000L,
                endTimeMillis = to?.let { now + it * 60_000L }, pauseDurationSeconds = 30 * 60, notes = "n$from", locationId = locationId("Büro")
            )
        )
        return sessions().single { it.id == id }
    }

    @Test
    fun `entries recorded for later do not count twice after clocking out`() = runBlocking {
        registerTag()
        val before = add(-600, -500)
        val within = add(-300, -200)
        val beyond = add(-100, 60)
        val later = add(100, 200)
        add(-480, null)
        val all = sessions()

        val stopped = (scan("04:5B") as TagScanResult.Stopped).work
        val end = stopped.end
        assertEquals(listOf(within, beyond), stopped.moved)
        fun stored(session: WorkSession) = runBlocking { sessions() }.single { it.id == session.id }
        assertEquals(listOf(before, later), listOf(before, later).map(::stored))
        // Nothing is left of it, but it is not deleted
        assertEquals(listOf(end, end, 0, "n-300"), stored(within).let { listOf(it.startTimeMillis, it.endTimeMillis, it.pauseDurationSeconds, it.notes) })
        assertEquals(end to beyond.endTimeMillis, stored(beyond).let { it.startTimeMillis to it.endTimeMillis })
        assertTrue(sessions().all { it.findOverlap(sessions(), end) == null })
        val messages = stopped.movedMessages().lines()
        assertTrue("$messages", messages[1].endsWith("zählt nicht mehr, du warst eingestempelt") && " beginnt jetzt um " in messages[2])

        assertTrue(repository.undoStop(stopped))
        assertEquals(all.toSet(), sessions().toSet())
    }

    @Test
    fun `clocking out cannot be undone if a moved entry was changed`() = runBlocking {
        val moved = add(-100, 60)
        add(-480, null)
        val stopped = repository.stopWork()!!
        repository.deleteSession(moved.id)
        assertFalse(repository.undoStop(stopped))
    }

    @Test
    fun `a forgotten session ends before the next entry and never changes it`() = runBlocking {
        val hours = 60L
        val next = add(-28 * hours, -20 * hours)
        val forgotten = add(-30 * hours, null)
        val ended = repository.endForgottenWork()!!
        assertEquals(next.startTimeMillis, ended.endTimeMillis)
        assertTrue(ended.isEndEstimated)

        // Also if the user clocks out instead
        repository.deleteSession(forgotten.id)
        add(-30 * hours, null)
        val stopped = repository.stopWork()!!
        assertTrue(stopped.moved.isEmpty())
        assertEquals(next.startTimeMillis, stopped.after.endTimeMillis)
        assertTrue(next in sessions())
    }

    @Test
    fun `clocking out much too late only estimates the end and can be undone`() = runBlocking {
        repository.savePeriod(WorkPeriod(id = 1, dailyTargetHours = 7.5))
        registerTag()
        val old = workSince(hours = 23)
        val stopped = repository.stopWork()!!
        assertEquals(old.copy(endTimeMillis = old.startTimeMillis + 8 * hour, isEndEstimated = true), sessions().single())
        assertEquals(sessions().single(), stopped.after)
        assertTrue(repository.undoStop(stopped))
        assertEquals(old, sessions().single())
    }

    @Test
    fun `clocking out can be undone if the location was found only afterwards`() = runBlocking {
        registerTag()
        val started = repository.startWork(null)!!.session
        val stopped = repository.stopWork()!!
        repository.assignLocation(started.id, location("Büro"), Transport.CAR)
        val located = sessions().single()
        assertEquals(locationId("Büro"), located.locationId)
        assertTrue(repository.undoStop(stopped))
        // Running again and the location is kept
        assertEquals(located.copy(endTimeMillis = null), sessions().single())
    }
}
