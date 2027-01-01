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

fun <T : Any> Flow<T>.asScreenState(scope: CoroutineScope): StateFlow<T?> =
    stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

val today: Flow<String> = flow {
    while (true) {
        emit(Dates.today())
        delay(15_000L)
    }
}.distinctUntilChanged()

/** Running sessions count up to this time. The database does not change meanwhile, so the state has to. */
val currentMinute: Flow<Long> = flow {
    while (true) {
        emit(System.currentTimeMillis())
        delay(60_000L)
    }
}
