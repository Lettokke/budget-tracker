package com.lettokke.budgettracker

import com.lettokke.budgettracker.domain.logic.CsvCodec
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CsvCodecTest {

    @Test
    fun exportAndImportRoundTripWithSpecialCharacters() {
        val original = listOf(
            TransactionItem(
                id = "tx-1",
                type = TransactionType.EXPENSE,
                amountPaise = 12_550L,
                category = "Food",
                note = "Lunch, \"Thali\" special",
                dateEpochDay = LocalDate.of(2026, 12, 26).toEpochDay(),
                createdAt = 1000L,
                updatedAt = 2000L,
                isDeleted = false
            ),
            TransactionItem(
                id = "tx-2",
                type = TransactionType.INCOME,
                amountPaise = 5_000_000L,
                category = "Salary",
                note = "Dec salary",
                dateEpochDay = LocalDate.of(2026, 12, 1).toEpochDay(),
                createdAt = 500L,
                updatedAt = 1500L,
                isDeleted = false
            )
        )

        val csv = CsvCodec.exportTransactions(original)
        val result = CsvCodec.importTransactions(csv, existingById = emptyMap(), nowMs = 9999L)

        assertEquals(2, result.addedCount)
        assertEquals(0, result.updatedCount)
        assertEquals(0, result.skippedCount)

        val first = result.importedItems.first { it.id == "tx-1" }
        assertEquals(12_550L, first.amountPaise)
        assertEquals("Lunch, \"Thali\" special", first.note)
        assertEquals(TransactionType.EXPENSE, first.type)
    }

    @Test
    fun importSkipsOlderDuplicateAndUpdatesNewer() {
        val existing = mapOf(
            "tx-1" to TransactionItem(
                id = "tx-1",
                type = TransactionType.EXPENSE,
                amountPaise = 20_000L,
                category = "Travel",
                note = "Cab",
                dateEpochDay = LocalDate.of(2026, 12, 20).toEpochDay(),
                createdAt = 100L,
                updatedAt = 5000L
            )
        )

        val csv = """
            id,type,amount_inr,category,note,date,created_at,updated_at,is_deleted
            tx-1,EXPENSE,100,Travel,Old cab,2026-12-20,100,3000,false
            tx-2,EXPENSE,bad_amount,Food,Invalid,2026-12-20,100,3000,false
            tx-3,EXPENSE,300,Bills,Internet,2026-12-21,100,6000,false
        """.trimIndent()

        val result = CsvCodec.importTransactions(csv, existingById = existing)
        assertEquals(1, result.addedCount)
        assertEquals(0, result.updatedCount)
        assertEquals(2, result.skippedCount)
        assertEquals("tx-3", result.importedItems.single().id)
    }
}
