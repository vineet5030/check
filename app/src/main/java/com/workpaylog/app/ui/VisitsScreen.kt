package com.workpaylog.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.workpaylog.app.WorkLogApp
import com.workpaylog.app.data.Visit
import com.workpaylog.app.data.WorkRepository
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Money
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Composable
fun VisitsScreen(viewModel: MainViewModel, onOpen: (Long) -> Unit) {
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    var search by rememberSaveable { mutableStateOf("") }
    val found = visits.filter { "${it.name} ${it.seva}".contains(search.trim(), ignoreCase = true) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Heading("भक्तों की सूची व सेवा", "Devotee visit log", Modifier.weight(1f))
                MainButton("+ जोड़ें", { onOpen(0) }, Modifier.testTag("add-visit"))
            }
        }
        item {
            OutlinedTextField(
                search, { search = it }, Modifier.fillMaxWidth().testTag("search"),
                placeholder = { Text("नाम या सेवा खोजें") }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            )
        }
        if (found.isEmpty()) item {
            Small(if (visits.isEmpty()) "अभी कोई भक्त दर्ज नहीं है। + जोड़ें दबाएं।" else "कोई नाम नहीं मिला।")
        }
        items(found, key = { it.id }) { visit ->
            Panel(onClick = { onOpen(visit.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(visit.name, visit.id)
                    Column(Modifier.weight(1f)) {
                        Text(visit.name, style = MaterialTheme.typography.titleMedium)
                        Small("${visit.seva}, ${visit.date.format(Dates.DAY_MONTH)}")
                    }
                    when {
                        visit.amountMinor == 0L -> Tag("सेवा")
                        visit.received -> Tag("${Money.format(visit.amountMinor, "INR")} मिला")
                        else -> Tag("${Money.format(visit.amountMinor, "INR")} बाकी", Seva.gold)
                    }
                }
            }
        }
    }
}

data class VisitForm(
    val id: Long = 0,
    val date: LocalDate = LocalDate.now(),
    val name: String = "",
    val seva: String = "",
    val amount: String = "",
    val received: Boolean = false,
    val saving: Boolean = false,
) {
    val amountMinor: Long? get() = if (amount.isBlank()) 0 else Money.parse(amount, "INR")
    val valid: Boolean get() = name.isNotBlank() && amountMinor != null && !saving
    fun toVisit() = Visit(id, date, name.trim(), seva.trim().ifEmpty { "सेवा" }, amountMinor ?: 0, received)
}

class VisitViewModel(private val repository: WorkRepository) : ViewModel() {
    private val _form = MutableStateFlow<VisitForm?>(null)
    val form = _form.asStateFlow()

    /** Opens a saved visit, or a new one pre-filled from the payment screen. */
    fun open(id: Long, amountMinor: Long, received: Boolean) {
        if (_form.value != null) return
        viewModelScope.launch {
            val saved = if (id == 0L) null else repository.visit(id)
            _form.value = if (saved == null) {
                VisitForm(amount = if (amountMinor > 0) Money.toInput(amountMinor, "INR") else "", received = received)
            } else VisitForm(
                saved.id, saved.date, saved.name, saved.seva,
                if (saved.amountMinor > 0) Money.toInput(saved.amountMinor, "INR") else "", saved.received,
            )
        }
    }

    fun edit(change: (VisitForm) -> VisitForm) = _form.update { it?.let(change) }

    fun save(onDone: () -> Unit) {
        val form = _form.value?.takeIf { it.valid } ?: return
        edit { it.copy(saving = true) }
        viewModelScope.launch { repository.saveVisit(form.toVisit()); onDone() }
    }

    fun delete(onDone: () -> Unit) {
        val form = _form.value ?: return
        viewModelScope.launch { repository.deleteVisit(form.toVisit()); onDone() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { VisitViewModel((this[APPLICATION_KEY] as WorkLogApp).repository) }
        }
    }
}

@Composable
fun VisitScreen(
    id: Long,
    amountMinor: Long,
    received: Boolean,
    onDone: () -> Unit,
    viewModel: VisitViewModel = viewModel(factory = VisitViewModel.Factory),
) {
    LaunchedEffect(Unit) { viewModel.open(id, amountMinor, received) }
    val current by viewModel.form.collectAsStateWithLifecycle()
    val form = current ?: return
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var askDelete by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onDone) { Icon(Icons.Filled.Close, contentDescription = "Close without saving") }
            Heading(if (id == 0L) "नया भक्त" else "भक्त का विवरण", "Devotee", Modifier.weight(1f))
            if (id != 0L) IconButton({ askDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                form.name, { v -> viewModel.edit { it.copy(name = v.take(60)) } },
                Modifier.fillMaxWidth().testTag("visit-name"), label = { Text("नाम / Name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            OutlinedTextField(
                form.seva, { v -> viewModel.edit { it.copy(seva = v.take(60)) } },
                Modifier.fillMaxWidth().testTag("visit-seva"), label = { Text("सेवा / Seva") }, singleLine = true,
            )
            OutlinedTextField(
                form.amount, { v -> viewModel.edit { it.copy(amount = v.take(12)) } },
                Modifier.fillMaxWidth().testTag("visit-amount"), label = { Text("राशि / Amount") },
                prefix = { Text("₹") }, singleLine = true, isError = form.amountMinor == null,
                supportingText = { Text(if (form.amountMinor == null) "रकम ऐसे लिखें: 501" else "पेमेंट नहीं है तो खाली छोड़ें") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(form.received, { viewModel.edit { it.copy(received = true) } }, { Text("पेमेंट मिला") })
                FilterChip(!form.received, { viewModel.edit { it.copy(received = false) } }, { Text("बाकी है") })
            }
            OutlinedButton({ pickDate = true }) {
                Icon(Icons.Filled.DateRange, contentDescription = null, Modifier.padding(end = 8.dp))
                Text(form.date.format(Dates.FULL_HI))
            }
        }
        MainButton(
            "सेव करें / Save", { viewModel.save(onDone) },
            Modifier.fillMaxWidth().padding(16.dp).testTag("save-visit"), enabled = form.valid,
        )
    }
    if (pickDate) PickDate(form.date, { date -> viewModel.edit { it.copy(date = date) } }) { pickDate = false }
    if (askDelete) ConfirmDialog(
        "${form.name} को हटाएं?", "यह विवरण ऐप और महीने के नोट दोनों से हट जाएगा।", "हटाएं / Delete",
        onConfirm = { viewModel.delete(onDone) }, onDismiss = { askDelete = false },
    )
}
