package com.lettokke.budgettracker

import com.lettokke.budgettracker.domain.logic.BackupMerger
import com.lettokke.budgettracker.domain.logic.BackupPayload
import com.lettokke.budgettracker.domain.logic.BudgetSettingsRecord
import com.lettokke.budgettracker.domain.logic.TransactionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMergerTest {

    private fun rec(
        id: String,
        paise: Long = 10_000L,
        note: String = "",
        updatedAt: Long = 1000L,
        deleted: Boolean = false
    ) = TransactionRecord(
        id = id,
        type = "EXPENSE",
        amountPaise = paise,
        category = "Food",
        note = note,
        dateEpochDay = 20_813L,
        createdAt = 500L,
        updatedAt = updatedAt,
        isDeleted = deleted
    )

    @Test
    fun emptyNewPhoneRestoresAllDataAndNeverOverwritesRemote() {
        val emptyLocal = BackupPayload(
            exportedAt = 0L,
            deviceId = "phone-b",
            transactions = emptyList(),
            settings = BudgetSettingsRecord()
        )
        val remote = BackupPayload(
            exportedAt = 5000L,
            deviceId = "phone-a",
            transactions = listOf(rec("1", paise = 25_000L, note = "Lunch")),
            settings = BudgetSettingsRecord(
                monthlyBudgetPaise = 2_000_000L,
                monthlyBudgetUpdatedAt = 4000L,
                reminderEnabled = true,
                reminderUpdatedAt = 4500L
            )
        )

        val result = BackupMerger.merge(emptyLocal, remote, nowMs = 9000L)
        assertFalse("Empty phone must never upload over non-empty remote", result.shouldUploadToRemote)
        assertEquals(1, result.addedFromRemoteCount)
        assertEquals(1, result.localToUpsert.size)
        assertEquals(2_000_000L, result.mergedSettings.monthlyBudgetPaise)
        assertTrue(result.mergedSettings.reminderEnabled)
    }

    @Test
    fun deletionTombstonePropagatesFromRemote() {
        val local = BackupPayload(
            exportedAt = 2000L,
            deviceId = "phone-b",
            transactions = listOf(rec("1", paise = 20_000L, updatedAt = 1000L, deleted = false))
        )
        val remote = BackupPayload(
            exportedAt = 4000L,
            deviceId = "phone-a",
            transactions = listOf(rec("1", paise = 20_000L, updatedAt = 3000L, deleted = true))
        )

        val result = BackupMerger.merge(local, remote, nowMs = 5000L)
        assertEquals(1, result.deletedFromRemoteCount)
        assertTrue(result.localToUpsert.single().isDeleted)
        assertFalse("Local had stale data; remote already holds tombstone", result.shouldUploadToRemote)
    }

    @Test
    fun concurrentEditsMergeByIdAndLatestTimestampWins() {
        val phoneA = BackupPayload(
            exportedAt = 5000L,
            deviceId = "phone-a",
            transactions = listOf(
                rec("shared", paise = 50_000L, note = "A older", updatedAt = 1000L),
                rec("only-a", paise = 10_000L, updatedAt = 2000L)
            ),
            settings = BudgetSettingsRecord(
                monthlyBudgetPaise = 1_500_000L,
                monthlyBudgetUpdatedAt = 5000L,
                reminderEnabled = false,
                reminderUpdatedAt = 1000L
            )
        )
        val phoneB = BackupPayload(
            exportedAt = 6000L,
            deviceId = "phone-b",
            transactions = listOf(
                rec("shared", paise = 75_000L, note = "B newer", updatedAt = 4000L),
                rec("only-b", paise = 30_000L, updatedAt = 2500L)
            ),
            settings = BudgetSettingsRecord(
                monthlyBudgetPaise = 1_000_000L,
                monthlyBudgetUpdatedAt = 2000L,
                reminderEnabled = true,
                reminderUpdatedAt = 6000L
            )
        )

        val ab = BackupMerger.merge(phoneA, phoneB, nowMs = 10_000L)
        val ba = BackupMerger.merge(phoneB, phoneA, nowMs = 10_000L)

        // Commutativity check
        assertEquals(ab.mergedPayload.transactions, ba.mergedPayload.transactions)
        assertEquals(ab.mergedPayload.settings, ba.mergedPayload.settings)

        // Expected merged values
        assertEquals(3, ab.mergedPayload.transactions.size)
        assertEquals(75_000L, ab.mergedPayload.transactions.first { it.id == "shared" }.amountPaise)
        assertEquals(1_500_000L, ab.mergedSettings.monthlyBudgetPaise)
        assertTrue(ab.mergedSettings.reminderEnabled)
        assertTrue(ab.shouldUploadToRemote)
    }

    @Test
    fun mergeIsIdempotentAndSkipsNoOpUpload() {
        val local = BackupPayload(
            exportedAt = 5000L,
            deviceId = "phone-a",
            transactions = listOf(rec("1", updatedAt = 1000L)),
            settings = BudgetSettingsRecord(monthlyBudgetPaise = 500_000L, monthlyBudgetUpdatedAt = 1000L)
        )
        val remote = local.copy(deviceId = "phone-b")

        val result = BackupMerger.merge(local, remote, nowMs = 9000L)
        assertEquals(0, result.addedFromRemoteCount)
        assertEquals(0, result.updatedFromRemoteCount)
        assertEquals(0, result.deletedFromRemoteCount)
        assertFalse(result.shouldUploadToRemote)
    }

    @Test
    fun tieTimestampDeterministicallyPrefersDeleteTombstone() {
        val active = BackupPayload(
            exportedAt = 2000L,
            deviceId = "phone-a",
            transactions = listOf(rec("1", updatedAt = 2000L, deleted = false))
        )
        val tombstone = BackupPayload(
            exportedAt = 2000L,
            deviceId = "phone-b",
            transactions = listOf(rec("1", updatedAt = 2000L, deleted = true))
        )
        val r1 = BackupMerger.merge(active, tombstone, nowMs = 3000L)
        val r2 = BackupMerger.merge(tombstone, active, nowMs = 3000L)
        assertTrue(r1.mergedPayload.transactions.single().isDeleted)
        assertTrue(r2.mergedPayload.transactions.single().isDeleted)
    }
}
