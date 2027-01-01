package com.workpaylog.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.workpaylog.app.data.NotesResult
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.cleanFolderName

@Composable
fun SettingsScreen(viewModel: MainViewModel, onEditProfile: (Long) -> Unit) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val picker = rememberNotesLocationPicker(viewModel::connectNotes)
    var rename by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)

        Section {
            Text("Jobs", style = MaterialTheme.typography.titleMedium)
            profiles.orEmpty().forEach { job ->
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = "Edit job") { onEditProfile(job.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(job.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${Money.format(job.dayRateMinor, job.currency)} a day, ${Hours.format(job.standardMinutes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.Edit, contentDescription = null)
                }
            }
            OutlinedButton(onClick = { onEditProfile(0) }) { Text("Add a job") }
        }

        Section {
            Text("Notes folder", style = MaterialTheme.typography.titleMedium)
            LabelledRow("Name", settings.folderName)
            LabelledRow(
                "Status",
                when (notes.result) {
                    is NotesResult.UpToDate -> if (notes.waiting > 0) "Updating" else "Up to date"
                    NotesResult.NotConnected -> "No location chosen"
                    is NotesResult.Failed -> "Not updated"
                },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { rename = true }) { Text("Rename") }
                OutlinedButton(onClick = { picker.launch(DocumentsFolder) }) {
                    Text(if (notes.result == NotesResult.NotConnected) "Choose location" else "Change location")
                }
                if (notes.result != NotesResult.NotConnected) {
                    OutlinedButton(onClick = viewModel::rewriteNotes) { Text("Rewrite all notes") }
                }
            }
        }

        Section {
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(settings.confirmations, role = Role.Switch, onValueChange = viewModel::setConfirmations),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Confirmation notifications", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tells you when a day is saved and its note is updated",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(settings.confirmations, onCheckedChange = null)
            }
        }
    }

    if (rename) RenameDialog(settings.folderName, viewModel::renameNotesFolder) { rename = false }
}

@Composable
private fun RenameDialog(current: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current) }
    val name = cleanFolderName(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename notes folder") },
        text = { OutlinedTextField(text, { text = it }, label = { Text("Folder name") }, singleLine = true) },
        confirmButton = {
            TextButton(
                enabled = name != null && name != current,
                onClick = { onDismiss(); name?.let(onRename) },
            ) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
