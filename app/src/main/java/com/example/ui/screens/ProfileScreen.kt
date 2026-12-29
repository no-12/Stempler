package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.FederalState
import com.example.data.model.RoundingMode
import com.example.data.model.TransportOptions
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.data.model.findByTag
import com.example.data.model.normalizeTagUid
import com.example.ui.TagTarget
import com.example.ui.components.LocationMapPickerDialog
import com.example.util.TimeUtils
import com.example.util.parseDecimal
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    profile: UserProfile,
    locations: List<WorkLocation>,
    currentDeviceCoords: Pair<Double, Double>?,
    onSaveProfile: (UserProfile) -> Unit,
    onAddLocation: (name: String, assignGps: Boolean, isHome: Boolean) -> Unit,
    onAssignGpsLocation: (WorkLocation) -> Unit,
    onUpdateLocationCoordinates: (WorkLocation, Double, Double) -> Unit,
    onDeleteLocation: (WorkLocation) -> Unit,
    learningTagFor: TagTarget?,
    learnedTagUid: String?,
    onStartLearningTag: (TagTarget) -> Unit,
    onRemoveTag: (WorkLocation) -> Unit,
    onStopLearningTag: () -> Unit,
    onLearnedTagShown: () -> Unit
) {
    val context = LocalContext.current

    var dailyHoursStr by remember(profile) { mutableStateOf(profile.dailyTargetHours.toString().replace('.', ',')) }
    var defaultTransportation by remember(profile) { mutableStateOf(profile.defaultTransportation) }
    var roundingMode by remember(profile) { mutableStateOf(profile.roundingMode) }
    var registeredTagUid by remember(profile) { mutableStateOf(profile.registeredTagUid) }
    var vacationAllowanceStr by remember(profile) { mutableStateOf(profile.yearlyVacationAllowance.toString()) }

    var federalState by remember(profile) { mutableStateOf(profile.federalState) }

    var selectedDays by remember(profile) {
        mutableStateOf(TimeUtils.parseWorkDaysCsv(profile.regularWorkDaysCsv))
    }

    LaunchedEffect(learnedTagUid) {
        if (learnedTagUid != null) {
            registeredTagUid = learnedTagUid
            onLearnedTagShown()
        }
    }
    DisposableEffect(Unit) {
        onDispose { onStopLearningTag() }
    }

    var showAddLocationDialog by remember { mutableStateOf(false) }
    var locationForMapPicker by remember { mutableStateOf<WorkLocation?>(null) }

    // Home location has special status as reference point for distance calculation
    val homeLocation = remember(locations) {
        locations.firstOrNull { it.isHome }
    }

    val daysOfWeek = listOf(
        1 to "Montag",
        2 to "Dienstag",
        3 to "Mittwoch",
        4 to "Donnerstag",
        5 to "Freitag",
        6 to "Samstag",
        7 to "Sonntag"
    )

    // Continues with the requested action as soon as the user grants any location access
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) afterPermission?.invoke()
        afterPermission = null
    }
    fun withLocationPermission(action: () -> Unit) {
        val permissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (permissions.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
            action()
        } else {
            afterPermission = action
            locationPermissionLauncher.launch(permissions)
        }
    }

    val dailyHours = parseDecimal(dailyHoursStr)?.takeIf { it > 0 && it <= 24 }
    val vacationAllowance = vacationAllowanceStr.trim().toIntOrNull()?.takeIf { it in 0..366 }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section: Locations & Arbeitsstätten
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("locations_card"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Locations & Arbeitsstätten",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        FilledTonalButton(
                            onClick = { showAddLocationDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("add_location_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Neu", fontSize = 13.sp)
                        }
                    }

                    Text(
                        text = "Home hat einen Sonderstatus als Basis. Für alle anderen Locations wird die Entfernung in km zu Home berechnet. Klicke auf die Koordinaten, um sie manuell auf der Karte zu setzen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Locations List
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        locations.forEach { loc ->
                            val isHome = loc.isHome
                            val distanceToHomeKm = if (!isHome) {
                                TimeUtils.calculateDistanceKm(
                                    loc.latitude, loc.longitude,
                                    homeLocation?.latitude, homeLocation?.longitude
                                )
                            } else null

                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("location_item_${loc.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isHome) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isHome) Icons.Default.Home else Icons.Default.Business,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = loc.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isHome) {
                                                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                                    Text("Home-Basis", color = MaterialTheme.colorScheme.onPrimary)
                                                }
                                            } else if (distanceToHomeKm != null) {
                                                Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                                                    Text(
                                                        text = String.format(Locale.GERMAN, "%.1f km zu Home", distanceToHomeKm),
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }

                                        // Delete action (the last home cannot be deleted)
                                        if ((!isHome || locations.count { it.isHome } > 1) && locations.size > 1) {
                                            IconButton(
                                                onClick = { onDeleteLocation(loc) },
                                                modifier = Modifier.size(32.dp).testTag("delete_loc_btn_${loc.id}")
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Löschen",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    // GPS Coordinates chip (Clickable to open map!) & Assign button
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            onClick = { locationForMapPicker = loc },
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            modifier = Modifier.testTag("location_coords_chip_${loc.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Map,
                                                    contentDescription = "Karte öffnen",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                val gpsText = if (loc.latitude != null && loc.longitude != null) {
                                                    String.format(Locale.GERMAN, "%.4f, %.4f", loc.latitude, loc.longitude)
                                                } else {
                                                    "Auf Karte setzen"
                                                }
                                                Text(
                                                    text = gpsText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }

                                        TextButton(
                                            onClick = { withLocationPermission { onAssignGpsLocation(loc) } },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.testTag("assign_gps_btn_${loc.id}")
                                        ) {
                                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Hier zuweisen", fontSize = 12.sp, maxLines = 1)
                                        }
                                    }

                                    val target = TagTarget.Location(loc.id, loc.name)
                                    LocationTagRow(
                                        location = loc,
                                        isLearning = learningTagFor == target,
                                        onLearn = { onStartLearningTag(target) },
                                        onCancel = onStopLearningTag,
                                        onRemove = { onRemoveTag(loc) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section: Arbeitszeit & Arbeitstage
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Arbeitszeit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = dailyHoursStr,
                        onValueChange = { dailyHoursStr = it },
                        label = { Text("Soll-Stunden / Tag") },
                        singleLine = true,
                        isError = dailyHours == null,
                        supportingText = if (dailyHours == null) {
                            { Text("Bitte eine Zahl bis 24 eingeben, z. B. 7,5") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("profile_daily_hours_input")
                    )

                    ProfileDropdown(
                        label = "Rundung",
                        options = RoundingMode.values().toList(),
                        selected = roundingMode,
                        optionLabel = { it.displayName },
                        onSelect = { roundingMode = it },
                        testTag = "profile_rounding_dropdown",
                        optionTestTag = { "rounding_${it.name}" }
                    )

                    Text(
                        text = "Konkrete Arbeitstage:",
                        style = MaterialTheme.typography.labelMedium
                    )

                    // Weekday Filter Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        daysOfWeek.take(5).forEach { (id, label) ->
                            val isSelected = selectedDays.contains(id)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedDays = if (isSelected) selectedDays - id else selectedDays + id
                                },
                                label = { Text(label.substring(0, 2), fontSize = 12.sp) },
                                modifier = Modifier.testTag("chip_dow_$id")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        daysOfWeek.drop(5).forEach { (id, label) ->
                            val isSelected = selectedDays.contains(id)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedDays = if (isSelected) selectedDays - id else selectedDays + id
                                },
                                label = { Text(label.substring(0, 2), fontSize = 12.sp) },
                                modifier = Modifier.testTag("chip_dow_$id")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = vacationAllowanceStr,
                        onValueChange = { vacationAllowanceStr = it },
                        label = { Text("Jahresurlaubsanspruch (Tage)") },
                        singleLine = true,
                        isError = vacationAllowance == null,
                        supportingText = if (vacationAllowance == null) {
                            { Text("Bitte ganze Tage eingeben, z. B. 30") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("profile_vacation_allowance_input")
                    )

                    ProfileDropdown(
                        label = "Bundesland (für Feiertage)",
                        options = listOf(null) + FederalState.values(),
                        selected = federalState,
                        optionLabel = { it?.displayName ?: "Nur bundesweite Feiertage" },
                        onSelect = { federalState = it },
                        testTag = "profile_federal_state_dropdown",
                        optionTestTag = { "federal_state_${it?.name ?: "none"}" },
                        supportingText = "Feiertage, die nur in manchen Gemeinden gelten (z. B. Mariä Himmelfahrt in Bayern), bitte als Sonderurlaub eintragen."
                    )
                }
            }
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
                                selected = defaultTransportation == transport,
                                onClick = { defaultTransportation = transport },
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

                    OutlinedTextField(
                        value = registeredTagUid,
                        onValueChange = { registeredTagUid = it },
                        label = { Text("Tag-UID (optional)") },
                        supportingText = locations.findByTag(registeredTagUid)?.let {
                            { Text("Dieser Tag gehört zu '${it.name}' und stempelt dort.") }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("registered_tag_uid_input")
                    )

                    OutlinedButton(
                        onClick = {
                            if (learningTagFor == TagTarget.AnyPlace) onStopLearningTag()
                            else onStartLearningTag(TagTarget.AnyPlace)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("learn_tag_button")
                    ) {
                        Text(if (learningTagFor == TagTarget.AnyPlace) "Tag jetzt ans Handy halten … (Abbrechen)" else "Tag einlesen")
                    }
                }
            }
        }

        // Save Button
        item {
            Button(
                onClick = {
                    if (dailyHours == null || vacationAllowance == null || selectedDays.isEmpty()) return@Button
                    val updated = profile.copy(
                        dailyTargetHours = dailyHours,
                        regularWorkDaysCsv = selectedDays.sorted().joinToString(","),
                        defaultTransportation = defaultTransportation,
                        roundingMode = roundingMode,
                        registeredTagUid = registeredTagUid,
                        yearlyVacationAllowance = vacationAllowance,
                        federalState = federalState
                    )
                    onSaveProfile(updated)
                },
                enabled = dailyHours != null && vacationAllowance != null && selectedDays.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_profile_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Profil speichern", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showAddLocationDialog) {
        var newLocationName by remember { mutableStateOf("") }
        var assignCurrentGps by remember { mutableStateOf(false) }
        var isHome by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddLocationDialog = false },
            title = { Text("Neue Location anlegen") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = newLocationName,
                        onValueChange = { newLocationName = it },
                        label = { Text("Name (z.B. Zweigstelle, Kunde X)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_location_name_input")
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = assignCurrentGps,
                            onCheckedChange = { checked ->
                                if (checked) withLocationPermission { assignCurrentGps = true } else assignCurrentGps = false
                            },
                            modifier = Modifier.testTag("new_location_gps_checkbox")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Aktuellen GPS-Standort zuweisen", fontSize = 14.sp)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = isHome,
                            onCheckedChange = { isHome = it },
                            modifier = Modifier.testTag("new_location_home_checkbox")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Zuhause (keine Anreise)", fontSize = 14.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newLocationName.isNotBlank()) {
                            onAddLocation(newLocationName, assignCurrentGps, isHome)
                            showAddLocationDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_location_btn")
                ) {
                    Text("Hinzufügen")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddLocationDialog = false },
                    modifier = Modifier.testTag("cancel_add_location_btn")
                ) {
                    Text("Abbrechen")
                }
            }
        )
    }

    if (locationForMapPicker != null) {
        val homeCoords = if (homeLocation?.latitude != null && homeLocation.longitude != null) {
            Pair(homeLocation.latitude!!, homeLocation.longitude!!)
        } else null

        LocationMapPickerDialog(
            location = locationForMapPicker!!,
            currentDeviceCoords = currentDeviceCoords,
            homeCoords = homeCoords,
            onDismiss = { locationForMapPicker = null },
            onSaveCoordinates = { lat, lng ->
                onUpdateLocationCoordinates(locationForMapPicker!!, lat, lng)
                locationForMapPicker = null
            }
        )
    }
}

/** Read-only field that opens a menu with all options. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ProfileDropdown(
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

/** Shows, reads or removes the NFC tag of a location. Changes are stored immediately. */
@Composable
private fun LocationTagRow(
    location: WorkLocation,
    isLearning: Boolean,
    onLearn: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit
) {
    val hasTag = normalizeTagUid(location.tagUid).isNotEmpty()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Nfc,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 10.dp).size(16.dp)
        )
        Text(
            text = when {
                isLearning -> "Tag ans Handy halten …"
                hasTag -> "Tag ${location.tagUid}"
                else -> "Kein Tag"
            },
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp).testTag("location_tag_${location.id}")
        )
        if (hasTag && !isLearning) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(32.dp).testTag("remove_tag_btn_${location.id}")
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Tag von ${location.name} entfernen",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        TextButton(
            onClick = if (isLearning) onCancel else onLearn,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.testTag("learn_tag_btn_${location.id}")
        ) {
            Text(if (isLearning) "Abbrechen" else "Tag einlesen", fontSize = 12.sp)
        }
    }
}
