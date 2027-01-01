package com.workpaylog.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.workpaylog.app.data.WorkEntry
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.MonthlyNote
import com.workpaylog.app.domain.Totals
import com.workpaylog.app.domain.formatDays
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

val ScreenPadding = 16.dp

@Composable
fun Section(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** Earnings first and largest, then days and hours. */
@Composable
fun TotalsBlock(title: String, totals: Totals, currency: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(Money.format(totals.payMinor, currency), style = MaterialTheme.typography.displaySmall)
        Text(daysAndHours(totals), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun LabelledRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}

fun daysAndHours(totals: Totals): String {
    val days = if (totals.halfDays == 2) "1 day" else "${formatDays(totals.halfDays)} days"
    return "$days, ${Hours.format(totals.minutes)}"
}

/** "8h" or "09:00–18:00, 8h". */
fun WorkEntry.hoursLabel(): String {
    val hours = Hours.format(workedMinutes)
    return if (startMinute != null && endMinute != null) {
        "${Hours.clock(startMinute)}–${Hours.clock(endMinute)}, $hours"
    } else hours
}

@Composable
fun ConfirmDialog(title: String, text: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// The Material date pickers work in UTC milliseconds.
fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
fun Long.toPickedDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

object UpToToday : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.toPickedDate() <= LocalDate.now()
    override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
}

@Composable
fun PickDate(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initial.toPickerMillis(), selectableDates = UpToToday)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { onDismiss(); state.selectedDateMillis?.let { onPick(it.toPickedDate()) } },
            ) { Text("Choose") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

/** Android's own folder picker, opened at Documents. */
@Composable
fun rememberNotesLocationPicker(onPicked: (Uri) -> Unit): ManagedActivityResultLauncher<Uri?, Uri?> =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(onPicked) }

val DocumentsFolder: Uri =
    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")

fun Context.shareNote(month: YearMonth, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, MonthlyNote.title(month))
        .putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, "Send a copy to"))
}

/** Offers every app that can open the note, plus Obsidian, which opens notes by vault name. */
fun Context.openNote(note: Uri, month: YearMonth, folderName: String): Boolean {
    val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(note, "text/markdown").addFlags(access)
    val obsidian = Intent(
        Intent.ACTION_VIEW,
        Uri.Builder().scheme("obsidian").authority("open")
            .appendQueryParameter("vault", folderName)
            .appendQueryParameter("file", MonthlyNote.fileName(month).removeSuffix(".md"))
            .build(),
    )
    val chooser = Intent.createChooser(view, "Open note with")
    if (obsidian.resolveActivity(packageManager) != null) {
        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(obsidian))
    }
    return try {
        startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
