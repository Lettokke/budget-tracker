package com.lettokke.budgettracker.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lettokke.budgettracker.domain.logic.MoneyFormatter
import com.lettokke.budgettracker.domain.model.ExpenseCategory
import com.lettokke.budgettracker.domain.model.IncomeCategory
import com.lettokke.budgettracker.domain.model.TransactionItem
import com.lettokke.budgettracker.domain.model.TransactionType
import com.lettokke.budgettracker.ui.components.TransactionRow
import java.time.LocalDate
import java.time.YearMonth

enum class DateRangeFilter(val label: String) {
    ALL("All time"),
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    LAST_7_DAYS("Last 7 days"),
    TODAY("Today")
}

enum class TypeFilter(val label: String) {
    ALL("All"),
    EXPENSE("Expenses"),
    INCOME("Income")
}

@Composable
fun HistoryScreen(
    transactions: List<TransactionItem>,
    today: LocalDate,
    onEditItem: (TransactionItem) -> Unit,
    onDeleteItem: (TransactionItem) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(TypeFilter.ALL) }
    var dateFilter by remember { mutableStateOf(DateRangeFilter.ALL) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    val availableCategories = remember(typeFilter) {
        when (typeFilter) {
            TypeFilter.EXPENSE -> ExpenseCategory.labels
            TypeFilter.INCOME -> IncomeCategory.labels
            TypeFilter.ALL -> (ExpenseCategory.labels + IncomeCategory.labels).distinct()
        }
    }

    val filtered = remember(transactions, searchQuery, typeFilter, dateFilter, selectedCategory, today) {
        val query = searchQuery.trim().lowercase()
        val thisMonth = YearMonth.from(today)
        val lastMonth = thisMonth.minusMonths(1)

        transactions.filter { item ->
            val matchesType = when (typeFilter) {
                TypeFilter.ALL -> true
                TypeFilter.EXPENSE -> item.type == TransactionType.EXPENSE
                TypeFilter.INCOME -> item.type == TransactionType.INCOME
            }
            val matchesCategory = selectedCategory == null || item.category.equals(selectedCategory, ignoreCase = true)
            val date = item.date
            val matchesDate = when (dateFilter) {
                DateRangeFilter.ALL -> true
                DateRangeFilter.TODAY -> date == today
                DateRangeFilter.LAST_7_DAYS -> !date.isBefore(today.minusDays(6)) && !date.isAfter(today)
                DateRangeFilter.THIS_MONTH -> YearMonth.from(date) == thisMonth
                DateRangeFilter.LAST_MONTH -> YearMonth.from(date) == lastMonth
            }
            val matchesQuery = query.isEmpty() ||
                item.note.lowercase().contains(query) ||
                item.category.lowercase().contains(query) ||
                MoneyFormatter.formatPlainCsv(item.amountPaise).contains(query)

            matchesType && matchesCategory && matchesDate && matchesQuery
        }
    }

    val totalExpensePaise = filtered.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
    val totalIncomePaise = filtered.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }
    val hasActiveFilters = searchQuery.isNotBlank() || typeFilter != TypeFilter.ALL || dateFilter != DateRangeFilter.ALL || selectedCategory != null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("History", style = MaterialTheme.typography.headlineMedium)
                if (hasActiveFilters) {
                    TextButton(
                        onClick = {
                            searchQuery = ""
                            typeFilter = TypeFilter.ALL
                            dateFilter = DateRangeFilter.ALL
                            selectedCategory = null
                        }
                    ) {
                        Text("Clear filters")
                    }
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search note, category, or amount") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Type filter chips
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TypeFilter.entries.forEach { tf ->
                    FilterChip(
                        selected = typeFilter == tf,
                        onClick = {
                            typeFilter = tf
                            if (selectedCategory != null) {
                                val nextCats = when (tf) {
                                    TypeFilter.EXPENSE -> ExpenseCategory.labels
                                    TypeFilter.INCOME -> IncomeCategory.labels
                                    TypeFilter.ALL -> (ExpenseCategory.labels + IncomeCategory.labels).distinct()
                                }
                                if (selectedCategory !in nextCats) selectedCategory = null
                            }
                        },
                        label = { Text(tf.label) }
                    )
                }
            }
        }

        // Date filter chips
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DateRangeFilter.entries.forEach { df ->
                    FilterChip(
                        selected = dateFilter == df,
                        onClick = { dateFilter = df },
                        label = { Text(df.label) }
                    )
                }
            }
        }

        // Category filter chips
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All categories") }
                )
                availableCategories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat) }
                    )
                }
            }
        }

        // Summary strip
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${filtered.size} record${if (filtered.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (totalExpensePaise > 0L || typeFilter == TypeFilter.EXPENSE) {
                            Text(
                                text = "-${MoneyFormatter.formatInr(totalExpensePaise)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (totalIncomePaise > 0L || typeFilter == TypeFilter.INCOME) {
                            Text(
                                text = "+${MoneyFormatter.formatInr(totalIncomePaise)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "No matching entries found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                TransactionRow(
                    item = item,
                    onEdit = onEditItem,
                    onDelete = onDeleteItem,
                    showDate = true
                )
            }
        }

        item { Spacer(Modifier.size(8.dp)) }
    }
}
