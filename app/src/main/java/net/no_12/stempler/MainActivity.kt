package net.no_12.stempler

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Color
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import net.no_12.stempler.ui.MainApp
import net.no_12.stempler.ui.MainViewModel
import net.no_12.stempler.ui.theme.LocalShowPlaceWarnings
import net.no_12.stempler.ui.theme.MyApplicationTheme
import net.no_12.stempler.ui.theme.ThemeMode
import net.no_12.stempler.nfc.scannedTagUid

class MainActivity : ComponentActivity() {

    override val defaultViewModelProviderFactory: ViewModelProvider.Factory get() = appContainer.viewModelFactory

    private val viewModel: MainViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null
    private var nfcPendingIntent: PendingIntent? = null
    private var isInForeground = false
    private var isDispatchEnabled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Setup NFC Adapter for physical RFID/NFC cards & tags
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        nfcPendingIntent = PendingIntent.getActivity(this, 0, intent, flags)

        lifecycleScope.launch {
            viewModel.isNfcNeeded.collect { updateForegroundDispatch() }
        }

        // Process tag if app was opened via NFC tag scan from background / launcher
        // Only for a genuinely new launch: after rotation, process restore or a start from
        // "recents" Android delivers the old scan intent again, which must not stamp twice.
        val fromHistory = getIntent().flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) {
            handleNfcIntent(getIntent())
        }

        setContent {
            val appearance by viewModel.appearance.collectAsStateWithLifecycle()
            val isDark = when (appearance.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // The icons of the system bars have to match the theme of the app, not of the system
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { isDark }
                )
                onDispose { }
            }
            MyApplicationTheme(darkTheme = isDark) {
                CompositionLocalProvider(LocalShowPlaceWarnings provides appearance.showPlaceWarnings) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        MainApp(viewModel = viewModel)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppOpened()
    }

    override fun onResume() {
        super.onResume()
        isInForeground = true
        updateForegroundDispatch()
    }

    override fun onPause() {
        super.onPause()
        // Must happen before the activity is paused completely
        isInForeground = false
        updateForegroundDispatch()
    }

    /** Receives tags directly while the app is open, but only if it has any use for them. */
    private fun updateForegroundDispatch() {
        val wanted = isInForeground && viewModel.isNfcNeeded.value
        if (wanted == isDispatchEnabled) return
        isDispatchEnabled = wanted
        if (wanted) {
            nfcAdapter?.enableForegroundDispatch(this, nfcPendingIntent, null, null)
        } else {
            nfcAdapter?.disableForegroundDispatch(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }

    private fun handleNfcIntent(intent: Intent?) {
        intent?.scannedTagUid()?.let { viewModel.handleTagScan(it) }
    }

    private companion object {
        // Defaults of enableEdgeToEdge behind the navigation buttons
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
