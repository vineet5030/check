package com.workpaylog.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.workpaylog.app.domain.WorkStatus
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun RecordsScreen(viewModel: MainViewModel, onOpen: (LocalDate) -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val state by viewModel.records.collectAsStateWithLifecycle()
    var showList by rememberSaveable { mutableStateOf(false) }
    var pickRange by rememberSaveable { mutableStateOf(false) }
    val job = profile ?: return
    val period = state.period

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Calendar", "List").forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = showList == (index == 1),
                        onClick = {
                            showList = index == 1
                            // The calendar always shows one whole month.
                            if (!showList && period.type != PeriodType.MONTH) {
                                viewModel.setPeriod(Period.month(YearMonth.from(minOf(period.to, LocalDate.now()))))
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) { Text(label) }
                }
            }
        }
        if ((profiles?.size ?: 0) > 1) item { JobPicker(profiles.orEmpty(), job, viewModel::selectProfile) }
        if (showList) item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PeriodType.entries.forEach { type ->
                    FilterChip(
                        selected = period.type == type,
                        onClick = {
                            val anchor = minOf(period.to, LocalDate.now())
                            when (type) {
                                PeriodType.WEEK -> viewModel.setPeriod(Period.week(anchor))
                                PeriodType.MONTH -> viewModel.setPeriod(Period.month(YearMonth.from(anchor)))
                                PeriodType.CUSTOM -> pickRange = true
                            }
                        },
                        label = { Text(type.label) },
                    )
                }
            }
        }
        item { PeriodBar(period, onShift = { viewModel.setPeriod(period.shift(it)) }, onPick = { pickRange = true }) }
        item { Section { TotalsBlock("Earned", state.totals, job.currency) } }

        if (!showList && period.type == PeriodType.MONTH) {
            item { MonthGrid(YearMonth.from(period.from), state.entries, job.currency, onOpen) }
            item { Legend() }
        } else {
            if (state.entries.isEmpty()) item {
                Text("Nothing logged in this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(state.entries.sortedByDescending { it.date }, key = { it.id }) { entry ->
                EntryRow(entry, job.currency) { onOpen(entry.date) }
            }
        }
    }

    if (pickRange) {
        RangeDialog(period, onPick = { from, to -> viewModel.setPeriod(Period.custom(from, to)) }) { pickRange = false }
    }
}

@Composable
private fun PeriodBar(period: Period, onShift: (Long) -> Unit, onPick: () -> Unit) {
    if (period.type == PeriodType.CUSTOM) {
        TextButton(onClick = onPick) { Text(period.label, style = MaterialTheme.typography.titleMedium) }
        return
    }
    val unit = period.type.label.lowercase()
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onShift(-1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous $unit")
        }
        Text(
            period.label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = { onShift(1) }, enabled = period.to < LocalDate.now()) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next $unit")
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, entries: List<WorkEntry>, currency: String, onOpen: (LocalDate) -> Unit) {
    val byDate = entries.associateBy { it.date }
    val today = LocalDate.now()
    val first = month.atDay(1)
    val blanks = first.dayOfWeek.value - 1 // weeks start on Monday
    val cells = List(blanks) { null } + (1..month.lengthOfMonth()).map(month::atDay)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach {
                Text(
                    it,
                    Modifier.weight(1f).clearAndSetSemantics {},
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(7) { column ->
                    val date = week.getOrNull(column)
                    if (date == null) Box(Modifier.weight(1f))
                    else DayCell(date, byDate[date], currency, date == today, date <= today, Modifier.weight(1f)) { onOpen(date) }
                }
            }
        }
    }
}

/** The cell fills up with the day: full, half, or empty with an outline for a day off. */
@Composable
private fun DayCell(
    date: LocalDate,
    entry: WorkEntry?,
    currency: String,
    isToday: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val description = date.format(Dates.FULL) + ", " + (
        entry?.let { "${it.status.label}, ${Hours.format(it.workedMinutes)}, ${Money.format(it.payMinor, currency)}" }
            ?: "not logged"
        )
    Box(
        modifier
            .aspectRatio(1f)
            .clip(CellShape)
            .statusFill(entry?.status)
            .then(if (isToday) Modifier.border(2.dp, colors.onSurface, CellShape) else Modifier)
            .clickable(enabled = enabled, onClickLabel = if (entry == null) "Log this day" else "Edit", onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        StatusFillLayer(entry?.status)
        Text(
            "${date.dayOfMonth}",
            Modifier.clearAndSetSemantics {},
            color = when (entry?.status) {
                WorkStatus.FULL_DAY -> colors.onPrimary
                WorkStatus.OVERTIME -> colors.onTertiary
                else -> colors.onSurface
            },
            fontWeight = if (isToday) FontWeight.Bold else null,
        )
    }
}

private val CellShape = RoundedCornerShape(10.dp)

@Composable
private fun Modifier.statusFill(status: WorkStatus?): Modifier {
    val colors = MaterialTheme.colorScheme
    return when (status) {
        WorkStatus.FULL_DAY -> background(colors.primary)
        WorkStatus.OVERTIME -> background(colors.tertiary)
        WorkStatus.OFF -> border(BorderStroke(1.dp, colors.outline), CellShape)
        else -> background(colors.surfaceContainer)
    }
}

/** The lower half of a half day. */
@Composable
private fun StatusFillLayer(status: WorkStatus?) {
    if (status != WorkStatus.HALF_DAY) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.5f).background(MaterialTheme.colorScheme.primaryContainer))
    }
}

@Composable
fun StatusSwatch(status: WorkStatus, modifier: Modifier = Modifier) {
    Box(modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).statusFill(status)) { StatusFillLayer(status) }
}

@Composable
private fun Legend() {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WorkStatus.entries.forEach {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusSwatch(it, Modifier.size(16.dp))
                Text(it.label, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun EntryRow(entry: WorkEntry, currency: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = onClick)) {
        Row(
            Modifier.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusSwatch(entry.status)
            Column(Modifier.weight(1f)) {
                Text(entry.date.format(Dates.WEEKDAY_DAY), style = MaterialTheme.typography.titleMedium)
                Text(
                    "${entry.status.label}, ${entry.hoursLabel()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (entry.note.isNotBlank()) {
                    Text(
                        entry.note,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(Money.format(entry.payMinor, currency), style = MaterialTheme.typography.titleMedium)
        }
        HorizontalDivider()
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
            ) { Text("Show") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state, Modifier.height(480.dp), title = null)
    }
}
