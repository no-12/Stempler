package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.FederalState
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.data.model.WorkLocation
import com.example.ui.components.LocationMapPickerDialog
import com.example.util.TimeUtils
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    profile: UserProfile,
    locations: List<WorkLocation>,
    currentDeviceCoords: Pair<Double, Double>?,
    onSaveProfile: (UserProfile) -> Unit,
    onAddLocation: (name: String, assignGps: Boolean) -> Unit,
    onAssignGpsLocation: (WorkLocation) -> Unit,
    onUpdateLocationCoordinates: (WorkLocation, Double, Double) -> Unit,
    onDeleteLocation: (WorkLocation) -> Unit
) {
    val context = LocalContext.current

    var dailyHoursStr by remember(profile) { mutableStateOf(profile.dailyTargetHours.toString()) }
    var workDaysCountStr by remember(profile) { mutableStateOf(profile.workDaysPerWeek.toString()) }
    var roundingMode by remember(profile) { mutableStateOf(profile.roundingMode) }
    var registeredTagUid by remember(profile) { mutableStateOf(profile.registeredTagUid) }
    var vacationAllowanceStr by remember(profile) { mutableStateOf(profile.yearlyVacationAllowance.toString()) }

    var federalState by remember(profile) { mutableStateOf(profile.federalState) }

    var selectedDays by remember(profile) {
        mutableStateOf(TimeUtils.parseWorkDaysCsv(profile.regularWorkDaysCsv))
    }

    var showAddLocationDialog by remember { mutableStateOf(false) }
    var locationForMapPicker by remember { mutableStateOf<WorkLocation?>(null) }

    // Home location has special status as reference point for distance calculation
    val homeLocation = remember(locations) {
        locations.firstOrNull { TimeUtils.isHomeWorkplace(it.name) }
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

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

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
                            val isHome = TimeUtils.isHomeWorkplace(loc.name)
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

                                        // Delete action (Home cannot be deleted)
                                        if (!isHome && locations.size > 1) {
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
                                                    String.format(Locale.GERMAN, "GPS: %.4f, %.4f (Karte)", loc.latitude, loc.longitude)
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
                                            onClick = {
                                                val hasFine = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.ACCESS_FINE_LOCATION
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (!hasFine) {
                                                    locationPermissionLauncher.launch(
                                                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                                    )
                                                } else {
                                                    onAssignGpsLocation(loc)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.testTag("assign_gps_btn_${loc.id}")
                                        ) {
                                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Hier zuweisen", fontSize = 12.sp)
                                        }
                                    }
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
                        text = "Arbeitszeitprofil",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = dailyHoursStr,
                            onValueChange = { dailyHoursStr = it },
                            label = { Text("Soll-Stunden / Tag") },
                            modifier = Modifier.weight(1f).testTag("profile_daily_hours_input")
                        )
                        OutlinedTextField(
                            value = workDaysCountStr,
                            onValueChange = { workDaysCountStr = it },
                            label = { Text("Tage / Woche") },
                            modifier = Modifier.weight(1f).testTag("profile_work_days_count_input")
                        )
                    }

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
                        modifier = Modifier.fillMaxWidth().testTag("profile_vacation_allowance_input")
                    )

                    FederalStateDropdown(selected = federalState, onSelect = { federalState = it })
                }
            }
        }

        // Section: Rundung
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
                        text = "Rundung der Arbeitszeit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Wähle, ob Zeiten minutengenau erfasst oder gerundet abgerechnet werden sollen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    RoundingMode.values().forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RadioButton(
                                selected = roundingMode == mode,
                                onClick = { roundingMode = mode },
                                modifier = Modifier.testTag("radio_rounding_${mode.name}")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(mode.displayName, style = MaterialTheme.typography.bodyMedium)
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
                            text = "RFID / NFC Tag Registrierung",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Jeder NFC/RFID-Tag kann zum Einstempeln genutzt werden. Wenn kein Tag hinterlegt ist, reagiert die Stempeluhr auf beliebige Tags.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = registeredTagUid,
                        onValueChange = { registeredTagUid = it },
                        label = { Text("Registrierte Tag-UID (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("registered_tag_uid_input")
                    )
                }
            }
        }

        // Save Button
        item {
            Button(
                onClick = {
                    val targetHours = dailyHoursStr.toDoubleOrNull() ?: profile.dailyTargetHours
                    val daysCount = workDaysCountStr.toIntOrNull() ?: profile.workDaysPerWeek
                    val vacation = vacationAllowanceStr.toIntOrNull() ?: profile.yearlyVacationAllowance
                    val csv = selectedDays.sorted().joinToString(",")

                    val updated = profile.copy(
                        dailyTargetHours = targetHours,
                        workDaysPerWeek = daysCount,
                        regularWorkDaysCsv = if (csv.isNotBlank()) csv else "1,2,3,4,5",
                        roundingMode = roundingMode,
                        registeredTagUid = registeredTagUid,
                        yearlyVacationAllowance = vacation,
                        federalState = federalState
                    )
                    onSaveProfile(updated)
                },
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
                            onCheckedChange = { assignCurrentGps = it },
                            modifier = Modifier.testTag("new_location_gps_checkbox")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Aktuellen GPS-Standort zuweisen", fontSize = 14.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newLocationName.isNotBlank()) {
                            onAddLocation(newLocationName, assignCurrentGps)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FederalStateDropdown(
    selected: FederalState?,
    onSelect: (FederalState?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    fun label(state: FederalState?) = state?.displayName ?: "Nur bundesweite Feiertage"

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = label(selected),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Bundesland (für Feiertage)") },
            supportingText = {
                Text("Feiertage, die nur in manchen Gemeinden gelten (z. B. Mariä Himmelfahrt in Bayern), bitte als Sonderurlaub eintragen.")
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .testTag("profile_federal_state_dropdown")
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (listOf(null) + FederalState.values()).forEach { state ->
                DropdownMenuItem(
                    text = { Text(label(state)) },
                    onClick = {
                        onSelect(state)
                        expanded = false
                    },
                    modifier = Modifier.testTag("federal_state_${state?.name ?: "none"}")
                )
            }
        }
    }
}
