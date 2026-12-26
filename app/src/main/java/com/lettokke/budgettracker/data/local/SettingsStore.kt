package com.lettokke.budgettracker.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lettokke.budgettracker.domain.model.BudgetSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "budget_settings")

data class SyncMetadata(
    val signedInEmail: String? = null,
    val lastBackupTimeMs: Long = 0L,
    val lastRemoteExportedAtMs: Long = 0L,
    val lastSyncStatus: String = "Not backed up yet"
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val MONTHLY_BUDGET_PAISE = longPreferencesKey("monthly_budget_paise")
        val MONTHLY_BUDGET_UPDATED_AT = longPreferencesKey("monthly_budget_updated_at")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_UPDATED_AT = longPreferencesKey("reminder_updated_at")
        val DARK_MODE_ENABLED = booleanPreferencesKey("dark_mode_enabled")
        val DARK_MODE_UPDATED_AT = longPreferencesKey("dark_mode_updated_at")

        val DEVICE_ID = stringPreferencesKey("device_id")
        val SIGNED_IN_EMAIL = stringPreferencesKey("signed_in_email")
        val LAST_BACKUP_TIME_MS = longPreferencesKey("last_backup_time_ms")
        val LAST_REMOTE_EXPORTED_AT_MS = longPreferencesKey("last_remote_exported_at_ms")
        val LAST_SYNC_STATUS = stringPreferencesKey("last_sync_status")
    }

    val budgetSettingsFlow: Flow<BudgetSettings> = context.dataStore.data.map { prefs ->
        BudgetSettings(
            monthlyBudgetPaise = prefs[Keys.MONTHLY_BUDGET_PAISE] ?: 0L,
            monthlyBudgetUpdatedAt = prefs[Keys.MONTHLY_BUDGET_UPDATED_AT] ?: 0L,
            reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: false,
            reminderUpdatedAt = prefs[Keys.REMINDER_UPDATED_AT] ?: 0L,
            darkModeEnabled = prefs[Keys.DARK_MODE_ENABLED] ?: true,
            darkModeUpdatedAt = prefs[Keys.DARK_MODE_UPDATED_AT] ?: 0L
        )
    }

    val syncMetadataFlow: Flow<SyncMetadata> = context.dataStore.data.map { prefs ->
        SyncMetadata(
            signedInEmail = prefs[Keys.SIGNED_IN_EMAIL]?.takeIf { it.isNotBlank() },
            lastBackupTimeMs = prefs[Keys.LAST_BACKUP_TIME_MS] ?: 0L,
            lastRemoteExportedAtMs = prefs[Keys.LAST_REMOTE_EXPORTED_AT_MS] ?: 0L,
            lastSyncStatus = prefs[Keys.LAST_SYNC_STATUS] ?: "Not backed up yet"
        )
    }

    suspend fun getBudgetSettings(): BudgetSettings = budgetSettingsFlow.first()

    suspend fun getSyncMetadata(): SyncMetadata = syncMetadataFlow.first()

    suspend fun getOrCreateDeviceId(): String {
        val current = context.dataStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val newId = UUID.randomUUID().toString()
        context.dataStore.edit { it[Keys.DEVICE_ID] = newId }
        return newId
    }

    suspend fun setMonthlyBudget(amountPaise: Long, updatedAt: Long = System.currentTimeMillis()) {
        context.dataStore.edit {
            it[Keys.MONTHLY_BUDGET_PAISE] = amountPaise.coerceAtLeast(0L)
            it[Keys.MONTHLY_BUDGET_UPDATED_AT] = updatedAt
        }
    }

    suspend fun setReminderEnabled(enabled: Boolean, updatedAt: Long = System.currentTimeMillis()) {
        context.dataStore.edit {
            it[Keys.REMINDER_ENABLED] = enabled
            it[Keys.REMINDER_UPDATED_AT] = updatedAt
        }
    }

    suspend fun setDarkModeEnabled(enabled: Boolean, updatedAt: Long = System.currentTimeMillis()) {
        context.dataStore.edit {
            it[Keys.DARK_MODE_ENABLED] = enabled
            it[Keys.DARK_MODE_UPDATED_AT] = updatedAt
        }
    }

    suspend fun applyMergedSettings(settings: BudgetSettings) {
        context.dataStore.edit {
            it[Keys.MONTHLY_BUDGET_PAISE] = settings.monthlyBudgetPaise
            it[Keys.MONTHLY_BUDGET_UPDATED_AT] = settings.monthlyBudgetUpdatedAt
            it[Keys.REMINDER_ENABLED] = settings.reminderEnabled
            it[Keys.REMINDER_UPDATED_AT] = settings.reminderUpdatedAt
            it[Keys.DARK_MODE_ENABLED] = settings.darkModeEnabled
            it[Keys.DARK_MODE_UPDATED_AT] = settings.darkModeUpdatedAt
        }
    }

    suspend fun setSignedInEmail(email: String?) {
        context.dataStore.edit {
            if (email.isNullOrBlank()) {
                it.remove(Keys.SIGNED_IN_EMAIL)
            } else {
                it[Keys.SIGNED_IN_EMAIL] = email
            }
        }
    }

    suspend fun updateSyncResult(
        status: String,
        lastBackupTimeMs: Long? = null,
        lastRemoteExportedAtMs: Long? = null
    ) {
        context.dataStore.edit {
            it[Keys.LAST_SYNC_STATUS] = status
            if (lastBackupTimeMs != null) {
                it[Keys.LAST_BACKUP_TIME_MS] = lastBackupTimeMs
            }
            if (lastRemoteExportedAtMs != null) {
                it[Keys.LAST_REMOTE_EXPORTED_AT_MS] = lastRemoteExportedAtMs
            }
        }
    }
}
