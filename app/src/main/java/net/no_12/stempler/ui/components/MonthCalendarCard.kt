package net.no_12.stempler.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import java.time.YearMonth
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.CalendarDay
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.dayOfWeekName
import net.no_12.stempler.ui.label
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils

internal enum class DayMark(@param:StringRes val label: Int, val light: Color, val dark: Color) {
    HOLIDAY(R.string.holiday, Color(0xFFFBE3A2), Color(0xFF6B5310)),
    SICK(R.string.sickness, Color(0xFFF7C6C5), Color(0xFF7A2E2E)),
    VACATION(R.string.vacation, Color(0xFFBFE8C7), Color(0xFF1F5A30)),
    SPECIAL(R.string.special_leave, Color(0xFFE3CFF5), Color(0xFF553A78)),
    WORK(R.string.work, Color(0xFFCFE0F5), Color(0xFF2B4A72))
}

internal fun AbsenceType.mark(): DayMark = when (this) {
    AbsenceType.KRANKHEIT -> DayMark.SICK
    AbsenceType.URLAUB -> DayMark.VACATION
    AbsenceType.SONDERURLAUB -> DayMark.SPECIAL
}

private fun CalendarDay.marks(): List<DayMark> = buildList {
    if (holiday != null) add(DayMark.HOLIDAY)
    addAll(absences.map { it.type.mark() }.distinct().sorted())
    if (workedMinutes != null) add(DayMark.WORK)
}

@Composable
private fun CalendarDay.details(): List<String> = buildList {
    holiday?.let { add(stringResource(R.string.calendar_holiday, it.label.asString())) }
    absences.forEach { add(it.label.asString()) }
    workedMinutes?.let { add(stringResource(R.string.calendar_work, TimeUtils.formatDuration(it))) }
    if (isPlaceUnknown) add(stringResource(R.string.unknown_place))
    if (isEmpty()) add(stringResource(R.string.calendar_nothing))
}

/** [collapse] is only read during layout. */
internal fun Modifier.collapsingHeight(expanded: Dp, compact: Dp, collapse: () -> Float): Modifier =
    layout { measurable, constraints ->
        val height = lerp(expanded, compact, collapse()).roundToPx()
        val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(placeable.width, height) { placeable.place(0, 0) }
    }

@Composable
internal fun dayHeight(): Dp = maxOf(40.dp, textHeight(NUMBER_LINE) + textHeight(LETTER_LINE) + DAY_MARGIN)

@Composable
internal fun compactDayHeight(): Dp = maxOf(28.dp, textHeight(NUMBER_LINE) + DAY_MARGIN)

@Composable
private fun textHeight(line: TextUnit): Dp = with(LocalDensity.current) { line.toDp() }

private val NUMBER_LINE = 16.sp
private val LETTER_LINE = 12.sp
private val DAY_PADDING = 2.dp
private val DAY_MARGIN = 8.dp

private const val MAX_COMPACT_LETTER_SCALE = 1.3f
private const val FREE_DAY_ALPHA = 0.65f // a contrast of 5:1

/** @param collapse 0 = normal, 1 = compact */
@Composable
fun MonthCalendarCard(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    schedule: WorkSchedule,
    today: String,
    now: Long,
    selectedDate: String,
    years: IntRange,
    onSelect: (date: String) -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    collapse: () -> Float = { 0f }
) {
    val month = Dates.monthOf(selectedDate)
    var showLegend by rememberSaveable { mutableStateOf(false) }
    val days = remember(sessions, absences, schedule, month, now) {
        WorkBalance.calendarMonth(sessions, absences, schedule, month, now)
    }

    val onMove = { step: Int -> onMonthChange(month.plusMonths(step.toLong())) }

    AppCard(modifier = modifier.swipePeriods(onMove), isCompact = true, spacing = 4.dp) {
        CalendarHeader(
            jump = PeriodJump(month, years, onMonthChange),
            showLegend = showLegend,
            onMove = onMove,
            onToday = { onSelect(today) },
            onToggleLegend = { showLegend = !showLegend }
        )
        if (showLegend) Legend()
        MonthGrid(days, today, selectedDate, onSelect, collapse)
    }
}

