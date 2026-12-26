package com.lettokke.budgettracker.data.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lettokke.budgettracker.BudgetTrackerApp
import java.util.concurrent.TimeUnit

object BackupSyncScheduler {
    private const val ONE_TIME_WORK_NAME = "drive_backup_auto_sync"
    private const val PERIODIC_WORK_NAME = "drive_backup_periodic_sync"

    private val connectedConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun enqueueDebouncedSync(context: Context) {
        val request = OneTimeWorkRequestBuilder<BackupSyncWorker>()
            .setConstraints(connectedConstraints)
            .setInitialDelay(5, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(ONE_TIME_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun ensurePeriodicSync(context: Context) {
        val request = PeriodicWorkRequestBuilder<BackupSyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(connectedConstraints)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class BackupSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BudgetTrackerApp ?: return Result.success()
        if (app.driveBackupManager.getSignedInEmail() == null) {
            return Result.success()
        }

        return when (app.driveBackupManager.syncAndMerge()) {
            is BackupSyncOutcome.Success -> Result.success()
            is BackupSyncOutcome.Offline -> Result.retry()
            is BackupSyncOutcome.Error -> Result.retry()
            is BackupSyncOutcome.NotSignedIn -> Result.success()
            is BackupSyncOutcome.NeedsConsent -> Result.success()
        }
    }
}
