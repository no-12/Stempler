package net.no_12.stempler.domain

import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils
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

fun shortenedMessage(entry: WorkSession, end: Long): String =
    "Eintrag ab ${TimeUtils.formatTime(entry.startTimeMillis)} Uhr endet jetzt um ${TimeUtils.formatTime(end)} Uhr" +
        entry.endTimeMillis?.let { " statt um ${TimeUtils.formatTime(it)} Uhr" }.orEmpty()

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

fun movedMessage(entry: WorkSession, end: Long): String {
    val start = TimeUtils.formatTime(entry.startTimeMillis)
    val entryEnd = entry.endTimeMillis
    return if (entryEnd != null && entryEnd > end) "Eintrag ab $start Uhr beginnt jetzt um ${TimeUtils.formatTime(end)} Uhr"
    else "Eintrag von $start bis ${entryEnd?.let(TimeUtils::formatTime)} Uhr zählt nicht mehr, du warst eingestempelt"
}

fun overlapMessage(other: WorkSession): String {
    val start = "${TimeUtils.formatDate(other.startTimeMillis)}, ${TimeUtils.formatTime(other.startTimeMillis)}"
    val end = other.endTimeMillis?.let { "bis ${TimeUtils.formatTime(it)} Uhr" } ?: "Uhr, läuft noch"
    return "Überschneidet sich mit einem anderen Eintrag ($start $end)"
}
