package com.lettokke.budgettracker.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.lettokke.budgettracker.domain.model.ExpenseCategory
import com.lettokke.budgettracker.domain.model.IncomeCategory
import com.lettokke.budgettracker.domain.model.TransactionType

object CategoryStyle {
    fun icon(category: String, type: TransactionType): ImageVector =
        if (type == TransactionType.INCOME) {
            when (IncomeCategory.fromLabel(category)) {
                IncomeCategory.SALARY -> Icons.Rounded.AccountBalanceWallet
                IncomeCategory.FREELANCE -> Icons.Rounded.Work
                IncomeCategory.GIFT -> Icons.Rounded.CardGiftcard
                IncomeCategory.INVESTMENT -> Icons.AutoMirrored.Rounded.TrendingUp
                IncomeCategory.OTHER -> Icons.Rounded.Category
            }
        } else {
            when (ExpenseCategory.fromLabel(category)) {
                ExpenseCategory.FOOD -> Icons.Rounded.Restaurant
                ExpenseCategory.TRAVEL -> Icons.Rounded.DirectionsBus
                ExpenseCategory.BILLS -> Icons.AutoMirrored.Rounded.ReceiptLong
                ExpenseCategory.SHOPPING -> Icons.Rounded.ShoppingBag
                ExpenseCategory.HEALTH -> Icons.Rounded.LocalHospital
                ExpenseCategory.OTHER -> Icons.Rounded.Category
            }
        }

    fun color(category: String, type: TransactionType): Color =
        if (type == TransactionType.INCOME) {
            Color(IncomeCategory.fromLabel(category).colorHex)
        } else {
            Color(ExpenseCategory.fromLabel(category).colorHex)
        }
}
