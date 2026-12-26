package com.lettokke.budgettracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lettokke.budgettracker.domain.logic.MoneyFormatter
import com.lettokke.budgettracker.domain.model.BudgetSummary
import com.lettokke.budgettracker.domain.model.BudgetWarningLevel
import com.lettokke.budgettracker.ui.theme.AmberWarning
import com.lettokke.budgettracker.ui.theme.AmberWarningContainer
import kotlin.math.roundToInt

@Composable
fun BudgetStatusCard(
    summary: BudgetSummary,
    onSetBudgetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Monthly Budget",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onSetBudgetClick) {
                    Text(if (summary.monthlyBudgetPaise > 0L) "Edit" else "Set Budget")
                }
            }

            if (summary.monthlyBudgetPaise <= 0L) {
                Text(
                    text = "Set a monthly budget to see remaining funds, safe daily spend, and 80% / 100% alerts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val progress = (summary.usagePercent / 100.0).toFloat().coerceIn(0f, 1f)
                val indicatorColor = when (summary.warningLevel) {
                    BudgetWarningLevel.EXCEEDED_100 -> MaterialTheme.colorScheme.error
                    BudgetWarningLevel.WARNING_80 -> AmberWarning
                    BudgetWarningLevel.NONE -> MaterialTheme.colorScheme.primary
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    color = indicatorColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BudgetStatItem(
                        label = "Spent",
                        value = MoneyFormatter.formatInr(summary.spentPaise),
                        sub = "${summary.usagePercent.roundToInt()}% of ${MoneyFormatter.formatInr(summary.monthlyBudgetPaise)}"
                    )
                    BudgetStatItem(
                        label = if (summary.remainingPaise >= 0L) "Remaining" else "Over by",
                        value = MoneyFormatter.formatInr(kotlin.math.abs(summary.remainingPaise)),
                        valueColor = if (summary.remainingPaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        alignment = Alignment.CenterHorizontally
                    )
                    BudgetStatItem(
                        label = "Safe / day",
                        value = MoneyFormatter.formatInr(summary.safeDailySpendPaise),
                        sub = "${summary.remainingDaysInMonth}d left",
                        valueColor = MaterialTheme.colorScheme.primary,
                        alignment = Alignment.End
                    )
                }

                when (summary.warningLevel) {
                    BudgetWarningLevel.WARNING_80 -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AmberWarningContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Warning: You've used ${summary.usagePercent.roundToInt()}% of your monthly budget.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = AmberWarning
                                )
                            }
                        }
                    }

                    BudgetWarningLevel.EXCEEDED_100 -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Budget exceeded! Over limit by ${MoneyFormatter.formatInr(-summary.remainingPaise)}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    BudgetWarningLevel.NONE -> Unit
                }
            }
        }
    }
}

@Composable
private fun BudgetStatItem(
    label: String,
    value: String,
    sub: String? = null,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    Column(horizontalAlignment = alignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
        if (sub != null) {
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
