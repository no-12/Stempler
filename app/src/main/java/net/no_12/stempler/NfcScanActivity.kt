package net.no_12.stempler

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import net.no_12.stempler.nfc.scannedTagUid

/**
 * Receives tags while the app is not open. Android cannot filter by UID, so this invisible
 * activity does it: registered tags are passed on to the app, all others are ignored.
 */
class NfcScanActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tagUid = intent.scannedTagUid()
        if (tagUid == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            if (appContainer.repository.isRegisteredTag(tagUid)) openApp()
            finish()
        }
    }

    private fun openApp() {
        startActivity(
            Intent(intent)
                .setClass(this, MainActivity::class.java)
                // Reuses an app that is already running instead of opening it a second time
                .setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
        )
    }
}
