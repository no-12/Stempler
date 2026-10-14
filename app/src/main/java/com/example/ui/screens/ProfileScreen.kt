package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Schedule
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
import com.example.data.model.RoundingMode
import com.example.data.model.UserProfile
import com.example.util.TimeUtils
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    profile: UserProfile,
    onSaveProfile: (UserProfile) -> Unit,
    onSaveCurrentLocationAs: (String) -> Unit
) {
    val context = LocalContext.current

    var dailyHoursStr by remember(profile) { mutableStateOf(profile.dailyTargetHours.toString()) }
    var workDaysCountStr by remember(profile) { mutableStateOf(profile.workDaysPerWeek.toString()) }
    var primaryPlace by remember(profile) { mutableStateOf(profile.primaryWorkplace) }
    var roundingMode by remember(profile) { mutableStateOf(profile.roundingMode) }
    var registeredTagUid by remember(profile) { mutableStateOf(profile.registeredTagUid) }
    var vacationAllowanceStr by remember(profile) { mutableStateOf(profile.yearlyVacationAllowance.toString()) }

    var selectedDays by remember(profile) {
        mutableStateOf(TimeUtils.parseWorkDaysCsv(profile.regularWorkDaysCsv))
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
    ) { permissions ->
        // After permission request, user can click the save location button again
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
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
                }
            }
        }

        // Section: Rundung & Primäre Arbeitsstätte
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
                        text = "Wähle, ob Zeiten minutengenau erfasst oder für Abrechnungszwecke gerundet werden sollen.",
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

                    Divider()

                    Text(
                        text = "Primäre Arbeitsstätte (Standard):",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Büro", "Home Office", "Unterwegs", "Kunde").forEach { place ->
                            FilterChip(
                                selected = primaryPlace == place,
                                onClick = { primaryPlace = place },
                                label = { Text(place) },
                                modifier = Modifier.testTag("primary_place_$place")
                            )
                        }
                    }
                }
            }
        }

        // Section: Automatische Standorterkennung (Großkoordinaten)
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
                            Icons.Default.MyLocation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Standorterkennung (Büro / Home Office)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Beim Einstempeln (oder RFID-Scan) schlägt die App automatisch Büro oder Home Office anhand deines aktuellen Standorts vor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Office coordinates display & button
                    val officeCoordsText = if (profile.officeLatitude != null && profile.officeLongitude != null) {
                        String.format(Locale.GERMAN, "Büro: %.4f, %.4f", profile.officeLatitude, profile.officeLongitude)
                    } else "Büro: Noch nicht hinterlegt"

                    Text(text = officeCoordsText, style = MaterialTheme.typography.bodySmall)

                    Button(
                        onClick = {
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (!fine) {
                                locationPermissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            } else {
                                onSaveCurrentLocationAs("office")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_office_location_button")
                    ) {
                        Icon(Icons.Default.Business, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Aktuellen Standort als Büro speichern")
                    }

                    // Home coordinates display & button
                    val homeCoordsText = if (profile.homeLatitude != null && profile.homeLongitude != null) {
                        String.format(Locale.GERMAN, "Home Office: %.4f, %.4f", profile.homeLatitude, profile.homeLongitude)
                    } else "Home Office: Noch nicht hinterlegt"

                    Text(text = homeCoordsText, style = MaterialTheme.typography.bodySmall)

                    OutlinedButton(
                        onClick = {
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (!fine) {
                                locationPermissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            } else {
                                onSaveCurrentLocationAs("home")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_home_location_button")
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Aktuellen Standort als Home Office speichern")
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
                        text = "Du kannst jeden NFC-Tag (z.B. Firmenchip, Schlüsselanhänger, NFC-Sticker) zum Einstempeln nutzen. Wenn kein Tag hinterlegt ist, reagiert die App auf beliebige NFC-Tags.",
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
                        primaryWorkplace = primaryPlace,
                        roundingMode = roundingMode,
                        registeredTagUid = registeredTagUid,
                        yearlyVacationAllowance = vacation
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
}
