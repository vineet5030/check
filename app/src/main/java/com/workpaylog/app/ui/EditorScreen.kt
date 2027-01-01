package com.workpaylog.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.workpaylog.app.data.WorkEntry
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.WorkStatus
import java.time.LocalDate

@Composable
fun EditorScreen(
    profileId: Long,
    date: LocalDate,
    status: WorkStatus,
    onClose: () -> Unit,
    onSaved: (WorkEntry) -> Unit,
    onDelete: (WorkEntry) -> Unit,
    viewModel: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    LaunchedEffect(Unit) { viewModel.open(profileId, date, status) }
    val current by viewModel.state.collectAsStateWithLifecycle()
    val state = current ?: return
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var askDelete by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopAppBar(
            title = { Text(if (state.original == null) "Log a day" else "Edit day") },
            navigationIcon = {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close without saving") }
            },
            actions = {
                if (state.original != null) {
                    IconButton(onClick = { askDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
                }
            },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = { pickDate = true }) {
                    Icon(Icons.Filled.DateRange, contentDescription = null, Modifier.padding(end = 8.dp))
                    Text(state.date.format(Dates.FULL))
                }
                state.dateError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkStatus.entries.forEach {
                    FilterChip(
                        selected = state.status == it,
                        onClick = { viewModel.setStatus(it) },
                        label = { Text(it.label) },
                    )
                }
            }
            if (state.status != WorkStatus.OFF) HoursInput(state, viewModel)
            PayInput(state, viewModel)
            NoteInput(state.note, viewModel::setNote)
        }
        Button(
            onClick = { viewModel.save(onSaved) },
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth().padding(ScreenPadding).heightIn(min = 56.dp),
        ) {
            val minutes = state.minutes
            val pay = state.pay
            Text(
                if (minutes == null || pay == null) "Save"
                else "Save ${Hours.format(minutes)}, ${Money.format(pay, state.profile.currency)}",
            )
        }
    }

    if (pickDate) PickDate(state.date, viewModel::setDate) { pickDate = false }
    if (askDelete) ConfirmDialog(
        title = "Delete this day?",
        text = "${state.original?.date?.format(Dates.FULL)} will be removed from your records and from the monthly note.",
        action = "Delete",
        onConfirm = { state.original?.let(onDelete) },
        onDismiss = { askDelete = false },
    )
}

@Composable
private fun NoteInput(note: String, onChange: (String) -> Unit) {
    // This is the last field, so scroll it above the keyboard once the keyboard has opened.
    val position = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, keyboard, note) { if (focused) position.bringIntoView() }
    OutlinedTextField(
        value = note,
        onValueChange = onChange,
        label = { Text("Note (optional)") },
        modifier = Modifier.fillMaxWidth()
            .bringIntoViewRequester(position)
            .onFocusChanged { focused = it.isFocused },
        maxLines = 4,
    )
}

@Composable
private fun HoursInput(state: EditorState, viewModel: EditorViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!state.useTimes, { viewModel.setUseTimes(false) }, { Text("Total hours") })
            FilterChip(state.useTimes, { viewModel.setUseTimes(true) }, { Text("Start and end time") })
        }
        if (state.useTimes) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TimeButton("Start", state.start, viewModel::setStart)
                TimeButton("End", state.end, viewModel::setEnd)
                OutlinedTextField(
                    value = state.breakText,
                    onValueChange = viewModel::setBreak,
                    label = { Text("Break (min)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(128.dp),
                )
            }
            val minutes = state.minutes
            when {
                minutes == null -> Text("The break is longer than the shift.", color = MaterialTheme.colorScheme.error)
                state.end <= state.start -> Text("${Hours.format(minutes)} worked, ending the next day")
                else -> Text("${Hours.format(minutes)} worked")
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.stepHours(-30) }) { Text("−30m") }
                OutlinedTextField(
                    value = state.hoursText,
                    onValueChange = viewModel::setHours,
                    label = { Text("Hours") },
                    singleLine = true,
                    isError = state.minutes == null,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { viewModel.stepHours(30) }) { Text("+30m") }
            }
            if (state.minutes == null) {
                Text("Enter up to 24 hours, like 8, 8.5 or 8:30.", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun PayInput(state: EditorState, viewModel: EditorViewModel) {
    val currency = state.profile.currency
    Column {
        OutlinedTextField(
            value = state.payText,
            onValueChange = viewModel::setPay,
            label = { Text("Payment for this day") },
            prefix = { Text(Money.symbol(currency)) },
            singleLine = true,
            isError = state.pay == null,
            supportingText = {
                Text(if (state.pay == null) "Enter an amount, like 1500" else "Default: ${Money.format(state.defaultPay, currency)}")
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.payOverridden && state.pay != state.defaultPay) {
            TextButton(onClick = viewModel::resetPay) { Text("Use default payment") }
        }
    }
}

@Composable
private fun TimeButton(label: String, minute: Int, onPick: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }) { Text("$label ${Hours.clock(minute)}") }
    if (open) {
        val picker = rememberTimePickerState(minute / 60, minute % 60)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("$label time") },
            text = { TimePicker(picker) },
            confirmButton = {
                TextButton(onClick = { open = false; onPick(picker.hour * 60 + picker.minute) }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}
