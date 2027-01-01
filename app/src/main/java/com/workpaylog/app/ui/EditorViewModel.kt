package com.workpaylog.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.workpaylog.app.WorkLogApp
import com.workpaylog.app.data.DateTakenException
import com.workpaylog.app.data.Profile
import com.workpaylog.app.data.WorkEntry
import com.workpaylog.app.data.WorkRepository
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.WorkRules
import com.workpaylog.app.domain.WorkStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorState(
    val profile: Profile,
    /** The saved entry being edited, or null for a new one. */
    val original: WorkEntry?,
    val date: LocalDate,
    val status: WorkStatus = WorkStatus.FULL_DAY,
    val useTimes: Boolean = false,
    val start: Int = 9 * 60,
    val end: Int = 18 * 60,
    val breakText: String = "0",
    val hoursText: String = "",
    val payText: String = "",
    val payOverridden: Boolean = false,
    val note: String = "",
    val dateError: String? = null,
    val saving: Boolean = false,
) {
    /** Null while the typed hours do not make sense. */
    val minutes: Int?
        get() = when {
            status == WorkStatus.OFF -> 0
            useTimes -> breakText.ifBlank { "0" }.toIntOrNull()?.let { WorkRules.minutesBetween(start, end, it) }
            else -> Hours.parse(hoursText)
        }?.takeIf { status == WorkStatus.OFF || it in 1..WorkRules.DAY_MINUTES }

    val pay: Long? get() = Money.parse(payText, profile.currency)

    val defaultPay: Long
        get() = WorkRules.defaultPay(
            status, profile.dayRateMinor, profile.standardMinutes, minutes ?: 0, profile.overtimePercent,
        )

    val canSave: Boolean get() = minutes != null && pay != null && dateError == null && !saving

    /** Keeps the payment on the default until the user types their own. */
    fun withDefaultPay() = if (payOverridden) this else copy(payText = Money.toInput(defaultPay, profile.currency))

    companion object {
        fun new(profile: Profile, date: LocalDate, status: WorkStatus) = EditorState(
            profile, original = null, date = date, status = status,
            hoursText = Hours.toInput(WorkRules.defaultMinutes(status, profile.standardMinutes)),
        ).withDefaultPay()

        fun of(profile: Profile, entry: WorkEntry) = EditorState(
            profile, original = entry, date = entry.date, status = entry.status,
            useTimes = entry.startMinute != null && entry.endMinute != null,
            start = entry.startMinute ?: (9 * 60), end = entry.endMinute ?: (18 * 60),
            breakText = entry.breakMinutes.toString(),
            hoursText = Hours.toInput(entry.workedMinutes),
            payText = Money.toInput(entry.payMinor, profile.currency),
            payOverridden = entry.payOverridden, note = entry.note,
        )
    }
}

class EditorViewModel(private val repository: WorkRepository) : ViewModel() {
    private val _state = MutableStateFlow<EditorState?>(null)
    val state: StateFlow<EditorState?> = _state.asStateFlow()

    /** Opens the entry saved for [date], or a new one. Does nothing after a screen rotation. */
    fun open(profileId: Long, date: LocalDate, status: WorkStatus) {
        if (_state.value != null) return
        viewModelScope.launch { load(profileId, date, status) }
    }

    private suspend fun load(profileId: Long, date: LocalDate, status: WorkStatus) {
        val profile = repository.profile(profileId) ?: return
        _state.value = repository.entryOn(profileId, date)?.let { EditorState.of(profile, it) }
            ?: EditorState.new(profile, date, status)
    }

    fun setDate(date: LocalDate) {
        val current = _state.value ?: return
        viewModelScope.launch {
            val saved = repository.entryOn(current.profile.id, date)
            when {
                saved == null -> change { it.copy(date = date, dateError = null) }
                saved.id == current.original?.id -> change { it.copy(date = date, dateError = null) }
                // A new log on a day that already has one: show the saved one instead of a duplicate.
                current.original == null -> _state.value = EditorState.of(current.profile, saved)
                else -> change {
                    it.copy(date = date, dateError = "${date.format(Dates.DAY_MONTH)} is already logged. Pick another day.")
                }
            }
        }
    }

    fun setStatus(status: WorkStatus) = change {
        it.copy(
            status = status,
            hoursText = Hours.toInput(WorkRules.defaultMinutes(status, it.profile.standardMinutes)),
        ).withDefaultPay()
    }

    fun setUseTimes(on: Boolean) = change {
        // Carry the worked-out hours over, so switching never loses a value.
        it.copy(useTimes = on, hoursText = it.minutes?.let(Hours::toInput) ?: it.hoursText).withDefaultPay()
    }

    fun setStart(minute: Int) = change { it.copy(start = minute).withDefaultPay() }
    fun setEnd(minute: Int) = change { it.copy(end = minute).withDefaultPay() }
    fun setBreak(text: String) = change { it.copy(breakText = text.filter(Char::isDigit).take(3)).withDefaultPay() }
    fun setHours(text: String) = change { it.copy(hoursText = text.take(5)).withDefaultPay() }

    fun stepHours(by: Int) = change {
        val next = ((Hours.parse(it.hoursText) ?: 0) + by).coerceIn(0, WorkRules.DAY_MINUTES)
        it.copy(hoursText = Hours.toInput(next)).withDefaultPay()
    }

    fun setPay(text: String) = change { it.copy(payText = text.take(14), payOverridden = true) }
    fun resetPay() = change { it.copy(payOverridden = false).withDefaultPay() }
    fun setNote(text: String) = change { it.copy(note = text.take(200)) }

    fun save(onSaved: (WorkEntry) -> Unit) {
        val s = _state.value ?: return
        val minutes = s.minutes ?: return
        val pay = s.pay ?: return
        if (!s.canSave) return
        change { it.copy(saving = true) }
        val times = s.useTimes && s.status != WorkStatus.OFF
        val entry = WorkEntry(
            id = s.original?.id ?: 0,
            profileId = s.profile.id,
            date = s.date,
            status = s.status,
            startMinute = s.start.takeIf { times },
            endMinute = s.end.takeIf { times },
            breakMinutes = if (times) s.breakText.toIntOrNull() ?: 0 else 0,
            workedMinutes = minutes,
            payMinor = pay,
            payOverridden = s.payOverridden && pay != s.defaultPay,
            note = s.note.trim(),
        )
        viewModelScope.launch {
            try {
                onSaved(repository.save(entry))
            } catch (_: DateTakenException) {
                change { it.copy(saving = false, dateError = "This day is already logged. Pick another day.") }
            }
        }
    }

    private fun change(edit: (EditorState) -> EditorState) = _state.update { it?.let(edit) }

    companion object {
        val Factory = viewModelFactory {
            initializer { EditorViewModel((this[APPLICATION_KEY] as WorkLogApp).repository) }
        }
    }
}
