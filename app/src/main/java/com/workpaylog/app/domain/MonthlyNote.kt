package com.workpaylog.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

data class NoteRow(
    val date: LocalDate,
    val status: WorkStatus,
    val minutes: Int,
    val payMinor: Long,
    val note: String,
)

data class NoteVisit(val date: LocalDate, val name: String, val seva: String, val amountMinor: Long, val received: Boolean)

data class NoteJob(val name: String, val currency: String, val rows: List<NoteRow>)

/** Builds the monthly note, as Markdown for the synced folder and as plain text for sharing. */
object MonthlyNote {
    private const val START = "<!-- work-log:start (this part is rewritten by the app) -->"
    private const val END = "<!-- work-log:end (write your own notes below this line) -->"

    fun fileName(month: YearMonth): String = month.atDay(1).format(Dates.FILE) + ".md"
    fun title(month: YearMonth): String = month.atDay(1).format(Dates.MONTH_YEAR) + " work log"

    fun markdown(month: YearMonth, jobs: List<NoteJob>, visits: List<NoteVisit>, updated: LocalDateTime): String = buildString {
        appendLine("# ${title(month)}")
        appendLine()
        val active = jobs.filter { it.rows.isNotEmpty() }
        if (active.isEmpty() && visits.isEmpty()) appendLine("No entries this month.\n")
        active.forEach { job ->
            appendLine("## ${cell(job.name)}")
            appendLine()
            appendLine("| Date | Status | Hours | Payment | Month total | Note |")
            appendLine("|---|---|--:|--:|--:|---|")
            withRunningTotal(job) { row, total ->
                appendLine(
                    "| ${row.date.format(Dates.WEEKDAY_DAY)} | ${row.status.label} | ${Hours.format(row.minutes)} " +
                        "| ${Money.format(row.payMinor, job.currency)} | ${Money.format(total, job.currency)} " +
                        "| ${cell(row.note)} |",
                )
            }
            appendLine()
            appendLine("**${summary(job)}**")
            appendLine()
        }
        if (visits.isNotEmpty()) {
            appendLine("## भक्त / Devotees")
            appendLine()
            appendLine("| Date | Name | Seva | Amount | Status |")
            appendLine("|---|---|---|--:|---|")
            visits.sortedBy { it.date }.forEach {
                appendLine(
                    "| ${it.date.format(Dates.WEEKDAY_DAY)} | ${cell(it.name)} | ${cell(it.seva)} " +
                        "| ${Money.format(it.amountMinor, "INR")} | ${visitStatus(it)} |",
                )
            }
            appendLine()
            appendLine("**${visitSummary(visits)}**")
            appendLine()
        }
        append("_Updated ${updated.format(Dates.STAMP)}_")
    }

    fun plainText(month: YearMonth, jobs: List<NoteJob>, visits: List<NoteVisit>): String = buildString {
        appendLine(title(month))
        val active = jobs.filter { it.rows.isNotEmpty() }
        if (active.isEmpty() && visits.isEmpty()) appendLine("\nNo entries this month.")
        active.forEach { job ->
            appendLine()
            appendLine(job.name)
            withRunningTotal(job) { row, total ->
                append("${row.date.format(Dates.WEEKDAY_DAY)}: ${row.status.label}, ${Hours.format(row.minutes)}, ")
                append("${Money.format(row.payMinor, job.currency)} (total ${Money.format(total, job.currency)})")
                appendLine(if (row.note.isBlank()) "" else " - ${oneLine(row.note)}")
            }
            appendLine(summary(job))
        }
        if (visits.isNotEmpty()) {
            appendLine("\nDevotees")
            visits.sortedBy { it.date }.forEach {
                val status = visitStatus(it).let { s -> if (s.isEmpty()) "" else ", $s" }
                appendLine(
                    "${it.date.format(Dates.WEEKDAY_DAY)}: ${oneLine(it.name)}, ${oneLine(it.seva)}, " +
                        Money.format(it.amountMinor, "INR") + status,
                )
            }
            appendLine(visitSummary(visits))
        }
    }.trimEnd()

    /** Puts [block] into the note and leaves everything the user wrote outside the markers alone. */
    fun merge(existing: String?, block: String): String {
        val wrapped = "$START\n$block\n$END"
        if (existing.isNullOrBlank()) return "$wrapped\n"
        val start = existing.indexOf(START)
        val end = if (start >= 0) existing.indexOf(END, start) else -1
        return if (end >= 0) existing.substring(0, start) + wrapped + existing.substring(end + END.length)
        else "$wrapped\n\n${existing.trimStart()}"
    }

    private inline fun withRunningTotal(job: NoteJob, line: (NoteRow, Long) -> Unit) {
        var total = 0L
        job.rows.sortedBy { it.date }.forEach { row ->
            total += row.payMinor
            line(row, total)
        }
    }

    private fun summary(job: NoteJob): String {
        val halfDays = job.rows.sumOf { it.status.halfDays }
        val days = if (halfDays == 2) "1 day" else "${formatDays(halfDays)} days"
        return "Total: $days, ${Hours.format(job.rows.sumOf { it.minutes })}, " +
            Money.format(job.rows.sumOf { it.payMinor }, job.currency)
    }

    private fun visitStatus(visit: NoteVisit) =
        if (visit.amountMinor == 0L) "" else if (visit.received) "Received" else "Due"

    private fun visitSummary(visits: List<NoteVisit>): String {
        val received = Money.format(visits.filter { it.received }.sumOf { it.amountMinor }, "INR")
        val due = visits.filter { !it.received }.sumOf { it.amountMinor }
        return "Devotees: ${visits.size}, received $received" +
            if (due > 0) ", due ${Money.format(due, "INR")}" else ""
    }

    private fun oneLine(text: String) = text.trim().replace(Regex("""\s*\n\s*"""), " ")

    private fun cell(text: String) = oneLine(text).replace("\\", "\\\\").replace("|", "\\|").replace("<!--", "< !--")
}

/** Makes a folder name that Android and every notes app accept. Returns null if nothing usable is left. */
fun cleanFolderName(raw: String): String? =
    raw.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "").trim().trimStart('.').trimEnd('.').trim().take(60).ifBlank { null }
