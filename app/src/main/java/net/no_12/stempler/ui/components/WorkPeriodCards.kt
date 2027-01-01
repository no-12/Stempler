package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.util.TimeUtils

private fun WorkSchedule.titleOf(period: WorkPeriod) = rangeLabel(period).let { range ->
    if (period.name.isBlank()) range else "${period.name}, ${range.replaceFirstChar { it.lowercase() }}"
}

private fun WorkPeriod.leftoverText() = when (leftoverExpiry) {
    null -> "Rest verfällt nie"
    LeftoverExpiry.YEAR_END -> "Rest verfällt am Jahresende"
    else -> "Rest bis ${LeftoverExpiry.format(leftoverExpiry)}"
}

private fun WorkPeriod.summary() =
    "${TimeUtils.formatNumber(dailyTargetHours)} Std. / Tag, ${TimeUtils.formatWorkDaysSummary(TimeUtils.parseWorkDaysCsv(regularWorkDaysCsv))}"

private fun WorkPeriod.details() =
    "$yearlyVacationAllowance Urlaubstage / Jahr, ${leftoverText()} • ${roundingMode.displayName} • " +
        (federalState?.displayName ?: "bundesweite Feiertage")

fun WorkPeriod.shortSummary() = "${summary()} • $yearlyVacationAllowance Urlaubstage"

@Composable
fun FirstSetupCard(schedule: WorkSchedule, locations: List<WorkLocation>, today: String, onSave: (WorkPeriod) -> Unit) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    val period = schedule.settingsAt(today)
    AppCard(modifier = Modifier.testTag("first_setup_card"), title = "Passt deine Arbeitszeit?", spacing = 8.dp) {
        Text(period.summary(), style = MaterialTheme.typography.bodyMedium)
        HintText(period.details())
        HintText("Damit rechnet die App. Ändern kannst du es jederzeit in den Einstellungen.")
        OutlinedButton(onClick = { isEditing = true }, modifier = Modifier.testTag("first_setup_edit")) { Text("Anpassen") }
    }
    if (isEditing) {
        WorkPeriodDialog(
            period = period,
            others = schedule.periods.filter { it.id != period.id },
            locations = locations,
            today = today,
            onDismiss = { isEditing = false },
            onSave = { changed, _ ->
                onSave(changed)
                isEditing = false
            }
        )
    }
}

@Composable
fun WorkPeriodsCard(
    schedule: WorkSchedule,
    vacationAccounts: VacationAccounts,
    locations: List<WorkLocation>,
    today: String,
    onSave: (WorkPeriod, extraDays: Map<Int, Double>?) -> Unit,
    onDelete: (WorkPeriod) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf<WorkPeriod?>(null) }
    var deleting by rememberSaveable { mutableStateOf<WorkPeriod?>(null) }
    val current = schedule.periodAt(today)

    SettingsListCard(
        title = "Arbeitszeit",
        hint = "Ändert sich etwas, lege einen neuen Zeitraum an. Frühere Tage rechnen dann weiter mit den alten Werten.",
        onAdd = { editing = schedule.periods.last().copy(id = 0, validFrom = today, name = "", isNewEmployer = false, validUntil = null, paidOutHours = 0.0) },
        testTag = "work_periods_card",
        addTestTag = "add_period_button"
    ) {
        schedule.periods.asReversed().forEach { period ->
            SettingsRow(
                title = schedule.titleOf(period),
                badge = "Aktuell".takeIf { period == current },
                summary = period.summary(),
                details = period.details() +
                    " • Neuer Arbeitgeber".takeIf { period.isNewEmployer && period != schedule.periods.first() }.orEmpty() +
                    locations.firstOrNull { it.id == period.primaryWorkplaceId }?.let { " • Erste Tätigkeitsstätte: ${it.label}" }.orEmpty() +
                    if (period.paidOutHours > 0) " • Ausgezahlt: ${TimeUtils.formatDuration(period.paidOutHours)}" else "",
                onEdit = { editing = period },
                testTag = "period_${period.id}",
                action = {
                    if (schedule.periods.size > 1) {
                        DeleteButton("Zeitraum löschen", { deleting = period }, "delete_period_${period.id}")
                    }
                }
            )
        }
    }

    editing?.let { period ->
        WorkPeriodDialog(
            period = period,
            others = schedule.periods.filter { it.id != period.id },
            locations = locations,
            today = today,
            extraDays = vacationAccounts.extraDaysOf(period),
            firstYear = vacationAccounts.firstYear,
            onDismiss = { editing = null },
            onSave = { changed, extraDays ->
                onSave(changed, extraDays)
                editing = null
            }
        )
    }

    deleting?.let { period ->
        val before = schedule.periods.getOrNull(schedule.periods.indexOf(period) - 1)
        val consequence = when {
            before == null -> "Für diese Tage gelten dann die Werte des Zeitraums danach."
            before.validUntil == null -> "Für diese Tage gelten dann die Werte des Zeitraums davor."
            else -> "Nach dem ${TimeUtils.formatShortDate(before.validUntil)} gibt es dann kein Soll und keinen Urlaub, bis ein neuer Zeitraum beginnt."
        }
        val lost = listOfNotNull(
            "ausgezahlte Überstunden".takeIf { period.paidOutHours > 0 },
            "Urlaubskorrekturen".takeIf { vacationAccounts.extraDaysOf(period).isNotEmpty() }
        ).takeIf { it.isNotEmpty() }?.joinToString(" und ", "Eingetragene ", " gehen verloren. ").orEmpty()
        DeleteSettingDialog(
            title = "Zeitraum löschen?",
            text = "$consequence ${lost}Überstunden und Urlaub werden neu berechnet.",
            onConfirm = {
                onDelete(period)
                deleting = null
            },
            onDismiss = { deleting = null },
            confirmTestTag = "confirm_delete_period"
        )
    }
}
