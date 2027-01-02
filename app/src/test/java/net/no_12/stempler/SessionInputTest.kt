package net.no_12.stempler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.SessionError
import net.no_12.stempler.domain.SessionInput
import net.no_12.stempler.domain.netMinutes

class SessionInputTest {

    private val day = SessionInput("2026-06-01", "08:00", null, "16:30", "30")

    private fun netMinutes(session: WorkSession) = session.netMinutes(now = 0)

    @Test
    fun `valid input becomes a session`() {
        assertNull(day.validate())
        assertEquals("2026-06-01", day.toSession(locationId = 1).date)
        assertEquals(480, netMinutes(day.toSession(locationId = 1)))
        assertEquals(day.toSession(locationId = 1), day.copy(endDate = "2026-06-01").toSession(locationId = 1))
        assertEquals(day, SessionInput.from(day.toSession(locationId = 1)))
        assertNull(SessionInput.from(day.toSession(locationId = 1).copy(endTimeMillis = null)).endDate)
    }

    @Test
    fun `night shift ends on the next day`() {
        val sameDay = day.copy(startTime = "22:00", endTime = "06:00")
        assertNotNull(sameDay.validate())
        val nextDay = sameDay.copy(endDate = "2026-06-02")
        assertNull(nextDay.validate())
        assertEquals(450, netMinutes(nextDay.toSession(locationId = 1)))
    }

    @Test
    fun `editing something else keeps a session over several days unchanged`() {
        val session = day.copy(endDate = "2026-06-02").toSession(locationId = 1).let {
            it.copy(id = 7, startTimeMillis = it.startTimeMillis + 42_000)
        }
        assertEquals(session, SessionInput.from(session).applyTo(session))
    }

    @Test
    fun `a session keeps its times to the second on another day`() {
        val session = day.copy(startTime = "22:00", endDate = "2026-06-02", endTime = "06:00").toSession(locationId = 1)
            .let { it.copy(startTimeMillis = it.startTimeMillis + 42_000, isEndEstimated = true) }
        val moved = SessionInput.from(session).withDate("2026-05-31")
        assertEquals("2026-06-01", moved.endDate)
        assertEquals(
            session.copy(
                date = "2026-05-31",
                startTimeMillis = session.startTimeMillis - 86_400_000L,
                endTimeMillis = session.endTimeMillis!! - 86_400_000L
            ),
            moved.applyTo(session)
        )
        assertEquals("2026-06-03", SessionInput.from(day.toSession(1)).withDate("2026-06-03").applyTo(day.toSession(1)).let(SessionInput::from).date)
    }

    @Test
    fun `the local time stays when a session moves across the clock change`() {
        val session = day.copy(date = "2026-03-27").toSession(locationId = 1)
        val moved = SessionInput.from(session).withDate("2026-03-30").applyTo(session)
        assertEquals(day.copy(date = "2026-03-30"), SessionInput.from(moved))
    }

    @Test
    fun `a running session cannot move to the future, but keeps its pause in the past`() {
        val session = day.toSession(locationId = 1).let {
            it.copy(endTimeMillis = null, currentPauseStartMillis = it.startTimeMillis + 3_600_000L)
        }
        val input = SessionInput.from(session)
        assertEquals(SessionError.START_IN_FUTURE, input.withDate("2026-06-02").validate(input, session.startTimeMillis + 7_200_000L))
        val moved = input.withDate("2026-05-31").applyTo(session)
        assertEquals("2026-05-31" to session.currentPauseStartMillis, moved.date to moved.currentPauseStartMillis)
        assertNull(moved.endTimeMillis)
    }

    @Test
    fun `invalid pauses are rejected`() {
        listOf("-60", "abc", "1,5", "600").forEach { assertNotNull(it, day.copy(pauseMinutes = it).validate()) }
        assertNull(day.copy(pauseMinutes = "").validate())
    }

