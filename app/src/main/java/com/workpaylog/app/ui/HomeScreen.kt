package com.workpaylog.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import com.workpaylog.app.domain.WorkStatus
import com.workpaylog.app.domain.formatDays
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onDay: (LocalDate, WorkStatus) -> Unit,
    onVisits: () -> Unit,
    onPay: () -> Unit,
) {
    val home by viewModel.home.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    AskForNotifications()
    val state = home ?: return

    Screen {
        if (profiles.orEmpty().size > 1) JobPicker(profiles.orEmpty(), state.profile, viewModel::selectProfile)
        CalendarPanel(state, onShift = viewModel::shiftMonth, onDay = { onDay(it, WorkStatus.FULL_DAY) })
        TodayPanel(state, onLog = { viewModel.quickLog(WorkStatus.FULL_DAY) }, onDetails = { onDay(state.today, it) })

        Panel(onClick = onVisits) {
            Small("भक्तों से मुलाकात / Devotees met")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.visits.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy((-16).dp)) {
                    state.visits.take(3).forEach { Avatar(it.name, it.id) }
                }
                Column(Modifier.weight(1f)) {
                    Text("${state.visits.size} भक्त मिले", style = MaterialTheme.typography.titleLarge)
                    Small(state.month.atDay(1).format(Dates.MONTH_YEAR))
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Small("महीने की कमाई / Month pay")
                    Text(
                        Money.format(state.totals.payMinor, state.profile.currency),
                        color = Seva.gold, style = MaterialTheme.typography.headlineSmall,
                    )
                }
                Text(
                    "${formatDays(state.totals.halfDays)} दिन\n${Hours.format(state.totals.minutes)}",
                    textAlign = TextAlign.End,
                )
            }
        }
        if (notes.result !is NotesResult.UpToDate) NotesPanel(viewModel, notes)
        MainButton("पेमेंट पेज / Next  →", onPay, Modifier.fillMaxWidth())
    }
}

@Composable
private fun CalendarPanel(state: HomeState, onShift: (Long) -> Unit, onDay: (LocalDate) -> Unit) {
    val byDate = state.entries.associateBy { it.date }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("कैलेंडर", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton({ onShift(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
            }
            Text(state.month.atDay(1).format(Dates.MONTH_YEAR_SHORT), style = MaterialTheme.typography.titleMedium)
            IconButton({ onShift(1) }, enabled = state.month < YearMonth.from(state.today)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
            }
        }
        Row {
            listOf("सो", "मं", "बु", "गु", "शु", "श", "र").forEach {
                Text(
                    it, Modifier.weight(1f).clearAndSetSemantics {},
                    color = Seva.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        val blanks = state.month.atDay(1).dayOfWeek.value - 1 // weeks start on Monday
        val cells = List(blanks) { null } + (1..state.month.lengthOfMonth()).map(state.month::atDay)
        cells.chunked(7).forEach { week ->
            Row {
                repeat(7) { column ->
                    val date = week.getOrNull(column)
                    Box(Modifier.weight(1f).height(40.dp), contentAlignment = Alignment.Center) {
                        if (date != null) CalendarDay(date, byDate[date], state, onDay)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, entry: WorkEntry?, state: HomeState, onDay: (LocalDate) -> Unit) {
    val enabled = date <= state.today
    val description = date.format(Dates.FULL) + ", " + (
        entry?.let {
            "${it.status.label}, ${Hours.format(it.workedMinutes)}, ${Money.format(it.payMinor, state.profile.currency)}"
        } ?: "not logged"
        )
    Box(
        Modifier.clip(CircleShape).clickable(enabled) { onDay(date) }.semantics { contentDescription = description },
    ) {
        DayCircle(
            date.dayOfMonth, entry?.status, date == state.today,
            Modifier.alpha(if (enabled) 1f else 0.4f).clearAndSetSemantics {},
        )
    }
}

@Composable
private fun TodayPanel(state: HomeState, onLog: () -> Unit, onDetails: (WorkStatus) -> Unit) {
    val entry = state.todayEntry
    val currency = state.profile.currency
    Panel(glow = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Gauge(entry?.workedMinutes ?: 0, state.profile.standardMinutes)
            Column(Modifier.weight(1f)) {
                Small("आज की मेहनत / Hours worked")
                if (entry == null) {
                    Text("आज अभी दर्ज नहीं", style = MaterialTheme.typography.titleMedium)
                } else {
                    Text(
                        if (entry.status == WorkStatus.OFF) "आज छुट्टी" else "${Hours.format(entry.workedMinutes)} मेहनत",
                        Modifier.testTag("today-hours"),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text("${entry.status.hindi}, ${Money.format(entry.payMinor, currency)}")
                }
            }
        }
        if (entry?.note?.isNotBlank() == true) Small(entry.note)
        if (entry == null) {
            MainButton(
                "पूरा दिन, ${Money.format(state.profile.dayRateMinor, currency)}", onLog,
                Modifier.fillMaxWidth().testTag("log-full"),
            )
            SideButton("आधा दिन, ओवरटाइम या छुट्टी", { onDetails(WorkStatus.HALF_DAY) }, Modifier.fillMaxWidth().testTag("log-other"))
        } else {
            SideButton("बदलें / Edit", { onDetails(entry.status) }, Modifier.fillMaxWidth().testTag("edit-today"))
        }
    }
}

@Composable
fun JobPicker(profiles: List<Profile>, selected: Profile, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }) {
            Text(selected.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Change job")
        }
        DropdownMenu(open, { open = false }) {
            profiles.forEach { job ->
                DropdownMenuItem({ Text(job.name) }, onClick = { open = false; onSelect(job.id) })
            }
        }
    }
}

/** Shown on the home screen only while the notes folder needs something from the user. */
@Composable
private fun NotesPanel(viewModel: MainViewModel, notes: NotesStatus) {
    val picker = rememberNotesLocationPicker(viewModel::connectNotes)
    Panel {
        Text("नोट फ़ोल्डर / Notes folder", style = MaterialTheme.typography.titleMedium)
        when (val result = notes.result) {
            NotesResult.NotConnected -> {
                Text("अगली स्क्रीन पर Documents खोलें, फिर Use this folder और Allow दबाएं। यह एक ही बार करना है।")
                MainButton("जगह चुनें / Choose location", { picker.launch(DocumentsFolder) }, Modifier.fillMaxWidth(), fill = Seva.goldFill)
            }
            is NotesResult.Failed -> {
                Text(result.reason, color = MaterialTheme.colorScheme.error)
                Text("आपका हिसाब ऐप में सुरक्षित है।")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SideButton("फिर कोशिश करें", viewModel::rewriteNotes)
                    SideButton("जगह चुनें", { picker.launch(DocumentsFolder) })
                }
            }
            is NotesResult.UpToDate -> Unit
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
