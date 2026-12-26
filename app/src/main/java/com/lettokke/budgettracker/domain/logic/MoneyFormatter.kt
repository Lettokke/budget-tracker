package com.lettokke.budgettracker.domain.logic

import kotlin.math.abs

/**
 * Formats and parses Indian Rupee (₹) amounts using exact integer paise
 * so arithmetic never suffers floating-point rounding drift.
 */
object MoneyFormatter {

    fun formatInr(paise: Long, includeSymbol: Boolean = true, forceDecimals: Boolean = false): String {
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remainder = absPaise % 100

        val groupedRupees = formatIndianGrouping(rupees)
        val body = if (forceDecimals || remainder != 0L) {
            "$groupedRupees.${remainder.toString().padStart(2, '0')}"
        } else {
            groupedRupees
        }

        val prefix = when {
            isNegative && includeSymbol -> "-₹"
            isNegative -> "-"
            includeSymbol -> "₹"
            else -> ""
        }
        return "$prefix$body"
    }

    fun formatForInput(paise: Long): String {
        if (paise <= 0L) return ""
        val rupees = paise / 100
        val remainder = paise % 100
        return if (remainder == 0L) {
            rupees.toString()
        } else {
            "$rupees.${remainder.toString().padStart(2, '0')}"
        }
    }

    fun formatPlainCsv(paise: Long): String {
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remainder = absPaise % 100
        val sign = if (isNegative) "-" else ""
        return if (remainder == 0L) {
            "$sign$rupees"
        } else {
            "$sign$rupees.${remainder.toString().padStart(2, '0')}"
        }
    }

    /**
     * Parses a user-entered rupee string (e.g. "250", "1,250.50", "₹99.5") into paise.
     * Returns null if invalid or non-positive (unless allowZero = true).
     */
    fun parseToPaise(raw: String, allowZero: Boolean = false): Long? {
        val cleaned = raw
            .trim()
            .replace("₹", "")
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        if (!Regex("^\\d+(\\.\\d{1,2})?$").matches(cleaned)) return null

        val parts = cleaned.split('.')
        val rupees = parts[0].toLongOrNull() ?: return null
        val fracPart = if (parts.size == 2) {
            parts[1].padEnd(2, '0').toLongOrNull() ?: return null
        } else {
            0L
        }

        val total = try {
            Math.addExact(Math.multiplyExact(rupees, 100L), fracPart)
        } catch (_: ArithmeticException) {
            return null
        }

        return if (allowZero) total else total.takeIf { it > 0L }
    }

    private fun formatIndianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits

        val lastThree = digits.takeLast(3)
        val prefix = digits.dropLast(3)
        val groups = mutableListOf<String>()
        var idx = prefix.length
        while (idx > 0) {
            val start = (idx - 2).coerceAtLeast(0)
            groups.add(prefix.substring(start, idx))
            idx = start
        }
        groups.reverse()
        return groups.joinToString(",") + "," + lastThree
    }
}
