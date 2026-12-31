package net.no_12.stempler.domain

import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.localDateTime

/**
 * The earliest of [sessions] that covers some of the same time, which would then count twice.
 * Compares full minutes as they are displayed, so that a session may start in the minute in which
 * the previous one ended. A running session counts up to [now].
 */
fun WorkSession.findOverlap(sessions: List<WorkSession>, now: Long): WorkSession? = sessions
    .filter { it.id != id && startMinute < it.endMinute(now) && it.startMinute < endMinute(now) }
    .minByOrNull { it.startTimeMillis }

private val WorkSession.startMinute: Long get() = startTimeMillis / 60_000L

private fun WorkSession.endMinute(now: Long): Long = (endTimeMillis ?: now) / 60_000L

/** Ends the session earlier. Its pause cannot be longer than what is left. */
fun WorkSession.shortenedTo(end: Long): WorkSession = copy(
    endTimeMillis = end,
    pauseDurationSeconds = pauseDurationSeconds.coerceAtMost(((end - startTimeMillis) / 1000L).toInt())
)

/** Tells the user that clocking in at [end] cut off the entry, which would have covered the same time. */
fun shortenedMessage(entry: WorkSession, end: Long): String =
    "Eintrag ab ${TimeUtils.formatTime(entry.startTimeMillis)} Uhr endet jetzt um ${TimeUtils.formatTime(end)} Uhr" +
        entry.endTimeMillis?.let { " statt um ${TimeUtils.formatTime(it)} Uhr" }.orEmpty()

/** Whether some of the time after [start] is also covered by the session that is clocked out at [end]. */
fun WorkSession.startsWithin(start: Long, end: Long): Boolean =
    startTimeMillis >= start && startMinute < end / 60_000L && endTimeMillis != null && endTimeMillis > startTimeMillis

/**
 * Leaves only what comes after [start]. If that is nothing, the entry stays without any time, so that its
 * notes are not lost.
 */
fun WorkSession.startingAt(start: Long): WorkSession {
    val end = endTimeMillis?.coerceAtLeast(start)
    return copy(
        date = localDateTime(start).toLocalDate().toString(),
        startTimeMillis = start,
        endTimeMillis = end,
        pauseDurationSeconds = if (end == null) 0 else pauseDurationSeconds.coerceAtMost(((end - start) / 1000L).toInt())
    )
}

/** Tells the user that the [entry] would have covered time before clocking out at [end]. */
fun movedMessage(entry: WorkSession, end: Long): String {
    val start = TimeUtils.formatTime(entry.startTimeMillis)
    val entryEnd = entry.endTimeMillis
    return if (entryEnd != null && entryEnd > end) "Eintrag ab $start Uhr beginnt jetzt um ${TimeUtils.formatTime(end)} Uhr"
    else "Eintrag von $start bis ${entryEnd?.let(TimeUtils::formatTime)} Uhr zählt nicht mehr, du warst eingestempelt"
}

/** Explains to the user with which session the entered one collides. */
fun overlapMessage(other: WorkSession): String {
    val start = "${TimeUtils.formatDate(other.startTimeMillis)}, ${TimeUtils.formatTime(other.startTimeMillis)}"
    val end = other.endTimeMillis?.let { "bis ${TimeUtils.formatTime(it)} Uhr" } ?: "Uhr, läuft noch"
    return "Überschneidet sich mit einem anderen Eintrag ($start $end)"
}
