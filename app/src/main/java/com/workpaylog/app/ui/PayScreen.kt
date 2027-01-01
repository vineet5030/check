package com.workpaylog.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.workpaylog.app.R
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.Upi

@Composable
fun PayScreen(viewModel: MainViewModel, onReceived: (Long) -> Unit) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf("") }
    var editUpi by rememberSaveable { mutableStateOf(false) }
    val minor = Money.parse(amount, "INR")
    val ready = Upi.isValid(settings.upiId)

    Screen {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Heading("पेमेंट प्राप्त करें", "Receive payment")
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (ready) {
                ScanFrame(Modifier.size(270.dp)) {
                    QrCode(
                        Upi.link(settings.upiId, settings.userName, minor),
                        Seva.qrColors[settings.qrStyle.coerceIn(Seva.qrColors.indices)].first,
                        Modifier.testTag("qr").semantics { contentDescription = "UPI QR code for ${settings.upiId}" },
                    )
                }
                Mascot(R.drawable.mascot_receipt, 62.dp, Modifier.align(Alignment.BottomEnd).offset(y = 16.dp))
            } else {
                ScanFrame(Modifier.size(230.dp)) { Mascot(R.drawable.mascot_receipt, 120.dp) }
            }
        }
        if (ready) {
            Text("क्यूआर दिखाएं, पेमेंट रिसीव करें\n${settings.upiId}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            OutlinedTextField(
                amount, { amount = it.take(12) }, Modifier.fillMaxWidth().testTag("qr-amount"),
                label = { Text("रकम / Amount") }, prefix = { Text("₹") }, singleLine = true,
                isError = amount.isNotEmpty() && minor == null,
                supportingText = { Text("खाली छोड़ें तो भक्त खुद रकम भरेंगे") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        } else Panel {
            Text("अपना QR बनाने के लिए अपनी UPI ID जोड़ें।", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            MainButton("UPI ID जोड़ें / Add UPI ID", { editUpi = true }, Modifier.fillMaxWidth().testTag("add-upi"), fill = Seva.goldFill)
        }

        val received = visits.filter { it.received && it.amountMinor > 0 }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("आज प्राप्त राशि"); Small("Received today") }
                Text(
                    Money.format(received.filter { it.date == today }.sumOf { it.amountMinor }, "INR"),
                    Modifier.testTag("received-today"), color = Seva.gold, style = MaterialTheme.typography.headlineMedium,
                )
            }
        }
        MainButton("पेमेंट मिला, दर्ज करें", { onReceived(minor ?: 0) }, Modifier.fillMaxWidth().testTag("received"))
        Small("पेमेंट सीधे आपके बैंक में आता है। अपने UPI या बैंक ऐप में देखकर ही दर्ज करें।")
        if (received.isNotEmpty()) Panel {
            Text("हाल के पेमेंट / Recent", style = MaterialTheme.typography.titleMedium)
            received.take(5).forEach { visit ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(visit.name, visit.id)
                    Column(Modifier.weight(1f)) {
                        Text(visit.name)
                        Small("${visit.seva}, ${visit.date.format(Dates.DAY_MONTH)}")
                    }
                    Text(Money.format(visit.amountMinor, "INR"), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (editUpi) UpiDialog(settings.upiId, viewModel::setUpiId) { editUpi = false }
}

@Composable
fun UpiDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    TextDialog(
        title = "UPI ID", label = "जैसे name@bank", initial = current,
        help = "पेमेंट इसी ID पर जाएगा। पहले ₹1 भेजकर जांच लें।",
        check = { if (Upi.isValid(it)) null else "UPI ID ऐसे लिखें: name@bank" },
        onSave = onSave, onDismiss = onDismiss,
    )
}
