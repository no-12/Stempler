package net.no_12.stempler.domain

import java.io.Serializable
import java.time.LocalDate
import java.time.LocalTime
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.localDateTime
import net.no_12.stempler.util.toMillis

enum class SessionError { INVALID_PAUSE, START_IN_FUTURE, END_BEFORE_START, PAUSE_TOO_LONG }

/** Dates are "yyyy-MM-dd", times "HH:mm". [endTime] null = still running, [endDate] null = same day. */
data class SessionInput(
    val date: String,
    val startTime: String,
    val endDate: String?,
    val endTime: String?,
    val pauseMinutes: String
) : Serializable {
    /**
     * Null if valid.
     *
     * @param stored input before editing, accepted even if both times lie within the same minute
     */
    fun validate(stored: SessionInput? = null, now: Long = System.currentTimeMillis()): SessionError? {
        val pause = parsePause() ?: return SessionError.INVALID_PAUSE
        val end = endMillis()
        val durationMinutes = ((end ?: now) - startMillis()) / 60_000L
        return when {
            end == null && startMillis() > now && !hasSameStart(stored) -> SessionError.START_IN_FUTURE
            end != null && durationMinutes <= 0 && !(hasSameStart(stored) && hasSameEnd(stored)) -> SessionError.END_BEFORE_START
            pause > durationMinutes.coerceAtLeast(0) -> SessionError.PAUSE_TOO_LONG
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

    /** Untouched times and pauses keep their seconds, an untouched end stays estimated. */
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
        return if (end == null) edited else edited.withPauseEnded(end)
    }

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
