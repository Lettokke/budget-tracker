package com.lettokke.budgettracker

import com.lettokke.budgettracker.domain.logic.BudgetCalculator
import com.lettokke.budgettracker.domain.model.BudgetWarningLevel
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetCalculatorTest {

    private val today = LocalDate.of(2026, 12, 26)
    private val month = YearMonth.of(2026, 12)

    private fun tx(
        id: String,
        type: TransactionType = TransactionType.EXPENSE,
        rupees: Long,
        category: String = "Food",
        date: LocalDate = today,
        deleted: Boolean = false
    ) = TransactionItem(
        id = id,
        type = type,
        amountPaise = rupees * 100L,
        category = category,
        note = "",
        dateEpochDay = date.toEpochDay(),
        createdAt = 1000L,
        updatedAt = 1000L,
        isDeleted = deleted
    )

    @Test
    fun todayTotalsExcludeDeletedAndIncomeAndOtherDays() {
        val items = listOf(
            tx("1", rupees = 200),
            tx("2", rupees = 150, category = "Travel"),
            tx("3", rupees = 500, deleted = true),
            tx("4", type = TransactionType.INCOME, rupees = 5000, category = "Salary"),
            tx("5", rupees = 300, date = today.minusDays(1))
        )

        assertEquals(35_000L, BudgetCalculator.todayTotalPaise(items, today))
        assertEquals(2, BudgetCalculator.todayExpenses(items, today).size)
    }

    @Test
    fun monthlyBudgetWarningsAndSafeDailySpend() {
        // Dec 26..31 => 6 days remaining including today
        val budget = 10_000L * 100L

        val under = listOf(tx("1", rupees = 7999))
        val s1 = BudgetCalculator.summarizeMonth(under, month, budget, today)
        assertEquals(BudgetWarningLevel.NONE, s1.warningLevel)
        assertEquals(200_100L, s1.remainingPaise)
        assertEquals(6, s1.remainingDaysInMonth)
        assertEquals(33_350L, s1.safeDailySpendPaise)

        val at80 = listOf(tx("1", rupees = 8000))
        val s2 = BudgetCalculator.summarizeMonth(at80, month, budget, today)
        assertEquals(BudgetWarningLevel.WARNING_80, s2.warningLevel)

        val at100 = listOf(tx("1", rupees = 10_000))
        val s3 = BudgetCalculator.summarizeMonth(at100, month, budget, today)
        assertEquals(BudgetWarningLevel.EXCEEDED_100, s3.warningLevel)
        assertEquals(0L, s3.safeDailySpendPaise)

        val over = listOf(tx("1", rupees = 12_000))
        val s4 = BudgetCalculator.summarizeMonth(over, month, budget, today)
        assertEquals(BudgetWarningLevel.EXCEEDED_100, s4.warningLevel)
        assertEquals(-200_000L, s4.remainingPaise)
        assertEquals(0L, s4.safeDailySpendPaise)
    }

    @Test
    fun incomeSavingsAndCategoryBreakdown() {
        val items = listOf(
            tx("inc1", type = TransactionType.INCOME, rupees = 50_000, category = "Salary"),
            tx("exp1", rupees = 6_000, category = "Food"),
            tx("exp2", rupees = 4_000, category = "Bills"),
            tx("exp3", rupees = 2_000, category = "Food", deleted = true)
        )

        val summary = BudgetCalculator.summarizeMonth(items, month, 0L, today)
        assertEquals(5_000_000L, summary.incomePaise)
        assertEquals(1_000_000L, summary.spentPaise)
        assertEquals(4_000_000L, summary.savingsPaise)
        assertEquals(80.0, summary.savingsRatePercent, 0.01)

        val breakdown = BudgetCalculator.categoryBreakdown(items, month)
        assertEquals(2, breakdown.size)
        assertEquals("Food", breakdown[0].category)
        assertEquals(600_000L, breakdown[0].totalPaise)
        assertEquals(60.0, breakdown[0].percentage, 0.01)
    }

    @Test
    fun editReflectedInTotals() {
        val original = listOf(tx("1", rupees = 200))
        assertEquals(20_000L, BudgetCalculator.todayTotalPaise(original, today))

        val edited = listOf(tx("1", rupees = 450))
        assertEquals(45_000L, BudgetCalculator.todayTotalPaise(edited, today))
    }

    @Test
    fun monthlyAndDailyReportsShape() {
        val items = listOf(
            tx("1", rupees = 100, date = LocalDate.of(2026, 12, 1)),
            tx("2", rupees = 250, date = LocalDate.of(2026, 12, 26)),
            tx("3", rupees = 500, date = LocalDate.of(2026, 11, 15))
        )
        val daily = BudgetCalculator.dailyTotalsForMonth(items, month)
        assertEquals(31, daily.size)
        assertEquals(10_000L, daily[0].totalPaise)
        assertEquals(25_000L, daily[25].totalPaise)

        val monthly = BudgetCalculator.monthlyTotals(items, month, monthCount = 6)
        assertEquals(6, monthly.size)
        assertEquals(YearMonth.of(2026, 11), monthly[4].yearMonth)
        assertEquals(50_000L, monthly[4].expensePaise)
        assertEquals(35_000L, monthly[5].expensePaise)
        assertTrue(monthly.take(4).all { it.expensePaise == 0L })
    }
}
