package net.no_12.stempler.data.backup

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class AutoBackupFailure { FOLDER_UNREACHABLE, PASSWORD_UNREADABLE, TOO_LARGE, NOT_WRITTEN, NOT_READ }

data class BackupCopy(val uri: String, val date: String)

/**
 * @property folder kept after switching off, so that its copies are still known
 * @property copies written by this installation, newest first. Only these may be deleted.
 */
data class AutoBackupState(
    val isEnabled: Boolean = false,
    val folder: String? = null,
    val protectedPassword: String? = null,
    val copies: List<BackupCopy> = emptyList(),
    val maxCopies: Int = 7,
    val contentHash: String? = null,
    val enabledAt: Long = 0,
    val lastSuccess: Long? = null,
    val failure: AutoBackupFailure? = null
) {
    fun isOverdue(now: Long): Boolean =
        isEnabled && failure != null && now - (lastSuccess ?: enabledAt) >= OVERDUE_AFTER_MILLIS

    fun isDue(now: Long): Boolean = isEnabled && (lastSuccess == null || now - lastSuccess !in 0 until DAY_MILLIS)

    companion object {
        private const val DAY_MILLIS = 24 * 3_600_000L
        private const val OVERDUE_AFTER_MILLIS = 3 * DAY_MILLIS
    }
}

/** Not part of the backups: folder access and password only work on this device. */
class AutoBackupSettings(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "auto_backup.json"))

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AutoBackupState> = _state.asStateFlow()

    @Throws(IOException::class)
    @Synchronized
    fun update(change: (AutoBackupState) -> AutoBackupState) {
        val new = change(_state.value)
        val stream = file.startWrite()
        try {
            stream.write(toJson(new).toString().toByteArray())
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            throw e
        }
        _state.value = new
    }

    private fun load(): AutoBackupState = try {
        fromJson(JSONObject(file.readFully().decodeToString()))
    } catch (e: IOException) {
        AutoBackupState()
    } catch (e: JSONException) {
        AutoBackupState()
    }

    private fun toJson(state: AutoBackupState) = JSONObject()
        .put("isEnabled", state.isEnabled)
        .put("folder", state.folder)
        .put("protectedPassword", state.protectedPassword)
        .put("copies", JSONArray(state.copies.map { JSONObject().put("uri", it.uri).put("date", it.date) }))
        .put("maxCopies", state.maxCopies)
        .put("contentHash", state.contentHash)
        .put("enabledAt", state.enabledAt)
        .put("lastSuccess", state.lastSuccess)
        .put("failure", state.failure?.name)

    private fun fromJson(json: JSONObject): AutoBackupState {
        fun text(key: String): String? = if (json.isNull(key)) null else json.getString(key)
        val copies = json.getJSONArray("copies")
        return AutoBackupState(
            isEnabled = json.getBoolean("isEnabled"),
            folder = text("folder"),
            protectedPassword = text("protectedPassword"),
            copies = List(copies.length()) { copies.getJSONObject(it).run { BackupCopy(getString("uri"), getString("date")) } },
            maxCopies = json.optInt("maxCopies", AutoBackupState().maxCopies), // missing in older files
            contentHash = text("contentHash"),
            enabledAt = json.getLong("enabledAt"),
            lastSuccess = if (json.isNull("lastSuccess")) null else json.getLong("lastSuccess"),
            failure = text("failure")?.let { name ->
                // Older files contain a message instead. The next run replaces it.
                AutoBackupFailure.entries.firstOrNull { it.name == name } ?: AutoBackupFailure.NOT_WRITTEN
            }
        )
    }
}
