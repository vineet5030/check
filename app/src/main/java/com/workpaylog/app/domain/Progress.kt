package com.workpaylog.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** One bar of the hours chart. */
data class HoursBar(val label: String, val minutes: Int)

object Progress {
    /**
     * Working days in a row, ending today or yesterday. A Sunday with nothing logged is skipped;
     * any other gap, and any day off, ends the streak.
     */
    fun streak(days: Map<LocalDate, WorkStatus>, today: LocalDate): Int {
        var date = if (today in days) today else today.minusDays(1)
        var count = 0
        while (true) {
            val status = days[date]
            when {
                status != null && status != WorkStatus.OFF -> count++
                status == null && date.dayOfWeek == DayOfWeek.SUNDAY -> Unit
                else -> return count
            }
            date = date.minusDays(1)
        }
    }

    /** One bar a day up to two weeks, one a week up to three months, then one a month. */
    fun bars(period: Period, minutes: Map<LocalDate, Int>): List<HoursBar> {
        val days = period.to.toEpochDay() - period.from.toEpochDay() + 1
        fun sum(from: LocalDate, to: LocalDate) =
            minutes.filterKeys { it >= maxOf(from, period.from) && it <= minOf(to, period.to) }.values.sum()
        return when {
            days <= 7 -> dates(period).map { HoursBar(it.format(Dates.WEEKDAY_HI), minutes[it] ?: 0) }
            days <= 14 -> dates(period).map { HoursBar("${it.dayOfMonth}", minutes[it] ?: 0) }
            days <= 92 -> generateSequence(Period.week(period.from)) { it.shift(1) }
                .takeWhile { it.from <= period.to }
                .map { HoursBar("${maxOf(it.from, period.from).dayOfMonth}", sum(it.from, it.to)) }.toList()
            else -> generateSequence(YearMonth.from(period.from)) { it.plusMonths(1) }
                .takeWhile { it <= YearMonth.from(period.to) }
                .map { HoursBar(it.atDay(1).format(Dates.MONTH_SHORT), sum(it.atDay(1), it.atEndOfMonth())) }.toList()
        }
    }

    private fun dates(period: Period) =
        generateSequence(period.from) { it.plusDays(1) }.takeWhile { it <= period.to }.toList()
}
