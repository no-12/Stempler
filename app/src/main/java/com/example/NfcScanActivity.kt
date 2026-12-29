package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.data.local.WorkDatabase
import com.example.data.repository.WorkRepository
import com.example.util.scannedTagUid
import kotlinx.coroutines.launch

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
            val repository = WorkRepository(WorkDatabase.getDatabase(applicationContext))
            if (repository.isRegisteredTag(tagUid)) openApp()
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
