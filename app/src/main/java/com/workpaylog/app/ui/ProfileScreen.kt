package com.workpaylog.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.workpaylog.app.data.Profile
import com.workpaylog.app.data.Settings
import com.workpaylog.app.data.WorkRepository
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileForm(
    val id: Long = 0,
    val name: String = "",
    val rate: String = "",
    val currency: String = "INR",
    val hours: String = "8",
    val overtime: String = "100",
    /** Changing the currency would relabel money that is already logged. */
    val currencyLocked: Boolean = false,
    val saving: Boolean = false,
) {
    val rateMinor get() = Money.parse(rate, currency)
    val minutes get() = Hours.parse(hours)?.takeIf { it > 0 }
    val overtimePercent get() = overtime.toIntOrNull()?.takeIf { it in 0..1000 }
    val valid get() = name.isNotBlank() && rateMinor != null && minutes != null && overtimePercent != null && !saving
}

class ProfileViewModel(private val repository: WorkRepository, private val settings: Settings) : ViewModel() {
    private val _form = MutableStateFlow<ProfileForm?>(null)
    val form = _form.asStateFlow()

    fun open(id: Long) {
        if (_form.value != null) return
        viewModelScope.launch {
            val saved = if (id == 0L) null else repository.profile(id)
            _form.value = if (saved == null) ProfileForm() else ProfileForm(
                id = saved.id,
                name = saved.name,
                rate = Money.toInput(saved.dayRateMinor, saved.currency),
                currency = saved.currency,
                hours = Hours.toInput(saved.standardMinutes),
                overtime = saved.overtimePercent.toString(),
                currencyLocked = repository.hasEntries(id),
            )
        }
    }

    fun edit(change: (ProfileForm) -> ProfileForm) = _form.update { it?.let(change) }

    fun save(onDone: () -> Unit) {
        val form = _form.value?.takeIf { it.valid } ?: return
        edit { it.copy(saving = true) }
        viewModelScope.launch {
            val id = repository.saveProfile(
                Profile(form.id, form.name.trim(), form.currency, form.rateMinor!!, form.minutes!!, form.overtimePercent!!),
            )
            if (form.id == 0L) settings.selectProfile(id)
            onDone()
        }
    }

    /** The first-run screen can come back later, if the last job is deleted. */
    fun reset() { _form.value = ProfileForm() }

    fun delete(onDone: () -> Unit) {
        val id = _form.value?.id ?: return
        viewModelScope.launch {
            repository.deleteProfile(id)
            onDone()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as WorkLogApp
                ProfileViewModel(app.repository, app.settings)
            }
        }
    }
}

@Composable
fun ProfileScreen(
    profileId: Long,
    firstRun: Boolean,
    onDone: () -> Unit,
    viewModel: ProfileViewModel = viewModel(key = "profile-$profileId-$firstRun", factory = ProfileViewModel.Factory),
) {
    LaunchedEffect(profileId) { viewModel.open(profileId) }
    val current by viewModel.form.collectAsStateWithLifecycle()
    val form = current ?: return
    var askDelete by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().then(if (firstRun) Modifier.safeDrawingPadding() else Modifier.imePadding())) {
        if (!firstRun) TopAppBar(
            title = { Text(if (profileId == 0L) "Add a job" else "Edit job") },
            navigationIcon = {
                IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            },
            actions = {
                if (profileId != 0L) {
                    IconButton(onClick = { askDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete job") }
                }
            },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (firstRun) {
                Text("Set up your job", style = MaterialTheme.typography.headlineSmall)
                Text("These are the defaults for each day. You can change any single day later.")
            }
            Field("Job or client name", form.name, form.name.isBlank() && form.name.isNotEmpty(), capitalize = true) { v ->
                viewModel.edit { it.copy(name = v.take(60)) }
            }
            CurrencyField(form) { code -> viewModel.edit { it.copy(currency = code) } }
            Field(
                "Payment per full day", form.rate, form.rate.isNotEmpty() && form.rateMinor == null,
                keyboard = KeyboardType.Decimal, prefix = Money.symbol(form.currency),
                help = if (profileId != 0L) "Applies to days you log from now on" else null,
            ) { v -> viewModel.edit { it.copy(rate = v.take(14)) } }
            Field(
                "Standard hours per day", form.hours, form.hours.isNotEmpty() && form.minutes == null,
                help = "For example 8, 8.5 or 8:30",
            ) { v -> viewModel.edit { it.copy(hours = v.take(5)) } }
            Field(
                "Overtime rate", form.overtime, form.overtimePercent == null,
                keyboard = KeyboardType.Number, suffix = "%",
                help = "100% pays extra hours at your normal hourly rate, 200% pays double",
            ) { v -> viewModel.edit { it.copy(overtime = v.filter(Char::isDigit).take(4)) } }
        }
        Button(
            onClick = { viewModel.save { if (firstRun) viewModel.reset() else onDone() } },
            enabled = form.valid,
            modifier = Modifier.fillMaxWidth().padding(ScreenPadding).heightIn(min = 56.dp),
        ) { Text(if (firstRun) "Start logging" else "Save job") }
    }

    if (askDelete) ConfirmDialog(
        title = "Delete ${form.name}?",
        text = "Every day logged for this job will be deleted from the app and from your monthly notes. This cannot be undone.",
        action = "Delete job",
        onConfirm = { viewModel.delete(onDone) },
        onDismiss = { askDelete = false },
    )
}

@Composable
private fun Field(
    label: String,
    value: String,
    isError: Boolean,
    keyboard: KeyboardType = KeyboardType.Text,
    prefix: String? = null,
    suffix: String? = null,
    help: String? = null,
    capitalize: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        supportingText = help?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CurrencyField(form: ProfileForm, onPick: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, onExpandedChange = { open = it && !form.currencyLocked }) {
        OutlinedTextField(
            value = form.currency,
            onValueChange = {},
            readOnly = true,
            enabled = !form.currencyLocked,
            label = { Text("Currency") },
            supportingText = if (form.currencyLocked) {
                { Text("Fixed once days are logged. Add another job for a different currency.") }
            } else null,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = !form.currencyLocked),
        )
        ExposedDropdownMenu(open, onDismissRequest = { open = false }) {
            Money.currencies.forEach { code ->
                DropdownMenuItem(
                    text = { Text("$code  ${Money.symbol(code).trim().takeIf { it != code }.orEmpty()}") },
                    onClick = { open = false; onPick(code) },
                )
            }
        }
    }
}
