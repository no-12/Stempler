package net.no_12.stempler.ui

import net.no_12.stempler.R
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.domain.CommuteSummary
import net.no_12.stempler.domain.Employment
import net.no_12.stempler.domain.HomeOfficeSummary
import net.no_12.stempler.domain.OvertimeItem
import net.no_12.stempler.domain.Overview
import net.no_12.stempler.domain.PeriodReport
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.PlaceDays
import net.no_12.stempler.domain.VacationAccount
import net.no_12.stempler.domain.VacationItem
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

/** Null = open. */
fun rangeText(from: String?, until: String?): UiText {
    val start = from?.let(TimeUtils::formatShortDate)
    val end = until?.let(TimeUtils::formatShortDate)
    return when {
        start != null && end != null -> textOf(R.string.range, start, end)
        start != null -> textOf(R.string.range_from, start)
        end != null -> textOf(R.string.range_until, end)
        else -> textOf(R.string.range_open)
    }
}

private val Employment.range: UiText get() = rangeText(from, until)

/** @param employment only for [PeriodUnit.EMPLOYMENT] */
fun PeriodUnit.title(date: String, employment: Employment?): UiText = when (this) {
    PeriodUnit.WEEK -> textOf(R.string.week_number, Dates.weekNumber(date))
    PeriodUnit.MONTH -> UiText.Plain(TimeUtils.formatMonth(Dates.monthOf(date)))
    PeriodUnit.YEAR -> UiText.Plain(Dates.yearOf(date).toString())
    PeriodUnit.EMPLOYMENT -> checkNotNull(employment).let { it.name?.let(UiText::Plain) ?: it.range }
}

val PeriodReport.title: UiText get() = unit.title(date, employment)

val PeriodReport.subtitle: UiText?
    get() = if (unit == PeriodUnit.WEEK) Dates.weekRange(date).let { (from, to) -> rangeText(from, to) }
    else employment?.takeIf { it.name != null }?.range

class CalculationText(val label: UiText, val value: String)

val Overview.calculationTexts: List<CalculationText>
    get() = calculation.map { CalculationText(textOf(it.item.label), TimeUtils.formatDuration(it.amount)) }

private val OvertimeItem.label: Int
    get() = when (this) {
        OvertimeItem.WORKED -> R.string.working_time
        OvertimeItem.ABSENCES -> R.string.calculation_absences
        OvertimeItem.TARGET -> R.string.calculation_target
        OvertimeItem.NOT_COUNTED_YET -> R.string.calculation_not_counted
        OvertimeItem.PAID_OUT -> R.string.calculation_paid_out
        OvertimeItem.RESULT -> R.string.calculation_overtime
    }

val VacationAccount.calculationTexts: List<CalculationText>
    get() = calculation.map { CalculationText(labelOf(it.item), TimeUtils.formatNumber(it.amount)) }

private fun VacationAccount.labelOf(item: VacationItem): UiText = when (item) {
    VacationItem.EARNED -> textOf(R.string.vacation_earned)
    VacationItem.LEFTOVER -> textOf(if (isPreliminary) R.string.vacation_leftover_preliminary else R.string.vacation_leftover, year - 1)
    VacationItem.OVERDRAWN_BEFORE -> textOf(R.string.vacation_overdrawn_before, year - 1)
    VacationItem.EXPIRED -> leftoverUntil?.let { textOf(R.string.vacation_expired_on, TimeUtils.formatDayAndMonth(it)) }
        ?: textOf(R.string.vacation_expired)
    VacationItem.ADDED -> textOf(R.string.vacation_added)
    VacationItem.DEDUCTED -> textOf(R.string.vacation_deducted)
    VacationItem.LOST_AT_CHANGE -> textOf(R.string.vacation_lost_at_change)
    VacationItem.SETTLED_AT_CHANGE -> textOf(R.string.vacation_settled_at_change)
    VacationItem.TAKEN -> textOf(R.string.vacation_taken)
    VacationItem.OVERDRAWN -> textOf(R.string.vacation_overdrawn)
    VacationItem.REMAINING -> textOf(R.string.vacation_remaining)
}

