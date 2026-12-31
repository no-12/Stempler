package net.no_12.stempler.domain

import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils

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
    pauseDurationMinutes = pauseDurationMinutes.coerceAtMost(((end - startTimeMillis) / 60_000L).toInt())
)

/** Tells the user that clocking in at [end] cut off the entry, which would have covered the same time. */
fun shortenedMessage(entry: WorkSession, end: Long): String =
    "Eintrag ab ${TimeUtils.formatTime(entry.startTimeMillis)} Uhr endet jetzt um ${TimeUtils.formatTime(end)} Uhr" +
        entry.endTimeMillis?.let { " statt um ${TimeUtils.formatTime(it)} Uhr" }.orEmpty()

/** Explains to the user with which session the entered one collides. */
fun overlapMessage(other: WorkSession): String {
    val start = "${TimeUtils.formatDate(other.startTimeMillis)}, ${TimeUtils.formatTime(other.startTimeMillis)}"
    val end = other.endTimeMillis?.let { "bis ${TimeUtils.formatTime(it)} Uhr" } ?: "Uhr, läuft noch"
    return "Überschneidet sich mit einem anderen Eintrag ($start $end)"
}
