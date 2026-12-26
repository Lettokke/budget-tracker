package com.lettokke.budgettracker.domain.logic

import com.lettokke.budgettracker.domain.model.BudgetSummary
import com.lettokke.budgettracker.domain.model.BudgetWarningLevel
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import java.time.LocalDate
import java.time.YearMonth

data class CategoryTotal(
    val category: String,
    val totalPaise: Long,
    val percentage: Double,
    val count: Int
)

data class DailyTotal(
    val date: LocalDate,
    val totalPaise: Long
)

data class MonthlyTotal(
    val yearMonth: YearMonth,
    val expensePaise: Long,
    val incomePaise: Long
)

object BudgetCalculator {

    fun activeTransactions(items: List<TransactionItem>): List<TransactionItem> =
        items.filter { !it.isDeleted }

    fun todayTotalPaise(items: List<TransactionItem>, today: LocalDate): Long {
        val todayDay = today.toEpochDay()
        return activeTransactions(items)
            .asSequence()
            .filter { it.type == TransactionType.EXPENSE && it.dateEpochDay == todayDay }
            .sumOf { it.amountPaise }
    }

    fun todayExpenses(items: List<TransactionItem>, today: LocalDate): List<TransactionItem> {
        val todayDay = today.toEpochDay()
        return activeTransactions(items)
            .filter { it.type == TransactionType.EXPENSE && it.dateEpochDay == todayDay }
            .sortedByDescending { it.createdAt }
    }

    fun summarizeMonth(
        items: List<TransactionItem>,
        month: YearMonth,
        monthlyBudgetPaise: Long,
        today: LocalDate
    ): BudgetSummary {
        val startDay = month.atDay(1).toEpochDay()
        val endDay = month.atEndOfMonth().toEpochDay()

        val monthItems = activeTransactions(items).filter { it.dateEpochDay in startDay..endDay }
        val spentPaise = monthItems.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
        val incomePaise = monthItems.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }
        val savingsPaise = incomePaise - spentPaise
        val savingsRate = if (incomePaise > 0L) {
            (savingsPaise.toDouble() / incomePaise.toDouble()) * 100.0
        } else {
            0.0
        }

        val currentMonth = YearMonth.from(today)
        val remainingDays = when {
            month < currentMonth -> 0
            month > currentMonth -> month.lengthOfMonth()
            else -> (month.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
        }

        val remainingPaise = if (monthlyBudgetPaise > 0L) monthlyBudgetPaise - spentPaise else 0L
        val safeDailySpendPaise = if (monthlyBudgetPaise > 0L && remainingPaise > 0L && remainingDays > 0) {
            remainingPaise / remainingDays
        } else {
            0L
        }

        val usagePercent = if (monthlyBudgetPaise > 0L) {
            (spentPaise.toDouble() / monthlyBudgetPaise.toDouble()) * 100.0
        } else {
            0.0
        }

        val warningLevel = when {
            monthlyBudgetPaise <= 0L -> BudgetWarningLevel.NONE
            spentPaise >= monthlyBudgetPaise -> BudgetWarningLevel.EXCEEDED_100
            spentPaise * 100L >= monthlyBudgetPaise * 80L -> BudgetWarningLevel.WARNING_80
            else -> BudgetWarningLevel.NONE
        }

        return BudgetSummary(
            monthlyBudgetPaise = monthlyBudgetPaise,
            spentPaise = spentPaise,
            incomePaise = incomePaise,
            remainingPaise = remainingPaise,
            safeDailySpendPaise = safeDailySpendPaise,
            savingsPaise = savingsPaise,
            savingsRatePercent = savingsRate,
            usagePercent = usagePercent,
            warningLevel = warningLevel,
            remainingDaysInMonth = remainingDays
        )
    }

    fun categoryBreakdown(items: List<TransactionItem>, month: YearMonth): List<CategoryTotal> {
        val startDay = month.atDay(1).toEpochDay()
        val endDay = month.atEndOfMonth().toEpochDay()
        val expenses = activeTransactions(items)
            .filter { it.type == TransactionType.EXPENSE && it.dateEpochDay in startDay..endDay }
        val grandTotal = expenses.sumOf { it.amountPaise }
        if (grandTotal <= 0L) return emptyList()

        return expenses
            .groupBy { it.category }
            .map { (cat, list) ->
                val total = list.sumOf { it.amountPaise }
                CategoryTotal(
                    category = cat,
                    totalPaise = total,
                    percentage = (total.toDouble() / grandTotal.toDouble()) * 100.0,
                    count = list.size
                )
            }
            .sortedByDescending { it.totalPaise }
    }

    fun dailyTotalsForMonth(items: List<TransactionItem>, month: YearMonth): List<DailyTotal> {
        val startDay = month.atDay(1).toEpochDay()
        val endDay = month.atEndOfMonth().toEpochDay()
        val grouped = activeTransactions(items)
            .filter { it.type == TransactionType.EXPENSE && it.dateEpochDay in startDay..endDay }
            .groupBy { it.dateEpochDay }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

        return (1..month.lengthOfMonth()).map { day ->
            val date = month.atDay(day)
            DailyTotal(date = date, totalPaise = grouped[date.toEpochDay()] ?: 0L)
        }
    }

    fun monthlyTotals(
        items: List<TransactionItem>,
        endMonth: YearMonth,
        monthCount: Int = 6
    ): List<MonthlyTotal> {
        val active = activeTransactions(items)
        return (monthCount - 1 downTo 0).map { offset ->
            val ym = endMonth.minusMonths(offset.toLong())
            val startDay = ym.atDay(1).toEpochDay()
            val endDay = ym.atEndOfMonth().toEpochDay()
            val inMonth = active.filter { it.dateEpochDay in startDay..endDay }
            MonthlyTotal(
                yearMonth = ym,
                expensePaise = inMonth.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise },
                incomePaise = inMonth.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }
            )
        }
    }
}
