package com.workpaylog.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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

    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().imePadding()) {
        TopAppBar(
            title = { Text(if (state.original == null) "दिन दर्ज करें" else "दिन बदलें") },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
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
            Modifier.weight(1f).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = { pickDate = true }) {
                    Icon(Icons.Filled.DateRange, contentDescription = null, Modifier.padding(end = 8.dp))
                    Text(state.date.format(Dates.FULL_HI))
                }
                state.dateError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkStatus.entries.forEach {
                    FilterChip(
                        selected = state.status == it,
                        onClick = { viewModel.setStatus(it) },
                        label = { Text(it.hindi) },
                    )
                }
            }
            if (state.status != WorkStatus.OFF) HoursInput(state, viewModel)
            PayInput(state, viewModel)
            NoteInput(state.note, scroll, viewModel::setNote)
        }
        val minutes = state.minutes
        val pay = state.pay
        MainButton(
            if (minutes == null || pay == null) "सेव करें / Save"
            else "सेव करें  ${Hours.format(minutes)}, ${Money.format(pay, state.profile.currency)}",
            { viewModel.save(onSaved) },
            Modifier.fillMaxWidth().padding(16.dp).testTag("save-day"),
            enabled = state.canSave,
        )
    }

    if (pickDate) PickDate(state.date, viewModel::setDate) { pickDate = false }
    if (askDelete) ConfirmDialog(
        title = "यह दिन हटाएं?",
        text = "${state.original?.date?.format(Dates.FULL_HI)} का हिसाब ऐप और महीने के नोट दोनों से हट जाएगा।",
        action = "हटाएं / Delete",
        onConfirm = { state.original?.let(onDelete) },
        onDismiss = { askDelete = false },
    )
}

@Composable
private fun NoteInput(note: String, scroll: ScrollState, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    // This is the last field. The form can scroll further once the keyboard has taken its space,
    // so go to the new end then; otherwise the keyboard covers what is being typed.
    // Each keyboard animation step restarts this, so it scrolls once, after the keyboard has settled.
    LaunchedEffect(focused, scroll.maxValue) {
        if (!focused) return@LaunchedEffect
        repeat(15) { withFrameNanos {} }
        scroll.animateScrollTo(scroll.maxValue)
    }
    OutlinedTextField(
        value = note,
        onValueChange = onChange,
        label = { Text("नोट / Note") },
        modifier = Modifier.fillMaxWidth().testTag("day-note").onFocusChanged { focused = it.isFocused },
        maxLines = 4,
    )
}

@Composable
private fun HoursInput(state: EditorState, viewModel: EditorViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!state.useTimes, { viewModel.setUseTimes(false) }, { Text("कुल घंटे") })
            FilterChip(state.useTimes, { viewModel.setUseTimes(true) }, { Text("शुरू और खत्म का समय") })
        }
        if (state.useTimes) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TimeButton("शुरू", state.start, viewModel::setStart)
                TimeButton("खत्म", state.end, viewModel::setEnd)
                OutlinedTextField(
                    value = state.breakText,
                    onValueChange = viewModel::setBreak,
                    label = { Text("आराम (मिनट)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(128.dp),
                )
            }
            val minutes = state.minutes
            when {
                minutes == null -> Text("आराम का समय काम से ज़्यादा है।", color = MaterialTheme.colorScheme.error)
                state.end <= state.start -> Text("${Hours.format(minutes)} काम, अगले दिन खत्म")
                else -> Text("${Hours.format(minutes)} काम")
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.stepHours(-30) }) { Text("−30m") }
                OutlinedTextField(
                    value = state.hoursText,
                    onValueChange = viewModel::setHours,
                    label = { Text("घंटे / Hours") },
                    singleLine = true,
                    isError = state.minutes == null,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { viewModel.stepHours(30) }) { Text("+30m") }
            }
            if (state.minutes == null) {
                Text("24 घंटे तक लिखें, जैसे 8, 8.5 या 8:30", color = MaterialTheme.colorScheme.error)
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
            label = { Text("इस दिन का वेतन / Payment") },
            prefix = { Text(Money.symbol(currency)) },
            singleLine = true,
            isError = state.pay == null,
            supportingText = {
                Text(if (state.pay == null) "रकम लिखें, जैसे 1500" else "तय वेतन: ${Money.format(state.defaultPay, currency)}")
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().testTag("day-pay"),
        )
        if (state.payOverridden && state.pay != state.defaultPay) {
            TextButton(onClick = viewModel::resetPay) { Text("तय वेतन लगाएं") }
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
            title = { Text("$label का समय") },
            text = { TimePicker(picker) },
            confirmButton = {
                TextButton(onClick = { open = false; onPick(picker.hour * 60 + picker.minute) }) { Text("ठीक है") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("रद्द करें") } },
        )
    }
}
