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
    val userName: String,
    val upiId: String,
    /** Index into the QR colours on the profile screen. */
    val qrStyle: Int,
    /** Null until the user has been asked. Only turned on after the phone's own check has worked once. */
    val appLock: Boolean?,
)

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    fun setNotesLocation(uri: Uri?) = save { putString("location", uri?.toString()) }
    fun setFolderName(name: String) = save { putString("folder", name) }
    fun selectProfile(id: Long) = save { putLong("profile", id) }
    fun setConfirmations(on: Boolean) = save { putBoolean("confirmations", on) }

    fun setUserName(name: String) = save { putString("name", name) }
    fun setUpiId(id: String) = save { putString("upi", id) }
    fun setQrStyle(index: Int) = save { putInt("qr", index) }
    fun setAppLock(on: Boolean) = save { putBoolean("lock", on) }

    private fun save(change: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit(action = change)
        _state.value = read()
    }

    private fun read() = SettingsState(
        notesLocation = prefs.getString("location", null)?.toUri(),
        folderName = prefs.getString("folder", null) ?: DEFAULT_FOLDER,
        selectedProfileId = prefs.getLong("profile", 0),
        confirmations = prefs.getBoolean("confirmations", true),
        userName = prefs.getString("name", null).orEmpty(),
        upiId = prefs.getString("upi", null).orEmpty(),
        qrStyle = prefs.getInt("qr", 0),
        appLock = if ("lock" in prefs) prefs.getBoolean("lock", false) else null,
    )

    companion object {
        const val DEFAULT_FOLDER = "Work & Payment Log"
    }
}
