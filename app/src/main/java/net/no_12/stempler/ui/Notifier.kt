package net.no_12.stempler.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** @property undo returns false if it is not possible anymore */
class Message(val text: String, val undo: (suspend () -> Boolean)? = null)

class Notifier(private val context: Context) {
    // Buffered: a tag can stamp while the app is still starting
    private val _messages = Channel<Message>(Channel.BUFFERED)

    /** Delivered once, so only one collector is allowed. */
    val messages: Flow<Message> = _messages.receiveAsFlow()

    suspend fun show(text: String, undo: (suspend () -> Boolean)? = null) = _messages.send(Message(text, undo))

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
            // Vibration is optional
        }
    }
}
