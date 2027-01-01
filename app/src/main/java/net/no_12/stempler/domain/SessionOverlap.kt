package net.no_12.stempler.domain

import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.localDateTime

/** Compares full minutes, so a session may start in the minute the previous one ended. */
fun WorkSession.findOverlap(sessions: List<WorkSession>, now: Long): WorkSession? = sessions
    .filter { it.id != id && startMinute < it.endMinute(now) && it.startMinute < endMinute(now) }
    .minByOrNull { it.startTimeMillis }

private val WorkSession.startMinute: Long get() = startTimeMillis / 60_000L

private fun WorkSession.endMinute(now: Long): Long = (endTimeMillis ?: now) / 60_000L

fun WorkSession.shortenedTo(end: Long): WorkSession = copy(
    endTimeMillis = end,
    pauseDurationSeconds = pauseDurationSeconds.coerceAtMost(((end - startTimeMillis) / 1000L).toInt())
)

fun WorkSession.startsWithin(start: Long, end: Long): Boolean =
    startTimeMillis >= start && startMinute < end / 60_000L && endTimeMillis != null && endTimeMillis > startTimeMillis

/** May leave an entry without any time, so that its notes are not lost. */
fun WorkSession.startingAt(start: Long): WorkSession {
    val end = endTimeMillis?.coerceAtLeast(start)
    return copy(
        date = localDateTime(start).toLocalDate().toString(),
        startTimeMillis = start,
        endTimeMillis = end,
        pauseDurationSeconds = if (end == null) 0 else pauseDurationSeconds.coerceAtMost(((end - start) / 1000L).toInt())
    )
}
