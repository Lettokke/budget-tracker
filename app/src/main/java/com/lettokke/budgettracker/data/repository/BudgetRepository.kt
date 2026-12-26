package com.lettokke.budgettracker.data.repository

import com.lettokke.budgettracker.data.local.SettingsStore
import com.lettokke.budgettracker.data.local.SyncMetadata
import com.lettokke.budgettracker.data.local.TransactionDao
import com.lettokke.budgettracker.data.local.TransactionEntity
import com.lettokke.budgettracker.domain.model.BudgetSettings
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID

class BudgetRepository(
    private val dao: TransactionDao,
    private val settingsStore: SettingsStore,
    private val onLocalDataChanged: () -> Unit = {}
) {
    val activeTransactionsFlow: Flow<List<TransactionItem>> =
        dao.observeAllActive().map { list -> list.map { it.toDomain() } }

    val budgetSettingsFlow: Flow<BudgetSettings> = settingsStore.budgetSettingsFlow

    val syncMetadataFlow: Flow<SyncMetadata> = settingsStore.syncMetadataFlow

    suspend fun getAllTransactionsIncludingDeleted(): List<TransactionItem> =
        dao.getAllIncludingDeleted().map { it.toDomain() }

    suspend fun getAllActiveTransactions(): List<TransactionItem> =
        dao.getAllActive().map { it.toDomain() }

    suspend fun getBudgetSettings(): BudgetSettings = settingsStore.getBudgetSettings()

    suspend fun addTransaction(
        type: TransactionType,
        amountPaise: Long,
        category: String,
        note: String,
        date: LocalDate
    ): TransactionItem {
        val now = System.currentTimeMillis()
        val item = TransactionItem(
            id = UUID.randomUUID().toString(),
            type = type,
            amountPaise = amountPaise,
            category = category.trim(),
            note = note.trim(),
            dateEpochDay = date.toEpochDay(),
            createdAt = now,
            updatedAt = now,
            isDeleted = false
        )
        dao.upsert(TransactionEntity.fromDomain(item))
        onLocalDataChanged()
        return item
    }

    suspend fun updateTransaction(
        id: String,
        type: TransactionType,
        amountPaise: Long,
        category: String,
        note: String,
        date: LocalDate
    ): TransactionItem? {
        val existing = dao.getById(id) ?: return null
        val now = maxOf(System.currentTimeMillis(), existing.updatedAt + 1L)
        val updated = existing.copy(
            type = type.name,
            amountPaise = amountPaise,
            category = category.trim(),
            note = note.trim(),
            dateEpochDay = date.toEpochDay(),
            updatedAt = now,
            isDeleted = false
        )
        dao.upsert(updated)
        onLocalDataChanged()
        return updated.toDomain()
    }

    suspend fun deleteTransaction(id: String) {
        val existing = dao.getById(id) ?: return
        val now = maxOf(System.currentTimeMillis(), existing.updatedAt + 1L)
        dao.softDelete(id = id, updatedAt = now)
        onLocalDataChanged()
    }

    suspend fun restoreDeletedTransaction(id: String) {
        val existing = dao.getById(id) ?: return
        val now = maxOf(System.currentTimeMillis(), existing.updatedAt + 1L)
        dao.upsert(existing.copy(isDeleted = false, updatedAt = now))
        onLocalDataChanged()
    }

    suspend fun upsertMergedTransactions(items: List<TransactionItem>) {
        if (items.isNotEmpty()) {
            dao.upsertAll(items.map { TransactionEntity.fromDomain(it) })
        }
    }

    suspend fun setMonthlyBudget(amountPaise: Long) {
        val existing = settingsStore.getBudgetSettings()
        val now = maxOf(System.currentTimeMillis(), existing.monthlyBudgetUpdatedAt + 1L)
        settingsStore.setMonthlyBudget(amountPaise, updatedAt = now)
        onLocalDataChanged()
    }

    suspend fun setReminderEnabled(enabled: Boolean) {
        val existing = settingsStore.getBudgetSettings()
        val now = maxOf(System.currentTimeMillis(), existing.reminderUpdatedAt + 1L)
        settingsStore.setReminderEnabled(enabled, updatedAt = now)
        onLocalDataChanged()
    }

    suspend fun setDarkModeEnabled(enabled: Boolean) {
        val existing = settingsStore.getBudgetSettings()
        val now = maxOf(System.currentTimeMillis(), existing.darkModeUpdatedAt + 1L)
        settingsStore.setDarkModeEnabled(enabled, updatedAt = now)
        onLocalDataChanged()
    }

    suspend fun applyMergedSettings(settings: BudgetSettings) {
        settingsStore.applyMergedSettings(settings)
    }

    suspend fun getOrCreateDeviceId(): String = settingsStore.getOrCreateDeviceId()

    suspend fun getSyncMetadata(): SyncMetadata = settingsStore.getSyncMetadata()

    suspend fun setSignedInEmail(email: String?) = settingsStore.setSignedInEmail(email)

    suspend fun updateSyncResult(
        status: String,
        lastBackupTimeMs: Long? = null,
        lastRemoteExportedAtMs: Long? = null
    ) = settingsStore.updateSyncResult(status, lastBackupTimeMs, lastRemoteExportedAtMs)
}
