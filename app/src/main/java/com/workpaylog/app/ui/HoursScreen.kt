package com.workpaylog.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.workpaylog.app.data.WorkEntry
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.Period
import com.workpaylog.app.domain.PeriodType
import com.workpaylog.app.domain.Progress
import com.workpaylog.app.domain.formatDays
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HoursScreen(viewModel: MainViewModel, onOpen: (LocalDate) -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val state by viewModel.records.collectAsStateWithLifecycle()
    val streak by viewModel.streak.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    var pickRange by rememberSaveable { mutableStateOf(false) }
    val job = profile ?: return
    val period = state.period

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Heading("मेहनत व कैलेंडर प्रगति", "Hours and progress") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PeriodType.entries.forEach { type ->
                    FilterChip(
                        period.type == type,
                        {
                            val anchor = minOf(period.to, today)
                            when (type) {
                                PeriodType.WEEK -> viewModel.setPeriod(Period.week(anchor))
                                PeriodType.MONTH -> viewModel.setPeriod(Period.month(YearMonth.from(anchor)))
                                PeriodType.CUSTOM -> pickRange = true
                            }
                        },
                        { Text(type.label) },
                    )
                }
            }
        }
        item {
            Panel {
                Text("काम के घंटे / Working hours", style = MaterialTheme.typography.titleMedium)
                PeriodBar(period, today, { viewModel.setPeriod(period.shift(it)) }) { pickRange = true }
                HoursChart(Progress.bars(period, state.entries.associate { it.date to it.workedMinutes }))
            }
        }
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("कुल काम / Total", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${formatDays(state.totals.halfDays)} दिन, ${Money.format(state.totals.payMinor, job.currency)}",
                            Modifier.testTag("period-total"),
                        )
                    }
                    Text(
                        Hours.format(state.totals.minutes), color = Seva.gold, style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }
        }
        item { StreakPanel(streak, today) }
        if (state.entries.isEmpty()) item { Small("इस समय में कुछ दर्ज नहीं है।") }
        items(state.entries.sortedByDescending { it.date }, key = { it.id }) { entry ->
            EntryRow(entry, job.currency) { onOpen(entry.date) }
        }
    }
    if (pickRange) RangeDialog(period, { a, b -> viewModel.setPeriod(Period.custom(a, b)) }) { pickRange = false }
}

@Composable
private fun StreakPanel(streak: StreakState, today: LocalDate) {
    Panel {
        Text("लगातार काम / Daily streak", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${streak.days}", color = Seva.gold, style = MaterialTheme.typography.displaySmall)
            Column { Text("दिन लगातार"); Small("रविवार की छुट्टी से क्रम नहीं टूटता") }
        }
        val monday = Period.week(today).from
        listOf(monday.minusWeeks(1), monday).forEach { start ->
            Row {
                repeat(7) { i ->
                    val date = start.plusDays(i.toLong())
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        DayCircle(date.dayOfMonth, streak.recent[date], date == today, size = 34.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodBar(period: Period, today: LocalDate, onShift: (Long) -> Unit, onPick: () -> Unit) {
    if (period.type == PeriodType.CUSTOM) {
        TextButton(onPick) { Text(period.label) }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onShift(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous") }
        Text(period.label, Modifier.weight(1f), textAlign = TextAlign.Center)
        IconButton({ onShift(1) }, enabled = period.to < today) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next")
        }
    }
}

@Composable
private fun EntryRow(entry: WorkEntry, currency: String, onClick: () -> Unit) {
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DayCircle(entry.date.dayOfMonth, entry.status, isToday = false)
            Column(Modifier.weight(1f)) {
                Text(entry.date.format(Dates.WEEKDAY_DAY), style = MaterialTheme.typography.titleMedium)
                Small("${entry.status.hindi}, ${entry.hoursLabel()}")
                if (entry.note.isNotBlank()) Text(entry.note, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(Money.format(entry.payMinor, currency), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun RangeDialog(period: Period, onPick: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = period.from.toPickerMillis(),
        initialSelectedEndDateMillis = period.to.toPickerMillis(),
        initialDisplayedMonthMillis = period.from.toPickerMillis(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null && state.selectedEndDateMillis != null,
                onClick = {
                    onDismiss()
                    onPick(state.selectedStartDateMillis!!.toPickedDate(), state.selectedEndDateMillis!!.toPickedDate())
                },
            ) { Text("दिखाएं / Show") }
        },
        dismissButton = { TextButton(onDismiss) { Text("रद्द करें") } },
    ) { DateRangePicker(state, Modifier.height(480.dp), title = null) }
}