val PlaceDays.name: UiText get() = place?.label ?: textOf(R.string.home_office)

val CommuteSummary.label: UiText
    get() = if (home == null) location.label else textOf(R.string.place_from_home, location.label, home.label)

val CommuteSummary.distanceText: UiText?
    get() = if (!needsRoad) null
    else roadKm?.let { textOf(R.string.road_km, TimeUtils.formatNumber(it)) } ?: textOf(R.string.road_missing)

val CommuteSummary.details: List<UiText>
    get() = listOfNotNull(
        when (days) {
            0 -> null
            totalDays -> transportText(daysByTransport) { UiText.Plain("$it") }
            else -> textOf(R.string.commute_both_ways, transportText(daysByTransport, ::daysText))
        },
        if (oneWayDays > 0) textOf(R.string.commute_one_way, transportText(oneWayByTransport, ::daysText)) else null,
        if (daysWithoutTrip > 0) textOf(R.string.commute_no_trip, daysText(daysWithoutTrip)) else null
    )

private fun transportText(byTransport: Map<Transport?, Int>, format: (Int) -> UiText): UiText =
    (Transport.entries + null).mapNotNull { transport ->
        byTransport[transport]?.let {
            textOf(R.string.labelled, transport?.label ?: textOf(R.string.transport_missing), format(it))
        }
    }.joined(" • ")

val HomeOfficeSummary.detail: UiText?
    get() = if (otherDays > 0) textOf(R.string.home_office_counting, daysText(days)) else null

/** For sharing. */
val PeriodReport.text: UiText
    get() = buildList {
        add(textOf(R.string.report_heading))
        add(subtitle?.let { textOf(R.string.report_period_with_range, title, it) } ?: textOf(R.string.report_period, title))
        overview.calculationTexts.forEach { add(textOf(R.string.labelled, it.label, it.value)) }
        overview.balance.countedUntil?.let { add(textOf(R.string.stats_until, TimeUtils.formatShortDate(it))) }
        add(textOf(R.string.report_sick_days, TimeUtils.formatNumber(overview.sickDays)))
        add(textOf(R.string.report_vacation_days, TimeUtils.formatNumber(overview.vacationDays)))
        vacationAtEnd?.let {
            add(
                if (it < 0) textOf(R.string.report_vacation_overdrawn, TimeUtils.formatNumber(-it))
                else textOf(R.string.report_vacation_left, TimeUtils.formatNumber(it))
            )
        }
        addPlaces(this@text)
        if (unknownPlaceDays > 0) {
            addSection(textOf(R.string.labelled, textOf(R.string.unknown_place), daysText(unknownPlaceDays)))
        }
        add(UiText.Plain(""))
    }.joined("\n")

private fun MutableList<UiText>.addSection(title: UiText) {
    add(UiText.Plain(""))
    add(title)
}

private fun MutableList<UiText>.addPlaces(report: PeriodReport) {
    if (report.placeDays != null) {
        if (report.placeDays.isNotEmpty()) addSection(textOf(R.string.report_places))
        report.placeDays.forEach { add(textOf(R.string.report_item, it.name, daysText(it.days))) }
        return
    }
    val (toPrimary, toOthers) = report.commutes.partition { it.isPrimary }
    addCommutes(R.string.primary_workplace, toPrimary)
    addCommutes(R.string.other_places, toOthers)
    if (report.homeOffice.totalDays > 0) {
        addSection(textOf(R.string.labelled, textOf(R.string.home_office), daysText(report.homeOffice.totalDays)))
        report.homeOffice.detail?.let { add(indented(it)) }
    }
}

private fun MutableList<UiText>.addCommutes(title: Int, commutes: List<CommuteSummary>) {
    if (commutes.isNotEmpty()) addSection(textOf(R.string.report_commutes, textOf(title)))
    commutes.forEach { commute ->
        add(textOf(R.string.report_item, commute.label, listOfNotNull(daysText(commute.totalDays), commute.distanceText).joined(", ")))
        commute.details.forEach { add(indented(it)) }
    }
}

private fun indented(text: UiText): UiText = listOf(UiText.Plain("  "), text).joined("")
