package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.CommuteDistance
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.commuteDistance
import net.no_12.stempler.data.model.currentHome
import net.no_12.stempler.data.model.distanceKmTo
import net.no_12.stempler.data.model.findByTag
import net.no_12.stempler.data.model.normalizeTagUid
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.parseDecimal
import java.util.Locale

private fun WorkLocation.positionText(): String? =
    if (latitude != null && longitude != null) String.format(Locale.GERMAN, "%.4f, %.4f", latitude, longitude) else null

private fun WorkLocation.tagText(): String? = tagUid.takeIf { normalizeTagUid(it).isNotEmpty() }

/**
 * Reads a tag for the location that is being edited.
 *
 * @property start returns why reading is impossible, or null.
 * @property readUid the tag that was read, until [stop] is called.
 */
class LocationTagReader(
    val isReading: Boolean,
    val readUid: String?,
    val start: () -> String?,
    val stop: () -> Unit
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
    onRestore: (WorkLocation) -> Unit,
    showWarnings: Boolean,
    onShowWarningsChange: (Boolean) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf<WorkLocation?>(null) }
    var deleting by rememberSaveable { mutableStateOf<WorkLocation?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val (archived, active) = locations.partition { it.isArchived }

    SettingsListCard(
        title = "Arbeitsorte",
        hint = "Zieht ein Arbeitsort um, lege ihn neu an und lösche den alten. Ist er deine erste Tätigkeitsstätte, lege dafür auch einen neuen Zeitraum bei „Arbeitszeit“ an. Ziehst du um, lege ein neues Zuhause an. Vorhandene Einträge behalten ihren Ort. Zum Bearbeiten auf einen Arbeitsort tippen.",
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

        HorizontalDivider()
        SwitchRow(
            title = "Vor unbekanntem Arbeitsort warnen",
            isChecked = showWarnings,
            onChange = onShowWarningsChange,
            testTag = "place_warnings_switch",
            hint = "Ausgeschaltet steht „Arbeitsort unbekannt“ nur noch unauffällig am Eintrag und in der Übersicht."
        )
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
            title = "Arbeitsort löschen?",
            text = "'${location.name}' ist dann nicht mehr auswählbar, der NFC-Chip wird entfernt. Gibt es schon Einträge dazu, wird der Arbeitsort archiviert und lässt sich wiederherstellen.",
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
        // Not twice if the location has the same name
        badge = "Zuhause".takeIf { location.isHome && !location.isArchived && location.name != it },
        summary = when {
            location.isHome && location.isArchived -> "Früheres Zuhause"
            distance != null -> "${distance.text} von Zuhause"
            location.positionText() == null -> "Kein Standort"
            location.isHome -> "Standort hinterlegt"
            else -> "Standort hinterlegt, Zuhause fehlt noch"
        },
        details = listOfNotNull(
            location.positionText() ?: "Kein Standort".takeIf { location.isHome && location.isArchived },
            (location.tagText()?.let { "NFC-Chip $it" } ?: "Kein NFC-Chip").takeIf { !location.isArchived }
        ).joinToString(" • ").ifEmpty { "Archiviert" },
        onEdit = onEdit,
        testTag = "location_${location.id}",
        warning = "Wird beim Einstempeln nicht erkannt"
            .takeIf { LocalShowPlaceWarnings.current && !location.isArchived && location.positionText() == null },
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
    val roadHomes = remember(homes) { homes.filter { location.id != 0L || !it.isArchived } }
    var roadTexts by rememberSaveable {
        val known = roadDistances.filter { it.locationId == location.id }.associate { it.homeId to TimeUtils.formatForInput(it.km) }
        mutableStateOf(roadHomes.associate { it.id to known[it.id].orEmpty() })
    }
    var draft by rememberSaveable { mutableStateOf(location) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var tagError by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(tagReader.readUid) {
        tagReader.readUid?.let {
            draft = draft.copy(tagUid = it)
            tagReader.stop()
        }
    }
    val stopReading by rememberUpdatedState(tagReader.stop)
    DisposableEffect(Unit) {
        onDispose { stopReading() }
    }

    val currentHome = others.firstOrNull { it.isHome }
    // A new home replaces the current one and may take over its name
    val isNameTaken = !location.isArchived && others.any { !(draft.isHome && it.isHome) && it.name.equals(draft.name.trim(), ignoreCase = true) }

    AppDialog(
        title = if (location.id == 0L) "Neuer Arbeitsort" else "Arbeitsort bearbeiten",
        onDismiss = onDismiss,
        confirmText = "Speichern",
        onConfirm = {
            val roadKm = if (draft.isHome) emptyMap() else roadTexts.mapValues { parseRoadKm(it.value) }
            onSave(draft.copy(name = draft.name.trim()), roadKm)
        },
        confirmEnabled = draft.name.isNotBlank() && !isNameTaken &&
            (draft.isHome || roadTexts.values.all { it.isBlank() || parseRoadKm(it) != null }),
        confirmTestTag = "save_location"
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
                HintText(
                    "Ersetzt '${currentHome.name}'. Das bisherige Zuhause wird archiviert und verliert seinen NFC-Chip, vorhandene Einträge bleiben gleich. Straßenstrecken ab dem neuen Zuhause trägst du bei den Arbeitsstätten ein.",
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
            HintText(
                "Eine Änderung gilt auch für vorhandene Einträge. Nach einem Umzug lege den Ort neu an." +
                    if (location.isHome) " Eingetragene Straßenstrecken bleiben gleich." else ""
            )
        }
        OutlinedButton(
            onClick = { showPicker = true },
            modifier = Modifier.testTag("location_set_position")
        ) { Text(if (draft.positionText() == null) "Standort festlegen" else "Standort ändern") }

        if (!draft.isHome && roadHomes.isNotEmpty()) {
            Text("Straßenstrecke", style = MaterialTheme.typography.labelMedium)
            HintText("Kürzeste Straßenverbindung, einfache Fahrt. Ohne Angabe zeigt die App die Luftlinie.")
            roadHomes.forEach { home ->
                RoadDistanceField(
                    home = home,
                    text = roadTexts[home.id].orEmpty(),
                    straightLineKm = draft.distanceKmTo(home),
                    onChange = { roadTexts = roadTexts + (home.id to it) }
                )
            }
        }

        // An archived location must not stamp
        if (!location.isArchived) {
            Text("NFC-Chip", style = MaterialTheme.typography.labelMedium)
            Text(
                if (tagReader.isReading) "Chip ans Handy halten …" else draft.tagText() ?: "Kein Chip",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("location_tag")
            )
            others.findByTag(draft.tagUid)?.let {
                HintText("Gehört bisher zu '${it.name}' und zieht beim Speichern hierher um.")
            }
            tagError?.let { ErrorText(it) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (tagReader.isReading) tagReader.stop() else tagError = tagReader.start()
                    },
                    modifier = Modifier.testTag("location_read_tag")
                ) { Text(if (tagReader.isReading) "Nicht einlesen" else "Chip einlesen") }
                if (draft.tagText() != null && !tagReader.isReading) {
                    OutlinedButton(
                        onClick = { draft = draft.copy(tagUid = "") },
                        modifier = Modifier.testTag("location_remove_tag")
                    ) { Text("Entfernen") }
                }
            }
        }
    }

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
    val straightLine = straightLineKm?.let { CommuteDistance(it, isRoad = false).text }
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
