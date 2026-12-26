package com.lettokke.budgettracker.domain.model

import java.time.LocalDate

enum class TransactionType {
    EXPENSE,
    INCOME;

    companion object {
        fun fromString(value: String): TransactionType =
            entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) } ?: EXPENSE
    }
}

enum class ExpenseCategory(val label: String, val colorHex: Long) {
    FOOD("Food", 0xFFFF8A65),
    TRAVEL("Travel", 0xFF4FC3F7),
    BILLS("Bills", 0xFFFFB74D),
    SHOPPING("Shopping", 0xFFBA68C8),
    HEALTH("Health", 0xFF81C784),
    OTHER("Other", 0xFF90A4AE);

    companion object {
        val labels: List<String> = entries.map { it.label }

        fun fromLabel(label: String): ExpenseCategory =
            entries.firstOrNull { it.label.equals(label.trim(), ignoreCase = true) } ?: OTHER
    }
}

enum class IncomeCategory(val label: String, val colorHex: Long) {
    SALARY("Salary", 0xFF16C79A),
    FREELANCE("Freelance", 0xFF4DD0E1),
    GIFT("Gift", 0xFFFFD54F),
    INVESTMENT("Investment", 0xFF7986CB),
    OTHER("Other", 0xFF90A4AE);

    companion object {
        val labels: List<String> = entries.map { it.label }

        fun fromLabel(label: String): IncomeCategory =
            entries.firstOrNull { it.label.equals(label.trim(), ignoreCase = true) } ?: OTHER
    }
}

data class TransactionItem(
    val id: String,
    val type: TransactionType,
    val amountPaise: Long,
    val category: String,
    val note: String,
    val dateEpochDay: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false
) {
    val date: LocalDate
        get() = LocalDate.ofEpochDay(dateEpochDay)
}

data class BudgetSettings(
    val monthlyBudgetPaise: Long = 0L,
    val monthlyBudgetUpdatedAt: Long = 0L,
    val reminderEnabled: Boolean = false,
    val reminderUpdatedAt: Long = 0L,
    val darkModeEnabled: Boolean = true,
    val darkModeUpdatedAt: Long = 0L
)

enum class BudgetWarningLevel {
    NONE,
    WARNING_80,
    EXCEEDED_100
}

data class BudgetSummary(
    val monthlyBudgetPaise: Long,
    val spentPaise: Long,
    val incomePaise: Long,
    val remainingPaise: Long,
    val safeDailySpendPaise: Long,
    val savingsPaise: Long,
    val savingsRatePercent: Double,
    val usagePercent: Double,
    val warningLevel: BudgetWarningLevel,
    val remainingDaysInMonth: Int
)
