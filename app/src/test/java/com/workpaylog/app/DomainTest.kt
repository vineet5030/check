package com.workpaylog.app

import com.workpaylog.app.domain.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    private val jan = YearMonth.of(2027, 1)
    private val now = LocalDateTime.of(2027, 1, 2, 18, 5)

    private fun row(day: Int, status: WorkStatus, minutes: Int, pay: Long, note: String = "") =
        NoteRow(jan.atDay(day), status, minutes, pay, note)

    @Test fun payFollowsStatus() {
        fun pay(s: WorkStatus, worked: Int = 480, pct: Int = 100) = WorkRules.defaultPay(s, 160_000, 480, worked, pct)
        assertEquals(160_000, pay(WorkStatus.FULL_DAY))
        assertEquals(160_000, pay(WorkStatus.FULL_DAY, worked = 420))
        assertEquals(80_000, pay(WorkStatus.HALF_DAY))
        assertEquals(0, pay(WorkStatus.OFF))
        assertEquals(200_000, pay(WorkStatus.OVERTIME, worked = 600))
        assertEquals(240_000, pay(WorkStatus.OVERTIME, worked = 600, pct = 200))
        assertEquals(160_000, pay(WorkStatus.OVERTIME, worked = 300))
    }

    @Test fun shiftsCanCrossMidnight() {
        assertEquals(480, WorkRules.minutesBetween(9 * 60, 18 * 60, 60))
        assertEquals(480, WorkRules.minutesBetween(22 * 60, 6 * 60, 0))
    }

    @Test fun hoursInput() {
        assertEquals(480, Hours.parse("8"))
        assertEquals(510, Hours.parse("8.5"))
        assertEquals(510, Hours.parse("8,5"))
        assertEquals(510, Hours.parse("8:30"))
        assertEquals(1440, Hours.parse("24"))
        listOf("", "abc", "25", "-1", "8:75", "24:30", "1e1").forEach { assertNull(it, Hours.parse(it)) }
        for (m in 0..1440) assertEquals(m, Hours.parse(Hours.toInput(m)))
    }

    @Test fun moneyRoundTripAndGrouping() {
        assertEquals(150_000L, Money.parse("1,500", "INR"))
        assertEquals(150_050L, Money.parse("1500.5", "USD"))
        assertEquals(1500L, Money.parse("1500", "JPY"))
        listOf("", "abc", "-5", "1e5", ".").forEach { assertNull(it, Money.parse(it, "INR")) }
        assertEquals("₹1,25,000", Money.format(12_500_000, "INR"))
        assertEquals("₹999", Money.format(99_900, "INR"))
        assertEquals("$125,000.50", Money.format(12_500_050, "USD"))
        assertEquals("S$1,234,567", Money.format(123_456_700, "SGD"))
        assertEquals("¥1,500", Money.format(1500, "JPY"))
        listOf(0L, 5L, 150_000L, 150_005L).forEach { assertEquals(it, Money.parse(Money.toInput(it, "INR"), "INR")) }
    }

    @Test fun periods() {
        val friday = LocalDate.of(2027, 1, 1)
        val week = Period.week(friday)
        assertEquals(LocalDate.of(2026, 12, 28), week.from)
        assertEquals(LocalDate.of(2027, 1, 3), week.to)
        assertEquals("28 Dec 2026 – 3 Jan 2027", week.label)
        assertEquals(LocalDate.of(2027, 2, 28), Period.month(jan).shift(1).to)
        assertEquals(friday, Period.custom(friday.plusDays(4), friday).from)
    }

    @Test fun noteHasRunningTotalInDateOrder() {
        val text = MonthlyNote.markdown(
            jan,
            listOf(
                NoteJob("Acme", "INR", listOf(row(2, WorkStatus.HALF_DAY, 240, 75_000, "a|b\nc"), row(1, WorkStatus.FULL_DAY, 480, 150_000))),
                NoteJob("Unused", "USD", emptyList()),
            ),
            emptyList(),
            now,
        )
        val rows = text.lines().filter { it.startsWith("| Fri") || it.startsWith("| Sat") }
        assertEquals("| Fri 1 Jan | Full day | 8h | ₹1,500 | ₹1,500 |  |", rows[0])
        assertEquals("| Sat 2 Jan | Half day | 4h | ₹750 | ₹2,250 | a\\|b c |", rows[1])
        assertTrue(text.contains("**Total: 1.5 days, 12h, ₹2,250**"))
        assertFalse(text.contains("Unused"))
        assertEquals("2027-01 January.md", MonthlyNote.fileName(jan))
    }

    @Test fun mergeKeepsWhatTheUserWrote() {
        val first = MonthlyNote.merge(null, "ONE")
        val edited = "My heading\n" + first + "\nAsk about invoice 12\n"
        val second = MonthlyNote.merge(edited, "TWO")
        assertTrue(second.startsWith("My heading\n"))
        assertTrue(second.endsWith("\nAsk about invoice 12\n"))
        assertTrue(second.contains("TWO") && !second.contains("ONE"))
        assertEquals(second, MonthlyNote.merge(second, "TWO"))
        assertTrue(MonthlyNote.merge("old text", "X").endsWith("old text"))
    }

    @Test fun aNoteCannotBreakTheMarkers() {
        val end = MonthlyNote.merge(null, "x").lines().last { it.isNotBlank() }
        val block = MonthlyNote.markdown(jan, listOf(NoteJob("A", "INR", listOf(row(1, WorkStatus.FULL_DAY, 480, 1, end)))), emptyList(), now)
        val once = MonthlyNote.merge(null, block)
        assertEquals(once, MonthlyNote.merge(once, block))
    }

    @Test fun folderNames() {
        assertEquals("Work & Payment Log", cleanFolderName(" Work & Payment Log "))
        assertEquals("AB", cleanFolderName("A/B:"))
        assertNull(cleanFolderName(" ../ "))
    }

    @Test fun upiLinks() {
        assertEquals("upi://pay?pa=a.b-1@okbank&pn=Ram%20Das&am=1250.50&cu=INR", Upi.link("a.b-1@okbank", "Ram Das", 125_050))
        assertEquals("upi://pay?pa=ab@upi&pn=ab%40upi&cu=INR", Upi.link("ab@upi", "", null))
        assertTrue(Upi.isValid("9876543210@ybl"))
        listOf("", "name", "a@b", "x y@upi", "name@", "a&am=1@upi", "name@bank.com").forEach { assertFalse(it, Upi.isValid(it)) }
    }

    @Test fun streakSkipsSundaysOnly() {
        val friday = LocalDate.of(2027, 1, 1)
        val days = (1L..10L).map { friday.minusDays(it) }.filter { it.dayOfWeek.value != 7 }.associateWith { WorkStatus.FULL_DAY }
        assertEquals(9, Progress.streak(days, friday))
        assertEquals(10, Progress.streak(days + (friday to WorkStatus.HALF_DAY), friday))
        assertEquals(2, Progress.streak(days + (friday.minusDays(3) to WorkStatus.OFF), friday))
        assertEquals(0, Progress.streak(emptyMap(), friday))
        assertEquals(0, Progress.streak(emptyMap(), LocalDate.of(2027, 1, 4)))
    }

    @Test fun hoursBarsAddUpToTheTotal() {
        val minutes = (0L..120L).associate { LocalDate.of(2026, 11, 20).plusDays(it) to 60 }
        listOf(
            Period.week(LocalDate.of(2027, 1, 1)) to 7,
            Period.month(jan) to 5,
            Period.custom(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)) to 10,
            Period.custom(LocalDate.of(2026, 11, 20), LocalDate.of(2027, 3, 5)) to 5,
        ).forEach { (period, bars) ->
            val result = Progress.bars(period, minutes)
            assertEquals(bars, result.size)
            assertEquals(minutes.filterKeys { it in period.from..period.to }.values.sum(), result.sumOf { it.minutes })
        }
    }

    @Test fun visitsGoIntoTheNote() {
        val visits = listOf(
            NoteVisit(jan.atDay(2), "राहुल", "फूल", 50_100, true),
            NoteVisit(jan.atDay(1), "A|B", "भोग", 11_000, false),
            NoteVisit(jan.atDay(3), "Mohan", "आरती", 0, true),
        )
        val text = MonthlyNote.markdown(jan, emptyList(), visits, now)
        assertTrue(text.contains("| Fri 1 Jan | A\\|B | भोग | ₹110 | Due |\n| Sat 2 Jan | राहुल | फूल | ₹501 | Received |"))
        assertTrue(text.contains("**Devotees: 3, received ₹501, due ₹110**"))
        assertFalse(text.contains("No entries"))
        assertTrue(MonthlyNote.plainText(jan, emptyList(), visits).endsWith("Devotees: 3, received ₹501, due ₹110"))
    }
}
