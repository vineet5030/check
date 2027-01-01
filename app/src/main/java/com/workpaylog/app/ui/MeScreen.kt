package com.workpaylog.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.workpaylog.app.data.NotesResult
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.MonthlyNote
import com.workpaylog.app.domain.Upi
import com.workpaylog.app.domain.cleanFolderName
import java.time.YearMonth
import kotlinx.coroutines.launch

private enum class Editing { NAME, UPI, FOLDER }

@Composable
fun MeScreen(viewModel: MainViewModel, onEditJob: (Long) -> Unit) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Editing?>(null) }

    Screen {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Avatar(settings.userName, 0, 86.dp)
            Text(settings.userName.ifBlank { "अपना नाम जोड़ें" }, style = MaterialTheme.typography.headlineSmall)
            SideButton("नाम बदलें / Edit name", { editing = Editing.NAME }, Modifier.testTag("edit-name"))
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Small("UPI ID"); Text(settings.upiId.ifBlank { "अभी नहीं जोड़ी" }) }
                SideButton(if (settings.upiId.isBlank()) "जोड़ें" else "बदलें", { editing = Editing.UPI })
            }
            if (Upi.isValid(settings.upiId)) {
                Text("क्यूआर डिज़ाइन / QR design", style = MaterialTheme.typography.titleMedium)
                QrStyles(settings.upiId, settings.qrStyle, viewModel::setQrStyle)
            }
        }
        Panel {
            Text("काम और वेतन / Jobs", style = MaterialTheme.typography.titleMedium)
            profiles.orEmpty().forEach { job ->
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = "Edit job") { onEditJob(job.id) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(job.name)
                        Small("रोज़ ${Money.format(job.dayRateMinor, job.currency)}, ${Hours.format(job.standardMinutes)}")
                    }
                    Icon(Icons.Filled.Edit, contentDescription = null)
                }
            }
            SideButton("+ नया काम / Add job", { onEditJob(0) })
        }
        NotesCard(viewModel) { editing = Editing.FOLDER }
        Panel {
            val check = rememberPhoneCheck(
                onPassed = { viewModel.setAppLock(true) },
                onNoLock = { viewModel.show("पहले फोन की सेटिंग में स्क्रीन लॉक लगाएं") },
            )
            Toggle("ऐप लॉक / App lock", "फोन के फिंगरप्रिंट या PIN से खुलेगा", settings.appLock == true) { on ->
                if (on) check() else viewModel.setAppLock(false)
            }
            Toggle("सूचना संदेश / Confirmations", "सेव होने पर सूचना मिलेगी", settings.confirmations, viewModel::setConfirmations)
        }
    }

    val close = { editing = null }
    when (editing) {
        Editing.NAME -> TextDialog(
            "आपका नाम / Your name", "नाम", settings.userName,
            help = "यह नाम पेमेंट करने वाले को दिख सकता है",
            check = { if (it.isBlank()) "नाम लिखें" else null }, onSave = viewModel::setUserName, onDismiss = close,
        )
        Editing.UPI -> UpiDialog(settings.upiId, viewModel::setUpiId, close)
        Editing.FOLDER -> TextDialog(
            "फ़ोल्डर का नाम / Folder name", "नाम", settings.folderName,
            check = { if (cleanFolderName(it) == null) "दूसरा नाम लिखें" else null },
            onSave = { name -> cleanFolderName(name)?.let(viewModel::renameNotesFolder) }, onDismiss = close,
        )
        null -> Unit
    }
}

@Composable
private fun QrStyles(upiId: String, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Seva.qrColors.forEachIndexed { index, (color, name) ->
            val chosen = selected == index
            Surface(
                Modifier.weight(1f).selectable(chosen, role = Role.RadioButton) { onSelect(index) },
                shape = RoundedCornerShape(14.dp),
                color = if (chosen) Seva.green else Color(0xFF0E3323),
                contentColor = if (chosen) Seva.onGreen else Seva.ink,
                border = BorderStroke(1.dp, if (chosen) Seva.green else Seva.line),
            ) {
                Column(Modifier.padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    QrCode(Upi.link(upiId, "", null), color)
                    Text(name, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun NotesCard(viewModel: MainViewModel, onRename: () -> Unit) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val picker = rememberNotesLocationPicker(viewModel::connectNotes)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val month = YearMonth.now()
    Panel {
        Text("महीने का नोट / Monthly note", style = MaterialTheme.typography.titleMedium)
        Small(
            when (val result = notes.result) {
                is NotesResult.UpToDate -> "${notes.folderName} / ${MonthlyNote.fileName(month).removeSuffix(".md")}"
                NotesResult.NotConnected -> "अभी कोई जगह नहीं चुनी"
                is NotesResult.Failed -> result.reason
            },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (notes.result is NotesResult.UpToDate) SideButton("खोलें / Open", {
                scope.launch {
                    val uri = viewModel.noteUri(month)
                    when {
                        uri == null -> viewModel.show("पहली बार दर्ज करने पर इस महीने का नोट बनेगा")
                        !context.openNote(uri, month, notes.folderName) -> viewModel.show("नोट खोलने वाला ऐप नहीं मिला")
                    }
                }
            })
            SideButton("भेजें / Share", { scope.launch { context.shareNote(month, viewModel.noteAsText(month)) } })
            SideButton(
                if (notes.result == NotesResult.NotConnected) "जगह चुनें" else "जगह बदलें",
                { picker.launch(DocumentsFolder) },
            )
            SideButton("नाम बदलें / Rename", onRename, Modifier.testTag("rename-folder"))
            if (notes.result != NotesResult.NotConnected) SideButton("सब नोट फिर लिखें", viewModel::rewriteNotes)
        }
    }
}

@Composable
private fun Toggle(title: String, help: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) { Text(title); Small(help) }
        Switch(on, onCheckedChange = null)
    }
}
