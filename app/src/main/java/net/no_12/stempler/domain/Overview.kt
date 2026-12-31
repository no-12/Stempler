package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates

/** Key figures of any period, e.g. a week, a month or a year. */
data class Overview(
    val workedTime: WorkedTime,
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
            today: String = Dates.today()
        ): Overview {
            return Overview(
                workedTime = sessions.filter { it.date in from..to }.workedTime(schedule),
                balance = WorkBalance.calculate(sessions, absences, schedule, from, to, today),
                sickDays = WorkBalance.absenceDays(absences, AbsenceType.KRANKHEIT, schedule, from, to),
                vacationDays = WorkBalance.absenceDays(absences, AbsenceType.URLAUB, schedule, from, to)
            )
        }
    }
}
