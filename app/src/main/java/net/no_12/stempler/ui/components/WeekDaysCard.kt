package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.no_12.stempler.R
import net.no_12.stempler.domain.DayHours
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.dayOfWeekName
import net.no_12.stempler.ui.label
import net.no_12.stempler.util.TimeUtils

@Composable
fun WeekDaysCard(days: List<DayHours>) {
    val fullBar = maxOf(days.maxOf { maxOf(it.targetHours, it.workedHours) }, 1.0)

    AppCard(modifier = Modifier.testTag("week_days_card"), title = stringResource(R.string.days_title)) {
        days.forEach { (day, worked) ->
            val isWorked = day.workedMinutes != null
            val notes = (listOfNotNull(day.holiday?.label) + day.absences.map { it.label }).map { it.asString() }
            Column(
                Modifier
                    .alpha(if (day.isRegularWorkDay || isWorked) 1f else 0.5f)
                    .testTag("week_day_${day.date}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "${dayOfWeekName(day.date).asString()}, ${TimeUtils.formatDayAndMonth(day.date)}",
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
                        if (isWorked) TimeUtils.formatDuration(worked) else "–",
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
