package net.no_12.stempler.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import net.no_12.stempler.util.Dates

/** State of a screen, null until it is loaded. Only kept up to date while the screen is shown. */
fun <T : Any> Flow<T>.asScreenState(scope: CoroutineScope): StateFlow<T?> =
    stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

/** Current date as "yyyy-MM-dd"; changes at midnight while the app stays open. */
val today: Flow<String> = flow {
    while (true) {
        emit(Dates.today())
        delay(15_000L)
    }
}.distinctUntilChanged()

/**
 * Current time every minute, up to which a running session counts. A screen has to get it as part of its state:
 * the entries in the database do not change while time goes by, so nothing else would update the screen.
 */
val currentMinute: Flow<Long> = flow {
    while (true) {
        emit(System.currentTimeMillis())
        delay(60_000L)
    }
}
