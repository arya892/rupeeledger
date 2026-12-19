package com.personal.rupeeledger.domain.calculator

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object CurrencyFormatter {

    /**
     * Formats integer paise into Indian Rupee format (e.g. 12345678L -> "₹1,23,456.78", 500L -> "₹5").
     */
    fun formatInr(paise: Long, showDecimalsWhenZero: Boolean = false, showPlusSign: Boolean = false): String {
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remPaise = absPaise % 100

        val rupeesStr = formatIndianGrouping(rupees)
        val decimalPart = if (remPaise != 0L || showDecimalsWhenZero) {
            ".${remPaise.toString().padStart(2, '0')}"
        } else {
            ""
        }

        val prefix = when {
            isNegative -> "-₹"
            showPlusSign && paise > 0 -> "+₹"
            else -> "₹"
        }
        return "$prefix$rupeesStr$decimalPart"
    }

    /**
     * Formats a plain rupee amount string suitable for TextField pre-fill (no ₹ symbol or commas).
     */
    fun toPlainRupeesString(paise: Long): String {
        if (paise == 0L) return ""
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remPaise = absPaise % 100
        val sign = if (isNegative) "-" else ""
        return if (remPaise == 0L) {
            "$sign$rupees"
        } else {
            "$sign$rupees.${remPaise.toString().padStart(2, '0')}"
        }
    }

    /**
     * Parses a user-entered rupee string (supports commas, ₹, spaces, decimals up to 2 places) into exact paise.
     * Returns null if invalid.
     */
    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("INR", "", ignoreCase = true)
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
                .setScale(2, RoundingMode.HALF_UP)
                .multiply(BigDecimal(100))
            bd.longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    private fun formatIndianGrouping(number: Long): String {
        val str = number.toString()
        if (str.length <= 3) return str
        val lastThree = str.substring(str.length - 3)
        val remaining = str.substring(0, str.length - 3)
        val sb = StringBuilder()
        var count = 0
        for (i in remaining.length - 1 downTo 0) {
            sb.append(remaining[i])
            count++
            if (count == 2 && i > 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().toString() + "," + lastThree
    }
}
