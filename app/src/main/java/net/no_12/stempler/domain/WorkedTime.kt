package net.no_12.stempler.domain

import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkSession
import kotlin.math.roundToInt

/** Every session is rounded on its own before adding them up. */
data class WorkedTime(val netMinutes: Int, val roundedMinutes: Int) {
    val netHours: Double get() = netMinutes / 60.0

    val roundedHours: Double get() = roundedMinutes / 60.0

    operator fun plus(other: WorkedTime) =
        WorkedTime(netMinutes + other.netMinutes, roundedMinutes + other.roundedMinutes)

    companion object {
        val NONE = WorkedTime(0, 0)
    }
}

fun WorkSession.netSeconds(end: Long): Long =
    ((end - startTimeMillis) / 1000L - pauseSeconds(end)).coerceAtLeast(0)

fun WorkSession.netMinutes(now: Long): Int {
    val end = endTimeMillis ?: now
    return netSeconds(end).toInt() / 60
}

fun RoundingMode.round(netMinutes: Int): Int =
    if (minutes <= 1) netMinutes else (netMinutes / minutes.toDouble()).roundToInt() * minutes

fun WorkSession.workedTime(mode: RoundingMode, now: Long): WorkedTime {
    val netMinutes = netMinutes(now)
    return WorkedTime(netMinutes, mode.round(netMinutes))
}

fun List<WorkSession>.workedTime(mode: RoundingMode, now: Long): WorkedTime =
    fold(WorkedTime.NONE) { sum, session -> sum + session.workedTime(mode, now) }

fun List<WorkSession>.workedTime(schedule: WorkSchedule, now: Long): WorkedTime =
    fold(WorkedTime.NONE) { sum, session -> sum + session.workedTime(schedule.roundingAt(session.date), now) }
