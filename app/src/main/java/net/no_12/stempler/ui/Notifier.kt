package net.no_12.stempler.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Tells the user what happened. */
class Notifier(private val context: Context) {
    // Keeps messages until the UI is ready: a scanned tag can stamp while the app is still starting
    private val _messages = Channel<String>(Channel.BUFFERED)

    /** Every message is delivered once, so only one part of the UI may collect them. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    suspend fun show(message: String) = _messages.send(message)

    /** Confirms stamping, also if nobody looks at the display. */
    @Suppress("DEPRECATION")
    fun vibrate() {
        try {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator.vibrate(120)
                }
            }
        } catch (e: Exception) {
            // Non-fatal
        }
    }
}
