package net.no_12.stempler

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import org.robolectric.Robolectric
import java.io.File
import java.io.FileNotFoundException

/** Stands for a folder the user has chosen: everything in [directory] is accessible with [uri]. */
class TestFolder(val directory: File) {
    val uri: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "primary:${directory.name}")
    val names get() = directory.list()!!.sorted()

    init {
        directory.deleteRecursively()
        directory.mkdirs()
        FolderProvider.root = directory.parentFile!!
        FolderProvider.isFull = false
        FolderProvider.isBroken = false
        FolderProvider.isUnreadable = false
        FolderProvider.maxBytes = Int.MAX_VALUE
        FolderProvider.isLoading = false
        Robolectric.buildContentProvider(FolderProvider::class.java).create(
            ProviderInfo().apply { authority = AUTHORITY }
        )
    }

    private companion object {
        const val AUTHORITY = "net.no_12.stempler.testfolder"
    }
}

/** Answers like a DocumentsProvider, which Robolectric cannot query. */
class FolderProvider : ContentProvider() {
    override fun onCreate() = true

    private fun file(document: Uri) = file(DocumentsContract.getDocumentId(document))
    private fun file(id: String) = File(root, id.removePrefix("primary:"))

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, arguments: Array<out String>?, order: String?): Cursor {
        val id = DocumentsContract.getDocumentId(uri)
        val names = file(uri).list() ?: throw FileNotFoundException("$uri")
        return MatrixCursor(projection).apply {
            if (isLoading) extras = Bundle().apply { putBoolean(DocumentsContract.EXTRA_LOADING, true) }
            else names.forEach { addRow(arrayOf("$id/$it")) }
        }
    }

    override fun call(method: String, argument: String?, extras: Bundle?): Bundle? {
        val uri = extras!!.getParcelable("uri", Uri::class.java)!!
        when (method) {
            "android:createDocument" -> {
                val name = extras.getString(Document.COLUMN_DISPLAY_NAME)!!
                // Like Android, chooses another name instead of overwriting
                val new = generateSequence(0) { it + 1 }.map { File(file(uri), if (it == 0) name else "$name ($it)") }.first { !it.exists() }
                new.createNewFile()
                val id = "${DocumentsContract.getDocumentId(uri)}/${new.name}"
                return Bundle().apply { putParcelable("uri", DocumentsContract.buildDocumentUriUsingTree(uri, id)) }
            }
            "android:deleteDocument" -> if (!file(uri).delete()) throw FileNotFoundException("$uri")
            else -> throw UnsupportedOperationException(method)
        }
        return null
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (isFull && "w" in mode) throw FileNotFoundException("No space left on device")
        if (isUnreadable && "w" !in mode) throw FileNotFoundException("$uri")
        if (isBroken) throw IllegalStateException("Not one of the documented exceptions")
        // As if the storage was full before the end
        if (mode == "r" && file(uri).length() > maxBytes) file(uri).writeText(file(uri).readText().take(maxBytes))
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.parseMode(mode))
    }

    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, arguments: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, arguments: Array<out String>?) = 0

    companion object {
        lateinit var root: File
        var isFull = false
        var isBroken = false
        var isUnreadable = false
        var maxBytes = Int.MAX_VALUE

        /** Whether files can be missing in the list. */
        var isLoading = false
    }
}
