package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.WorkSession
import com.example.util.CalendarDay
import com.example.util.Overview
import com.example.util.TimeUtils
import com.example.util.WorkSchedule

/** The working time of every day of a week, with absences and public holidays. */
@Composable
fun WeekDaysCard(days: List<CalendarDay>, sessions: List<WorkSession>, schedule: WorkSchedule) {
    val hours = days.map { day -> Overview.roundedHours(sessions.filter { it.date == day.date }, schedule) }
    // A full bar is the target, or the longest day if that is more
    val fullBar = maxOf(days.maxOf { schedule.settingsAt(it.date).dailyTargetHours }, hours.max(), 1.0)

    AppCard(modifier = Modifier.testTag("week_days_card"), title = "Tage") {
        days.zip(hours).forEach { (day, worked) ->
            val isWorked = day.workedMinutes != null
            val notes = listOfNotNull(day.holiday) +
                day.absences.map { it.type.displayName + if (it.isHalfDay) " (halber Tag)" else "" }
            Column(
                Modifier
                    // Days off stay in the background, as in the calendar
                    .alpha(if (day.isRegularWorkDay || isWorked) 1f else 0.5f)
                    .testTag("week_day_${day.date}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "${TimeUtils.getDayOfWeekDisplay(day.date).take(2)}, ${TimeUtils.formatDayAndMonth(day.date)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.widthIn(min = 72.dp)
                    )
                    LinearProgressIndicator(
                        progress = { (worked / fullBar).toFloat() },
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                        trackColor = MaterialTheme.colorScheme.surface,
                        drawStopIndicator = {}
                    )
                    Text(
                        if (isWorked) TimeUtils.formatDecimalHours(worked) else "–",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = 60.dp)
                    )
                }
                if (notes.isNotEmpty()) HintText(notes.joinToString(" · "))
            }
        }
    }
}
