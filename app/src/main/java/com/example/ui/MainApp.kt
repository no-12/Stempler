package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.WorkSession
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.TimeTrackingScreen
import com.example.util.VacationAccounts
import kotlinx.coroutines.flow.collectLatest

private val MIN_LABEL_SIZE = 6.sp

enum class AppScreen(val title: String, val icon: ImageVector) {
    TIMER("Stempeluhr", Icons.Default.Timer),
    HISTORY("Kalender", Icons.Default.CalendarMonth),
    STATS("Übersicht", Icons.Default.BarChart),
    PROFILE("Einstellungen", Icons.Default.Settings)
}

@Composable
fun MainApp(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    var currentScreen by remember { mutableStateOf(AppScreen.TIMER) }
    val snackbarHostState = remember { SnackbarHostState() }

    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val allSessions by viewModel.allSessions.collectAsStateWithLifecycle()
    val allAbsences by viewModel.allAbsences.collectAsStateWithLifecycle()
    val allLocations by viewModel.allLocations.collectAsStateWithLifecycle()
    val roadDistances by viewModel.roadDistances.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val schedule by viewModel.schedule.collectAsStateWithLifecycle()
    val vacationAdjustments by viewModel.vacationAdjustments.collectAsStateWithLifecycle()
    val liveDurationSeconds by viewModel.liveDurationSeconds.collectAsStateWithLifecycle()
    val suggestedLocationId by viewModel.suggestedLocationId.collectAsStateWithLifecycle()
    val deviceCoordinates by viewModel.deviceCoordinates.collectAsStateWithLifecycle()
    val learningTagFor by viewModel.learningTagFor.collectAsStateWithLifecycle()
    val learnedTagUid by viewModel.learnedTagUid.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()

    // Filter today's sessions for Stempeluhr
    val todayDateStr = rememberToday()
    val todaySessions = remember(allSessions, todayDateStr) {
        allSessions.filter { it.date == todayDateStr }
    }

    val vacationAccounts = remember(schedule, vacationAdjustments, allAbsences, allSessions, todayDateStr) {
        val firstDay = (allSessions.map { it.date } + allAbsences.map { it.startDate }).minOrNull()
        VacationAccounts(schedule, vacationAdjustments, allAbsences, firstDay?.take(4)?.toIntOrNull(), todayDateStr)
    }

    // Listen to snackbar notifications from ViewModel
    LaunchedEffect(Unit) {
        viewModel.notificationMessage.collectLatest { msg ->
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
        }
    }

    // Android standard back handling: Return to Home (TIMER) if on another tab
    if (currentScreen != AppScreen.TIMER) {
        BackHandler {
            currentScreen = AppScreen.TIMER
        }
    }

    Scaffold(
        modifier = modifier.testTag("main_app_scaffold"),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.testTag("main_bottom_nav"),
                windowInsets = WindowInsets.navigationBars
            ) {
                // All labels shrink together until the longest one fits, also with a large system font
                val initialSize = MaterialTheme.typography.labelMedium.fontSize
                var labelSize by remember { mutableStateOf(initialSize) }
                // Also names the current screen, so there is no title bar
                AppScreen.entries.forEach { screen ->
                    NavigationBarItem(
                        selected = currentScreen == screen,
                        onClick = { currentScreen = screen },
                        icon = { Icon(screen.icon, contentDescription = null) },
                        label = {
                            Text(
                                text = screen.title,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = labelSize,
                                    letterSpacing = 0.sp
                                ),
                                maxLines = 1,
                                softWrap = false,
                                onTextLayout = {
                                    if (it.hasVisualOverflow && labelSize > MIN_LABEL_SIZE) labelSize *= 0.95f
                                }
                            )
                        },
                        modifier = Modifier.testTag("nav_item_${screen.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentScreen) {
                AppScreen.TIMER -> {
                    TimeTrackingScreen(
                        activeSession = activeSession,
                        liveDurationSeconds = liveDurationSeconds,
                        profile = profile,
                        period = schedule.settingsAt(todayDateStr),
                        locations = allLocations,
                        roadDistances = roadDistances,
                        today = todayDateStr,
                        todaySessions = todaySessions,
                        suggestedLocationId = suggestedLocationId,
                        onStartWork = { place, transport -> viewModel.startWork(place, null, transport) },
                        onPauseWork = { viewModel.pauseWork() },
                        onResumeWork = { viewModel.resumeWork() },
                        onStopWork = { viewModel.stopWork() },
                        onSimulateRfid = { uid -> viewModel.handleRfidScan(uid) },
                        onUpdateSession = { updated -> viewModel.updateSession(updated) },
                        onDeleteSession = { id -> viewModel.deleteSession(id) },
                        onRefreshLocation = { viewModel.refreshSuggestedLocation() }
                    )
                }
                AppScreen.HISTORY -> {
                    HistoryScreen(
                        sessions = allSessions,
                        absences = allAbsences,
                        today = todayDateStr,
                        locations = allLocations,
                        roadDistances = roadDistances,
                        profile = profile,
                        schedule = schedule,
                        onUpdateSession = { updated -> viewModel.updateSession(updated) },
                        onDeleteSession = { id -> viewModel.deleteSession(id) },
                        onManualAdd = { viewModel.addManualSession(it) },
                        onAddAbsence = { abs -> viewModel.addAbsence(abs) },
                        onDeleteAbsence = { abs -> viewModel.deleteAbsence(abs) }
                    )
                }
                AppScreen.STATS -> {
                    StatisticsScreen(
                        viewModel = viewModel,
                        sessions = allSessions,
                        locations = allLocations,
                        roadDistances = roadDistances,
                        absences = allAbsences,
                        schedule = schedule,
                        vacationAccounts = vacationAccounts,
                        selectedYear = selectedYear,
                        selectedMonth = selectedMonth,
                        onPeriodChange = { y, m -> viewModel.setSelectedPeriod(y, m) }
                    )
                }
                AppScreen.PROFILE -> {
                    ProfileScreen(
                        profile = profile,
                        themeMode = themeMode,
                        onThemeModeChange = { viewModel.setThemeMode(it) },
                        schedule = schedule,
                        vacationAccounts = vacationAccounts,
                        today = todayDateStr,
                        onSavePeriod = { viewModel.savePeriod(it) },
                        onDeletePeriod = { viewModel.deletePeriod(it) },
                        onSaveVacationAdjustment = { year, days -> viewModel.saveVacationAdjustment(year, days) },
                        locations = allLocations,
                        roadDistances = roadDistances,
                        currentDeviceCoords = deviceCoordinates,
                        onDefaultTransportationChange = { viewModel.setDefaultTransportation(it) },
                        onRemoveTag = { viewModel.removeTag() },
                        onLocateDevice = { viewModel.locateDevice() },
                        onSaveLocation = { location, roadKm -> viewModel.saveLocation(location, roadKm) },
                        onDeleteLocation = { loc -> viewModel.deleteLocation(loc) },
                        onRestoreLocation = { loc -> viewModel.restoreLocation(loc) },
                        learningTagFor = learningTagFor,
                        learnedTagUid = learnedTagUid,
                        onStartLearningTag = { viewModel.startLearningTag(it) },
                        onStopLearningTag = { viewModel.stopLearningTag() },
                        onLearnedTagShown = { viewModel.onLearnedTagShown() }
                    )
                }
            }
        }
    }
}
