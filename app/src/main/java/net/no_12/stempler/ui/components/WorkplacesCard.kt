package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import net.no_12.stempler.R
import net.no_12.stempler.domain.CommuteSummary
import net.no_12.stempler.domain.HomeOffice
import net.no_12.stempler.domain.HomeOfficeSummary
import net.no_12.stempler.domain.PlaceDays
import net.no_12.stempler.ui.LocalOpenSettings
import net.no_12.stempler.ui.SettingsPage
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.daysText
import net.no_12.stempler.ui.detail
import net.no_12.stempler.ui.details
import net.no_12.stempler.ui.distanceText
import net.no_12.stempler.ui.label
import net.no_12.stempler.ui.name
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings

/** Only the days per place, for more than a year. */
@Composable
fun PlaceDaysCard(places: List<PlaceDays>, unknownPlaceDays: Int) {
    val allDays = places.sumOf { it.days } + unknownPlaceDays
    AppCard(modifier = Modifier.testTag("place_days_card"), title = stringResource(R.string.places)) {
        if (allDays == 0) HintText(stringResource(R.string.no_work_days))
        places.forEach { Column { WorkplaceRow(it.name.asString(), it.days, allDays) } }
        if (unknownPlaceDays > 0) UnknownPlaceRow(unknownPlaceDays)
        HintText(stringResource(R.string.places_year_hint))
    }
}

/** @param hasPrimaryWorkplace false if none is set for the whole time */
@Composable
fun WorkplacesCard(commutes: List<CommuteSummary>, homeOffice: HomeOfficeSummary, hasPrimaryWorkplace: Boolean, unknownPlaceDays: Int) {
    val openSettings = LocalOpenSettings.current
    var showInfo by rememberSaveable { mutableStateOf(false) }
    val (primary, others) = commutes.partition { it.isPrimary }
    // One day can have several places
    val allDays = commutes.sumOf { it.totalDays } + homeOffice.totalDays + unknownPlaceDays
    val showHomes = commutes.distinctBy { it.home?.id }.size > 1

    AppCard(
        modifier = Modifier.testTag("workplaces_card"),
        title = stringResource(R.string.places_and_tax),
        actions = {
            InfoToggle(stringResource(R.string.explanation), showInfo, { showInfo = !showInfo }, "tax_info_toggle")
        }
    ) {
        if (allDays == 0) HintText(stringResource(R.string.no_work_days))

        CommuteGroup(stringResource(R.string.primary_workplace), primary, allDays, showHomes)
        if (homeOffice.totalDays > 0) {
            Column(modifier = Modifier.testTag("home_office_row")) {
                WorkplaceRow(stringResource(R.string.home_office), homeOffice.totalDays, allDays)
                homeOffice.detail?.let { HintText(it.asString()) }
            }
        }
        CommuteGroup(if (hasPrimaryWorkplace) stringResource(R.string.other_places) else stringResource(R.string.commutes), others, allDays, showHomes)

        if (unknownPlaceDays > 0) {
            Column {
                UnknownPlaceRow(unknownPlaceDays)
                if (LocalShowPlaceWarnings.current) HintText(stringResource(R.string.unknown_place_hint))
            }
        }

        if (!hasPrimaryWorkplace && commutes.isNotEmpty()) {
            HintText(
                stringResource(R.string.primary_workplace_question),
                Modifier.testTag("primary_workplace_hint")
            )
            OutlinedButton(
                onClick = { openSettings(SettingsPage.WORKING_TIME) },
                modifier = Modifier.testTag("open_primary_workplace")
            ) { Text(stringResource(R.string.set_in_period)) }
        }
        if (commutes.any { it.isRoadMissing }) {
            OutlinedButton(
                onClick = { openSettings(SettingsPage.PLACES) },
                modifier = Modifier.testTag("open_road_distances")
            ) { Text(stringResource(R.string.add_missing_roads)) }
        }
        if (homeOffice.days > HomeOffice.MAX_DAYS_PER_YEAR) {
            HintText(stringResource(R.string.home_office_limit, HomeOffice.MAX_DAYS_PER_YEAR))
        }
        if (showInfo) TaxInfo()
    }
}

@Composable
private fun UnknownPlaceRow(days: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("unknown_place_row")) {
        UnknownPlace(Modifier.weight(1f), MaterialTheme.typography.bodyMedium)
        Text(daysText(days).asString(), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TaxInfo() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("tax_info")) {
        HorizontalDivider()
        HintText(stringResource(R.string.tax_info_help))
        HintText(stringResource(R.string.tax_info_km))
        HintText(stringResource(R.string.tax_info_one_way))
        HintText(stringResource(R.string.tax_info_travel))
        HintText(stringResource(R.string.tax_info_home_office))
    }
}

@Composable
private fun CommuteGroup(title: String, commutes: List<CommuteSummary>, allDays: Int, showHomes: Boolean) {
    if (commutes.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    commutes.forEach { commute ->
        Column {
            WorkplaceRow(commute.location.label.asString(), commute.totalDays, allDays, commute.distanceText?.asString(), commute.isRoadMissing)
            if (showHomes) commute.home?.let { HintText(stringResource(R.string.from_place, it.label.asString())) }
            commute.details.forEach { HintText(it.asString()) }
        }
    }
}

@Composable
private fun WorkplaceRow(name: String, days: Int, allDays: Int, distance: String? = null, isMissing: Boolean = false) {
    val share = days.toFloat() / allDays
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        distance?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            daysText(days).asString(),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 64.dp)
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        LinearProgressIndicator(
            progress = { share },
            modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
            trackColor = MaterialTheme.colorScheme.surface
        )
        Text(
            "${(share * 100).roundToInt()} %",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 64.dp)
        )
    }
}
