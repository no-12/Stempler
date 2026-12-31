package net.no_12.stempler

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import net.no_12.stempler.nfc.scannedTagUid

/** Invisible. Android cannot filter by UID, so only registered tags are passed on to the app. */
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
                .setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
        )
    }
}
