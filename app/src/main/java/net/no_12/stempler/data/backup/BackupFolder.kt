package net.no_12.stempler.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException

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

    fun isReachable(folder: Uri): Boolean = exists(documentOf(folder))

    fun exists(document: Uri): Boolean = try {
        resolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.moveToFirst() } == true
    } catch (e: Exception) {
        // The provider of the folder is another app, which reports this in its own way
        false
    }

    /** If the name is taken, the provider of the folder chooses a similar one. */
    @Throws(IOException::class)
    fun create(folder: Uri, name: String): Uri = try {
        // With a more specific type the extension could be changed
        DocumentsContract.createDocument(resolver, documentOf(folder), "application/octet-stream", name)
    } catch (e: RuntimeException) {
        throw IOException(e)
    } ?: throw IOException("Cannot create $name")

    /** Returns whether it is gone. */
    fun delete(document: Uri): Boolean = try {
        DocumentsContract.deleteDocument(resolver, document)
    } catch (e: Exception) {
        !exists(document)
    }

    private fun documentOf(folder: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))

    companion object {
        private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** For the user, e.g. "Dokumente/Stempler". */
        fun nameOf(folder: Uri): String =
            DocumentsContract.getTreeDocumentId(folder).let { id -> id.substringAfter(':').ifEmpty { id } }
    }
}
