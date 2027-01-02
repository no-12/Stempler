package net.no_12.stempler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Buttons of the notification. Also shows it again after a restart or an update, which remove it. */
class WorkNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val result: PendingResult? = goAsync()
        context.appContainer.handleNotification(intent, onDone = { result?.finish() })
    }
}
