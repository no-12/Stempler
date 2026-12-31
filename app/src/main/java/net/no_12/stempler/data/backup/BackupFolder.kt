package net.no_12.stempler.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException

/** @param isComplete false if there can be more files than the ones in [ids] */
class FolderContent(private val ids: Set<String>, private val isComplete: Boolean) {

    /** False if in doubt: a file that is only temporarily not available still exists. */
    fun isMissing(document: Uri): Boolean = isComplete && DocumentsContract.getDocumentId(document) !in ids
}

/** Returns whether it was deleted. */
internal fun ContentResolver.deleteDocument(document: Uri): Boolean = try {
    DocumentsContract.deleteDocument(this, document)
} catch (e: Exception) {
    false
}

/** A folder the user has chosen and whose access is kept until it is released. */
class BackupFolder(context: Context) {
    private val resolver = context.contentResolver

    @Throws(SecurityException::class)
    fun keepAccess(folder: Uri) = resolver.takePersistableUriPermission(folder, ACCESS)

    fun releaseAccess(folder: Uri) = try {
        resolver.releasePersistableUriPermission(folder, ACCESS)
    } catch (e: SecurityException) {
        // It was withdrawn already
    }

    /** The files in [folder], or null if it is not reachable. */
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
        // The provider of the folder is another app, which reports this in its own way
        null
    }

    /** If the name is taken, the provider of the folder chooses a similar one. */
    @Throws(IOException::class)
    fun create(folder: Uri, name: String): Uri = try {
        // With a more specific type the extension could be changed
        DocumentsContract.createDocument(resolver, documentOf(folder), "application/octet-stream", name)
    } catch (e: RuntimeException) {
        throw IOException(e)
    } ?: throw IOException("Cannot create $name")

    /** Returns whether it was deleted. */
    fun delete(document: Uri): Boolean = resolver.deleteDocument(document)

    private fun documentOf(folder: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))

    companion object {
        private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** For the user, e.g. "Dokumente/Stempler". */
        fun nameOf(folder: Uri): String =
            DocumentsContract.getTreeDocumentId(folder).let { id -> id.substringAfter(':').ifEmpty { id } }
    }
}
