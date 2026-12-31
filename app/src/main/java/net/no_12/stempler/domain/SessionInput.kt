package net.no_12.stempler.domain

import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.localDateTime
import net.no_12.stempler.util.toMillis
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalTime

/**
 * What the user entered for a session. Dates ("yyyy-MM-dd") and times ("HH:mm") come from pickers
 * and are well-formed; [endTime] is null while the session is still running, [endDate] is null if
 * the session ends on the day it started.
 */
data class SessionInput(
    val date: String,
    val startTime: String,
    val endDate: String?,
    val endTime: String?,
    val pauseMinutes: String
) : Serializable {
    /**
     * Returns a user-facing message, or null if the input is valid.
     *
     * @param stored the input before editing. Its times are accepted even if they lie within the same minute.
     * @param now up to which a running session counts
     */
    fun validate(stored: SessionInput? = null, now: Long = System.currentTimeMillis()): String? {
        val pause = parsePause() ?: return "Pause bitte in ganzen Minuten angeben (z. B. 30)"
        val end = endMillis()
        val durationMinutes = ((end ?: now) - startMillis()) / 60_000L
        return when {
            end == null && startMillis() > now && !hasSameStart(stored) -> "Der Start darf nicht in der Zukunft liegen"
            end != null && durationMinutes <= 0 && !(hasSameStart(stored) && hasSameEnd(stored)) -> "Das Ende muss nach dem Start liegen. Bei Nachtschichten bitte das Enddatum anpassen."
            pause > durationMinutes.coerceAtLeast(0) -> "Die Pause ist länger als die Arbeitszeit"
            else -> null
        }
    }

    fun toSession(locationId: Long?): WorkSession = WorkSession(
        date = date,
        startTimeMillis = startMillis(),
        endTimeMillis = endMillis(),
        pauseDurationSeconds = parsePauseSeconds(),
        locationId = locationId
    )

    /** Applies the input to [session]. Untouched times and pauses keep their seconds, and an untouched end stays estimated. */
    fun applyTo(session: WorkSession): WorkSession {
        val before = from(session)
        val start = if (hasSameStart(before)) session.startTimeMillis else startMillis()
        val end = if (hasSameEnd(before)) session.endTimeMillis else endMillis()

        val edited = session.copy(
            startTimeMillis = start,
            endTimeMillis = end,
            pauseDurationSeconds = if (pauseMinutes == before.pauseMinutes) session.pauseDurationSeconds else parsePauseSeconds(),
            currentPauseStartMillis = session.currentPauseStartMillis?.coerceAtLeast(start),
            isEndEstimated = session.isEndEstimated && hasSameEnd(before)
        )
        // Ending a session during a pause also ends the pause
        return if (end == null) edited else edited.withPauseEnded(end)
    }

    /** Whether [other] covers the same time. */
    fun hasSameTimes(other: SessionInput): Boolean = hasSameStart(other) && hasSameEnd(other)

    private fun hasSameStart(other: SessionInput?) = other != null && date == other.date && startTime == other.startTime

    private fun hasSameEnd(other: SessionInput?) = other != null && endDate == other.endDate && endTime == other.endTime

    private fun parsePause(): Int? =
        if (pauseMinutes.isBlank()) 0 else pauseMinutes.trim().toIntOrNull()?.takeIf { it >= 0 }

    private fun parsePauseSeconds(): Int = (parsePause() ?: 0) * 60

    private fun startMillis(): Long = toMillis(date, startTime)

    private fun endMillis(): Long? = endTime?.let { toMillis(endDate ?: date, it) }

    companion object {
        fun from(session: WorkSession): SessionInput {
            val start = format(session.startTimeMillis)
            val end = session.endTimeMillis?.let(::format)
            return SessionInput(
                date = start.first,
                startTime = start.second,
                endDate = end?.first?.takeIf { it != start.first },
                endTime = end?.second,
                pauseMinutes = (session.pauseDurationSeconds / 60).toString()
            )
        }

        private fun toMillis(date: String, time: String): Long =
            LocalDate.parse(date).atTime(LocalTime.parse(time)).toMillis()

        private fun format(millis: Long): Pair<String, String> =
            localDateTime(millis).toLocalDate().toString() to TimeUtils.formatTime(millis)
    }
}
