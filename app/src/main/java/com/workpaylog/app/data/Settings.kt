package com.workpaylog.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsState(
    /** The place the user picked, inside which the notes folder is created. */
    val notesLocation: Uri?,
    val folderName: String,
    val selectedProfileId: Long,
    val confirmations: Boolean,
)

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    fun setNotesLocation(uri: Uri?) = save { putString("location", uri?.toString()) }
    fun setFolderName(name: String) = save { putString("folder", name) }
    fun selectProfile(id: Long) = save { putLong("profile", id) }
    fun setConfirmations(on: Boolean) = save { putBoolean("confirmations", on) }

    private fun save(change: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit(action = change)
        _state.value = read()
    }

    private fun read() = SettingsState(
        notesLocation = prefs.getString("location", null)?.toUri(),
        folderName = prefs.getString("folder", null) ?: DEFAULT_FOLDER,
        selectedProfileId = prefs.getLong("profile", 0),
        confirmations = prefs.getBoolean("confirmations", true),
    )

    companion object {
        const val DEFAULT_FOLDER = "Work & Payment Log"
    }
}
