package com.lettokke.budgettracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lettokke.budgettracker.domain.logic.CategoryTotal
import com.lettokke.budgettracker.domain.logic.DailyTotal
import com.lettokke.budgettracker.domain.logic.MoneyFormatter
import com.lettokke.budgettracker.domain.logic.MonthlyTotal
import com.lettokke.budgettracker.domain.model.TransactionType
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val SHORT_MONTH_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM")

@Composable
fun CategoryDonutChart(
    categories: List<CategoryTotal>,
    totalExpensePaise: Long,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier.size(190.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(176.dp)) {
            val strokeWidth = 28.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)

            if (categories.isEmpty() || totalExpensePaise <= 0L) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
            } else {
                var startAngle = -90f
                val gap = if (categories.size > 1) 2.5f else 0f
                categories.forEach { cat ->
                    val sweep = (cat.totalPaise.toFloat() / totalExpensePaise.toFloat()) * 360f
                    val drawSweep = (sweep - gap).coerceAtLeast(1.5f)
                    drawArc(
                        color = CategoryStyle.color(cat.category, TransactionType.EXPENSE),
                        startAngle = startAngle,
                        sweepAngle = drawSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                    startAngle += sweep
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Total",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = MoneyFormatter.formatInr(totalExpensePaise),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CategoryLegendRow(item: CategoryTotal) {
    val color = CategoryStyle.color(item.category, TransactionType.EXPENSE)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = item.category,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${item.count} entr${if (item.count == 1) "y" else "ies"} · ${item.percentage.roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = MoneyFormatter.formatInr(item.totalPaise),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun DailyBarChart(
    dailyTotals: List<DailyTotal>,
    modifier: Modifier = Modifier
) {
    val maxPaise = (dailyTotals.maxOfOrNull { it.totalPaise } ?: 0L).coerceAtLeast(1L)
    val barColor = MaterialTheme.colorScheme.primary
    val baseColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val count = dailyTotals.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.65f).coerceAtLeast(2.dp.toPx())
            val maxBarHeight = size.height - 6.dp.toPx()

            // baseline
            drawLine(
                color = baseColor,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.5.dp.toPx()
            )

            dailyTotals.forEachIndexed { index, entry ->
                val x = index * slotWidth + (slotWidth - barWidth) / 2f
                val ratio = entry.totalPaise.toFloat() / maxPaise.toFloat()
                val height = if (entry.totalPaise > 0L) {
                    (ratio * maxBarHeight).coerceAtLeast(4.dp.toPx())
                } else {
                    2.dp.toPx()
                }
                val color = if (entry.totalPaise > 0L) barColor else baseColor.copy(alpha = 0.6f)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, size.height - height),
                    size = Size(barWidth, height),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val days = dailyTotals.size
            Text("1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${days / 2}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$days", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MonthlyTotalsBarChart(
    monthlyTotals: List<MonthlyTotal>,
    modifier: Modifier = Modifier
) {
    val maxPaise = monthlyTotals
        .maxOfOrNull { maxOf(it.expensePaise, it.incomePaise) }
        ?.coerceAtLeast(1L) ?: 1L
    val incomeColor = MaterialTheme.colorScheme.primary
    val expenseColor = MaterialTheme.colorScheme.error
    val baseColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            val count = monthlyTotals.size.coerceAtLeast(1)
            val groupWidth = size.width / count
            val barWidth = (groupWidth * 0.28f).coerceAtLeast(6.dp.toPx())
            val gap = 4.dp.toPx()
            val maxBarHeight = size.height - 6.dp.toPx()

            drawLine(
                color = baseColor,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.5.dp.toPx()
            )

            monthlyTotals.forEachIndexed { index, entry ->
                val centerX = index * groupWidth + groupWidth / 2f

                // Income bar (left)
                val incHeight = if (entry.incomePaise > 0L) {
                    (entry.incomePaise.toFloat() / maxPaise.toFloat() * maxBarHeight).coerceAtLeast(4.dp.toPx())
                } else {
                    2.dp.toPx()
                }
                drawRoundRect(
                    color = if (entry.incomePaise > 0L) incomeColor else baseColor.copy(alpha = 0.5f),
                    topLeft = Offset(centerX - gap / 2f - barWidth, size.height - incHeight),
                    size = Size(barWidth, incHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                // Expense bar (right)
                val expHeight = if (entry.expensePaise > 0L) {
                    (entry.expensePaise.toFloat() / maxPaise.toFloat() * maxBarHeight).coerceAtLeast(4.dp.toPx())
                } else {
                    2.dp.toPx()
                }
                drawRoundRect(
                    color = if (entry.expensePaise > 0L) expenseColor else baseColor.copy(alpha = 0.5f),
                    topLeft = Offset(centerX + gap / 2f, size.height - expHeight),
                    size = Size(barWidth, expHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            monthlyTotals.forEach { entry ->
                Text(
                    text = entry.yearMonth.format(SHORT_MONTH_FORMAT),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = incomeColor, label = "Income")
            LegendDot(color = expenseColor, label = "Expenses")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
