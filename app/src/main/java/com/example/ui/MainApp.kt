package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.WorkSession
import com.example.ui.screens.AbsenceScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.TimeTrackingScreen
import kotlinx.coroutines.flow.collectLatest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppScreen(val title: String) {
    TIMER("Stempeluhr"),
    HISTORY("Historie"),
    STATS("Übersicht"),
    ABSENCE("Abwesenheit"),
    PROFILE("Profil")
}

@OptIn(ExperimentalMaterial3Api::class)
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
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val liveDurationSeconds by viewModel.liveDurationSeconds.collectAsStateWithLifecycle()
    val suggestedWorkplace by viewModel.suggestedWorkplace.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()

    // Filter today's sessions for Stempeluhr
    val todayDateStr = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }
    val todaySessions = remember(allSessions, todayDateStr) {
        allSessions.filter { it.date == todayDateStr }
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
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = currentScreen.title,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.testTag("main_bottom_nav"),
                windowInsets = WindowInsets.navigationBars
            ) {
                NavigationBarItem(
                    selected = currentScreen == AppScreen.TIMER,
                    onClick = { currentScreen = AppScreen.TIMER },
                    icon = { Icon(Icons.Default.Timer, contentDescription = "Stempeluhr") },
                    label = { Text("Stempeluhr") },
                    modifier = Modifier.testTag("nav_item_timer")
                )
                NavigationBarItem(
                    selected = currentScreen == AppScreen.HISTORY,
                    onClick = { currentScreen = AppScreen.HISTORY },
                    icon = { Icon(Icons.Default.History, contentDescription = "Historie") },
                    label = { Text("Historie") },
                    modifier = Modifier.testTag("nav_item_history")
                )
                NavigationBarItem(
                    selected = currentScreen == AppScreen.STATS,
                    onClick = { currentScreen = AppScreen.STATS },
                    icon = { Icon(Icons.Default.BarChart, contentDescription = "Übersicht") },
                    label = { Text("Übersicht") },
                    modifier = Modifier.testTag("nav_item_stats")
                )
                NavigationBarItem(
                    selected = currentScreen == AppScreen.ABSENCE,
                    onClick = { currentScreen = AppScreen.ABSENCE },
                    icon = { Icon(Icons.Default.BeachAccess, contentDescription = "Abwesenheit") },
                    label = { Text("Urlaub & Frei") },
                    modifier = Modifier.testTag("nav_item_absence")
                )
                NavigationBarItem(
                    selected = currentScreen == AppScreen.PROFILE,
                    onClick = { currentScreen = AppScreen.PROFILE },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Profil") },
                    label = { Text("Profil") },
                    modifier = Modifier.testTag("nav_item_profile")
                )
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
                        todaySessions = todaySessions,
                        suggestedWorkplace = suggestedWorkplace,
                        onStartWork = { place -> viewModel.startWork(place) },
                        onPauseWork = { viewModel.pauseWork() },
                        onResumeWork = { viewModel.resumeWork() },
                        onStopWork = { viewModel.stopWork() },
                        onSimulateRfid = { uid -> viewModel.handleRfidScan(uid) },
                        onManualAdd = { date, start, end, pause, place, notes ->
                            viewModel.addManualSession(date, start, end, pause, place, notes)
                        },
                        onRefreshLocation = { viewModel.refreshSuggestedWorkplace() }
                    )
                }
                AppScreen.HISTORY -> {
                    HistoryScreen(
                        sessions = allSessions,
                        profile = profile,
                        onUpdateSession = { updated -> viewModel.updateSession(updated) },
                        onDeleteSession = { id -> viewModel.deleteSession(id) },
                        onManualAdd = { date, start, end, pause, place, notes ->
                            viewModel.addManualSession(date, start, end, pause, place, notes)
                        }
                    )
                }
                AppScreen.STATS -> {
                    StatisticsScreen(
                        viewModel = viewModel,
                        sessions = allSessions,
                        absences = allAbsences,
                        profile = profile,
                        selectedYear = selectedYear,
                        selectedMonth = selectedMonth,
                        onPeriodChange = { y, m -> viewModel.setSelectedPeriod(y, m) }
                    )
                }
                AppScreen.ABSENCE -> {
                    AbsenceScreen(
                        absences = allAbsences,
                        profile = profile,
                        onAddAbsence = { abs -> viewModel.addAbsence(abs) },
                        onDeleteAbsence = { abs -> viewModel.deleteAbsence(abs) }
                    )
                }
                AppScreen.PROFILE -> {
                    ProfileScreen(
                        profile = profile,
                        onSaveProfile = { prof -> viewModel.saveProfile(prof) },
                        onSaveCurrentLocationAs = { type -> viewModel.setLocationCoordinates(type) }
                    )
                }
            }
        }
    }
}
