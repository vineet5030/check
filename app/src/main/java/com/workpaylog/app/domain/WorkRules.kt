package com.workpaylog.app.domain

import java.util.Locale

/** [halfDays] is the value of the day in half-day units, so totals stay exact. */
enum class WorkStatus(val label: String, val hindi: String, val halfDays: Int) {
    FULL_DAY("Full day", "पूरा दिन", 2),
    HALF_DAY("Half day", "आधा दिन", 1),
    OVERTIME("Overtime", "ओवरटाइम", 2),
    OFF("Off", "छुट्टी", 0),
}

data class Totals(val halfDays: Int = 0, val minutes: Int = 0, val payMinor: Long = 0) {
    operator fun plus(other: Totals) =
        Totals(halfDays + other.halfDays, minutes + other.minutes, payMinor + other.payMinor)
}

object WorkRules {
    const val DAY_MINUTES = 24 * 60
    private const val DEFAULT_OVERTIME_MINUTES = 120

    fun defaultMinutes(status: WorkStatus, standardMinutes: Int): Int = when (status) {
        WorkStatus.FULL_DAY -> standardMinutes
        WorkStatus.HALF_DAY -> standardMinutes / 2
        WorkStatus.OVERTIME -> (standardMinutes + DEFAULT_OVERTIME_MINUTES).coerceAtMost(DAY_MINUTES)
        WorkStatus.OFF -> 0
    }

    /**
     * Full day = the day rate. Half day = half of it. Off = 0.
     * Overtime = the day rate plus the hours beyond a standard day at the hourly rate
     * (day rate / standard hours) times [overtimePercent].
     */
    fun defaultPay(
        status: WorkStatus,
        dayRateMinor: Long,
        standardMinutes: Int,
        workedMinutes: Int,
        overtimePercent: Int,
    ): Long = when (status) {
        WorkStatus.FULL_DAY -> dayRateMinor
        WorkStatus.HALF_DAY -> (dayRateMinor + 1) / 2
        WorkStatus.OFF -> 0
        WorkStatus.OVERTIME -> {
            val extra = (workedMinutes - standardMinutes).coerceAtLeast(0).toLong()
            val divisor = standardMinutes.coerceAtLeast(1) * 100L
            dayRateMinor + (dayRateMinor * extra * overtimePercent + divisor / 2) / divisor
        }
    }

    /** An end time at or before the start time means the shift finished the next day. */
    fun minutesBetween(start: Int, end: Int, breakMinutes: Int): Int {
        val span = if (end > start) end - start else end - start + DAY_MINUTES
        return span - breakMinutes
    }
}

object Hours {
    private val CLOCK = Regex("""(\d{1,2}):([0-5]\d)""")
    private val DECIMAL = Regex("""\d{1,2}([.,]\d{0,2})?""")

    /** Accepts "8", "8.5", "8,5" and "8:30". Returns null for anything else or over 24 hours. */
    fun parse(text: String): Int? {
        val value = text.trim()
        val minutes = CLOCK.matchEntire(value)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
            ?: value.takeIf { DECIMAL.matches(it) }
                ?.replace(',', '.')?.toDoubleOrNull()?.let { Math.round(it * 60).toInt() }
        return minutes?.takeIf { it in 0..WorkRules.DAY_MINUTES }
    }

    fun format(minutes: Int): String = when {
        minutes % 60 == 0 -> "${minutes / 60}h"
        minutes < 60 -> "${minutes}m"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }

    fun toInput(minutes: Int): String =
        if (minutes % 60 == 0) "${minutes / 60}"
        else String.format(Locale.ENGLISH, "%d:%02d", minutes / 60, minutes % 60)

    fun clock(minuteOfDay: Int): String =
        String.format(Locale.ENGLISH, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)
}

fun formatDays(halfDays: Int): String =
    if (halfDays % 2 == 0) "${halfDays / 2}" else "${halfDays / 2}.5"
