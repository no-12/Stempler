package net.no_12.stempler.ui.components

import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.MAX_PAID_OUT_HOURS
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.util.Dates
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.domain.VacationAccount
import net.no_12.stempler.domain.VacationAccounts
import net.no_12.stempler.domain.WorkSchedule
import net.no_12.stempler.util.parseDecimal

private fun formatHours(hours: Double) = TimeUtils.formatDays(hours)

private fun WorkSchedule.titleOf(period: WorkPeriod) = rangeLabel(period).let { range ->
    if (period.name.isBlank()) range else "${period.name}, ${range.replaceFirstChar { it.lowercase() }}"
}

private fun WorkPeriod.leftoverText() = when (leftoverExpiry) {
    null -> "Rest verfällt nie"
    LeftoverExpiry.YEAR_END -> "Rest verfällt am Jahresende"
    else -> "Rest bis ${LeftoverExpiry.format(leftoverExpiry)}"
}

private fun WorkPeriod.summary() =
    "${formatHours(dailyTargetHours)} Std. / Tag, ${TimeUtils.formatWorkDaysSummary(TimeUtils.parseWorkDaysCsv(regularWorkDaysCsv))}"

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
        hint = "Ändert sich etwas, lege einen neuen Zeitraum an. Frühere Tage rechnen dann weiter mit den alten Werten. Zum Korrigieren auf einen Zeitraum tippen.",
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