@Composable
private fun CalendarHeader(
    jump: PeriodJump,
    showLegend: Boolean,
    onMove: (Int) -> Unit,
    onToday: () -> Unit,
    onToggleLegend: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PeriodSwitcher(
            label = TimeUtils.formatMonth(jump.shown),
            unit = PeriodUnit.MONTH,
            onMove = onMove,
            testTag = "calendar",
            modifier = Modifier.weight(1f),
            onToday = onToday,
            jump = jump
        )
        InfoToggle(stringResource(R.string.legend), showLegend, onToggleLegend, "calendar_legend_toggle")
    }
}

@Composable
private fun MonthGrid(
    days: List<CalendarDay>,
    today: String,
    selectedDate: String,
    onSelect: (String) -> Unit,
    collapse: () -> Float
) {
    val isCompact by remember(collapse) { derivedStateOf { collapse() > 0.3f } }
    val height = dayHeight()
    val compactHeight = compactDayHeight()
    Row(Modifier.fillMaxWidth()) {
        val workDays = days.filter { it.isRegularWorkDay }.map { it.dayOfWeek }.toSet()
        (1..7).forEach { dayOfWeek ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    dayOfWeekName(dayOfWeek).asString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (dayOfWeek in workDays) 1f else FREE_DAY_ALPHA)
                )
            }
        }
    }
    val cells: List<CalendarDay?> = List(days.first().dayOfWeek - 1) { null } + days
    Column {
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { index ->
                    val day = week.getOrNull(index)
                    if (day == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayCell(
                            day = day,
                            isToday = day.date == today,
                            isSelected = day.date == selectedDate,
                            isCompact = isCompact,
                            onClick = { onSelect(day.date) },
                            modifier = Modifier
                                .weight(1f)
                                .collapsingHeight(height, compactHeight, collapse)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: CalendarDay,
    isToday: Boolean,
    isSelected: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val marks = day.marks()
    val shape = RoundedCornerShape(8.dp)
    val isSubdued = !day.isRegularWorkDay && marks.isEmpty() && !isToday && !isSelected
    val dayTexts = listOfNotNull(
        TimeUtils.formatDateDisplay(day.date),
        if (isToday) stringResource(R.string.calendar_today) else null,
        if (day.isRegularWorkDay) null else stringResource(R.string.calendar_day_off)
    )
    val description = stringResource(R.string.labelled, dayTexts.joinToString(), day.details().joinToString())

    Box(
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("calendar_day_${day.date}")
            .clearAndSetSemantics {
                contentDescription = description
                selected = isSelected
                role = Role.Button
                onClick { onClick(); true }
            }
            .padding(DAY_PADDING)
            .clip(shape)
            .background(marks.firstOrNull()?.color() ?: Color.Transparent)
            .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val number = @Composable {
            Text(
                day.date.takeLast(2).trimStart('0'),
                fontSize = 14.sp,
                lineHeight = NUMBER_LINE,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.onPrimary
                else LocalContentColor.current.copy(alpha = if (isSubdued) FREE_DAY_ALPHA else 1f),
                modifier = if (isToday) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape).padding(horizontal = 5.dp)
                else Modifier
            )
        }
        val letters = @Composable {
            if (marks.isNotEmpty()) {
                Text(
                    marks.map { stringResource(it.label).take(1) }.joinToString("+"),
                    fontSize = 10.sp,
                    lineHeight = LETTER_LINE,
                    letterSpacing = 0.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (isCompact) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                number()
                if (LocalDensity.current.fontScale <= MAX_COMPACT_LETTER_SCALE) letters()
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                number()
                letters()
            }
        }
        if (day.isPlaceUnknown && LocalShowPlaceWarnings.current) WarningIcon(12.dp, Modifier.align(Alignment.TopEnd).padding(1.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.testTag("calendar_legend")
    ) {
        listOf(DayMark.WORK, DayMark.VACATION, DayMark.SICK, DayMark.SPECIAL, DayMark.HOLIDAY).forEach { mark ->
            val label = stringResource(mark.label)
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Black)) { append(label.take(1)) }
                    append(label.drop(1))
                },
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(mark.color())
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        if (LocalShowPlaceWarnings.current) Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(vertical = 2.dp)
        ) {
            WarningIcon(12.dp)
            Text(stringResource(R.string.place_unknown_short), fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.sp)
        }
    }
}

@Composable
internal fun DayMark.color(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) light else dark