    @Test
    fun `a running session cannot start in the future or pause longer than it lasts`() {
        val running = day.copy(startTime = "09:00", endTime = null, pauseMinutes = "0")
        val now = running.copy(startTime = "09:10").toSession(1).startTimeMillis
        assertNull(running.validate(running, now))
        assertNull(running.copy(startTime = "09:10").validate(running, now))
        assertNotNull(running.copy(startTime = "19:00").validate(running, now))
        assertNull(running.copy(pauseMinutes = "10").validate(running, now))
        assertNotNull(running.copy(pauseMinutes = "11").validate(running, now))
        val future = running.copy(startTime = "19:00")
        assertNull(future.validate(future, now))
    }

    @Test
    fun `setting an end during a pause also ends the pause`() {
        val start = day.toSession(locationId = 1)
        val paused = start.copy(endTimeMillis = null, currentPauseStartMillis = start.startTimeMillis + 4 * 3_600_000L)
        val ended = SessionInput.from(paused).copy(endTime = "13:00").applyTo(paused)
        assertNull(ended.currentPauseStartMillis)
        assertEquals(90 * 60, ended.pauseDurationSeconds)
        assertEquals(210, netMinutes(ended))
    }

    @Test
    fun `already stored sessions with an open pause no longer shrink`() {
        val start = day.toSession(locationId = 1)
        val broken = start.copy(currentPauseStartMillis = start.endTimeMillis!! - 3_600_000L)
        assertEquals(420, netMinutes(broken))
    }

    @Test
    fun `entry within one minute can be edited as long as its times stay the same`() {
        val start = day.toSession(locationId = 1).startTimeMillis
        val session = day.toSession(locationId = 1)
            .copy(startTimeMillis = start + 5_000, endTimeMillis = start + 50_000, pauseDurationSeconds = 0)
        val stored = SessionInput.from(session)
        assertNull(stored.validate(stored))
        assertEquals(session, stored.applyTo(session))
        assertNull(stored.withDate("2026-06-02").validate(stored))
        assertNotNull(stored.copy(pauseMinutes = "1").validate(stored))
        assertNotNull(stored.copy(startTime = "08:01").validate(stored))
        assertNotNull(stored.validate())
    }

    @Test
    fun `running pause is added to the completed ones to the second`() {
        val session = day.toSession(locationId = 1).let {
            it.copy(endTimeMillis = null, currentPauseStartMillis = it.startTimeMillis + 3_600_000L)
        }
        val now = session.currentPauseStartMillis!! + 119_000
        assertEquals(119_000L, session.openPauseMillis(now))
        assertEquals(30 * 60 + 119, session.pauseSeconds(now))
        assertEquals(30 * 60, session.pauseSeconds(session.startTimeMillis))
        val ended = session.withPauseEnded(now)
        assertEquals(30 * 60 + 119, ended.pauseDurationSeconds)
        assertNull(ended.currentPauseStartMillis)
        assertEquals(ended, ended.withPauseEnded(now + 3_600_000L))
    }

    @Test
    fun `an estimated end is only confirmed by changing it`() {
        val session = SessionInput("2026-06-01", "08:00", null, "16:00", "0").toSession(null).copy(isEndEstimated = true)
        val input = SessionInput.from(session)
        assertEquals(true, input.copy(pauseMinutes = "30").applyTo(session.copy(locationId = 2)).isEndEstimated)
        assertEquals(false, input.copy(endTime = "17:00").applyTo(session).isEndEstimated)
    }

    @Test
    fun `many short pauses are deducted completely`() {
        var session = day.toSession(locationId = 1).copy(pauseDurationSeconds = 0)
        repeat(6) {
            val pause = session.startTimeMillis + (it + 1) * 3_600_000L
            session = session.copy(currentPauseStartMillis = pause).withPauseEnded(pause + 290_000)
        }
        assertEquals(29 * 60, session.pauseDurationSeconds)
        assertEquals(510 - 29, netMinutes(session))
    }

    @Test
    fun `an untouched pause keeps its seconds`() {
        val session = day.toSession(locationId = 1).copy(pauseDurationSeconds = 290)
        val input = SessionInput.from(session)
        assertEquals("4", input.pauseMinutes)
        assertEquals(290, input.copy(endTime = "17:00").applyTo(session).pauseDurationSeconds)
        assertEquals(300, input.copy(pauseMinutes = "5").applyTo(session).pauseDurationSeconds)
    }
}
