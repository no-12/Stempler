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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import net.no_12.stempler.ui.screens.HistoryTab
import net.no_12.stempler.ui.screens.SettingsTab
import net.no_12.stempler.ui.screens.StatisticsTab
import net.no_12.stempler.ui.screens.TimeTrackingTab

private val MIN_LABEL_SIZE = 6.sp
private const val MAX_LABEL_SCALE = 1.6f

/** @property splitTitle in two lines, for a large font */
enum class AppScreen(val title: String, private val splitAt: Int, val icon: ImageVector) {
    TIMER("Stempeluhr", 7, Icons.Default.Timer),
    HISTORY("Kalender", 5, Icons.Default.CalendarMonth),
    STATS("Übersicht", 4, Icons.Default.BarChart),
    SETTINGS("Einstellungen", 7, Icons.Default.Settings);

    val splitTitle: String get() = title.take(splitAt) + "-\n" + title.drop(splitAt)
}

@Composable
fun MainApp(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    var currentScreen by rememberSaveable { mutableStateOf(AppScreen.TIMER) }
    val settingsPage = rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // Every tab stays as it was left
    val tabStates = rememberSaveableStateHolder()
    val openSettings: (SettingsPage) -> Unit = remember {
        {
            settingsPage.value = it
            currentScreen = AppScreen.SETTINGS
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collectLatest { msg ->
            val result = snackbarHostState.showSnackbar(
                message = msg.text,
                actionLabel = "Rückgängig".takeIf { msg.undo != null },
                duration = if (msg.undo != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(msg)
        }
    }

    if (currentScreen != AppScreen.TIMER) {
        BackHandler {
            currentScreen = AppScreen.TIMER
        }
    }

    Scaffold(
        modifier = modifier.testTag("main_app_scaffold"),
        snackbarHost = {
            val isFontLarge = LocalDensity.current.fontScale > 1.3f
            SnackbarHost(snackbarHostState) { Snackbar(it, actionOnNewLine = isFontLarge) }
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.testTag("main_bottom_nav"),
                windowInsets = WindowInsets.navigationBars
            ) {
                val fontScale = LocalDensity.current.fontScale
                val isSplit = fontScale > 1.3f
                val initialSize = MaterialTheme.typography.labelMedium.fontSize * minOf(1f, MAX_LABEL_SCALE / fontScale)
                var labelSize by remember(initialSize) { mutableStateOf(initialSize) }
                AppScreen.entries.forEach { screen ->
                    NavigationBarItem(
                        selected = currentScreen == screen,
                        onClick = { currentScreen = screen },
                        icon = { Icon(screen.icon, contentDescription = null) },
                        label = {
                            Text(
                                text = if (isSplit) screen.splitTitle else screen.title,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = labelSize,
                                    lineHeight = labelSize * 1.15f,
                                    textAlign = TextAlign.Center,
                                    letterSpacing = 0.sp
                                ),
                                maxLines = if (isSplit) 2 else 1,
                                modifier = Modifier.semantics { if (isSplit) contentDescription = screen.title },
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
            tabStates.SaveableStateProvider(currentScreen.name) {
                CompositionLocalProvider(LocalOpenSettings provides openSettings) {
                    when (currentScreen) {
                        AppScreen.TIMER -> TimeTrackingTab()
                        AppScreen.HISTORY -> HistoryTab()
                        AppScreen.STATS -> StatisticsTab()
                        AppScreen.SETTINGS -> SettingsTab(settingsPage)
                    }
                }
            }
        }
    }
}
