package com.workpaylog.app.ui

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.workpaylog.app.WorkLogApp
import com.workpaylog.app.data.NotesResult
import com.workpaylog.app.data.Profile
import com.workpaylog.app.data.Settings
import com.workpaylog.app.data.Visit
import com.workpaylog.app.data.WorkEntry
import com.workpaylog.app.data.WorkRepository
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Period
import com.workpaylog.app.domain.Progress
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
    /** The month shown in the calendar, with its days, totals and devotees. */
    val month: YearMonth,
    val entries: List<WorkEntry>,
    val visits: List<Visit>,
) {
    val totals = entries.totals()
}

data class StreakState(val days: Int = 0, val recent: Map<LocalDate, WorkStatus> = emptyMap())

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
    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today
    private val shownMonth = MutableStateFlow(YearMonth.now())
    private val messages = Channel<Message>(Channel.BUFFERED)
    private val period = MutableStateFlow(Period.week(LocalDate.now()))

    private var saving = false
    private var leftAt: Long? = null
    private val _locked = MutableStateFlow(settings.state.value.appLock == true)
    val locked: StateFlow<Boolean> = _locked

    val visits: StateFlow<List<Visit>> =
        repository.visits.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val messageFlow = messages.receiveAsFlow()
    val settingsState = settings.state

    /** Null until the database has answered, so the setup screen does not flash on start. */
    val profiles: StateFlow<List<Profile>?> =
        repository.profiles.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val profile: StateFlow<Profile?> = combine(profiles, settings.state) { list, s ->
        list?.firstOrNull { it.id == s.selectedProfileId } ?: list?.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val home: StateFlow<HomeState?> = combine(profile, today, shownMonth, ::Triple).flatMapLatest { (profile, day, month) ->
        if (profile == null) return@flatMapLatest flowOf(null)
        val shown = Period.month(month)
        combine(
            repository.entries(profile.id, minOf(shown.from, day), maxOf(shown.to, day)),
            visits,
        ) { entries, visits ->
            HomeState(
                profile = profile,
                today = day,
                todayEntry = entries.firstOrNull { it.date == day },
                month = month,
                entries = entries.filter { it.date in shown.from..shown.to },
                visits = visits.filter { it.date in shown.from..shown.to },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val streak: StateFlow<StreakState> = combine(profile, today, ::Pair).flatMapLatest { (profile, day) ->
        if (profile == null) return@flatMapLatest flowOf(StreakState())
        repository.entries(profile.id, LocalDate.of(2000, 1, 1), day).map { entries ->
            val days = entries.associate { it.date to it.status }
            StreakState(Progress.streak(days, day), days.filterKeys { it > day.minusDays(15) })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StreakState())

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
        val now = LocalDate.now()
        if (now != _today.value) {
            _today.value = now
            shownMonth.value = YearMonth.from(now)
        }
        viewModelScope.launch { repository.syncNotes() }
    }

    fun shiftMonth(steps: Long) {
        val next = shownMonth.value.plusMonths(steps)
        if (next <= YearMonth.from(_today.value)) shownMonth.value = next
    }

    fun setUserName(name: String) = settings.setUserName(name)
    fun setUpiId(id: String) = settings.setUpiId(id)
    fun setQrStyle(index: Int) = settings.setQrStyle(index)
    fun setAppLock(on: Boolean) = settings.setAppLock(on)

    fun unlock() { _locked.value = false }

    fun onBackground() { leftAt = SystemClock.elapsedRealtime() }

    /** Locks again after two minutes away; shorter trips, such as to the folder picker, do not. */
    fun onForeground() {
        val away = leftAt?.let { SystemClock.elapsedRealtime() - it } ?: 0
        if (away > RELOCK_AFTER_MS && settings.state.value.appLock == true) _locked.value = true
        refresh()
    }

    fun show(message: String) { messages.trySend(Message(message)) }
    fun setPeriod(value: Period) { period.value = value }
    fun selectProfile(id: Long) = settings.selectProfile(id)
    fun setConfirmations(on: Boolean) = settings.setConfirmations(on)

    fun quickLog(status: WorkStatus) {
        val state = home.value ?: return
        if (state.todayEntry != null || saving) return
        saving = true // a second tap must not save and announce the day twice
        viewModelScope.launch {
            val saved = try {
                repository.save(state.profile.newEntry(state.today, status))
            } finally {
                saving = false
            }
            messages.send(Message(savedMessage(saved), undo = saved))
        }
    }

    fun delete(entry: WorkEntry) {
        viewModelScope.launch {
            repository.delete(entry)
            messages.send(Message("${entry.date.format(Dates.WEEKDAY_DAY)} हटाया गया"))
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
                is NotesResult.UpToDate -> "नोट फ़ोल्डर तैयार है"
                NotesResult.NotConnected -> "सेव हुआ। नोट के लिए जगह चुनें।"
                is NotesResult.Failed -> result.reason
            }
            messages.send(Message(text))
        }
    }

    private fun savedMessage(entry: WorkEntry): String {
        val note = when (repository.notesResult.value) {
            is NotesResult.UpToDate -> ", नोट अपडेट हुआ"
            NotesResult.NotConnected -> ""
            is NotesResult.Failed -> ", नोट अभी अपडेट नहीं हुआ"
        }
        return "${entry.date.format(Dates.WEEKDAY_DAY)} सेव हुआ$note"
    }

    companion object {
        private const val RELOCK_AFTER_MS = 120_000L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as WorkLogApp
                MainViewModel(app.repository, app.settings)
            }
        }
    }
}
