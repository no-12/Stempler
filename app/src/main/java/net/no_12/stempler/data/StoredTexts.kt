package net.no_12.stempler.data

import android.content.res.Resources
import net.no_12.stempler.R
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils

/** Texts that are saved in the database or a backup. */
class StoredTexts(private val resources: Resources) {
    val home: String get() = resources.getString(R.string.home)

    val office: String get() = resources.getString(R.string.office)

    fun dumpHeader(date: String): String = resources.getString(R.string.dump_header, TimeUtils.formatDateDisplay(date))

    /** In local time and in one line, since a line break would end the comment. */
    fun describe(session: WorkSession, locations: List<WorkLocation>): String {
        val start = dateAndTime(session.startTimeMillis)
        val end = session.endTimeMillis
        val place = locations.firstOrNull { it.id == session.locationId }
            ?.let { if (it.isArchived) resources.getString(R.string.archived_name, it.name) else it.name }
            ?: resources.getString(R.string.unknown_place)
        val text = when {
            end == null -> resources.getString(R.string.dump_session_running, start, place)
            TimeUtils.formatDate(end) == TimeUtils.formatDate(session.startTimeMillis) ->
                resources.getString(R.string.dump_session, start, TimeUtils.formatTime(end), place)
            else -> resources.getString(R.string.dump_session, start, dateAndTime(end), place)
        }
        return text.replace(Regex("[\\r\\n]+"), " ")
    }

    private fun dateAndTime(millis: Long) = "${TimeUtils.formatDate(millis)} ${TimeUtils.formatTime(millis)}"
}
