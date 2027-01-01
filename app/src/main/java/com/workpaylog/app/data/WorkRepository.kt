package com.workpaylog.app.data

import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.workpaylog.app.domain.Dates
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.Money
import com.workpaylog.app.domain.MonthlyNote
import com.workpaylog.app.domain.NoteJob
import com.workpaylog.app.domain.NoteRow
import com.workpaylog.app.domain.NoteVisit
import com.workpaylog.app.notes.Confirmations
import com.workpaylog.app.notes.NotesFolder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface NotesResult {
    /** [path] is the last note written, or null when every note was already up to date. */
    data class UpToDate(val path: String?) : NotesResult
    data object NotConnected : NotesResult
    data class Failed(val reason: String) : NotesResult
}

class DateTakenException : Exception()

/**
 * The single door to saved data. A change is committed to Room together with a "this month's note is
 * out of date" mark, then the note is written. If writing fails, the mark stays and is retried later.
 */
class WorkRepository(
    private val db: WorkDatabase,
    private val settings: Settings,
    private val notes: NotesFolder,
    private val confirmations: Confirmations,
    /** Lives as long as the app, so leaving a screen never cancels a save halfway. */
    private val appScope: CoroutineScope,
) {
    private val dao = db.dao()
    private val syncLock = Mutex()
    private val _notesResult = MutableStateFlow(
        if (settings.state.value.notesLocation == null) NotesResult.NotConnected else NotesResult.UpToDate(null),
    )

    val notesResult: StateFlow<NotesResult> = _notesResult.asStateFlow()
    val notesWaiting: Flow<Int> = dao.dirtyCount()
    val profiles: Flow<List<Profile>> = dao.profiles()
    val visits: Flow<List<Visit>> = dao.visits()

    fun entries(profileId: Long, from: LocalDate, to: LocalDate) = dao.entries(profileId, from, to)
    suspend fun profile(id: Long) = dao.profile(id)
    suspend fun entryOn(profileId: Long, date: LocalDate) = dao.entryOn(profileId, date)
    suspend fun visit(id: Long) = dao.visit(id)
    suspend fun hasEntries(profileId: Long) = dao.entryCount(profileId) > 0

    /** Adds or updates a day. Throws [DateTakenException] if an edit moves it onto a day that is already logged. */
    suspend fun save(entry: WorkEntry): WorkEntry = inApp {
        val saved = db.withTransaction {
            val sameDay = dao.entryOn(entry.profileId, entry.date)
            val previous = if (entry.id != 0L) dao.entry(entry.id) else null
            val result = when {
                previous != null && sameDay != null && sameDay.id != previous.id -> throw DateTakenException()
                previous != null -> entry.also { dao.updateEntry(it) }
                sameDay != null -> entry.copy(id = sameDay.id).also { dao.updateEntry(it) }
                else -> entry.copy(id = 0).let { it.copy(id = dao.insertEntry(it)) }
            }
            markOutOfDate(listOfNotNull(entry.date, previous?.date))
            result
        }
        val currency = dao.profile(saved.profileId)?.currency ?: "INR"
        confirm(
            "काम दर्ज हुआ / Work saved",
            "${saved.date.format(Dates.WEEKDAY_DAY)}: ${saved.status.label}, ${Hours.format(saved.workedMinutes)}, " +
                Money.format(saved.payMinor, currency) + ".",
            syncNotes(),
        )
        saved
    }

    suspend fun delete(entry: WorkEntry) = inApp {
        db.withTransaction {
            dao.deleteEntry(entry.id)
            markOutOfDate(listOf(entry.date))
        }
        confirm("दिन हटाया गया / Day deleted", "${entry.date.format(Dates.WEEKDAY_DAY)} was removed.", syncNotes())
    }

    suspend fun saveVisit(visit: Visit) = inApp {
        db.withTransaction {
            val previous = if (visit.id != 0L) dao.visit(visit.id) else null
            if (previous == null) dao.insertVisit(visit.copy(id = 0)) else dao.updateVisit(visit)
            markOutOfDate(listOfNotNull(visit.date, previous?.date))
        }
        val amount = if (visit.amountMinor > 0) ", ${Money.format(visit.amountMinor, "INR")}" else ""
        confirm(
            if (visit.received && visit.amountMinor > 0) "पेमेंट दर्ज हुआ / Payment saved" else "भक्त दर्ज हुआ / Visit saved",
            "${visit.name}$amount.",
            syncNotes(),
        )
    }

    suspend fun deleteVisit(visit: Visit) = inApp {
        db.withTransaction {
            dao.deleteVisit(visit.id)
            markOutOfDate(listOf(visit.date))
        }
        confirm("हटाया गया / Deleted", "${visit.name}.", syncNotes())
    }

    suspend fun saveProfile(profile: Profile): Long = inApp {
        val id = db.withTransaction {
            if (profile.id == 0L) dao.insertProfile(profile)
            else {
                dao.updateProfile(profile)
                markOutOfDate(dao.datesOf(profile.id))
                profile.id
            }
        }
        syncNotes()
        id
    }

    suspend fun deleteProfile(id: Long) = inApp {
        db.withTransaction {
            val dates = dao.datesOf(id)
            dao.deleteProfile(id)
            markOutOfDate(dates)
        }
        syncNotes()
    }

    suspend fun connectNotes(location: Uri): NotesResult = inApp {
        runCatching { notes.connect(location) }.exceptionOrNull()?.let {
            return@inApp failed(it)
        }
        rewriteAllNotes()
    }

    suspend fun renameNotesFolder(name: String): NotesResult = inApp {
        syncLock.withLock {
            runCatching { notes.rename(name) }.onFailure { settings.setFolderName(name) }
        }
        rewriteAllNotes()
    }

    suspend fun rewriteAllNotes(): NotesResult = inApp {
        db.withTransaction { markOutOfDate(dao.allDates()) }
        syncNotes()
    }

    /** Writes every note that is out of date. */
    suspend fun syncNotes(): NotesResult = inApp {
        syncLock.withLock {
            val result = when {
                !notes.isConnected() -> NotesResult.NotConnected
                else -> try {
                    NotesResult.UpToDate(dao.dirtyMonths().map { writeNote(it) }.lastOrNull())
                } catch (e: Exception) {
                    failed(e)
                }
            }
            result.also { _notesResult.value = it }
        }
    }

    suspend fun noteAsText(month: YearMonth): String = MonthlyNote.plainText(month, jobsFor(month), visitsFor(month))
    suspend fun noteUri(month: YearMonth): Uri? = withContext(Dispatchers.IO) {
        runCatching { notes.find(month) }.getOrNull()
    }

    private suspend fun writeNote(sync: MonthSync): String {
        val month = YearMonth.parse(sync.month)
        val path = notes.write(month, MonthlyNote.markdown(month, jobsFor(month), visitsFor(month), LocalDateTime.now()))
        dao.markWritten(sync.month, sync.revision)
        return path
    }

    private suspend fun visitsFor(month: YearMonth): List<NoteVisit> =
        dao.visitsBetween(month.atDay(1), month.atEndOfMonth())
            .map { NoteVisit(it.date, it.name, it.seva, it.amountMinor, it.received) }

    private suspend fun jobsFor(month: YearMonth): List<NoteJob> {
        val byProfile = dao.allEntries(month.atDay(1), month.atEndOfMonth()).groupBy { it.profileId }
        return dao.profilesNow().map { profile ->
            NoteJob(
                profile.name,
                profile.currency,
                byProfile[profile.id].orEmpty().map { NoteRow(it.date, it.status, it.workedMinutes, it.payMinor, it.note) },
            )
        }
    }

    private suspend fun markOutOfDate(dates: List<LocalDate>) {
        dates.map { YearMonth.from(it).toString() }.distinct().forEach {
            dao.addMonth(MonthSync(it, dirty = true, revision = 0))
            dao.touchMonth(it)
        }
    }

    private fun confirm(title: String, what: String, result: NotesResult) {
        if (!settings.state.value.confirmations) return
        val note = when (result) {
            is NotesResult.UpToDate -> result.path?.let { " Note updated: $it." }.orEmpty()
            NotesResult.NotConnected -> " Choose a notes folder in Profile to get the monthly note too."
            is NotesResult.Failed -> " The note was not updated yet; the app will try again."
        }
        confirmations.show(title, what + note)
    }

    private fun failed(e: Throwable): NotesResult.Failed {
        Log.w("WorkPayLog", "Updating the notes folder failed", e)
        return NotesResult.Failed(e.message ?: "The notes folder could not be updated")
    }

    private suspend fun <T> inApp(block: suspend () -> T): T = appScope.async(Dispatchers.IO) { block() }.await()
}
