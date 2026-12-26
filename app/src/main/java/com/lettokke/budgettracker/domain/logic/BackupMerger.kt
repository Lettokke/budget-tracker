package com.lettokke.budgettracker.domain.logic

import com.lettokke.budgettracker.domain.model.BudgetSettings
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import kotlinx.serialization.Serializable

@Serializable
data class TransactionRecord(
    val id: String,
    val type: String,
    val amountPaise: Long,
    val category: String,
    val note: String,
    val dateEpochDay: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false
) {
    fun toDomain(): TransactionItem = TransactionItem(
        id = id,
        type = TransactionType.fromString(type),
        amountPaise = amountPaise,
        category = category,
        note = note,
        dateEpochDay = dateEpochDay,
        createdAt = createdAt,
        updatedAt = updatedAt,
        isDeleted = isDeleted
    )

    companion object {
        fun fromDomain(item: TransactionItem): TransactionRecord = TransactionRecord(
            id = item.id,
            type = item.type.name,
            amountPaise = item.amountPaise,
            category = item.category,
            note = item.note,
            dateEpochDay = item.dateEpochDay,
            createdAt = item.createdAt,
            updatedAt = item.updatedAt,
            isDeleted = item.isDeleted
        )
    }
}

@Serializable
data class BudgetSettingsRecord(
    val monthlyBudgetPaise: Long = 0L,
    val monthlyBudgetUpdatedAt: Long = 0L,
    val reminderEnabled: Boolean = false,
    val reminderUpdatedAt: Long = 0L,
    val darkModeEnabled: Boolean = true,
    val darkModeUpdatedAt: Long = 0L
) {
    fun toDomain(): BudgetSettings = BudgetSettings(
        monthlyBudgetPaise = monthlyBudgetPaise,
        monthlyBudgetUpdatedAt = monthlyBudgetUpdatedAt,
        reminderEnabled = reminderEnabled,
        reminderUpdatedAt = reminderUpdatedAt,
        darkModeEnabled = darkModeEnabled,
        darkModeUpdatedAt = darkModeUpdatedAt
    )

    companion object {
        fun fromDomain(settings: BudgetSettings): BudgetSettingsRecord = BudgetSettingsRecord(
            monthlyBudgetPaise = settings.monthlyBudgetPaise,
            monthlyBudgetUpdatedAt = settings.monthlyBudgetUpdatedAt,
            reminderEnabled = settings.reminderEnabled,
            reminderUpdatedAt = settings.reminderUpdatedAt,
            darkModeEnabled = settings.darkModeEnabled,
            darkModeUpdatedAt = settings.darkModeUpdatedAt
        )
    }
}

@Serializable
data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long,
    val deviceId: String,
    val transactions: List<TransactionRecord> = emptyList(),
    val settings: BudgetSettingsRecord = BudgetSettingsRecord()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class MergeResult(
    val mergedPayload: BackupPayload,
    val localToUpsert: List<TransactionItem>,
    val mergedSettings: BudgetSettings,
    val addedFromRemoteCount: Int,
    val updatedFromRemoteCount: Int,
    val deletedFromRemoteCount: Int,
    val shouldUploadToRemote: Boolean
)

/**
 * Pure, commutative, idempotent Last-Write-Wins (LWW) merger with tombstones.
 * Guarantees:
 * - Never overwrites a newer backup with older or empty data.
 * - Merges all transactions by unique UUID, preserving newer edits and deletions.
 * - Merges budget settings independently by field-level timestamps.
 */
object BackupMerger {

    fun isMeaningfullyEmpty(transactions: List<TransactionRecord>, settings: BudgetSettingsRecord): Boolean {
        return transactions.isEmpty() &&
            settings.monthlyBudgetUpdatedAt == 0L &&
            settings.reminderUpdatedAt == 0L &&
            settings.darkModeUpdatedAt == 0L
    }

