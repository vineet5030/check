package com.workpaylog.app.notes

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.workpaylog.app.data.Settings
import com.workpaylog.app.domain.MonthlyNote
import java.io.IOException
import java.time.YearMonth

/**
 * Reads and writes the monthly notes through Android's Storage Access Framework. The user picks
 * a location once; the app then has lasting access to that location only, with no storage permission.
 *
 * Every function here does disk work: call it off the main thread.
 */
class NotesFolder(private val context: Context, private val settings: Settings) {
    private val resolver get() = context.contentResolver

    fun connect(location: Uri) {
        resolver.takePersistableUriPermission(location, READ_WRITE)
        val previous = settings.state.value.notesLocation
        settings.setNotesLocation(location)
        if (previous != null && previous != location) {
            runCatching { resolver.releasePersistableUriPermission(previous, READ_WRITE) }
        }
    }

    /** False when nothing was picked yet, or access was lost (reinstall, folder removed). */
    fun isConnected(): Boolean {
        val location = settings.state.value.notesLocation ?: return false
        return resolver.persistedUriPermissions.any { it.uri == location && it.isWritePermission }
    }

    /** Creates or updates one monthly note and returns where it is, for the confirmation message. */
    fun write(month: YearMonth, block: String): String {
        val folder = folder(create = true) ?: throw IOException("The notes folder could not be created")
        val name = MonthlyNote.fileName(month)
        val existing = folder.findFile(name)
        val previousText = existing?.let { read(it.uri) }
        val file = existing ?: create(folder, name)
        val bytes = MonthlyNote.merge(previousText, block).toByteArray()
        // "wt" truncates first; plain "w" can leave the tail of a longer old note behind.
        val stream = resolver.openOutputStream(file.uri, "wt") ?: throw IOException("The note could not be opened")
        stream.use { it.write(bytes) }
        return "${folder.name ?: settings.state.value.folderName} / ${name.removeSuffix(".md")}"
    }

    fun find(month: YearMonth): Uri? =
        if (!isConnected()) null else folder(create = false)?.findFile(MonthlyNote.fileName(month))?.uri

    /** Renames the folder on the phone. If that is not possible a new one is created on the next write. */
    fun rename(newName: String) {
        if (isConnected()) {
            val parent = DocumentFile.fromTreeUri(context, settings.state.value.notesLocation!!)
            val current = folder(create = false)
            val isPickedFolder = parent?.name == settings.state.value.folderName
            if (!isPickedFolder && parent?.findFile(newName) == null) runCatching { current?.renameTo(newName) }
        }
        settings.setFolderName(newName)
    }

    private fun create(folder: DocumentFile, name: String): DocumentFile {
        val file = folder.createFile("text/markdown", name) ?: throw IOException("The note could not be created")
        // Some phones add their own extension to types they do not know.
        if (file.name != name) file.renameTo(name)
        return file
    }

    private fun read(uri: Uri): String {
        val stream = resolver.openInputStream(uri) ?: throw IOException("The existing note could not be read")
        return stream.use { it.readBytes().decodeToString() }
    }

    private fun folder(create: Boolean): DocumentFile? {
        val (location, folderName) = settings.state.value
        val parent = location?.let { DocumentFile.fromTreeUri(context, it) }
        if (parent == null || !parent.isDirectory) throw IOException("The notes location is no longer available")
        // The user may have picked the log folder itself, for example after reinstalling.
        if (parent.name == folderName) return parent
        return parent.findFile(folderName)?.takeIf { it.isDirectory }
            ?: if (create) parent.createDirectory(folderName) else null
    }

    private companion object {
        const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
