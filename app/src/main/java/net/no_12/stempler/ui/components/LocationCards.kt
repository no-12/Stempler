package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale
import net.no_12.stempler.R
import net.no_12.stempler.data.model.CommuteDistance
import net.no_12.stempler.data.model.Coordinates
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.commuteDistance
import net.no_12.stempler.data.model.currentHome
import net.no_12.stempler.data.model.distanceKmTo
import net.no_12.stempler.data.model.findByTag
import net.no_12.stempler.data.model.normalizeTagUid
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.label
import net.no_12.stempler.ui.text
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.util.parseDecimal

private fun WorkLocation.positionText(): String? =
    if (latitude != null && longitude != null) String.format(Locale.GERMAN, "%.4f, %.4f", latitude, longitude) else null

private fun WorkLocation.tagText(): String? = tagUid.takeIf { normalizeTagUid(it).isNotEmpty() }

/** @property start returns why reading is impossible, or null */
class LocationTagReader(
    val isReading: Boolean,
    val readUid: String?,
    val start: () -> UiText?,
    val stop: () -> Unit
)

@Composable
fun LocationsCard(
    locations: List<WorkLocation>,
    usedLocationIds: Set<Long>,
    roadDistances: List<RoadDistance>,
    tagReader: LocationTagReader,
    deviceCoordinates: Coordinates?,
    onLocateDevice: suspend () -> Coordinates?,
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
        title = stringResource(R.string.places),
        hint = null,
        onAdd = { editing = WorkLocation(name = "") },
        testTag = "locations_card",
        addTestTag = "add_location_button"
    ) {
        active.forEach { location ->
            LocationRow(location, active, roadDistances, onEdit = { editing = location }) {
                // The home can only be replaced
                if (active.size > 1 && !location.isHome) {
                    if (location.id in usedLocationIds) ArchiveButton(location, onClick = { deleting = location })
                    else DeleteButton(stringResource(R.string.delete_named, location.name), { deleting = location }, "delete_location_${location.id}")
                }
            }
        }

        if (archived.isNotEmpty()) {
            TextButton(
                onClick = { showArchived = !showArchived },
                modifier = Modifier.testTag("toggle_archived_locations")
            ) {
                Text(stringResource(if (showArchived) R.string.archived_hide else R.string.archived_show, archived.size))
            }
            if (showArchived) archived.forEach { location ->
                LocationRow(location, active, roadDistances, onEdit = { editing = location }) {
                    TextButton(
                        onClick = { onRestore(location) },
                        modifier = Modifier.testTag("restore_location_${location.id}")
                    ) { Text(stringResource(R.string.restore)) }
                }
            }
        }

        HorizontalDivider()
        SwitchRow(
            title = stringResource(R.string.warn_unknown_place),
            isChecked = showWarnings,
            onChange = onShowWarningsChange,
            testTag = "place_warnings_switch",
            hint = stringResource(R.string.warn_unknown_place_hint)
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
        if (location.id in usedLocationIds) AppDialog(
            title = stringResource(R.string.place_archive_title),
            onDismiss = { deleting = null },
            confirmText = stringResource(R.string.archive),
            onConfirm = {
                onDelete(location)
                deleting = null
            },
            confirmTestTag = "confirm_archive_location"
        ) {
            Text(stringResource(R.string.place_archive_text, location.name))
        } else DeleteSettingDialog(
            title = stringResource(R.string.place_delete_title),
            text = stringResource(R.string.place_delete_text, location.name),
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
private fun ArchiveButton(location: WorkLocation, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag("archive_location_${location.id}")) {
        Icon(
            Icons.Default.Archive,
            contentDescription = stringResource(R.string.archive_named, location.name),
            modifier = Modifier.size(18.dp)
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
        badge = stringResource(R.string.home).takeIf { location.isHome && !location.isArchived && location.name != it },
        summary = when {
            location.isHome && location.isArchived -> stringResource(R.string.former_home)
            distance != null -> stringResource(R.string.distance_from_home, distance.text.asString())
            location.positionText() == null -> stringResource(R.string.no_position)
            location.isHome -> stringResource(R.string.position_known)
            else -> stringResource(R.string.position_known_no_home)
        },
        details = listOfNotNull(
            location.address.ifEmpty { null },
            when {
                location.isArchived -> stringResource(R.string.archived)
                location.tagText() != null -> stringResource(R.string.with_tag)
                else -> null
            }
        ).joinToString(" • ").ifEmpty { null },
        onEdit = onEdit,
        testTag = "location_${location.id}",
        warning = stringResource(R.string.place_not_detected)
            .takeIf { LocalShowPlaceWarnings.current && !location.isArchived && location.positionText() == null },
        action = action
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocationDialog(
    location: WorkLocation,
    others: List<WorkLocation>,
    homes: List<WorkLocation>,
    roadDistances: List<RoadDistance>,
    tagReader: LocationTagReader,
    deviceCoordinates: Coordinates?,
    onLocateDevice: suspend () -> Coordinates?,
    onDismiss: () -> Unit,
    onSave: (WorkLocation, roadKm: Map<Long, Double?>) -> Unit
) {
    // A former home does not matter for a new location
    val roadHomes = remember(homes) { homes.filter { location.id != 0L || !it.isArchived } }
    var roadTexts by rememberSaveable {
        val known = roadDistances.filter { it.locationId == location.id }.associate { it.homeId to TimeUtils.formatForInput(it.km) }
        mutableStateOf(roadHomes.associate { it.id to known[it.id].orEmpty() })
    }
    var draft by rememberSaveable { mutableStateOf(location) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var tagError by rememberSaveable { mutableStateOf<UiText?>(null) }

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
    val isNameTaken = !location.isArchived && others.any { !(draft.isHome && it.isHome) && it.name.equals(draft.name.trim(), ignoreCase = true) }

    AppDialog(
        title = if (location.id == 0L) stringResource(R.string.place_new) else stringResource(R.string.place_edit),
        onDismiss = onDismiss,
        confirmText = stringResource(R.string.save),
        onConfirm = {
            val roadKm = if (draft.isHome) emptyMap() else roadTexts.mapValues { parseRoadKm(it.value) }
            onSave(draft.copy(name = draft.name.trim(), address = draft.address.trim()), roadKm)
        },
        confirmEnabled = draft.name.isNotBlank() && !isNameTaken &&
            (draft.isHome || roadTexts.values.all { it.isBlank() || parseRoadKm(it) != null }),
        confirmTestTag = "save_location",
        hasChanges = hasChanged(draft, roadTexts)
    ) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { draft = draft.copy(name = it) },
            label = { Text(stringResource(R.string.name)) },
            singleLine = true,
            isError = isNameTaken,
            supportingText = {
                Text(
                    when {
                        isNameTaken -> stringResource(R.string.name_taken)
                        location.id == 0L -> stringResource(R.string.place_name_hint)
                        else -> stringResource(R.string.place_name_scope)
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
                Text(stringResource(R.string.place_is_home), style = MaterialTheme.typography.bodyMedium)
            }
            if (draft.isHome && currentHome != null) {
                HintText(
                    stringResource(R.string.place_replaces_home, currentHome.name),
                    modifier = Modifier.testTag("location_replaces_home")
                )
            }
        }

        OutlinedTextField(
            value = draft.address,
            onValueChange = { draft = draft.copy(address = it) },
            label = { Text(stringResource(R.string.address)) },
            singleLine = true,
            supportingText = { Text(stringResource(R.string.address_optional)) },
            modifier = Modifier.fillMaxWidth().testTag("location_address")
        )

        Text(stringResource(R.string.position), style = MaterialTheme.typography.labelMedium)
        Text(
            draft.positionText() ?: stringResource(R.string.no_position),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("location_position")
        )
        if (location.id != 0L) {
            HintText(
                stringResource(R.string.place_move_hint) + " " +
                    stringResource(if (location.isHome) R.string.place_move_hint_home else R.string.place_move_hint_primary)
            )
        }
        OutlinedButton(
            onClick = { showPicker = true },
            modifier = Modifier.testTag("location_set_position")
        ) { Text(if (draft.positionText() == null) stringResource(R.string.position_set) else stringResource(R.string.position_change)) }

        if (!draft.isHome && roadHomes.isNotEmpty()) {
            Text(stringResource(R.string.road_distance), style = MaterialTheme.typography.labelMedium)
            HintText(stringResource(R.string.road_distance_hint))
            roadHomes.forEach { home ->
                RoadDistanceField(
                    home = home,
                    text = roadTexts[home.id].orEmpty(),
                    straightLineKm = draft.distanceKmTo(home),
                    onChange = { roadTexts = roadTexts + (home.id to it) }
                )
            }
        }

        if (!location.isArchived) {
            Text(stringResource(R.string.nfc_tag), style = MaterialTheme.typography.labelMedium)
            Text(
                if (tagReader.isReading) stringResource(R.string.tag_reading) else draft.tagText() ?: stringResource(R.string.tag_none),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("location_tag")
            )
            others.findByTag(draft.tagUid)?.let {
                HintText(stringResource(R.string.tag_moves, it.name))
            }
            tagError?.let { ErrorText(it.asString()) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (tagReader.isReading) tagReader.stop() else tagError = tagReader.start()
                    },
                    modifier = Modifier.testTag("location_read_tag")
                ) { Text(if (tagReader.isReading) stringResource(R.string.tag_stop_reading) else stringResource(R.string.tag_read)) }
                if (draft.tagText() != null && !tagReader.isReading) {
                    OutlinedButton(
                        onClick = { draft = draft.copy(tagUid = "") },
                        modifier = Modifier.testTag("location_remove_tag")
                    ) { Text(stringResource(R.string.remove)) }
                }
            }
        }
    }

    if (showPicker) {
        LocationPickerDialog(
            location = draft,
            deviceCoordinates = deviceCoordinates,
            homeCoordinates = currentHome?.coordinates,
            onLocateDevice = onLocateDevice,
            onDismiss = { showPicker = false },
            onSave = { position, foundAddress ->
                draft = draft.copy(
                    latitude = position.latitude, longitude = position.longitude, address = foundAddress ?: draft.address
                )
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
    val straightLine = straightLineKm?.let { CommuteDistance(it, isRoad = false).text.asString() }
    val hint = when {
        isInvalid -> stringResource(R.string.km_error)
        km != null && straightLine != null && km < straightLineKm -> stringResource(R.string.km_too_short, straightLine)
        else -> straightLine
    }
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.from_place_label, home.label.asString())) },
        suffix = { Text(stringResource(R.string.km_unit)) },
        singleLine = true,
        isError = isInvalid,
        supportingText = hint?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().testTag("road_km_${home.id}")
    )
}