    fun merge(
        local: BackupPayload,
        remote: BackupPayload?,
        nowMs: Long = System.currentTimeMillis()
    ): MergeResult {
        if (remote == null) {
            val localEmpty = isMeaningfullyEmpty(local.transactions, local.settings)
            return MergeResult(
                mergedPayload = local.copy(exportedAt = nowMs),
                localToUpsert = emptyList(),
                mergedSettings = local.settings.toDomain(),
                addedFromRemoteCount = 0,
                updatedFromRemoteCount = 0,
                deletedFromRemoteCount = 0,
                shouldUploadToRemote = !localEmpty
            )
        }

        val localMap = local.transactions.associateBy { it.id }
        val remoteMap = remote.transactions.associateBy { it.id }
        val allIds = localMap.keys + remoteMap.keys

        val mergedMap = linkedMapOf<String, TransactionRecord>()
        val localToUpsert = mutableListOf<TransactionItem>()
        var addedFromRemote = 0
        var updatedFromRemote = 0
        var deletedFromRemote = 0
        var differsFromRemote = false

        for (id in allIds.sorted()) {
            val l = localMap[id]
            val r = remoteMap[id]
            val winner = when {
                l == null -> {
                    localToUpsert.add(r!!.toDomain())
                    if (r.isDeleted) deletedFromRemote++ else addedFromRemote++
                    r
                }
                r == null -> {
                    differsFromRemote = true
                    l
                }
                else -> {
                    val chosen = pickWinner(l, r)
                    if (chosen != l) {
                        localToUpsert.add(chosen.toDomain())
                        if (chosen.isDeleted && !l.isDeleted) {
                            deletedFromRemote++
                        } else {
                            updatedFromRemote++
                        }
                    }
                    if (chosen != r) {
                        differsFromRemote = true
                    }
                    chosen
                }
            }
            mergedMap[id] = winner
        }

        val mergedSettings = mergeSettings(local.settings, remote.settings)
        if (mergedSettings != remote.settings) {
            differsFromRemote = true
        }

        val remoteNonEmpty = !isMeaningfullyEmpty(remote.transactions, remote.settings)
        val localEmpty = isMeaningfullyEmpty(local.transactions, local.settings)

        // Strict safety guard: never upload if local was completely empty while remote had data
        val shouldUpload = when {
            localEmpty && remoteNonEmpty -> false
            else -> differsFromRemote
        }

        val mergedExportedAt = if (shouldUpload) {
            maxOf(nowMs, remote.exportedAt + 1L, local.exportedAt)
        } else {
            maxOf(remote.exportedAt, local.exportedAt)
        }

        val mergedPayload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = mergedExportedAt,
            deviceId = local.deviceId,
            transactions = mergedMap.values.toList(),
            settings = mergedSettings
        )

        return MergeResult(
            mergedPayload = mergedPayload,
            localToUpsert = localToUpsert,
            mergedSettings = mergedSettings.toDomain(),
            addedFromRemoteCount = addedFromRemote,
            updatedFromRemoteCount = updatedFromRemote,
            deletedFromRemoteCount = deletedFromRemote,
            shouldUploadToRemote = shouldUpload
        )
    }

    private fun pickWinner(a: TransactionRecord, b: TransactionRecord): TransactionRecord {
        return when {
            a.updatedAt > b.updatedAt -> a
            b.updatedAt > a.updatedAt -> b
            // Deterministic tie-breaker: prefer deletion tombstone, then lexicographically stable fields
            a.isDeleted != b.isDeleted -> if (a.isDeleted) a else b
            a.createdAt != b.createdAt -> if (a.createdAt < b.createdAt) a else b
            else -> a
        }
    }

    private fun mergeSettings(
        local: BudgetSettingsRecord,
        remote: BudgetSettingsRecord
    ): BudgetSettingsRecord {
        val (budget, budgetTs) = if (local.monthlyBudgetUpdatedAt >= remote.monthlyBudgetUpdatedAt) {
            local.monthlyBudgetPaise to local.monthlyBudgetUpdatedAt
        } else {
            remote.monthlyBudgetPaise to remote.monthlyBudgetUpdatedAt
        }

        val (reminder, reminderTs) = if (local.reminderUpdatedAt >= remote.reminderUpdatedAt) {
            local.reminderEnabled to local.reminderUpdatedAt
        } else {
            remote.reminderEnabled to remote.reminderUpdatedAt
        }

        val (dark, darkTs) = if (local.darkModeUpdatedAt >= remote.darkModeUpdatedAt) {
            local.darkModeEnabled to local.darkModeUpdatedAt
        } else {
            remote.darkModeEnabled to remote.darkModeUpdatedAt
        }

        return BudgetSettingsRecord(
            monthlyBudgetPaise = budget,
            monthlyBudgetUpdatedAt = budgetTs,
            reminderEnabled = reminder,
            reminderUpdatedAt = reminderTs,
            darkModeEnabled = dark,
            darkModeUpdatedAt = darkTs
        )
    }
}
