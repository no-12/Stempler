package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.UNKNOWN_PLACE
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

/** @property workedHours rounded */
data class DayHours(val day: CalendarDay, val workedHours: Double, val targetHours: Double)

/**
 * Everything the app reports about a week, a month or a year.
 *
 * @property vacation account of the whole year
 * @property weekDays every day of a week, empty for longer periods
 */
data class PeriodReport(
    val title: String,
    val subtitle: String?,
    val overview: Overview,
    val vacation: VacationAccount,
    val roundingModes: Set<RoundingMode>,
    val weekDays: List<DayHours>,
    val commutes: List<CommuteSummary>,
    val homeOffice: HomeOfficeSummary,
    val unknownPlaceDays: Int,
    val hasPrimaryWorkplace: Boolean
) {
    /** To share with others. */
    val text: String
        get() = buildString {
            appendLine("=== STEMPLER BERICHT ===")
            appendLine("Zeitraum: $title" + subtitle?.let { " ($it)" }.orEmpty())
            appendLine("Arbeitszeit: ${TimeUtils.formatDecimalHours(overview.workedTime.roundedHours)}")
            overview.calculation.forEach { appendLine(it) }
            appendLine("Überstunden: ${TimeUtils.formatDecimalHours(overview.balance.overtimeHours)}")
            overview.balance.countedUntil?.let { appendLine("Stand: ${TimeUtils.formatShortDate(it)}") }
            appendLine("Krankheitstage: ${TimeUtils.formatDays(overview.sickDays)}")
            appendLine("Urlaubstage: ${TimeUtils.formatDays(overview.vacationDays)}")
            val (toPrimary, toOthers) = commutes.partition { it.isPrimary }
            appendCommutes("Erste Tätigkeitsstätte", toPrimary)
            appendCommutes("Auswärtige Arbeitsorte", toOthers)
            if (homeOffice.totalDays > 0) {
                appendLine("\nHomeoffice: ${formatDays(homeOffice.totalDays)}")
                homeOffice.detail?.let { appendLine("  $it") }
            }
            if (unknownPlaceDays > 0) appendLine("\n$UNKNOWN_PLACE: ${formatDays(unknownPlaceDays)}")
        }

    private fun StringBuilder.appendCommutes(title: String, commutes: List<CommuteSummary>) {
        if (commutes.isNotEmpty()) appendLine("\n$title (einfache Straßenstrecke):")
        commutes.forEach { commute ->
            appendLine("• ${commute.label}: ${listOfNotNull(formatDays(commute.totalDays), commute.distanceText).joinToString()}")
            commute.details.forEach { appendLine("  $it") }
        }
    }

    companion object {
        /** @param date any day of the period */
        fun create(
            unit: PeriodUnit,
            date: String,
            today: String,
            schedule: WorkSchedule,
            vacationAccounts: VacationAccounts,
            sessions: List<WorkSession>,
            absences: List<Absence>,
            locations: List<WorkLocation>,
            roadDistances: List<RoadDistance>
        ): PeriodReport {
            val (from, to) = unit.rangeAt(date)
            val isWeek = unit == PeriodUnit.WEEK
            return PeriodReport(
                title = unit.titleAt(date),
                subtitle = if (isWeek) "${TimeUtils.formatShortDate(from)} – ${TimeUtils.formatShortDate(to)}" else null,
                overview = Overview.calculate(sessions, absences, schedule, from, to, today),
                vacation = vacationAccounts.of(Dates.yearOf(date)),
                roundingModes = schedule.roundingModes(from, to),
                weekDays = if (isWeek) dayHours(sessions, absences, schedule, from, to) else emptyList(),
                commutes = Commutes.summarize(sessions, locations, roadDistances, schedule, from, to),
                homeOffice = HomeOffice.summarize(sessions, locations, schedule, from, to),
                unknownPlaceDays = unknownPlaceDays(sessions, from, to),
                hasPrimaryWorkplace = schedule.hasPrimaryWorkplace(from, to)
            )
        }

        private fun dayHours(
            sessions: List<WorkSession>, absences: List<Absence>, schedule: WorkSchedule, from: String, to: String
        ): List<DayHours> = WorkBalance.calendarDays(sessions, absences, schedule, from, to).map { day ->
            DayHours(
                day = day,
                workedHours = sessions.filter { it.date == day.date }.workedTime(schedule).roundedHours,
                targetHours = schedule.settingsAt(day.date).dailyTargetHours
            )
        }
    }
}
