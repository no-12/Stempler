package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import net.no_12.stempler.R
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.monthName

class PeriodJump(val shown: YearMonth, val years: IntRange, val onSelect: (YearMonth) -> Unit)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeriodPickerDialog(unit: PeriodUnit, jump: PeriodJump, onDismiss: () -> Unit) {
    val shown = jump.shown
    var year by rememberSaveable { mutableIntStateOf(shown.year) }

    fun select(month: YearMonth) {
        jump.onSelect(month)
        onDismiss()
    }

    AppDialog(title = if (unit == PeriodUnit.YEAR) stringResource(R.string.choose_year) else stringResource(R.string.choose_month), onDismiss = onDismiss) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            jump.years.forEach { option ->
                FilterChip(
                    selected = option == year,
                    onClick = { if (unit == PeriodUnit.YEAR) select(shown.withYear(option)) else year = option },
                    label = { Text("$option") },
                    modifier = Modifier.testTag("pick_year_$option")
                )
            }
        }
        if (unit != PeriodUnit.YEAR) {
            HorizontalDivider()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
                (1..12).map { YearMonth.of(year, it) }.forEach { month ->
                    FilterChip(
                        selected = month == shown,
                        onClick = { select(month) },
                        label = {
                            Text(monthName(month).asString(), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1)
                        },
                        modifier = Modifier.weight(1f).testTag("pick_month_${month.monthValue}")
                    )
                }
            }
        }
    }
}
