package net.no_12.stempler.ui

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.CommuteDistance
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.domain.Holiday
import net.no_12.stempler.domain.PeriodError
import net.no_12.stempler.domain.SessionError
import net.no_12.stempler.location.DevicePlace
import net.no_12.stempler.util.TimeUtils

/** E.g. "1 Tag" or "27,5 Tage" */
fun daysText(days: Double): UiText = textOf(if (days == 1.0) R.string.day else R.string.days, TimeUtils.formatNumber(days))

fun daysText(days: Int): UiText = daysText(days.toDouble())

fun monthName(month: YearMonth): UiText = UiText.Item(R.array.months, month.monthValue - 1)

/** @param day 1 = Monday .. 7 = Sunday */
fun dayOfWeekName(day: Int): UiText = UiText.Item(R.array.days_of_week, day - 1)

fun dayOfWeekName(date: String): UiText = dayOfWeekName(LocalDate.parse(date).dayOfWeek.value)

/** E.g. "Mo–Fr" or "Mo, Sa" */
fun workDaysText(workDays: Set<Int>): UiText {
    val days = workDays.filter { it in 1..7 }.sorted()
    val isRange = days.size > 2 && days.last() - days.first() == days.size - 1
    return if (isRange) listOf(days.first(), days.last()).map(::dayOfWeekName).joined("–")
    else days.map(::dayOfWeekName).joined(", ")
}

val Transport.label: UiText
    get() = textOf(
        when (this) {
            Transport.CAR -> R.string.transport_car
            Transport.BICYCLE -> R.string.transport_bicycle
            Transport.PASSENGER -> R.string.transport_passenger
            Transport.MOTORCYCLE -> R.string.transport_motorcycle
            Transport.PUBLIC -> R.string.transport_public
            Transport.WALK -> R.string.transport_walk
        }
    )

/** Null = there and back. */
val CommuteTrips?.label: UiText
    get() = textOf(
        when (this) {
            null -> R.string.trips_both
            CommuteTrips.OUTBOUND -> R.string.trips_outbound
            CommuteTrips.RETURN -> R.string.trips_return
            CommuteTrips.NONE -> R.string.trips_none
        }
    )

val WorkLocation.label: UiText get() = if (isArchived) textOf(R.string.archived_name, name) else UiText.Plain(name)

fun WorkLocation.nameWith(transport: Transport?): UiText =
    if (transport == null) UiText.Plain(name) else textOf(R.string.place_with_transport, name, transport.label)

val CommuteDistance.text: UiText
    get() = if (isRoad) textOf(R.string.road_km, TimeUtils.formatNumber(km))
    else textOf(R.string.straight_line_km, String.format(Locale.GERMAN, "%.1f", km))

val AbsenceType.label: UiText
    get() = textOf(
        when (this) {
            AbsenceType.URLAUB -> R.string.vacation
            AbsenceType.KRANKHEIT -> R.string.sickness
            AbsenceType.SONDERURLAUB -> R.string.special_leave
        }
    )

val Absence.label: UiText get() = if (isHalfDay) textOf(R.string.half_day, type.label) else type.label

val RoundingMode.label: UiText
    get() = if (this == RoundingMode.EXACT) textOf(R.string.rounding_exact) else textOf(R.string.rounding_minutes, minutes)

val FederalState.label: UiText
    get() = textOf(
        when (this) {
            FederalState.BW -> R.string.state_bw
            FederalState.BY -> R.string.state_by
            FederalState.BE -> R.string.state_be
            FederalState.BB -> R.string.state_bb
            FederalState.HB -> R.string.state_hb
            FederalState.HH -> R.string.state_hh
            FederalState.HE -> R.string.state_he
            FederalState.MV -> R.string.state_mv
            FederalState.NI -> R.string.state_ni
            FederalState.NW -> R.string.state_nw
            FederalState.RP -> R.string.state_rp
            FederalState.SL -> R.string.state_sl
            FederalState.SN -> R.string.state_sn
            FederalState.ST -> R.string.state_st
            FederalState.SH -> R.string.state_sh
            FederalState.TH -> R.string.state_th
        }
    )

val Holiday.label: UiText
    get() = textOf(
        when (this) {
            Holiday.NEW_YEAR -> R.string.holiday_new_year
            Holiday.EPIPHANY -> R.string.holiday_epiphany
            Holiday.WOMENS_DAY -> R.string.holiday_womens_day
            Holiday.GOOD_FRIDAY -> R.string.holiday_good_friday
            Holiday.EASTER_SUNDAY -> R.string.holiday_easter_sunday
            Holiday.EASTER_MONDAY -> R.string.holiday_easter_monday
            Holiday.LABOUR_DAY -> R.string.holiday_labour_day
            Holiday.LIBERATION_DAY -> R.string.holiday_liberation_day
            Holiday.ASCENSION -> R.string.holiday_ascension
            Holiday.WHIT_SUNDAY -> R.string.holiday_whit_sunday
            Holiday.WHIT_MONDAY -> R.string.holiday_whit_monday
            Holiday.CORPUS_CHRISTI -> R.string.holiday_corpus_christi
            Holiday.UPRISING_DAY -> R.string.holiday_uprising_day
            Holiday.ASSUMPTION -> R.string.holiday_assumption
            Holiday.CHILDRENS_DAY -> R.string.holiday_childrens_day
            Holiday.GERMAN_UNITY -> R.string.holiday_german_unity
            Holiday.REFORMATION -> R.string.holiday_reformation
            Holiday.ALL_SAINTS -> R.string.holiday_all_saints
            Holiday.REPENTANCE -> R.string.holiday_repentance
            Holiday.CHRISTMAS_DAY -> R.string.holiday_christmas_day
            Holiday.SECOND_CHRISTMAS_DAY -> R.string.holiday_second_christmas_day
        }
    )

val DevicePlace.Unknown.reason: UiText
    get() = textOf(
        when (this) {
            DevicePlace.Unknown.NOT_NEARBY -> R.string.unknown_not_nearby
            DevicePlace.Unknown.NO_POSITION -> R.string.unknown_no_position
            DevicePlace.Unknown.IMPRECISE -> R.string.unknown_imprecise
            DevicePlace.Unknown.NO_PERMISSION -> R.string.unknown_no_permission
        }
    )

val SessionError.text: UiText
    get() = textOf(
        when (this) {
            SessionError.INVALID_PAUSE -> R.string.session_invalid_pause
            SessionError.START_IN_FUTURE -> R.string.session_start_in_future
            SessionError.END_BEFORE_START -> R.string.session_end_before_start
            SessionError.PAUSE_TOO_LONG -> R.string.session_pause_too_long
        }
    )

val PeriodError.text: UiText
    get() = when (this) {
        PeriodError.StartTaken -> textOf(R.string.period_start_taken)
        is PeriodError.StartAfterNext -> textOf(R.string.period_start_after_next, TimeUtils.formatShortDate(next))
        PeriodError.EndBeforeStart -> textOf(R.string.period_end_before_start)
        is PeriodError.EndAfterNext -> textOf(R.string.period_end_after_next, TimeUtils.formatShortDate(next))
    }
