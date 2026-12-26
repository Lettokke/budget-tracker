package com.lettokke.budgettracker.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["dateEpochDay"]),
        Index(value = ["type"]),
        Index(value = ["isDeleted"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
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
        fun fromDomain(item: TransactionItem): TransactionEntity = TransactionEntity(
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
