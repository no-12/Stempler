package com.example.ui

import com.example.domain.WorkBalance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** State of a screen, null until it is loaded. Only kept up to date while the screen is shown. */
fun <T : Any> Flow<T>.asScreenState(scope: CoroutineScope): StateFlow<T?> =
    stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

/** Current date as "yyyy-MM-dd"; changes at midnight while the app stays open. */
val today: Flow<String> = flow {
    while (true) {
        emit(WorkBalance.today())
        delay(15_000L)
    }
}.distinctUntilChanged()
