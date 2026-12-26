package com.lettokke.budgettracker

import android.app.Application
import com.lettokke.budgettracker.data.backup.BackupSyncScheduler
import com.lettokke.budgettracker.data.backup.DriveBackupManager
import com.lettokke.budgettracker.data.local.AppDatabase
import com.lettokke.budgettracker.data.local.SettingsStore
import com.lettokke.budgettracker.data.repository.BudgetRepository

class BudgetTrackerApp : Application() {
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var repository: BudgetRepository
        private set
    lateinit var driveBackupManager: DriveBackupManager
        private set

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        repository = BudgetRepository(
            dao = db.transactionDao(),
            settingsStore = settingsStore,
            onLocalDataChanged = {
                if (driveBackupManager.getSignedInEmail() != null) {
                    BackupSyncScheduler.enqueueDebouncedSync(this)
                }
            }
        )
        driveBackupManager = DriveBackupManager(this, repository)
    }
}
