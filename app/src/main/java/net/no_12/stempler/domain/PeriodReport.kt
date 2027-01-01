package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.UNKNOWN_PLACE
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

data class DayHours(val day: CalendarDay, val workedHours: Double, val targetHours: Double)

data class PlaceDays(val name: String, val days: Int)

/**
 * @property isOver for a former employer, [vacation] is what was left at the end
 * @property placeDays only for a whole employment, the details for the tax return apply to a year
 */
data class PeriodReport(
    val title: String,
    val subtitle: String?,
    val overview: Overview,
    val vacation: VacationAccount,
    val isOver: Boolean,
    val roundingModes: Set<RoundingMode>,
    val weekDays: List<DayHours>,
    val commutes: List<CommuteSummary>,
    val homeOffice: HomeOfficeSummary,
    val unknownPlaceDays: Int,
    val hasPrimaryWorkplace: Boolean,
    val placeDays: List<PlaceDays>?
) {
    val vacationAtEnd: Double? get() = vacation.remaining.takeIf { isOver }

    val text: String
        get() = buildString {
            appendLine("=== STEMPLER BERICHT ===")
            appendLine("Zeitraum: $title" + subtitle?.let { " ($it)" }.orEmpty())
            overview.calculation.forEach { appendLine("${it.label}: ${it.value}") }
            overview.balance.countedUntil?.let { appendLine("Stand: ${TimeUtils.formatShortDate(it)}") }
            appendLine("Krankheitstage: ${TimeUtils.formatNumber(overview.sickDays)}")
            appendLine("Urlaubstage: ${TimeUtils.formatNumber(overview.vacationDays)}")
            vacationAtEnd?.let { appendLine(if (it < 0) "Zu viel Urlaub am Ende: ${TimeUtils.formatNumber(-it)}" else "Resturlaub am Ende: ${TimeUtils.formatNumber(it)}") }
            if (placeDays != null) {
                if (placeDays.isNotEmpty()) appendLine("\nArbeitsorte:")
                placeDays.forEach { appendLine("• ${it.name}: ${TimeUtils.formatDays(it.days)}") }
            } else {
                appendTaxDetails()
            }
            if (unknownPlaceDays > 0) appendLine("\n$UNKNOWN_PLACE: ${TimeUtils.formatDays(unknownPlaceDays)}")
        }

    private fun StringBuilder.appendTaxDetails() {
        val (toPrimary, toOthers) = commutes.partition { it.isPrimary }
        appendCommutes("Erste Tätigkeitsstätte", toPrimary)
        appendCommutes("Auswärtige Arbeitsorte", toOthers)
        if (homeOffice.totalDays > 0) {
            appendLine("\nHomeoffice: ${TimeUtils.formatDays(homeOffice.totalDays)}")
            homeOffice.detail?.let { appendLine("  $it") }
        }
    }

    private fun StringBuilder.appendCommutes(title: String, commutes: List<CommuteSummary>) {
        if (commutes.isNotEmpty()) appendLine("\n$title (einfache Straßenstrecke):")
        commutes.forEach { commute ->
            appendLine("• ${commute.label}: ${listOfNotNull(TimeUtils.formatDays(commute.totalDays), commute.distanceText).joinToString()}")
            commute.details.forEach { appendLine("  $it") }
        }
    }

    companion object {
        fun create(
            unit: PeriodUnit,
            date: String,
            today: String,
            now: Long,
            schedule: WorkSchedule,
            vacationAccounts: VacationAccounts,
            sessions: List<WorkSession>,
            absences: List<Absence>,
            locations: List<WorkLocation>,
            roadDistances: List<RoadDistance>
        ): PeriodReport {
            val range = unit.rangeAt(date, schedule)
            val isWeek = unit == PeriodUnit.WEEK
            val employment = if (unit == PeriodUnit.EMPLOYMENT) schedule.employmentAt(date) else null
            val (from, to) = if (employment == null) range else range.limitedTo(sessions.map { it.date } + absences.map { it.date } + today)
            val isOver = employment != null && range.second < today
            val commutes = Commutes.summarize(sessions, locations, roadDistances, schedule, from, to)
            val homeOffice = HomeOffice.summarize(sessions, locations, schedule, from, to, now)
            return PeriodReport(
                title = unit.titleAt(date, schedule),
                subtitle = when {
                    isWeek -> "${TimeUtils.formatShortDate(from)} – ${TimeUtils.formatShortDate(to)}"
                    employment?.commonName() != null -> schedule.rangeLabel(employment)
                    else -> null
                },
                overview = Overview.calculate(sessions, absences, schedule, from, to, today, now)
                    .copy(paidOutHours = employment.orEmpty().sumOf { it.paidOutHours }),
                vacation = if (employment != null && isOver) vacationAccounts.accountAtEnd(employment.last()) else vacationAccounts.of(Dates.yearOf(date)),
                isOver = isOver,
                roundingModes = schedule.roundingModes(from, to),
                weekDays = if (isWeek) dayHours(sessions, absences, schedule, from, to, now) else emptyList(),
                commutes = commutes,
                homeOffice = homeOffice,
                unknownPlaceDays = unknownPlaceDays(sessions, from, to),
                hasPrimaryWorkplace = schedule.hasPrimaryWorkplace(from, to),
                placeDays = if (employment == null) null else placeDays(commutes, homeOffice)
            )
        }

        private fun Pair<String, String>.limitedTo(dates: List<String>) = maxOf(first, dates.min()) to minOf(second, dates.max())

        private fun placeDays(commutes: List<CommuteSummary>, homeOffice: HomeOfficeSummary): List<PlaceDays> =
            (commutes.groupBy { it.location }.map { (place, group) -> PlaceDays(place.label, group.sumOf { it.totalDays }) } +
                PlaceDays("Homeoffice", homeOffice.totalDays))
                .filter { it.days > 0 }
                .sortedByDescending { it.days }

        private fun dayHours(
            sessions: List<WorkSession>, absences: List<Absence>, schedule: WorkSchedule, from: String, to: String, now: Long
        ): List<DayHours> = WorkBalance.calendarDays(sessions, absences, schedule, from, to, now).map { day ->
            DayHours(
                day = day,
                workedHours = sessions.filter { it.date == day.date }.workedTime(schedule, now).roundedHours,
                targetHours = schedule.settingsAt(day.date).dailyTargetHours
            )
        }
    }
}
