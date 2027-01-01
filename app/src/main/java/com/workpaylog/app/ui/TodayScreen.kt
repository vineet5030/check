package com.workpaylog.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.workpaylog.app.data.NotesResult
import com.workpaylog.app.data.Profile
import com.workpaylog.app.data.WorkEntry
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.MonthlyNote
import com.workpaylog.app.domain.WorkStatus
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.launch

@Composable
fun TodayScreen(viewModel: MainViewModel, onEdit: (LocalDate, WorkStatus) -> Unit) {
    val home by viewModel.home.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    AskForNotifications()

    val state = home ?: return
    val currency = state.profile.currency
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                state.today.format(Dates.FULL),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            JobPicker(profiles.orEmpty(), state.profile, viewModel::selectProfile)
        }

        val entry = state.todayEntry
        if (entry == null) {
            QuickLog(
                state.profile,
                onLog = viewModel::quickLog,
                onDetails = { status -> onEdit(state.today, status) },
            )
        } else {
            LoggedToday(entry, currency, onEdit = { onEdit(state.today, entry.status) })
        }

        Section {
            TotalsBlock(state.today.format(Dates.MONTH_YEAR), state.month, currency)
            LabelledRow("This week", "${Money.format(state.week.payMinor, currency)}, ${daysAndHours(state.week)}")
        }

        NotesSection(viewModel, notes, YearMonth.from(state.today))
    }
}

@Composable
private fun QuickLog(profile: Profile, onLog: (WorkStatus) -> Unit, onDetails: (WorkStatus) -> Unit) {
    val full = remember(profile) { profile.newEntry(LocalDate.now(), WorkStatus.FULL_DAY) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { onLog(WorkStatus.FULL_DAY) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
            shape = MaterialTheme.shapes.large,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Log full day", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${Hours.format(full.workedMinutes)}, ${Money.format(full.payMinor, profile.currency)}",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onLog(WorkStatus.HALF_DAY) }) { Text("Half day") }
            OutlinedButton(onClick = { onLog(WorkStatus.OFF) }) { Text("Day off") }
            // Overtime hours differ every time, so this one opens the form.
            OutlinedButton(onClick = { onDetails(WorkStatus.OVERTIME) }) { Text("Overtime") }
        }
        TextButton(onClick = { onDetails(WorkStatus.FULL_DAY) }) { Text("Enter hours, payment or a note") }
    }
}

@Composable
private fun LoggedToday(entry: WorkEntry, currency: String, onEdit: () -> Unit) {
    Section {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusSwatch(entry.status)
            Column(Modifier.weight(1f)) {
                Text("${entry.status.label} logged", style = MaterialTheme.typography.titleLarge)
                Text("${entry.hoursLabel()}, ${Money.format(entry.payMinor, currency)}")
            }
            OutlinedButton(onClick = onEdit) { Text("Edit") }
        }
        if (entry.note.isNotBlank()) Text(entry.note, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun JobPicker(profiles: List<Profile>, selected: Profile, onSelect: (Long) -> Unit) {
    if (profiles.size < 2) {
        Text(selected.name, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text(selected.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Change job")
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            profiles.forEach {
                DropdownMenuItem(text = { Text(it.name) }, onClick = { open = false; onSelect(it.id) })
            }
        }
    }
}

@Composable
private fun NotesSection(viewModel: MainViewModel, notes: NotesStatus, month: YearMonth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberNotesLocationPicker(viewModel::connectNotes)
    val noteName = MonthlyNote.fileName(month).removeSuffix(".md")

    Section {
        Text("Notes folder", style = MaterialTheme.typography.titleMedium)
        when (val result = notes.result) {
            NotesResult.NotConnected -> {
                Text(
                    "Choose where \"${notes.folderName}\" should live. On the next screen, open Documents, " +
                        "tap Use this folder, then Allow. You only do this once.",
                )
                Button(onClick = { picker.launch(DocumentsFolder) }) { Text("Choose location") }
            }
            is NotesResult.Failed -> {
                Text(result.reason, color = MaterialTheme.colorScheme.error)
                Text("Your entries are safe in the app.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = viewModel::rewriteNotes) { Text("Try again") }
                    OutlinedButton(onClick = { picker.launch(DocumentsFolder) }) { Text("Choose location") }
                }
            }
            is NotesResult.UpToDate -> {
                Text(
                    if (notes.waiting > 0) "Updating notes" else "${notes.folderName} / $noteName",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            val uri = viewModel.noteUri(month)
                            when {
                                uri == null -> viewModel.show("This month's note appears after the first log")
                                !context.openNote(uri, month, notes.folderName) ->
                                    viewModel.show("No app on this phone can open the note")
                            }
                        }
                    }) { Text("Open note") }
                    OutlinedButton(onClick = {
                        scope.launch { context.shareNote(month, viewModel.noteAsText(month)) }
                    }) { Text("Send a copy") }
                }
            }
        }
    }
}

/** Android 13 and newer ask before the first notification. Older versions never show this. */
@Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(permission)
        }
    }
}
