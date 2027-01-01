package com.workpaylog.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class PeriodType(val label: String) { WEEK("हफ्ता"), MONTH("महीना"), CUSTOM("तारीख चुनें") }

/** An inclusive date range that the Records screen totals up. */
data class Period(val type: PeriodType, val from: LocalDate, val to: LocalDate) {

    fun shift(steps: Long): Period = when (type) {
        PeriodType.WEEK -> week(from.plusWeeks(steps))
        PeriodType.MONTH -> month(YearMonth.from(from).plusMonths(steps))
        PeriodType.CUSTOM -> this
    }

    val label: String
        get() = when {
            type == PeriodType.MONTH -> from.format(Dates.MONTH_YEAR)
            from.year == to.year -> "${from.format(Dates.DAY_MONTH)} – ${to.format(Dates.DAY_MONTH_YEAR)}"
            else -> "${from.format(Dates.DAY_MONTH_YEAR)} – ${to.format(Dates.DAY_MONTH_YEAR)}"
        }

    companion object {
        fun week(date: LocalDate): Period {
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return Period(PeriodType.WEEK, monday, monday.plusDays(6))
        }

        fun month(month: YearMonth) = Period(PeriodType.MONTH, month.atDay(1), month.atEndOfMonth())

        fun custom(a: LocalDate, b: LocalDate) = Period(PeriodType.CUSTOM, minOf(a, b), maxOf(a, b))
    }
}

object Dates {
    private fun pattern(p: String) = DateTimeFormatter.ofPattern(p, Locale.ENGLISH)
    val MONTH_YEAR: DateTimeFormatter = pattern("MMMM yyyy")
    val DAY_MONTH: DateTimeFormatter = pattern("d MMM")
    val DAY_MONTH_YEAR: DateTimeFormatter = pattern("d MMM yyyy")
    val WEEKDAY_DAY: DateTimeFormatter = pattern("EEE d MMM")
    val FULL: DateTimeFormatter = pattern("EEEE, d MMMM")
    val FULL_HI: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("hi-IN"))
    val WEEKDAY_HI: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.forLanguageTag("hi-IN"))
    val MONTH_SHORT: DateTimeFormatter = pattern("MMM")
    val MONTH_YEAR_SHORT: DateTimeFormatter = pattern("MMM yyyy")
    val FILE: DateTimeFormatter = pattern("yyyy-MM MMMM")
    val STAMP: DateTimeFormatter = pattern("d MMM yyyy, HH:mm")
}
