package com.workpaylog.app

import android.app.Application
import com.workpaylog.app.data.Settings
import com.workpaylog.app.data.WorkDatabase
import com.workpaylog.app.data.WorkRepository
import com.workpaylog.app.notes.Confirmations
import com.workpaylog.app.notes.NotesFolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class WorkLogApp : Application() {
    val settings by lazy { Settings(this) }
    val repository by lazy {
        WorkRepository(
            db = WorkDatabase.create(this),
            settings = settings,
            notes = NotesFolder(this, settings),
            confirmations = Confirmations(this),
            appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
}
