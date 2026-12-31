package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

/** @property label begins with the sign, except for the first line */
data class CalculationLine(val label: String, val hours: Double) {
    val value: String get() = TimeUtils.formatDecimalHours(hours)
}

/** Key figures of any period, e.g. a week, a month or a year. */
data class Overview(
    val workedTime: WorkedTime,
    val balance: WorkBalance.Balance,
    val sickDays: Double,
    val vacationDays: Double
) {
    /** Worked hours that do not count yet, e.g. because the user is still clocked in today. */
    private val openHours get() = workedTime.roundedHours - balance.workedHours

    /** How the overtime results from the hours worked: all lines but the last one add up to it. */
    val calculation: List<CalculationLine>
        get() = buildList {
            add(CalculationLine("Arbeitszeit", workedTime.roundedHours))
            if (balance.creditedHours > 0) add(CalculationLine("+ Abwesenheit", balance.creditedHours))
            add(CalculationLine("− Soll bisher", balance.targetHours))
            if (openHours > 0.001) add(CalculationLine("− Noch nicht im Saldo", openHours))
            add(CalculationLine("= Überstunden", balance.overtimeHours))
        }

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
