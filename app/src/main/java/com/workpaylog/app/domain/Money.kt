package com.workpaylog.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Money is stored as whole minor units (paise, cents), never as a floating point number. */
object Money {
    private class Info(val symbol: String, val decimals: Int = 2)

    private val info = linkedMapOf(
        "INR" to Info("₹"),
        "USD" to Info("$"),
        "SGD" to Info("S$"),
        "EUR" to Info("€"),
        "GBP" to Info("£"),
        "AED" to Info("AED "),
        "AUD" to Info("A$"),
        "CAD" to Info("C$"),
        "MYR" to Info("RM "),
        "JPY" to Info("¥", 0),
    )
    val currencies: List<String> = info.keys.toList()

    private val INPUT = Regex("""\d{1,10}(\.\d*)?|\.\d+""")

    fun symbol(code: String): String = info[code]?.symbol ?: "$code "
    private fun decimals(code: String): Int = info[code]?.decimals ?: 2

    fun parse(text: String, code: String): Long? {
        val clean = text.replace(",", "").trim()
        if (!INPUT.matches(clean)) return null
        return BigDecimal(clean.trimEnd('.'))
            .setScale(decimals(code), RoundingMode.HALF_UP)
            .movePointRight(decimals(code))
            .longValueExact()
    }

    /** Plain number for a text field: 1500 or 1500.50. */
    fun toInput(minor: Long, code: String): String {
        val value = BigDecimal.valueOf(minor, decimals(code))
        return if (value.stripTrailingZeros().scale() <= 0) value.toBigInteger().toString() else value.toPlainString()
    }

    /** ₹1,25,000 for rupees, $125,000.50 elsewhere. Zero decimals are left out. */
    fun format(minor: Long, code: String): String {
        val parts = toInput(minor, code).split('.')
        val whole = group(parts[0], if (code == "INR") 2 else 3)
        return symbol(code) + whole + if (parts.size > 1) ".${parts[1]}" else ""
    }

    private fun group(digits: String, groupSize: Int): String {
        if (digits.length <= 3) return digits
        val head = digits.dropLast(3).reversed().chunked(groupSize).joinToString(",").reversed()
        return "$head,${digits.takeLast(3)}"
    }
}
