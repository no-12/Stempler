package net.no_12.stempler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.findOverlap

class SessionOverlapTest {

    private val minute = 60_000L

    private fun session(id: Long, start: Long, end: Long?) =
        WorkSession(id, "2026-06-01", start * minute, end?.times(minute), locationId = 1)

    private fun overlap(session: WorkSession, vararg others: WorkSession) =
        session.findOverlap(others.toList(), now = 1000 * minute)?.id

    @Test
    fun `sessions may follow each other but not cover the same time`() {
        val other = session(1, 100, 200)
        assertNull(overlap(session(0, 50, 100), other))
        assertNull(overlap(session(0, 200, 300), other))
        listOf(50L to 101L, 199L to 300L, 120L to 130L, 50L to 300L, 100L to 200L).forEach { (start, end) ->
            assertEquals("$start-$end", 1L, overlap(session(0, start, end), other))
        }
        assertEquals("the earliest one", 1L, overlap(session(0, 50, 500), session(2, 300, 400), other))
    }

    @Test
    fun `seconds do not matter because only minutes are displayed`() {
        val stamped = session(1, 100, 200).let { it.copy(endTimeMillis = it.endTimeMillis!! + 42_000) }
        assertNull(overlap(session(0, 200, 300), stamped))
    }

    @Test
    fun `a session does not overlap itself and a running one lasts until now`() {
        assertNull(overlap(session(1, 100, 250), session(1, 100, 200)))
        val running = session(1, 900, null)
        assertEquals(1L, overlap(session(0, 950, 960), running))
        assertNull(overlap(session(0, 1000, 1100), running))
        assertEquals(2L, overlap(running, session(2, 950, 960)))
    }
}
