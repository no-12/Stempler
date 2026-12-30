package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CommuteDistance
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.commuteDistance
import com.example.data.model.currentHome
import com.example.data.model.distanceKmTo
import com.example.data.model.findByTag
import com.example.data.model.normalizeTagUid
import com.example.util.TimeUtils
import com.example.util.parseDecimal
import java.util.Locale

private fun WorkLocation.positionText(): String? =
    if (latitude != null && longitude != null) String.format(Locale.GERMAN, "%.4f, %.4f", latitude, longitude) else null

private fun WorkLocation.tagText(): String? = tagUid.takeIf { normalizeTagUid(it).isNotEmpty() }

/**
 * Reads a tag for the location that is being edited.
 *
 * @property start returns why reading is impossible, or null.
 * @property readUid the tag that was read, until [onReadUidShown] is called.
 */
class LocationTagReader(
    val isReading: Boolean,
    val readUid: String?,
    val start: () -> String?,
    val stop: () -> Unit,
    val onReadUidShown: () -> Unit
)

/** All work locations. Changes are stored immediately. */
@Composable
fun LocationsCard(
    locations: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    tagReader: LocationTagReader,
    deviceCoordinates: Pair<Double, Double>?,
    onLocateDevice: suspend () -> Pair<Double, Double>?,
    onSave: (WorkLocation, roadKm: Map<Long, Double?>) -> Unit,
    onDelete: (WorkLocation) -> Unit,
    onRestore: (WorkLocation) -> Unit
) {
    var editing by remember { mutableStateOf<WorkLocation?>(null) }
    var deleting by remember { mutableStateOf<WorkLocation?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    val (archived, active) = locations.partition { it.isArchived }

    SettingsListCard(
        title = "Locations & Arbeitsstätten",
        hint = "Zieht eine Arbeitsstätte um, lege sie neu an und lösche die alte. Ist sie deine erste Tätigkeitsstätte, lege dafür auch einen neuen Zeitraum bei „Arbeitszeit“ an. Ziehst du um, lege ein neues Zuhause an. Vorhandene Einträge behalten ihren Ort. Zum Bearbeiten auf eine Location tippen.",
        onAdd = { editing = WorkLocation(name = "") },
        testTag = "locations_card",
        addTestTag = "add_location_button"
    ) {
        active.forEach { location ->
            LocationRow(location, active, roadDistances, onEdit = { editing = location }) {
                // The home is needed for distances and can only be replaced
                if (active.size > 1 && !location.isHome) {
                    DeleteButton("${location.name} löschen", { deleting = location }, "delete_location_${location.id}")
                }
            }
        }

        if (archived.isNotEmpty()) {
            TextButton(
                onClick = { showArchived = !showArchived },
                modifier = Modifier.testTag("toggle_archived_locations")
            ) {
                Text("${archived.size} archiviert – ${if (showArchived) "ausblenden" else "anzeigen"}")
            }
            if (showArchived) archived.forEach { location ->
                LocationRow(location, active, roadDistances, onEdit = { editing = location }) {
                    TextButton(
                        onClick = { onRestore(location) },
                        modifier = Modifier.testTag("restore_location_${location.id}")
                    ) { Text("Wiederherstellen") }
                }
            }
        }
    }

    editing?.let { location ->
        LocationDialog(
            location = location,
            others = active.filter { it.id != location.id },
            homes = locations.filter { it.isHome }.sortedBy { it.isArchived },
            roadDistances = roadDistances,
            tagReader = tagReader,
            deviceCoordinates = deviceCoordinates,
            onLocateDevice = onLocateDevice,
            onDismiss = { editing = null },
            onSave = { changed, roadKm ->
                onSave(changed, roadKm)
                editing = null
            }
        )
    }

    deleting?.let { location ->
        DeleteSettingDialog(
            title = "Location löschen?",
            text = "'${location.name}' ist dann nicht mehr auswählbar, der NFC-Tag wird entfernt. Gibt es schon Einträge dazu, wird die Location archiviert und lässt sich wiederherstellen.",
            onConfirm = {
                onDelete(location)
                deleting = null
            },
            onDismiss = { deleting = null },
            confirmTestTag = "confirm_delete_location"
        )
    }
}

@Composable
private fun LocationRow(
    location: WorkLocation,
    active: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    onEdit: () -> Unit,
    action: @Composable () -> Unit
) {
    val distance = active.currentHome()?.takeIf { !location.isHome }?.let { location.commuteDistance(it, roadDistances) }
    SettingsRow(
        title = location.name,
        badge = "Home-Basis".takeIf { location.isHome && !location.isArchived },
        summary = when {
            location.isHome && location.isArchived -> "Früheres Zuhause"
            distance != null -> "${TimeUtils.formatDistance(distance)} von Home"
            location.positionText() == null -> "Kein Standort"
            location.isHome -> "Standort hinterlegt"
            else -> "Standort hinterlegt, Home fehlt noch"
        },
        details = listOfNotNull(
            location.positionText() ?: "Kein Standort".takeIf { location.isHome && location.isArchived },
            (location.tagText()?.let { "Tag $it" } ?: "Kein Tag").takeIf { !location.isArchived }
        ).joinToString(" • ").ifEmpty { "Archiviert" },
        onEdit = onEdit,
        testTag = "location_${location.id}",
        action = action
    )
}

/** Creates (id 0) or edits a location. Nothing is stored before saving. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocationDialog(
    location: WorkLocation,
    others: List<WorkLocation>,
    homes: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    tagReader: LocationTagReader,
    deviceCoordinates: Pair<Double, Double>?,
    onLocateDevice: suspend () -> Pair<Double, Double>?,
    onDismiss: () -> Unit,
    onSave: (WorkLocation, roadKm: Map<Long, Double?>) -> Unit
) {
    // A new location cannot have been reached from a former home
    val roadHomes = remember { homes.filter { location.id != 0L || !it.isArchived } }
    val roadTexts = remember {
        val known = roadDistances.filter { it.locationId == location.id }.associate { it.homeId to TimeUtils.formatKm(it.km) }
        mutableStateMapOf<Long, String>().apply { roadHomes.forEach { put(it.id, known[it.id].orEmpty()) } }
    }
    var draft by remember { mutableStateOf(location) }
    var showPicker by remember { mutableStateOf(false) }
    var tagError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tagReader.readUid) {
        tagReader.readUid?.let {
            draft = draft.copy(tagUid = it)
            tagReader.onReadUidShown()
        }
    }
    val stopReading by rememberUpdatedState(tagReader.stop)
    DisposableEffect(Unit) {
        onDispose { stopReading() }
    }

    val currentHome = others.firstOrNull { it.isHome }
    // A new home replaces the current one and may take over its name
    val isNameTaken = !location.isArchived && others.any { !(draft.isHome && it.isHome) && it.name.equals(draft.name.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (location.id == 0L) "Neue Location" else "Location bearbeiten") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { draft = draft.copy(name = it) },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = isNameTaken,
                    supportingText = {
                        Text(
                            when {
                                isNameTaken -> "Diesen Namen gibt es schon"
                                location.id == 0L -> "Z. B. Zweigstelle oder Kunde X"
                                else -> "Gilt auch für alle vorhandenen Einträge"
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("location_name")
                )
                if (location.id == 0L) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = draft.isHome,
                            onCheckedChange = { draft = draft.copy(isHome = it) },
                            modifier = Modifier.testTag("location_home")
                        )
                        Text("Zuhause (keine Anreise)", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (draft.isHome && currentHome != null) {
                        Text(
                            "Ersetzt '${currentHome.name}'. Das bisherige Zuhause wird archiviert und verliert seinen NFC-Tag, vorhandene Einträge bleiben gleich. Straßenstrecken ab dem neuen Zuhause trägst du bei den Arbeitsstätten ein.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("location_replaces_home")
                        )
                    }
                }

                Text("Standort", style = MaterialTheme.typography.labelMedium)
                Text(
                    draft.positionText() ?: "Kein Standort",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("location_position")
                )
                if (location.id != 0L) {
                    Text(
                        "Eine Änderung gilt auch für vorhandene Einträge. Nach einem Umzug lege den Ort neu an." +
                            if (location.isHome) " Eingetragene Straßenstrecken bleiben gleich." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showPicker = true },
                    modifier = Modifier.testTag("location_set_position")
                ) { Text(if (draft.positionText() == null) "Standort festlegen" else "Standort ändern") }

                if (!draft.isHome && roadHomes.isNotEmpty()) {
                    Text("Straßenstrecke", style = MaterialTheme.typography.labelMedium)
                    Text(
                        "Kürzeste Straßenverbindung, einfache Fahrt. Ohne Angabe zeigt die App die Luftlinie.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    roadHomes.forEach { home ->
                        RoadDistanceField(
                            home = home,
                            text = roadTexts.getValue(home.id),
                            straightLineKm = draft.distanceKmTo(home),
                            onChange = { roadTexts[home.id] = it }
                        )
                    }
                }

                // An archived location must not stamp
                if (!location.isArchived) {
                    Text("NFC-Tag", style = MaterialTheme.typography.labelMedium)
                    Text(
                        if (tagReader.isReading) "Tag ans Handy halten …" else draft.tagText() ?: "Kein Tag",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("location_tag")
                    )
                    others.findByTag(draft.tagUid)?.let {
                        Text(
                            "Gehört bisher zu '${it.name}' und zieht beim Speichern hierher um.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    tagError?.let { ErrorText(it) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (tagReader.isReading) tagReader.stop() else tagError = tagReader.start()
                            },
                            modifier = Modifier.testTag("location_read_tag")
                        ) { Text(if (tagReader.isReading) "Nicht einlesen" else "Tag einlesen") }
                        if (draft.tagText() != null && !tagReader.isReading) {
                            OutlinedButton(
                                onClick = { draft = draft.copy(tagUid = "") },
                                modifier = Modifier.testTag("location_remove_tag")
                            ) { Text("Entfernen") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val roadKm = if (draft.isHome) emptyMap() else roadTexts.mapValues { parseRoadKm(it.value) }
                    onSave(draft.copy(name = draft.name.trim()), roadKm)
                },
                enabled = draft.name.isNotBlank() && !isNameTaken &&
                    (draft.isHome || roadTexts.values.all { it.isBlank() || parseRoadKm(it) != null }),
                modifier = Modifier.testTag("save_location")
            ) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )

    if (showPicker) {
        LocationPickerDialog(
            location = draft,
            deviceCoordinates = deviceCoordinates,
            homeCoordinates = currentHome?.latitude?.let { latitude -> currentHome.longitude?.let { latitude to it } },
            onLocateDevice = onLocateDevice,
            onDismiss = { showPicker = false },
            onSave = { latitude, longitude ->
                draft = draft.copy(latitude = latitude, longitude = longitude)
                showPicker = false
            }
        )
    }
}

private fun parseRoadKm(text: String): Double? = parseDecimal(text)?.takeIf { it > 0 && it <= 5000 }

@Composable
private fun RoadDistanceField(home: WorkLocation, text: String, straightLineKm: Double?, onChange: (String) -> Unit) {
    val km = parseRoadKm(text)
    val isInvalid = text.isNotBlank() && km == null
    val straightLine = straightLineKm?.let { TimeUtils.formatDistance(CommuteDistance(it, isRoad = false)) }
    val hint = when {
        isInvalid -> "Bitte Kilometer eingeben, z. B. 23,4"
        km != null && straightLineKm != null && km < straightLineKm -> "Kürzer als die $straightLine, bitte prüfen"
        else -> straightLine
    }
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text("Ab ${home.label}") },
        suffix = { Text("km") },
        singleLine = true,
        isError = isInvalid,
        supportingText = hint?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag("road_km_${home.id}")
    )
}

@Composable
private fun ErrorText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}
