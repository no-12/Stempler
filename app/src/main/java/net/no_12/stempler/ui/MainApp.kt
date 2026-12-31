package net.no_12.stempler.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import net.no_12.stempler.ui.screens.HistoryTab
import net.no_12.stempler.ui.screens.ProfileTab
import net.no_12.stempler.ui.screens.StatisticsTab
import net.no_12.stempler.ui.screens.TimeTrackingTab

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
    var currentScreen by rememberSaveable { mutableStateOf(AppScreen.TIMER) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Listen to snackbar notifications from ViewModel
    LaunchedEffect(Unit) {
        viewModel.messages.collectLatest { msg ->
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
                AppScreen.TIMER -> TimeTrackingTab(onSimulateTagScan = viewModel::handleTagScan)
                AppScreen.HISTORY -> HistoryTab()
                AppScreen.STATS -> StatisticsTab()
                AppScreen.PROFILE -> ProfileTab()
            }
        }
    }
}
