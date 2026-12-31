package net.no_12.stempler.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import net.no_12.stempler.appContainer
import java.util.concurrent.TimeUnit

/** Runs the automatic backup while the app is closed. Android decides when exactly. */
class BackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result = when {
        applicationContext.appContainer.autoBackup.run() -> Result.success()
        runAttemptCount < MAX_RETRIES -> Result.retry()
        else -> Result.failure() // the next day is not affected
    }

    companion object {
        private const val NAME = "auto_backup"
        private const val MAX_RETRIES = 2

        fun setScheduled(context: Context, scheduled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (scheduled) {
                val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                    .setInitialDelay(1, TimeUnit.DAYS) // the first one is made right away
                    .build()
                workManager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            } else {
                workManager.cancelUniqueWork(NAME)
            }
        }
    }
}
