package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates

/**
 * Where the user stands today with the current employer. The overtime is the same as in the overview of the whole employment.
 *
 * @property overtimeHours null if no day is due yet
 */
data class Totals(val overtimeHours: Double?, val vacationDays: Double) {

    companion object {
        /** Null until something is recorded. */
        fun calculate(
            sessions: List<WorkSession>,
            absences: List<Absence>,
            schedule: WorkSchedule,
            vacationAccounts: VacationAccounts,
            today: String,
            now: Long
        ): Totals? {
            val firstDay = (sessions.map { it.date } + absences.map { it.date }).minOrNull() ?: return null
            val employment = schedule.employmentAt(today)
            val (from, to) = schedule.rangeOf(employment)
            val balance = WorkBalance.calculate(
                sessions, absences, schedule, maxOf(from, firstDay), minOf(to, today), today, now
            )
            return Totals(
                overtimeHours = balance.countedUntil?.let {
                    WorkBalance.withoutRoundingNoise(balance.overtimeHours - employment.sumOf { it.paidOutHours })
                },
                vacationDays = vacationAccounts.of(Dates.yearOf(today)).remaining
            )
        }
    }
}
