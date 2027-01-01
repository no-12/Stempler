package net.no_12.stempler.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.VacationAdjustment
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
import net.no_12.stempler.ui.components.SettingsPageCard
import net.no_12.stempler.ui.components.VacationCard
import net.no_12.stempler.ui.components.WorkPeriodsCard
import net.no_12.stempler.ui.components.shortSummary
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
        onSaveVacationAdjustments = viewModel::saveVacationAdjustments,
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
    onSaveVacationAdjustments: (List<VacationAdjustment>) -> Unit,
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
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    BackHandler(enabled = page != null) { page = null }
    // A tag scanned later is meant to stamp
    LifecycleStartEffect(page) {
        onStopOrDispose { onStopReadingTag() }
    }

    val listContent: LazyListScope.() -> Unit = {
        when (page) {
            null -> {
                item {
                    SettingsPage.WORKING_TIME.Link(schedule.settingsAt(today).shortSummary()) { page = it }
                }
                item {
                    SettingsPage.PLACES.Link(locations.filter { !it.isArchived }.joinToString { it.name }) { page = it }
                }
                item {
                    SettingsPage.BACKUP.Link("Exportieren, importieren, täglich sichern") { page = it }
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
                    }
                }
            }

            SettingsPage.WORKING_TIME -> {
                item {
                    WorkPeriodsCard(
                        schedule = schedule,
                        vacationAccounts = vacationAccounts,
                        locations = locations,
                        today = today,
                        onSave = onSavePeriod,
                        onDelete = onDeletePeriod
                    )
                }

                item {
                    VacationCard(
                        accounts = vacationAccounts,
                        schedule = schedule,
                        initialYear = Dates.yearOf(today),
                        onSaveAdjustments = onSaveVacationAdjustments
                    )
                }
            }

            SettingsPage.PLACES -> {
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
                        onRestore = onRestoreLocation,
                        showWarnings = appearance.showPlaceWarnings,
                        onShowWarningsChange = { onAppearanceChange(appearance.copy(showPlaceWarnings = it)) }
                    )
                }

                item {
                    AppCard(modifier = Modifier.testTag("transport_card"), title = "Transportmittel") {
                        HintText("Dein Standard für den Arbeitsweg, z. B. beim Stempeln per NFC.")
                        TransportChips(profile.defaultTransportation, onDefaultTransportationChange, tagPrefix = "profile")
                    }
                }

                item {
                    AppCard(title = "NFC-Chip ohne festen Ort", icon = Icons.Default.Nfc) {
                        HintText("Optional, z. B. für deinen Türöffner: Den Arbeitsort bestimmt dann der Standort. Chips für feste Orte liest du beim Arbeitsort ein.")

                        val isReading = tagReading.target == TagTarget.AnyPlace
                        val hasTag = normalizeTagUid(profile.registeredTagUid).isNotEmpty()
                        Text(
                            when {
                                isReading -> "Chip ans Handy halten …"
                                hasTag -> profile.registeredTagUid
                                else -> "Kein Chip"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("profile_tag")
                        )
                        locations.findByTag(profile.registeredTagUid)?.let {
                            HintText("Dieser Chip gehört zu '${it.name}' und stempelt dort.")
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { if (isReading) onStopReadingTag() else onStartReadingTag(TagTarget.AnyPlace) },
                                modifier = Modifier.testTag("learn_tag_button")
                            ) { Text(if (isReading) "Nicht einlesen" else "Chip einlesen") }
                            if (hasTag && !isReading) {
                                OutlinedButton(onClick = onRemoveTag, modifier = Modifier.testTag("remove_tag_button")) {
                                    Text("Entfernen")
                                }
                            }
                        }
                    }
                }
            }

            SettingsPage.BACKUP -> item { backupSection() }
        }
    }
    Column(Modifier.fillMaxSize()) {
        page?.let { PageHeader(it, onBack = { page = null }) }
        key(page) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("profile_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = listContent
            )
        }
    }
}

private enum class SettingsPage(val title: String, val icon: ImageVector) {
    WORKING_TIME("Arbeitszeit & Urlaub", Icons.Default.Schedule),
    PLACES("Arbeitsorte & Arbeitsweg", Icons.Default.LocationOn),
    BACKUP("Datensicherung", Icons.Default.Save)
}

@Composable
private fun SettingsPage.Link(summary: String, onOpen: (SettingsPage) -> Unit) =
    SettingsPageCard(title, icon, summary, onOpen = { onOpen(this) }, testTag = "settings_$name")

@Composable
private fun PageHeader(page: SettingsPage, onBack: () -> Unit) {
    Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
        }
        Text(page.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}
