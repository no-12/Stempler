package com.example.util

import com.example.data.model.RoundingMode
import com.example.data.model.WorkSession

/** Net working time of one or more sessions. Every session is rounded on its own before adding them up. */
data class WorkedTime(val netMinutes: Int, val roundedMinutes: Int) {
    val netHours: Double get() = netMinutes / 60.0

    val roundedHours: Double get() = roundedMinutes / 60.0

    operator fun plus(other: WorkedTime) =
        WorkedTime(netMinutes + other.netMinutes, roundedMinutes + other.roundedMinutes)

    companion object {
        val NONE = WorkedTime(0, 0)
    }
}

/** A running session counts up to now. */
fun WorkSession.workedTime(mode: RoundingMode): WorkedTime {
    val netMinutes = TimeUtils.calculateNetMinutes(this)
    return WorkedTime(netMinutes, TimeUtils.roundMinutes(netMinutes, mode))
}

/** For sessions of the same day. */
fun List<WorkSession>.workedTime(mode: RoundingMode): WorkedTime =
    fold(WorkedTime.NONE) { sum, session -> sum + session.workedTime(mode) }

/** For sessions of different days, each rounded as it applied on its day. */
fun List<WorkSession>.workedTime(schedule: WorkSchedule): WorkedTime =
    fold(WorkedTime.NONE) { sum, session -> sum + session.workedTime(schedule.roundingAt(session.date)) }
