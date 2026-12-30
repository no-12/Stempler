package com.example.util

import com.example.data.model.Absence
import com.example.data.model.AbsenceType
import com.example.data.model.WorkSession

/** Key figures of any period, e.g. a week, a month or a year. */
data class Overview(
    val workedHoursExact: Double,
    val workedHoursRounded: Double,
    val balance: WorkBalance.Balance,
    val sickDays: Double,
    val vacationDays: Double
) {
    companion object {
        fun calculate(
            sessions: List<WorkSession>,
            absences: List<Absence>,
            schedule: WorkSchedule,
            from: String,
            to: String,
            today: String = WorkBalance.today()
        ): Overview {
            val sessionsInPeriod = sessions.filter { it.date in from..to }
            return Overview(
                workedHoursExact = sessionsInPeriod.sumOf { TimeUtils.calculateNetMinutes(it) } / 60.0,
                workedHoursRounded = roundedHours(sessionsInPeriod, schedule),
                balance = WorkBalance.calculate(sessions, absences, schedule, from, to, today),
                sickDays = WorkBalance.absenceDays(absences, AbsenceType.KRANKHEIT, schedule, from, to),
                vacationDays = WorkBalance.absenceDays(absences, AbsenceType.URLAUB, schedule, from, to)
            )
        }

        /** Every session is rounded on its own. */
        fun roundedHours(sessions: List<WorkSession>, schedule: WorkSchedule): Double =
            sessions.sumOf { TimeUtils.roundMinutes(TimeUtils.calculateNetMinutes(it), schedule.roundingAt(it.date)) } / 60.0
    }
}
