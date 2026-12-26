package com.lettokke.budgettracker.domain.logic

import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import java.time.LocalDate
import java.util.UUID

data class CsvImportResult(
    val importedItems: List<TransactionItem>,
    val addedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int
)

/**
 * RFC 4180 CSV encoder and decoder for exporting/importing transactions.
 * Handles commas, double quotes, and newlines inside notes safely.
 */
object CsvCodec {

    private const val HEADER = "id,type,amount_inr,category,note,date,created_at,updated_at,is_deleted"

    fun exportTransactions(items: List<TransactionItem>, includeDeleted: Boolean = false): String {
        val sb = StringBuilder()
        sb.appendLine(HEADER)
        val filtered = if (includeDeleted) items else items.filter { !it.isDeleted }
        filtered.sortedWith(compareByDescending<TransactionItem> { it.dateEpochDay }.thenByDescending { it.createdAt })
            .forEach { item ->
                sb.append(escape(item.id)).append(',')
                sb.append(escape(item.type.name)).append(',')
                sb.append(escape(MoneyFormatter.formatPlainCsv(item.amountPaise))).append(',')
                sb.append(escape(item.category)).append(',')
                sb.append(escape(item.note)).append(',')
                sb.append(escape(item.date.toString())).append(',')
                sb.append(item.createdAt).append(',')
                sb.append(item.updatedAt).append(',')
                sb.append(item.isDeleted)
                sb.appendLine()
            }
        return sb.toString()
    }

    fun importTransactions(
        csvContent: String,
        existingById: Map<String, TransactionItem>,
        nowMs: Long = System.currentTimeMillis()
    ): CsvImportResult {
        val rows = parseCsvRows(csvContent.removePrefix("\uFEFF"))
        if (rows.isEmpty()) {
            return CsvImportResult(emptyList(), 0, 0, 0)
        }

        val headerRow = rows.first().map { it.trim().lowercase() }
        val hasHeader = headerRow.contains("amount_inr") || headerRow.contains("amount") || headerRow.contains("category")
        val dataRows = if (hasHeader) rows.drop(1) else rows

        fun colIndex(names: List<String>, fallback: Int): Int {
            if (!hasHeader) return fallback
            for (name in names) {
                val idx = headerRow.indexOf(name)
                if (idx >= 0) return idx
            }
            return -1
        }

        val idIdx = colIndex(listOf("id"), 0)
        val typeIdx = colIndex(listOf("type"), 1)
        val amountIdx = colIndex(listOf("amount_inr", "amount"), 2)
        val categoryIdx = colIndex(listOf("category"), 3)
        val noteIdx = colIndex(listOf("note", "description"), 4)
        val dateIdx = colIndex(listOf("date"), 5)
        val createdIdx = colIndex(listOf("created_at"), 6)
        val updatedIdx = colIndex(listOf("updated_at"), 7)
        val deletedIdx = colIndex(listOf("is_deleted"), 8)

        val toUpsert = mutableListOf<TransactionItem>()
        var added = 0
        var updated = 0
        var skipped = 0

        dataRows.forEach { row ->
            if (row.all { it.isBlank() }) return@forEach

            val rawAmount = row.getOrNull(amountIdx)?.trim().orEmpty()
            val amountPaise = MoneyFormatter.parseToPaise(rawAmount)
            val rawDate = row.getOrNull(dateIdx)?.trim().orEmpty()
            val parsedDate = try {
                if (rawDate.isBlank()) LocalDate.now() else LocalDate.parse(rawDate)
            } catch (_: Exception) {
                null
            }

            if (amountPaise == null || parsedDate == null) {
                skipped++
                return@forEach
            }

            val id = row.getOrNull(idIdx)?.trim()?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val type = TransactionType.fromString(row.getOrNull(typeIdx).orEmpty().ifBlank { "EXPENSE" })
            val category = row.getOrNull(categoryIdx)?.trim().orEmpty().ifBlank { "Other" }
            val note = row.getOrNull(noteIdx)?.trim().orEmpty()
            val createdAt = row.getOrNull(createdIdx)?.trim()?.toLongOrNull() ?: nowMs
            val updatedAt = row.getOrNull(updatedIdx)?.trim()?.toLongOrNull() ?: nowMs
            val isDeleted = row.getOrNull(deletedIdx)?.trim()?.equals("true", ignoreCase = true) ?: false

            val existing = existingById[id]
            if (existing == null) {
                toUpsert.add(
                    TransactionItem(
                        id = id,
                        type = type,
                        amountPaise = amountPaise,
                        category = category,
                        note = note,
                        dateEpochDay = parsedDate.toEpochDay(),
                        createdAt = createdAt,
                        updatedAt = updatedAt,
                        isDeleted = isDeleted
                    )
                )
                added++
            } else if (updatedAt > existing.updatedAt) {
                toUpsert.add(
                    TransactionItem(
                        id = id,
                        type = type,
                        amountPaise = amountPaise,
                        category = category,
                        note = note,
                        dateEpochDay = parsedDate.toEpochDay(),
                        createdAt = minOf(existing.createdAt, createdAt),
                        updatedAt = updatedAt,
                        isDeleted = isDeleted
                    )
                )
                updated++
            } else {
                skipped++
            }
        }

        return CsvImportResult(
            importedItems = toUpsert,
            addedCount = added,
            updatedCount = updated,
            skippedCount = skipped
        )
    }

    private fun escape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    internal fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            currentField.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentField.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                ch == '\r' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    rows.add(currentRow.toList())
                    currentRow.clear()
                    if (i + 1 < input.length && input[i + 1] == '\n') i++
                }
                ch == '\n' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> currentField.append(ch)
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            rows.add(currentRow.toList())
        }

        return rows
    }
}
