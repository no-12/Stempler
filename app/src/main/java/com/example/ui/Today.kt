package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.example.util.WorkBalance
import kotlinx.coroutines.delay

/** Current date as "yyyy-MM-dd"; changes at midnight while the app stays open. */
@Composable
fun rememberToday(): String {
    val today by produceState(WorkBalance.today()) {
        while (true) {
            value = WorkBalance.today()
            delay(15_000L)
        }
    }
    return today
}