/** @param extraDays null hides the correction of the vacation */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkPeriodDialog(
    period: WorkPeriod,
    others: List<WorkPeriod>,
    locations: List<WorkLocation>,
    today: String,
    onDismiss: () -> Unit,
    onSave: (WorkPeriod, extraDays: Map<Int, Double>?) -> Unit,
    extraDays: Map<Int, Double>? = null,
    firstYear: Int? = null
) {
    var name by rememberSaveable { mutableStateOf(period.name) }
    var isNewEmployer by rememberSaveable { mutableStateOf(period.isNewEmployer) }
    var validFrom by rememberSaveable { mutableStateOf(period.validFrom) }
    var validUntil by rememberSaveable { mutableStateOf(period.validUntil) }
    var hours by rememberSaveable { mutableStateOf(TimeUtils.formatForInput(period.dailyTargetHours)) }
    var workDays by rememberSaveable { mutableStateOf(TimeUtils.parseWorkDaysCsv(period.regularWorkDaysCsv)) }
    var rounding by rememberSaveable { mutableStateOf(period.roundingMode) }
    var federalState by rememberSaveable { mutableStateOf(period.federalState) }
    var leftoverExpiry by rememberSaveable { mutableStateOf(period.leftoverExpiry) }
    var primaryWorkplaceId by rememberSaveable { mutableStateOf(period.primaryWorkplaceId) }
    var vacation by rememberSaveable { mutableStateOf(period.yearlyVacationAllowance.toString()) }
    var paidOut by rememberSaveable { mutableStateOf(if (period.paidOutHours == 0.0) "" else TimeUtils.formatForInput(period.paidOutHours)) }
    var extraTexts by rememberSaveable { mutableStateOf(extraDays.orEmpty().mapValues { formatSigned(it.value) }) }

    var showMore by rememberSaveable {
        mutableStateOf(
            period.name.isNotBlank() || period.validUntil != null || (period.isNewEmployer && period.id != 0L) ||
                period.paidOutHours > 0 || !extraDays.isNullOrEmpty()
        )
    }

    val parsedExtra = extraTexts.mapValues { parseExtraDays(it.value) }
    val parsedPaidOut = if (paidOut.isBlank()) 0.0 else parseDecimal(paidOut)?.takeIf { it in 0.0..MAX_PAID_OUT_HOURS }
    val parsedHours = parseDecimal(hours)?.takeIf { it > 0 && it <= 24 }
    val parsedVacation = vacation.trim().toIntOrNull()?.takeIf { it in 0..366 }
    // Only the first period can have no start
    val isFirst = period.id != 0L && others.none { it.validFrom.orEmpty() < period.validFrom.orEmpty() }
    val next = others.firstOrNull().takeIf { isFirst }?.validFrom
    val dateError = when {
        others.any { it.validFrom == validFrom } -> "An diesem Tag beginnt schon ein anderer Zeitraum"
        next != null && validFrom.orEmpty() > next ->
            "Muss vor dem nächsten Zeitraum (${TimeUtils.formatShortDate(next)}) liegen"
        else -> null
    }
    val nextStart = others.mapNotNull { it.validFrom }.filter { it > validFrom.orEmpty() }.minOrNull()
    val endError = validUntil?.let { end ->
        when {
            end < validFrom.orEmpty() -> "Muss nach dem Beginn liegen"
            nextStart != null && end >= nextStart -> "Am ${TimeUtils.formatShortDate(nextStart)} beginnt schon der nächste Zeitraum"
            else -> null
        }
    }

    val isMoreNeeded = endError != null || parsedPaidOut == null || parsedExtra.values.any { it == null }
    FullSizeForm(
        title = if (period.id == 0L) "Neuer Zeitraum" else "Zeitraum bearbeiten",
        onDismiss = onDismiss,
        confirmText = "Speichern",
        onConfirm = {
            if (parsedHours == null || parsedVacation == null || parsedPaidOut == null) return@FullSizeForm
            onSave(
                period.copy(
                    validFrom = validFrom,
                    dailyTargetHours = parsedHours,
                    regularWorkDaysCsv = workDays.sorted().joinToString(","),
                    roundingMode = rounding,
                    federalState = federalState,
                    yearlyVacationAllowance = parsedVacation,
                    leftoverExpiry = leftoverExpiry,
                    primaryWorkplaceId = primaryWorkplaceId,
                    name = name.trim(),
                    isNewEmployer = isNewEmployer && !isFirst,
                    validUntil = validUntil,
                    paidOutHours = parsedPaidOut
                ),
                extraDays?.let { parsedExtra.mapValues { it.value ?: 0.0 } }
            )
        },
        confirmEnabled = dateError == null && endError == null && parsedHours != null && parsedVacation != null &&
            parsedPaidOut != null && parsedExtra.values.none { it == null } && workDays.isNotEmpty(),
        confirmTestTag = "save_period",
        hasChanges = hasChanged(
            name, isNewEmployer, validFrom, validUntil, hours, workDays.sorted(), rounding, federalState, leftoverExpiry,
            primaryWorkplaceId, vacation, paidOut, extraTexts.toSortedMap()
        )
    ) {
        DateField(
            label = if (isFirst) "Beginn (optional)" else "Gültig ab",
            date = validFrom ?: today,
            onDateChange = { validFrom = it },
            modifier = Modifier.fillMaxWidth().testTag("period_valid_from"),
            displayText = validFrom?.let { TimeUtils.formatShortDate(it) } ?: "Von Anfang an"
        )
        if (dateError != null) {
            ErrorText(dateError, modifier = Modifier.testTag("period_date_error"))
        }
        if (isFirst) {
            if (validFrom != null) {
                TextButton(
                    onClick = { validFrom = null },
                    modifier = Modifier.testTag("period_clear_start")
                ) { Text("Beginn entfernen") }
            }
            HintText(
                "Trage hier deinen Jobbeginn ein, wenn du mitten im Jahr angefangen hast. Davor gibt es kein Soll und keinen Urlaub."
            )
        }

        FormSection("Arbeitszeit")
        OutlinedTextField(
            value = hours,
            onValueChange = { hours = it },
            label = { Text("Soll-Stunden / Tag") },
            singleLine = true,
            isError = parsedHours == null,
            supportingText = if (parsedHours == null) {
                { Text("Bitte eine Zahl bis 24 eingeben, z. B. 7,5") }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().testTag("period_hours")
        )

        Text("Arbeitstage", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEachIndexed { index, label ->
                val day = index + 1
                FilterChip(
                    selected = day in workDays,
                    onClick = { workDays = if (day in workDays) workDays - day else workDays + day },
                    label = { Text(label) },
                    modifier = Modifier.testTag("period_day_$day")
                )
            }
        }

        DropdownField(
            label = "Rundung",
            options = RoundingMode.values().toList(),
            selected = rounding,
            optionLabel = { it.displayName },
            onSelect = { rounding = it },
            testTag = "period_rounding",
            optionTestTag = { "rounding_${it.name}" }
        )

        FormSection("Urlaub")
        OutlinedTextField(
            value = vacation,
            onValueChange = { vacation = it },
            label = { Text("Urlaubstage / Jahr") },
            singleLine = true,
            isError = parsedVacation == null,
            supportingText = {
                Text(
                    if (parsedVacation == null) "Bitte ganze Tage eingeben, z. B. 30"
                    else "= ${TimeUtils.formatDays(parsedVacation / 12.0)} Tage pro Monat"
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("period_vacation")
        )
        DropdownField(
            label = "Resturlaub verfällt",
            options = listOf(
                LeftoverExpiry.YEAR_END,
                leftoverExpiry?.takeIf { it != LeftoverExpiry.YEAR_END } ?: LeftoverExpiry.DEFAULT,
                null
            ),
            selected = leftoverExpiry,
            optionLabel = {
                when (it) {
                    null -> "Nie"
                    LeftoverExpiry.YEAR_END -> "Am Jahresende"
                    else -> "Im Folgejahr nach einem Stichtag"
                }
            },
            onSelect = { leftoverExpiry = it },
            testTag = "period_leftover",
            optionTestTag = {
                when (it) {
                    null -> "leftover_never"
                    LeftoverExpiry.YEAR_END -> "leftover_year_end"
                    else -> "leftover_date"
                }
            }
        )
        leftoverExpiry?.takeIf { it != LeftoverExpiry.YEAR_END }?.let { expiry ->
            // Only day and month count
            DateField(
                label = "Stichtag im Folgejahr",
                date = checkNotNull(LeftoverExpiry.dateIn(Dates.yearOf(today) + 1, expiry)),
                onDateChange = { leftoverExpiry = it.takeLast(5) },
                modifier = Modifier.fillMaxWidth().testTag("period_leftover_date"),
                displayText = LeftoverExpiry.format(expiry)
            )
        }

        FormSection("Feiertage")
        DropdownField(
            label = "Bundesland",
            options = listOf(null) + FederalState.values(),
            selected = federalState,
            optionLabel = { it?.displayName ?: "Nur bundesweite Feiertage" },
            onSelect = { federalState = it },
            testTag = "period_federal_state",
            optionTestTag = { "federal_state_${it?.name ?: "none"}" },
            supportingText = "Feiertage, die nur in manchen Gemeinden gelten (z. B. Mariä Himmelfahrt in Bayern), bitte als Sonderurlaub eintragen."
        )

        FormSection("Steuer")
        // May be archived meanwhile
        val workplaces = locations.filter { !it.isHome }.sortedBy { it.isArchived }
        DropdownField(
            label = "Erste Tätigkeitsstätte",
            options = listOf(null) + workplaces.map { it.id },
            selected = primaryWorkplaceId,
            optionLabel = { id -> workplaces.firstOrNull { it.id == id }?.label ?: "Keine" },
            onSelect = { primaryWorkplaceId = it },
            testTag = "period_primary_workplace",
            optionTestTag = { "primary_workplace_${it ?: "none"}" },
            supportingText = "Der Ort, dem dein Arbeitgeber dich dauerhaft zugeordnet hat. Wichtig für die Entfernungspauschale."
        )

        HorizontalDivider()
        val isMoreShown = showMore || isMoreNeeded
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (isMoreShown) "Ausblenden" else "Einblenden") { showMore = !isMoreShown }
                .padding(vertical = 8.dp)
                .testTag("period_more")
        ) {
            Column(Modifier.weight(1f)) {
                Text("Weitere Angaben", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                HintText(if (extraDays == null) "Name, Ende und ausgezahlte Überstunden" else "Name, Ende, Arbeitgeberwechsel, Auszahlung und Urlaubskorrektur")
            }
            Icon(if (isMoreShown) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
        }
        if (isMoreShown) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name (optional)") },
                singleLine = true,
                supportingText = { Text("Z. B. der Arbeitgeber oder „Teilzeit“") },
                modifier = Modifier.fillMaxWidth().testTag("period_name")
            )
            DateField(
                label = "Ende (optional)",
                date = validUntil ?: maxOf(today, validFrom.orEmpty()),
                onDateChange = { validUntil = it },
                modifier = Modifier.fillMaxWidth().testTag("period_valid_until"),
                displayText = validUntil?.let { TimeUtils.formatShortDate(it) } ?: "Offen"
            )
            if (endError != null) ErrorText(endError, modifier = Modifier.testTag("period_end_error"))
            if (validUntil != null) {
                TextButton(
                    onClick = { validUntil = null },
                    modifier = Modifier.testTag("period_clear_end")
                ) { Text("Ende entfernen") }
                HintText("Der letzte Tag, der noch zählt. Danach gibt es kein Soll und keinen Urlaub, bis ein neuer Zeitraum beginnt.")
            }
            if (!isFirst) {
                SwitchRow(
                    title = "Neuer Arbeitgeber",
                    isChecked = isNewEmployer,
                    onChange = { isNewEmployer = it },
                    testTag = "period_new_employer",
                    hint = "Der Resturlaub beginnt an diesem Tag bei null, auch wenn vorher zu viel genommen wurde. Was offen war, muss der alte Arbeitgeber in der Regel auszahlen."
                )
            }
            OutlinedTextField(
                value = paidOut,
                onValueChange = { paidOut = it },
                label = { Text("Ausgezahlte Überstunden (optional)") },
                singleLine = true,
                isError = parsedPaidOut == null,
                supportingText = {
                    Text(
                        if (parsedPaidOut == null) "Bitte eine Zahl eingeben, z. B. 40 oder 12,5"
                        else "Alle Stunden zusammen. Sie werden in der Übersicht unter „Gesamt“ abgezogen."
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("period_paid_out")
            )
            if (extraDays != null) {
                val currentYear = Dates.yearOf(today)
                val startYear = validFrom?.let(Dates::yearOf) ?: minOf(firstYear ?: currentYear, currentYear)
                val endYear = (validUntil ?: nextStart?.let { Dates.plusDays(it, -1) })?.let(Dates::yearOf)
                ExtraDaysFields(
                    texts = extraTexts,
                    years = startYear..(endYear ?: maxOf(startYear, currentYear + 1)),
                    onChange = { extraTexts = it }
                )
            }
        }
    }
}

@Composable
private fun FormSection(title: String) {
    HorizontalDivider()
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

private fun parseExtraDays(text: String): Double? =
    if (text.isBlank()) 0.0 else parseDecimal(text)?.takeIf { it in -366.0..366.0 }

@Composable
private fun ExtraDaysFields(texts: Map<Int, String>, years: IntRange, onChange: (Map<Int, String>) -> Unit) {
    var showYears by remember { mutableStateOf(false) }
    val newYears = years.reversed() - texts.keys

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Urlaubskorrektur", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
        Box {
            TextButton(
                onClick = { showYears = true },
                enabled = newYears.isNotEmpty(),
                modifier = Modifier.testTag("period_add_extra")
            ) { Text("Jahr hinzufügen") }
            DropdownMenu(expanded = showYears, onDismissRequest = { showYears = false }) {
                newYears.forEach { year ->
                    DropdownMenuItem(
                        text = { Text("$year") },
                        onClick = {
                            onChange(texts + (year to ""))
                            showYears = false
                        },
                        modifier = Modifier.testTag("extra_year_$year")
                    )
                }
            }
        }
    }
    texts.toSortedMap().forEach { (year, text) ->
        val isInvalid = parseExtraDays(text) == null
        OutlinedTextField(
            value = text,
            onValueChange = { onChange(texts + (year to it)) },
            label = { Text("Zusatztage $year") },
            singleLine = true,
            isError = isInvalid,
            supportingText = when {
                isInvalid -> ({ Text("Bitte eine Zahl eingeben, z. B. 2 oder -1,5") })
                year !in years -> ({ Text("Liegt nicht in diesem Zeitraum und zählt deshalb nicht") })
                else -> null
            },
            trailingIcon = { DeleteButton("Korrektur für $year entfernen", { onChange(texts - year) }, "remove_extra_$year") },
            modifier = Modifier.fillMaxWidth().testTag("period_extra_$year")
        )
    }
    if (texts.isNotEmpty()) {
        HintText("Z. B. 2 oder -1,5. Nicht genommener Urlaub wird automatisch übertragen, nur Resturlaub aus der Zeit vor deinem ersten Eintrag gehört hierher.")
    }
}

@Composable
fun VacationCard(accounts: VacationAccounts, initialYear: Int) {
    var year by rememberSaveable { mutableIntStateOf(initialYear) }
    val account = accounts.of(year)

    AppCard(
        modifier = Modifier.testTag("vacation_card"),
        title = "Urlaubsanspruch",
        actions = { PeriodSwitcher("$year", PeriodUnit.YEAR, { year += it }, testTag = "vacation_year", fill = false) },
        spacing = 4.dp
    ) {
        Text(
            "${TimeUtils.formatDays(account.total)} Tage",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("vacation_total")
        )
        HintText(account.breakdown(), modifier = Modifier.testTag("vacation_breakdown"))
        HintText("Korrigieren kannst du den Urlaub oben im Zeitraum unter „Weitere Angaben“.")
    }
}

private fun VacationAccount.breakdown(): String = buildString {
    append("${TimeUtils.formatDays(fromPeriods)} aus Arbeitszeit")
    if (leftover > 0) {
        append(" + ${TimeUtils.formatDays(leftover - expired)} Resturlaub")
        val notes = listOfNotNull(
            "voraussichtlich".takeIf { isPreliminary },
            leftoverUntil?.let {
                val day = TimeUtils.formatDayAndMonth(it)
                if (expired > 0) "${TimeUtils.formatDays(expired)} am $day verfallen" else "bis $day"
            }
        )
        if (notes.isNotEmpty()) append(notes.joinToString(", ", " (", ")"))
    }
    if (leftover < 0) append(" − ${TimeUtils.formatDays(-leftover)} im Vorjahr zu viel genommen")
    if (lostAtChange < 0) append(" + ${TimeUtils.formatDays(-lostAtChange)} Ausgleich beim Arbeitgeberwechsel")
    if (lostAtChange > 0) append(" − ${TimeUtils.formatDays(lostAtChange)} beim Arbeitgeberwechsel")
    if (extra != 0.0) append(" ${if (extra > 0) "+" else "−"} ${TimeUtils.formatDays(Math.abs(extra))} Zusatztage")
    changeNote()?.let { append(", $it") }
}

/** Null unless days are lost at a future change of employer. */
fun VacationAccount.changeNote(): String? = employerChange?.takeIf { openUntilChange > 0 }?.let {
    "davon ${TimeUtils.formatDays(openUntilChange)} nur vor dem Arbeitgeberwechsel am ${TimeUtils.formatDayAndMonth(it)}"
}

private fun formatSigned(days: Double) = (if (days > 0) "+" else "") + TimeUtils.formatForInput(days)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> DropdownField(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    testTag: String,
    optionTestTag: (T) -> String,
    supportingText: String? = null
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = optionLabel(selected),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            supportingText = supportingText?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .testTag(testTag)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                    modifier = Modifier.testTag(optionTestTag(option))
                )
            }
        }
    }
}
