package net.no_12.stempler.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Info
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
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.UNKNOWN_PLACE
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.CalendarDay
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.WorkBalance
import net.no_12.stempler.domain.WorkSchedule
import java.time.YearMonth

/** What a day can be marked with. The letter keeps the meaning readable without colors. */
internal enum class DayMark(val letter: String, val label: String, val light: Color, val dark: Color) {
    HOLIDAY("F", "Feiertag", Color(0xFFFBE3A2), Color(0xFF6B5310)),
    SICK("K", "Krankheit", Color(0xFFF7C6C5), Color(0xFF7A2E2E)),
    VACATION("U", "Urlaub", Color(0xFFBFE8C7), Color(0xFF1F5A30)),
    SPECIAL("S", "Sonderurlaub", Color(0xFFE3CFF5), Color(0xFF553A78)),
    WORK("A", "Arbeit", Color(0xFFCFE0F5), Color(0xFF2B4A72))
}

internal fun AbsenceType.mark(): DayMark = when (this) {
    AbsenceType.KRANKHEIT -> DayMark.SICK
    AbsenceType.URLAUB -> DayMark.VACATION
    AbsenceType.SONDERURLAUB -> DayMark.SPECIAL
}

/** All marks of the day, the first one determines the color. */
private fun CalendarDay.marks(): List<DayMark> = buildList {
    if (holiday != null) add(DayMark.HOLIDAY)
    addAll(absences.map { it.type.mark() }.distinct().sorted())
    if (workedMinutes != null) add(DayMark.WORK)
}

private fun CalendarDay.details(): List<String> = buildList {
    holiday?.let { add("Feiertag: $it") }
    absences.forEach { add(it.label) }
    workedMinutes?.let { add("Arbeit: ${TimeUtils.formatDuration(it)}") }
    if (isPlaceUnknown) add(UNKNOWN_PLACE)
    if (isEmpty()) add("Keine Einträge")
}

/** Height that shrinks from [expanded] to [compact]; [collapse] is only read during layout. */
internal fun Modifier.collapsingHeight(expanded: Dp, compact: Dp, collapse: () -> Float): Modifier =
    layout { measurable, constraints ->
        val height = lerp(expanded, compact, collapse()).roundToPx()
        val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(placeable.width, height) { placeable.place(0, 0) }
    }

/** Height of a day in the calendar, more than usual if a large font needs it. */
@Composable
internal fun dayHeight(): Dp = maxOf(40.dp, textHeight(NUMBER_LINE) + textHeight(LETTER_LINE) + DAY_MARGIN)

/** Like [dayHeight] for the compact calendar, which shows number and letter next to each other. */
@Composable
internal fun compactDayHeight(): Dp = maxOf(28.dp, textHeight(NUMBER_LINE) + DAY_MARGIN)

@Composable
private fun textHeight(line: TextUnit): Dp = with(LocalDensity.current) { line.toDp() }

private val NUMBER_LINE = 16.sp
private val LETTER_LINE = 12.sp
private val DAY_PADDING = 2.dp
private val DAY_MARGIN = 8.dp // padding and some space around the text

/** With larger fonts, number and letter do not fit next to each other. The color of the day still shows. */
private const val MAX_COMPACT_LETTER_SCALE = 1.3f
private const val FREE_DAY_ALPHA = 0.4f

/**
 * Overview of the month of [selectedDate] with work days, absences and public holidays.
 *
 * @param now up to which a running session counts
 * @param collapse 0 = normal, 1 = compact
 */
@Composable
fun MonthCalendarCard(
    sessions: List<WorkSession>,
    absences: List<Absence>,
    schedule: WorkSchedule,
    today: String,
    now: Long,
    selectedDate: String,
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
            month = month,
            showLegend = showLegend,
            onMove = onMove,
            onToday = { onSelect(today) },
            onToggleLegend = { showLegend = !showLegend }
        )
        if (showLegend) Legend()
        MonthGrid(days, today, selectedDate, onSelect, collapse)
    }
}

/** Month navigation and calendar actions in a single line. */
@Composable
private fun CalendarHeader(
    month: YearMonth,
    showLegend: Boolean,
    onMove: (Int) -> Unit,
    onToday: () -> Unit,
    onToggleLegend: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PeriodSwitcher(
            label = TimeUtils.formatMonth(month),
            unit = PeriodUnit.MONTH,
            onMove = onMove,
            testTag = "calendar",
            modifier = Modifier.weight(1f),
            onToday = onToday
        )
        IconButton(onClick = onToggleLegend, modifier = Modifier.size(40.dp).testTag("calendar_legend_toggle")) {
            Icon(
                if (showLegend) Icons.Filled.Info else Icons.Outlined.Info,
                contentDescription = if (showLegend) "Legende ausblenden" else "Legende einblenden"
            )
        }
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
        listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEachIndexed { index, label ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                        .copy(alpha = if (index + 1 in workDays) 1f else FREE_DAY_ALPHA)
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
    // Free days step back unless there is something to see
    val isSubdued = !day.isRegularWorkDay && marks.isEmpty() && !isToday && !isSelected
    val description = "${TimeUtils.formatDateDisplay(day.date)}${if (isToday) ", heute" else ""}" +
        "${if (day.isRegularWorkDay) "" else ", kein Arbeitstag"}: " +
        day.details().joinToString()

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
            .then(
                when {
                    isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape)
                    isToday -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    else -> Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val number = @Composable {
            Text(
                day.date.takeLast(2).trimStart('0'),
                fontSize = 14.sp,
                lineHeight = NUMBER_LINE,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = LocalContentColor.current.copy(alpha = if (isSubdued) FREE_DAY_ALPHA else 1f)
            )
        }
        val letters = @Composable {
            if (marks.isNotEmpty()) {
                Text(
                    marks.joinToString("+") { it.letter },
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

/** One tinted label per mark; its bold first letter is the one shown in the day cells. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.testTag("calendar_legend")
    ) {
        listOf(DayMark.WORK, DayMark.VACATION, DayMark.SICK, DayMark.SPECIAL, DayMark.HOLIDAY).forEach { mark ->
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Black)) { append(mark.label.take(1)) }
                    append(mark.label.drop(1))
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
            Text("Ort unbekannt", fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.sp)
        }
    }
}

@Composable
internal fun DayMark.color(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) light else dark
