package net.no_12.stempler.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.ui.components.SwitchRow
import net.no_12.stempler.ui.components.TransportChips
import net.no_12.stempler.ui.components.BackupSection
import net.no_12.stempler.ui.components.HintText
import net.no_12.stempler.ui.components.AppCard
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.findByTag
import net.no_12.stempler.data.model.normalizeTagUid
import net.no_12.stempler.ui.TagTarget
import net.no_12.stempler.ui.components.LocationTagReader
import net.no_12.stempler.ui.components.LocationsCard
import net.no_12.stempler.ui.components.VacationCard
import net.no_12.stempler.ui.components.WorkPeriodsCard
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.ui.theme.ThemeMode
import net.no_12.stempler.util.Dates

@Composable
fun ProfileTab(viewModel: ProfileViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(
        state = state ?: return,
        onAppearanceChange = viewModel::setAppearance,
        onSavePeriod = viewModel::savePeriod,
        onDeletePeriod = viewModel::deletePeriod,
        onSaveVacationAdjustment = viewModel::saveVacationAdjustment,
        onLocateDevice = viewModel::locateDevice,
        onDefaultTransportationChange = viewModel::setDefaultTransportation,
        onRemoveTag = viewModel::removeTag,
        onSaveLocation = viewModel::saveLocation,
        onDeleteLocation = viewModel::deleteLocation,
        onRestoreLocation = viewModel::restoreLocation,
        onStartReadingTag = viewModel::startReadingTag,
        onStopReadingTag = viewModel::stopReadingTag,
        backupSection = { BackupSection() }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onAppearanceChange: (Appearance) -> Unit,
    onSavePeriod: (WorkPeriod) -> Unit,
    onDeletePeriod: (WorkPeriod) -> Unit,
    onSaveVacationAdjustment: (year: Int, days: Double) -> Unit,
    onLocateDevice: suspend () -> Pair<Double, Double>?,
    onDefaultTransportationChange: (Transport) -> Unit,
    onRemoveTag: () -> Unit,
    onSaveLocation: (WorkLocation, roadKm: Map<Long, Double?>) -> Unit,
    onDeleteLocation: (WorkLocation) -> Unit,
    onRestoreLocation: (WorkLocation) -> Unit,
    onStartReadingTag: (TagTarget) -> String?,
    onStopReadingTag: () -> Unit,
    backupSection: @Composable () -> Unit = {}
) {
    val today = state.today
    val profile = state.profile
    val schedule = state.schedule
    val vacationAccounts = state.vacationAccounts
    val locations = state.locations
    val roadDistances = state.roadDistances
    val deviceCoordinates = state.deviceCoordinates
    val tagReading = state.tagReading
    val appearance = state.appearance
    // Also in the background: a tag scanned later is meant to stamp
    LifecycleStartEffect(Unit) {
        onStopOrDispose { onStopReadingTag() }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            LocationsCard(
                locations = locations,
                roadDistances = roadDistances,
                tagReader = LocationTagReader(
                    isReading = tagReading.target == TagTarget.EditedLocation,
                    readUid = tagReading.uidForLocation,
                    start = { onStartReadingTag(TagTarget.EditedLocation) },
                    stop = onStopReadingTag
                ),
                deviceCoordinates = deviceCoordinates,
                onLocateDevice = onLocateDevice,
                onSave = onSaveLocation,
                onDelete = onDeleteLocation,
                onRestore = onRestoreLocation
            )
        }

        item {
            WorkPeriodsCard(
                schedule = schedule,
                locations = locations,
                today = today,
                onSave = onSavePeriod,
                onDelete = onDeletePeriod
            )
        }

        item {
            VacationCard(
                accounts = vacationAccounts,
                initialYear = Dates.yearOf(today),
                onSaveAdjustment = onSaveVacationAdjustment
            )
        }

        item {
            AppCard(modifier = Modifier.testTag("transport_card"), title = "Transportmittel") {
                HintText("Dein Standard für den Arbeitsweg, z. B. beim Stempeln per NFC.")
                TransportChips(profile.defaultTransportation, onDefaultTransportationChange, tagPrefix = "profile")
            }
        }

        item {
            AppCard(title = "Tag ohne festen Ort", icon = Icons.Default.Nfc) {
                HintText("Optional, z. B. für deinen Einlass-Chip: Den Arbeitsort bestimmt dann der Standort. Tags für feste Orte liest du oben beim Arbeitsort ein. Ist nirgends ein Tag hinterlegt, reagiert die App nicht auf NFC.")

                val isReading = tagReading.target == TagTarget.AnyPlace
                val hasTag = normalizeTagUid(profile.registeredTagUid).isNotEmpty()
                Text(
                    when {
                        isReading -> "Tag ans Handy halten …"
                        hasTag -> profile.registeredTagUid
                        else -> "Kein Tag"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("profile_tag")
                )
                locations.findByTag(profile.registeredTagUid)?.let {
                    HintText("Dieser Tag gehört zu '${it.name}' und stempelt dort.")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { if (isReading) onStopReadingTag() else onStartReadingTag(TagTarget.AnyPlace) },
                        modifier = Modifier.testTag("learn_tag_button")
                    ) { Text(if (isReading) "Nicht einlesen" else "Tag einlesen") }
                    if (hasTag && !isReading) {
                        OutlinedButton(onClick = onRemoveTag, modifier = Modifier.testTag("remove_tag_button")) {
                            Text("Entfernen")
                        }
                    }
                }
            }
        }

        item {
            AppCard(modifier = Modifier.testTag("appearance_card"), title = "Darstellung") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = mode == appearance.themeMode,
                            onClick = { onAppearanceChange(appearance.copy(themeMode = mode)) },
                            shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                            modifier = Modifier.testTag("theme_${mode.name}")
                        ) { Text(mode.label) }
                    }
                }
                SwitchRow(
                    title = "Vor unbekanntem Arbeitsort warnen",
                    isChecked = appearance.showPlaceWarnings,
                    onChange = { onAppearanceChange(appearance.copy(showPlaceWarnings = it)) },
                    testTag = "place_warnings_switch",
                    hint = "Ausgeschaltet steht „Arbeitsort unbekannt“ nur noch unauffällig am Eintrag und in der Übersicht."
                )
            }
        }

        item { backupSection() }
    }
}
