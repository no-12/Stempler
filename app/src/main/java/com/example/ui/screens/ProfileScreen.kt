package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.Transport
import com.example.ui.components.TransportChips
import com.example.ui.components.HintText
import com.example.ui.components.AppCard
import com.example.data.model.RoadDistance
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.WorkPeriod
import com.example.data.model.findByTag
import com.example.data.model.normalizeTagUid
import com.example.ui.TagTarget
import com.example.ui.components.LocationTagReader
import com.example.ui.components.LocationsCard
import com.example.ui.components.VacationCard
import com.example.ui.components.WorkPeriodsCard
import com.example.ui.theme.ThemeMode
import com.example.util.VacationAccounts
import com.example.util.WorkSchedule

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    profile: UserProfile,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    schedule: WorkSchedule,
    vacationAccounts: VacationAccounts,
    today: String,
    onSavePeriod: (WorkPeriod) -> Unit,
    onDeletePeriod: (WorkPeriod) -> Unit,
    onSaveVacationAdjustment: (year: Int, days: Double) -> Unit,
    locations: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    currentDeviceCoords: Pair<Double, Double>?,
    onLocateDevice: suspend () -> Pair<Double, Double>?,
    onDefaultTransportationChange: (Transport) -> Unit,
    onRemoveTag: () -> Unit,
    onSaveLocation: (WorkLocation, roadKm: Map<Long, Double?>) -> Unit,
    onDeleteLocation: (WorkLocation) -> Unit,
    onRestoreLocation: (WorkLocation) -> Unit,
    learningTagFor: TagTarget?,
    learnedTagUid: String?,
    onStartLearningTag: (TagTarget) -> String?,
    onStopLearningTag: () -> Unit,
    onLearnedTagShown: () -> Unit
) {
    DisposableEffect(Unit) {
        onDispose { onStopLearningTag() }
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
                    isReading = learningTagFor == TagTarget.EditedLocation,
                    readUid = learnedTagUid,
                    start = { onStartLearningTag(TagTarget.EditedLocation) },
                    stop = onStopLearningTag,
                    onReadUidShown = onLearnedTagShown
                ),
                deviceCoordinates = currentDeviceCoords,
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
                initialYear = today.take(4).toInt(),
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

                val isReading = learningTagFor == TagTarget.AnyPlace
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
                        onClick = { if (isReading) onStopLearningTag() else onStartLearningTag(TagTarget.AnyPlace) },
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
                            selected = mode == themeMode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                            modifier = Modifier.testTag("theme_${mode.name}")
                        ) { Text(mode.label) }
                    }
                }
            }
        }
    }
}
