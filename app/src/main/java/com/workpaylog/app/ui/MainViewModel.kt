package com.workpaylog.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.workpaylog.app.WorkLogApp
import com.workpaylog.app.data.NotesResult
import com.workpaylog.app.data.Profile
import com.workpaylog.app.data.Settings
import com.workpaylog.app.data.WorkEntry
import com.workpaylog.app.data.WorkRepository
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Period
import com.workpaylog.app.domain.Totals
import com.workpaylog.app.domain.WorkRules
import com.workpaylog.app.domain.WorkStatus
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
    val profile: Profile,
    val today: LocalDate,
    val todayEntry: WorkEntry?,
    val week: Totals,
    val month: Totals,
)

data class RecordsState(val period: Period, val entries: List<WorkEntry>) {
    val totals = entries.totals()
}

data class NotesStatus(val result: NotesResult, val waiting: Int, val folderName: String)

/** A short message at the bottom of the screen, with an optional Undo for [undo]. */
data class Message(val text: String, val undo: WorkEntry? = null)

fun List<WorkEntry>.totals(): Totals =
    fold(Totals()) { sum, e -> sum + Totals(e.status.halfDays, e.workedMinutes, e.payMinor) }

fun Profile.newEntry(date: LocalDate, status: WorkStatus): WorkEntry {
    val minutes = WorkRules.defaultMinutes(status, standardMinutes)
    return WorkEntry(
        profileId = id,
        date = date,
        status = status,
        workedMinutes = minutes,
        payMinor = WorkRules.defaultPay(status, dayRateMinor, standardMinutes, minutes, overtimePercent),
    )
}

class MainViewModel(private val repository: WorkRepository, private val settings: Settings) : ViewModel() {
    private val today = MutableStateFlow(LocalDate.now())
    private val messages = Channel<Message>(Channel.BUFFERED)
    private val period = MutableStateFlow(Period.month(YearMonth.now()))

    val messageFlow = messages.receiveAsFlow()
    val settingsState = settings.state

    /** Null until the database has answered, so the setup screen does not flash on start. */
    val profiles: StateFlow<List<Profile>?> =
        repository.profiles.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val profile: StateFlow<Profile?> = combine(profiles, settings.state) { list, s ->
        list?.firstOrNull { it.id == s.selectedProfileId } ?: list?.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val home: StateFlow<HomeState?> = combine(profile, today, ::Pair).flatMapLatest { (profile, day) ->
        if (profile == null) return@flatMapLatest flowOf(null)
        val week = Period.week(day)
        val month = Period.month(YearMonth.from(day))
        repository.entries(profile.id, minOf(week.from, month.from), maxOf(week.to, month.to)).map { entries ->
            HomeState(
                profile = profile,
                today = day,
                todayEntry = entries.firstOrNull { it.date == day },
                week = entries.filter { it.date in week.from..week.to }.totals(),
                month = entries.filter { it.date in month.from..month.to }.totals(),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val records: StateFlow<RecordsState> = combine(profile, period, ::Pair).flatMapLatest { (profile, p) ->
        if (profile == null) flowOf(RecordsState(p, emptyList()))
        else repository.entries(profile.id, p.from, p.to).map { RecordsState(p, it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordsState(period.value, emptyList()))

    val notes: StateFlow<NotesStatus> =
        combine(repository.notesResult, repository.notesWaiting, settings.state) { result, waiting, s ->
            NotesStatus(result, waiting, s.folderName)
        }.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            NotesStatus(repository.notesResult.value, 0, settings.state.value.folderName),
        )

    fun refresh() {
        today.value = LocalDate.now()
        viewModelScope.launch { repository.syncNotes() }
    }

    fun show(message: String) { messages.trySend(Message(message)) }
    fun setPeriod(value: Period) { period.value = value }
    fun selectProfile(id: Long) = settings.selectProfile(id)
    fun setConfirmations(on: Boolean) = settings.setConfirmations(on)

    fun quickLog(status: WorkStatus) {
        val state = home.value ?: return
        if (state.todayEntry != null) return
        viewModelScope.launch {
            val saved = repository.save(state.profile.newEntry(state.today, status))
            messages.send(Message(savedMessage(saved), undo = saved))
        }
    }

    fun delete(entry: WorkEntry) {
        viewModelScope.launch {
            repository.delete(entry)
            messages.send(Message("${entry.date.format(Dates.WEEKDAY_DAY)} removed"))
        }
    }

    fun onSaved(entry: WorkEntry) { messages.trySend(Message(savedMessage(entry))) }

    fun connectNotes(location: Uri) = notesAction { repository.connectNotes(location) }
    fun renameNotesFolder(name: String) = notesAction { repository.renameNotesFolder(name) }
    fun rewriteNotes() = notesAction { repository.rewriteAllNotes() }

    suspend fun noteAsText(month: YearMonth) = repository.noteAsText(month)
    suspend fun noteUri(month: YearMonth) = repository.noteUri(month)

    private fun notesAction(action: suspend () -> NotesResult) {
        viewModelScope.launch {
            val text = when (val result = action()) {
                is NotesResult.UpToDate -> "Notes folder is up to date"
                NotesResult.NotConnected -> "Saved. Choose a location to start writing notes."
                is NotesResult.Failed -> result.reason
            }
            messages.send(Message(text))
        }
    }

    private fun savedMessage(entry: WorkEntry): String {
        val note = when (repository.notesResult.value) {
            is NotesResult.UpToDate -> ", note updated"
            NotesResult.NotConnected -> ""
            is NotesResult.Failed -> ", note not updated yet"
        }
        return "${entry.date.format(Dates.WEEKDAY_DAY)} saved$note"
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as WorkLogApp
                MainViewModel(app.repository, app.settings)
            }
        }
    }
}
