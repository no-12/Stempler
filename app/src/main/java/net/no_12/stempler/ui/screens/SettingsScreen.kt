package net.no_12.stempler.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Coordinates
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.findByTag
import net.no_12.stempler.data.model.normalizeTagUid
import net.no_12.stempler.ui.SettingsPage
import net.no_12.stempler.ui.TagTarget
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.components.AppCard
import net.no_12.stempler.ui.components.BackupSection
import net.no_12.stempler.ui.components.ChoiceRow
import net.no_12.stempler.ui.components.HintText
import net.no_12.stempler.ui.components.LocationTagReader
import net.no_12.stempler.ui.components.LocationsCard
import net.no_12.stempler.ui.components.SettingsPageCard
import net.no_12.stempler.ui.components.TransportChips
import net.no_12.stempler.ui.components.WorkNotificationCard
import net.no_12.stempler.ui.components.WorkPeriodsCard
import net.no_12.stempler.ui.components.shortSummary
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.ui.theme.ThemeMode

@Composable
fun SettingsTab(page: MutableState<SettingsPage?>, viewModel: SettingsViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state ?: return,
        onAppearanceChange = viewModel::setAppearance,
        onNotificationsDenied = viewModel::onNotificationsDenied,
        onSavePeriod = viewModel::savePeriod,
        onDeletePeriod = viewModel::deletePeriod,
        onLocateDevice = viewModel::locateDevice,
        onDefaultTransportationChange = viewModel::setDefaultTransportation,
        onRemoveTag = viewModel::removeTag,
        onSaveLocation = viewModel::saveLocation,
        onDeleteLocation = viewModel::deleteLocation,
        onRestoreLocation = viewModel::restoreLocation,
        onStartReadingTag = viewModel::startReadingTag,
        onStopReadingTag = viewModel::stopReadingTag,
        backupSection = { BackupSection() },
        openPage = page
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onAppearanceChange: (Appearance) -> Unit,
    onNotificationsDenied: () -> Unit,
    onSavePeriod: (WorkPeriod, extraDays: Map<Int, Double>?) -> Unit,
    onDeletePeriod: (WorkPeriod) -> Unit,
    onLocateDevice: suspend () -> Coordinates?,
    onDefaultTransportationChange: (Transport) -> Unit,
    onRemoveTag: () -> Unit,
    onSaveLocation: (WorkLocation, roadKm: Map<Long, Double?>) -> Unit,
    onDeleteLocation: (WorkLocation) -> Unit,
    onRestoreLocation: (WorkLocation) -> Unit,
    onStartReadingTag: (TagTarget) -> UiText?,
    onStopReadingTag: () -> Unit,
    backupSection: @Composable () -> Unit = {},
    openPage: MutableState<SettingsPage?> = rememberSaveable { mutableStateOf(null) }
) {
    val locations = state.locations
    val tagReading = state.tagReading
    val appearance = state.appearance
    var page by openPage
    BackHandler(enabled = page != null) { page = null }
    // A tag scanned later is meant to stamp
    LifecycleStartEffect(page) {
        onStopOrDispose { onStopReadingTag() }
    }

    val listContent: LazyListScope.() -> Unit = {
        when (page) {
            null -> {
                item {
                    SettingsPage.WORKING_TIME.Link(state.schedule.settingsAt(state.today).shortSummary()) { page = it }
                }
                item {
                    SettingsPage.PLACES.Link(locations.filter { !it.isArchived }.joinToString { it.name }) { page = it }
                }
                item {
                    SettingsPage.BACKUP.Link(stringResource(R.string.backup_summary)) { page = it }
                }
                item {
                    WorkNotificationCard(
                        isOn = appearance.showWorkNotification,
                        onChange = { onAppearanceChange(appearance.copy(showWorkNotification = it)) },
                        onDenied = onNotificationsDenied
                    )
                }
                item {
                    AppCard(modifier = Modifier.testTag("appearance_card"), title = stringResource(R.string.appearance)) {
                        ChoiceRow(
                            options = ThemeMode.entries.map { it to stringResource(it.label) },
                            selected = appearance.themeMode,
                            onSelect = { onAppearanceChange(appearance.copy(themeMode = it)) },
                            optionTestTag = { "theme_${it.name}" }
                        )
                    }
                }
            }

            SettingsPage.WORKING_TIME -> {
                item {
                    WorkPeriodsCard(
                        schedule = state.schedule,
                        vacationAccounts = state.vacationAccounts,
                        locations = locations,
                        today = state.today,
                        onSave = onSavePeriod,
                        onDelete = onDeletePeriod
                    )
                }
            }

            SettingsPage.PLACES -> {
                item {
                    LocationsCard(
                        locations = locations,
                        usedLocationIds = state.usedLocationIds,
                        roadDistances = state.roadDistances,
                        tagReader = LocationTagReader(
                            isReading = tagReading.target == TagTarget.EditedLocation,
                            readUid = tagReading.uidForLocation,
                            start = { onStartReadingTag(TagTarget.EditedLocation) },
                            stop = onStopReadingTag
                        ),
                        deviceCoordinates = state.deviceCoordinates,
                        onLocateDevice = onLocateDevice,
                        onSave = onSaveLocation,
                        onDelete = onDeleteLocation,
                        onRestore = onRestoreLocation,
                        showWarnings = appearance.showPlaceWarnings,
                        onShowWarningsChange = { onAppearanceChange(appearance.copy(showPlaceWarnings = it)) }
                    )
                }

                item {
                    AppCard(modifier = Modifier.testTag("transport_card"), title = stringResource(R.string.transport)) {
                        HintText(stringResource(R.string.transport_hint))
                        TransportChips(state.profile.defaultTransportation, onDefaultTransportationChange, tagPrefix = "default")
                    }
                }

                item {
                    AppCard(title = stringResource(R.string.free_tag_title), icon = Icons.Default.Nfc) {
                        HintText(stringResource(R.string.free_tag_hint))

                        val isReading = tagReading.target == TagTarget.AnyPlace
                        val hasTag = normalizeTagUid(state.profile.registeredTagUid).isNotEmpty()
                        Text(
                            when {
                                isReading -> stringResource(R.string.tag_reading)
                                hasTag -> state.profile.registeredTagUid
                                else -> stringResource(R.string.tag_none)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("tag_without_place")
                        )
                        locations.findByTag(state.profile.registeredTagUid)?.let {
                            HintText(stringResource(R.string.tag_of_place, it.name))
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { if (isReading) onStopReadingTag() else onStartReadingTag(TagTarget.AnyPlace) },
                                modifier = Modifier.testTag("learn_tag_button")
                            ) { Text(if (isReading) stringResource(R.string.tag_stop_reading) else stringResource(R.string.tag_read)) }
                            if (hasTag && !isReading) {
                                OutlinedButton(onClick = onRemoveTag, modifier = Modifier.testTag("remove_tag_button")) {
                                    Text(stringResource(R.string.remove))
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
                modifier = Modifier.fillMaxSize().testTag("settings_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = listContent
            )
        }
    }
}

@Composable
private fun SettingsPage.Link(summary: String, onOpen: (SettingsPage) -> Unit) =
    SettingsPageCard(stringResource(title), icon, summary, onOpen = { onOpen(this) }, testTag = "settings_$name")

@Composable
private fun PageHeader(page: SettingsPage, onBack: () -> Unit) {
    Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
        }
        Text(stringResource(page.title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}
