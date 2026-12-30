package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TransportOptions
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
import com.example.util.TimeUtils
import com.example.util.VacationAccounts
import com.example.util.WorkSchedule

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    profile: UserProfile,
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
    onDefaultTransportationChange: (String) -> Unit,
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

        // Section: Transportmittel
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("transport_card"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Transportmittel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Dein Standard für den Arbeitsweg, z. B. beim Stempeln per NFC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TransportOptions.OPTIONS.forEach { transport ->
                            FilterChip(
                                selected = profile.defaultTransportation == transport,
                                onClick = { onDefaultTransportationChange(transport) },
                                label = { Text("${TimeUtils.getTransportEmoji(transport)} $transport", fontSize = 12.sp) },
                                modifier = Modifier.testTag("profile_transport_$transport")
                            )
                        }
                    }
                }
            }
        }

        // Section: RFID / NFC Tag
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Nfc,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tag ohne festen Ort",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Optional, z. B. für deinen Einlass-Chip: Den Arbeitsort bestimmt dann der Standort. Tags für feste Orte liest du oben beim Arbeitsort ein. Ist nirgends ein Tag hinterlegt, reagiert die App nicht auf NFC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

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
                        Text(
                            "Dieser Tag gehört zu '${it.name}' und stempelt dort.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
        }
    }
}
