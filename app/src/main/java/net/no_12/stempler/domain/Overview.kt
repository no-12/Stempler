package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.WorkSession

/** @property amount the item tells whether it is added or deducted */
data class CalculationLine<T>(val item: T, val amount: Double)

enum class OvertimeItem { WORKED, ABSENCES, TARGET, NOT_COUNTED_YET, PAID_OUT, RESULT }

/** @property paidOutHours only for a whole employment. Weeks, months and years show the overtime as it was worked. */
data class Overview(
    val workedTime: WorkedTime,
    val balance: WorkBalance.Balance,
    val sickDays: Double,
    val vacationDays: Double,
    val paidOutHours: Double = 0.0
) {
    val overtimeHours: Double get() = WorkBalance.withoutRoundingNoise(balance.overtimeHours - paidOutHours)

    /** Not in the balance yet, e.g. while still clocked in. */
    private val openHours get() = workedTime.roundedHours - balance.workedHours

    val calculation: List<CalculationLine<OvertimeItem>>
        get() = buildList {
            add(CalculationLine(OvertimeItem.WORKED, workedTime.roundedHours))
            if (balance.creditedHours > 0) add(CalculationLine(OvertimeItem.ABSENCES, balance.creditedHours))
            add(CalculationLine(OvertimeItem.TARGET, balance.targetHours))
            if (openHours > 0.001) add(CalculationLine(OvertimeItem.NOT_COUNTED_YET, openHours))
            if (paidOutHours > 0) add(CalculationLine(OvertimeItem.PAID_OUT, paidOutHours))
            add(CalculationLine(OvertimeItem.RESULT, overtimeHours))
        }

    companion object {
        fun calculate(
            sessions: List<WorkSession>,
            absences: List<Absence>,
            schedule: WorkSchedule,
            from: String,
            to: String,
            today: String,
            now: Long
        ): Overview = Overview(
            workedTime = sessions.filter { it.date in from..to }.workedTime(schedule, now),
            balance = WorkBalance.calculate(sessions, absences, schedule, from, to, today, now),
            sickDays = WorkBalance.absenceDays(absences, AbsenceType.KRANKHEIT, schedule, from, to),
            vacationDays = WorkBalance.absenceDays(absences, AbsenceType.URLAUB, schedule, from, to)
        )
    }
}
