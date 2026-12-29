package com.example

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.example.ui.MainApp
import com.example.ui.MainViewModel
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null
    private var nfcPendingIntent: PendingIntent? = null
    private var isInForeground = false
    private var isDispatchEnabled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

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
            MyApplicationTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainApp(viewModel = viewModel)
                }
            }
        }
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
        if (intent == null) return
        val action = intent.action
        if (NfcAdapter.ACTION_NDEF_DISCOVERED == action ||
            NfcAdapter.ACTION_TAG_DISCOVERED == action ||
            NfcAdapter.ACTION_TECH_DISCOVERED == action
        ) {
            val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }

            val tagBytes = tag?.id ?: intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)
            if (tagBytes != null && tagBytes.isNotEmpty()) {
                val hexUid = tagBytes.joinToString(":") { "%02X".format(it) }
                viewModel.handleRfidScan(hexUid)
            }
        }
    }
}
