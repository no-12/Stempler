package net.no_12.stempler.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException

class FolderContent(private val ids: Set<String>, private val isComplete: Boolean) {

    /** False if in doubt: a file that is only temporarily not available still exists. */
    fun isMissing(document: Uri): Boolean = isComplete && DocumentsContract.getDocumentId(document) !in ids
}

internal fun ContentResolver.deleteDocument(document: Uri): Boolean = try {
    DocumentsContract.deleteDocument(this, document)
} catch (e: Exception) {
    false
}

class BackupFolder(context: Context) {
    private val resolver = context.contentResolver

    @Throws(SecurityException::class)
    fun keepAccess(folder: Uri) = resolver.takePersistableUriPermission(folder, ACCESS)

    fun releaseAccess(folder: Uri) = try {
        resolver.releasePersistableUriPermission(folder, ACCESS)
    } catch (e: SecurityException) {
        // It was withdrawn already
    }

    fun list(folder: Uri): FolderContent? = try {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { cursor ->
            FolderContent(
                ids = buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) },
                isComplete = cursor.extras?.run {
                    getBoolean(DocumentsContract.EXTRA_LOADING) || containsKey(DocumentsContract.EXTRA_ERROR)
                } != true
            )
        }
    } catch (e: Exception) {
        // Depends on the other app that provides the folder
        null
    }

    @Throws(IOException::class)
    fun create(folder: Uri, name: String): Uri = try {
        // A more specific type could change the extension
        DocumentsContract.createDocument(resolver, documentOf(folder), "application/octet-stream", name)
    } catch (e: RuntimeException) {
        throw IOException(e)
    } ?: throw IOException("Cannot create $name")

    fun delete(document: Uri): Boolean = resolver.deleteDocument(document)

    private fun documentOf(folder: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))

    companion object {
        private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        fun nameOf(folder: Uri): String =
            DocumentsContract.getTreeDocumentId(folder).let { id -> id.substringAfter(':').ifEmpty { id } }
    }
}
