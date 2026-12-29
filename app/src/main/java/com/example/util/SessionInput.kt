package com.example.util

import com.example.data.model.WorkSession
import java.text.SimpleDateFormat
import java.util.Locale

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
) {
    /** Returns a user-facing message, or null if the input is valid. */
    fun validate(): String? {
        val pause = parsePause() ?: return "Pause bitte in ganzen Minuten angeben (z. B. 30)"
        val end = endMillis() ?: return null
        val durationMinutes = (end - startMillis()) / 60_000L
        return when {
            durationMinutes <= 0 -> "Das Ende muss nach dem Start liegen. Bei Nachtschichten bitte das Enddatum anpassen."
            pause > durationMinutes -> "Die Pause ist länger als die Arbeitszeit"
            else -> null
        }
    }

    fun toSession(locationId: Long): WorkSession = WorkSession(
        date = date,
        startTimeMillis = startMillis(),
        endTimeMillis = endMillis(),
        pauseDurationMinutes = parsePause() ?: 0,
        locationId = locationId
    )

    /** Applies the input to [session]. Untouched times keep their seconds. */
    fun applyTo(session: WorkSession): WorkSession {
        val before = from(session)
        val start = if (startTime == before.startTime) session.startTimeMillis else startMillis()
        val end = if (endDate == before.endDate && endTime == before.endTime) session.endTimeMillis else endMillis()

        // Ending a session during a pause also ends the pause
        val pauseStart = session.currentPauseStartMillis
        val openPause = if (end != null && pauseStart != null) {
            ((end - maxOf(pauseStart, start)) / 60_000L).toInt().coerceAtLeast(0)
        } else 0

        return session.copy(
            startTimeMillis = start,
            endTimeMillis = end,
            pauseDurationMinutes = (parsePause() ?: 0) + openPause,
            currentPauseStartMillis = if (end == null) pauseStart else null
        )
    }

    private fun parsePause(): Int? =
        if (pauseMinutes.isBlank()) 0 else pauseMinutes.trim().toIntOrNull()?.takeIf { it >= 0 }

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
                pauseMinutes = session.pauseDurationMinutes.toString()
            )
        }

        private fun formatter() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)

        private fun toMillis(date: String, time: String): Long =
            checkNotNull(formatter().parse("$date $time")).time

        private fun format(millis: Long): Pair<String, String> {
            val (date, time) = formatter().format(millis).split(" ")
            return date to time
        }
    }
}

/** Accepts "7,5" as well as "7.5". */
fun parseDecimal(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
