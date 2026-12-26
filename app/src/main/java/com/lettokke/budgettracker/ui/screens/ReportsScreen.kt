package com.lettokke.budgettracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lettokke.budgettracker.domain.logic.BudgetCalculator
import com.lettokke.budgettracker.domain.logic.MoneyFormatter
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.ui.components.CategoryDonutChart
import com.lettokke.budgettracker.ui.components.CategoryLegendRow
import com.lettokke.budgettracker.ui.components.DailyBarChart
import com.lettokke.budgettracker.ui.components.MonthlyTotalsBarChart
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val MONTH_YEAR_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")

@Composable
fun ReportsScreen(
    transactions: List<TransactionItem>,
    selectedMonth: YearMonth,
    monthlyBudgetPaise: Long,
    today: LocalDate,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit
) {
    val summary = remember(transactions, selectedMonth, monthlyBudgetPaise, today) {
        BudgetCalculator.summarizeMonth(transactions, selectedMonth, monthlyBudgetPaise, today)
    }
    val categoryTotals = remember(transactions, selectedMonth) {
        BudgetCalculator.categoryBreakdown(transactions, selectedMonth)
    }
    val dailyTotals = remember(transactions, selectedMonth) {
        BudgetCalculator.dailyTotalsForMonth(transactions, selectedMonth)
    }
    val monthlyTotals = remember(transactions, selectedMonth) {
        BudgetCalculator.monthlyTotals(transactions, selectedMonth, monthCount = 6)
    }

    val nonZeroDays = dailyTotals.count { it.totalPaise > 0L }
    val avgPerActiveDay = if (nonZeroDays > 0) summary.spentPaise / nonZeroDays else 0L
    val peakDay = dailyTotals.maxByOrNull { it.totalPaise }?.takeIf { it.totalPaise > 0L }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Reports", style = MaterialTheme.typography.headlineMedium)
        }

        // Month selector
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPreviousMonth) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                    }
                    Text(
                        text = selectedMonth.format(MONTH_YEAR_FORMAT),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onNextMonth) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                    }
                }
            }
        }

        // Monthly totals summary cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportStatCard(
                    label = "Spent",
                    value = MoneyFormatter.formatInr(summary.spentPaise),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                ReportStatCard(
                    label = "Income",
                    value = MoneyFormatter.formatInr(summary.incomePaise),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            ReportStatCard(
                label = "Net Savings (${selectedMonth.format(DateTimeFormatter.ofPattern("MMM"))})",
                value = MoneyFormatter.formatInr(summary.savingsPaise),
                color = if (summary.savingsPaise >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Category chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Spending by Category", style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CategoryDonutChart(
                            categories = categoryTotals,
                            totalExpensePaise = summary.spentPaise
                        )
                    }

                    if (categoryTotals.isEmpty()) {
                        Text(
                            text = "No expenses logged in this month yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            categoryTotals.forEachIndexed { idx, cat ->
                                CategoryLegendRow(cat)
                                if (idx < categoryTotals.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Daily totals chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Daily Totals", style = MaterialTheme.typography.titleLarge)
                    DailyBarChart(dailyTotals = dailyTotals)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Avg active day: ${MoneyFormatter.formatInr(avgPerActiveDay)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (peakDay != null) {
                            Text(
                                text = "Peak (${peakDay.date.dayOfMonth}): ${MoneyFormatter.formatInr(peakDay.totalPaise)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 6-Month totals chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Last 6 Months", style = MaterialTheme.typography.titleLarge)
                    MonthlyTotalsBarChart(monthlyTotals = monthlyTotals)
                    Spacer(Modifier.height(4.dp))
                    monthlyTotals.reversed().forEach { mt ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = mt.yearMonth.format(MONTH_YEAR_FORMAT),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "In ${MoneyFormatter.formatInr(mt.incomePaise)} · Out ${MoneyFormatter.formatInr(mt.expensePaise)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportStatCard(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
