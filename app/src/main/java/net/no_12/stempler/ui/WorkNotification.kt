package net.no_12.stempler.ui

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.Metric.TimeDifference
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import net.no_12.stempler.MainActivity
import net.no_12.stempler.R
import net.no_12.stempler.WorkNotificationReceiver
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.StoppedWork
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.domain.netMinutes
import net.no_12.stempler.ui.theme.Appearance
import net.no_12.stempler.util.TimeUtils

/**
 * Shows the running session outside the app. Android counts the time itself, so nothing has to run in the background.
 */
class WorkNotification(
    private val context: Context,
    private val repository: WorkRepository,
    private val appearance: StateFlow<Appearance>
) {
    private data class Running(val session: WorkSession, val placeName: String?)

    private val manager = NotificationManagerCompat.from(context)

    private val running: Flow<Running?> = combine(repository.activeSession, repository.allLocations) { session, locations ->
        session?.let { Running(it, locations.firstOrNull { place -> place.id == it.locationId }?.name) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            appearance.map { it.showWorkNotification }.distinctUntilChanged()
                .flatMapLatest { isOn -> if (isOn) running else flowOf(null) }
                .distinctUntilChanged()
                .collect(::show)
        }
    }

    /** Also brings it back if the user has swiped it away. */
    suspend fun refresh() {
        if (appearance.value.showWorkNotification) show(running.first())
    }

    /** Returns only after the notification is up to date, because Android may stop the process then. */
    suspend fun handle(intent: Intent) {
        when (intent.action) {
            ACTION_PAUSE -> repository.pauseWork()
            ACTION_RESUME -> repository.resumeWork()
            ACTION_STOP -> repository.stopWork()?.let { notify(STOPPED_ID, stoppedNotification(it)) }
            ACTION_UNDO -> undo(IntentCompat.getSerializableExtra(intent, EXTRA_STOPPED_WORK, StoppedWork::class.java))
        }
        refresh()
    }

    private suspend fun undo(work: StoppedWork?) {
        manager.cancel(STOPPED_ID)
        if (work != null && !repository.undoStop(work)) {
            notify(STOPPED_ID, builder(textOf(R.string.undo_impossible)).setTimeoutAfter(STOPPED_TIMEOUT_MILLIS).build())
        }
    }

    private fun show(running: Running?) {
        if (running == null) manager.cancel(RUNNING_ID)
        else notify(RUNNING_ID, runningNotification(running))
    }

    private fun runningNotification(running: Running): Notification {
        val title = when {
            running.session.currentPauseStartMillis != null -> textOf(R.string.status_paused)
            running.placeName != null -> textOf(R.string.status_running, running.placeName)
            else -> textOf(R.string.work_running)
        }
        val publicTitle = if (running.session.currentPauseStartMillis != null) title else textOf(R.string.work_running)
        return runningBuilder(title, running.session)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(runningBuilder(publicTitle, running.session).build())
            .build()
    }

    private fun runningBuilder(title: UiText, session: WorkSession): NotificationCompat.Builder {
        val pauseStart = session.currentPauseStartMillis
        return builder(title)
            .setElapsedTime(
                title = title.resolve(context.resources),
                label = context.getString(if (pauseStart == null) R.string.working_time else R.string.pause),
                since = textOf(R.string.work_since, TimeUtils.formatTime(session.startTimeMillis)).resolve(context.resources),
                zeroMillis = pauseStart ?: (session.startTimeMillis + session.pauseDurationSeconds * 1000L)
            )
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(
                if (pauseStart == null) action(R.string.pause, ACTION_PAUSE) else action(R.string.resume, ACTION_RESUME)
            )
            .addAction(action(R.string.clock_out, ACTION_STOP))
    }

    /**
     * In hours and minutes. The chronometer of a notification always shows seconds, so a clock counts instead,
     * until Android 17 can do it. Own layouts are never promoted to a live update.
     */
    private fun NotificationCompat.Builder.setElapsedTime(title: String, label: String, since: String, zeroMillis: Long) = apply {
        setContentText(since)
        if (Build.VERSION.SDK_INT >= 37) {
            val elapsed = TimeDifference.forStopwatch(Instant.ofEpochMilli(zeroMillis), TimeDifference.FORMAT_ADAPTIVE)
            setStyle(NotificationCompat.MetricStyle().addMetric(NotificationCompat.Metric(elapsed, label)).setCriticalMetric(0))
            setRequestPromotedOngoing(true)
        } else {
            setStyle(NotificationCompat.DecoratedCustomViewStyle())
            setCustomContentView(
                RemoteViews(context.packageName, R.layout.notification_running).apply {
                    setTextViewText(R.id.title, title)
                    setString(R.id.elapsed, "setTimeZone", timeZoneWithMidnightAt(zeroMillis))
                    setTextViewText(R.id.since, since)
                }
            )
        }
    }

    /** A clock in this time zone shows the hours and minutes since then, for one day. */
    private fun timeZoneWithMidnightAt(millis: Long): String {
        val minuteOfDay = Math.floorMod(Math.floorDiv(millis, 60_000L), MINUTES_PER_DAY).toInt()
        val offset = if (minuteOfDay <= MINUTES_PER_DAY / 2) -minuteOfDay else MINUTES_PER_DAY.toInt() - minuteOfDay
        return "GMT%s%02d:%02d".format(Locale.ROOT, if (offset < 0) "-" else "+", abs(offset) / 60, abs(offset) % 60)
    }

    private fun stoppedNotification(work: StoppedWork): Notification {
        val title = if (work.after.isEndEstimated) R.string.estimated_end_saved else R.string.session_saved
        val workedTime = TimeUtils.formatDuration(work.after.netMinutes(work.end))
        val text = textOf(R.string.labelled, textOf(R.string.working_time), workedTime)
            .withLines(work.movedMessages())
            .resolve(context.resources)
        return builder(textOf(title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setTimeoutAfter(STOPPED_TIMEOUT_MILLIS)
            .addAction(action(R.string.undo, ACTION_UNDO) { putExtra(EXTRA_STOPPED_WORK, work) })
            .build()
    }

    private fun builder(title: UiText) = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title.resolve(context.resources))
        .setContentIntent(openApp())
        .setAutoCancel(false)
        .setOnlyAlertOnce(true)

    private fun openApp(): PendingIntent {
        // Like the launcher, so that a running app only comes to the front
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClass(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(title: Int, action: String, extras: Intent.() -> Unit = {}): NotificationCompat.Action {
        val intent = Intent(context, WorkNotificationReceiver::class.java).setAction(action).apply(extras)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return NotificationCompat.Action(0, context.getString(title), PendingIntent.getBroadcast(context, 0, intent, flags))
    }

    @SuppressLint("MissingPermission") // included in areNotificationsEnabled
    private fun notify(id: Int, notification: Notification) {
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.work_notification_channel))
                .setShowBadge(false)
                .build()
        )
        manager.notify(id, notification)
    }

    internal companion object {
        const val RUNNING_ID = 1
        const val STOPPED_ID = 2
        private const val CHANNEL = "running_work"
        private const val MINUTES_PER_DAY = 24 * 60L
        private const val STOPPED_TIMEOUT_MILLIS = 2 * 60_000L

        private const val ACTION_PAUSE = "net.no_12.stempler.PAUSE"
        private const val ACTION_RESUME = "net.no_12.stempler.RESUME"
        private const val ACTION_STOP = "net.no_12.stempler.STOP"
        private const val ACTION_UNDO = "net.no_12.stempler.UNDO"
        private const val EXTRA_STOPPED_WORK = "stopped_work"
    }
}
