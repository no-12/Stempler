package net.no_12.stempler.ui

import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.StartedWork
import net.no_12.stempler.data.repository.StoppedWork
import net.no_12.stempler.util.TimeUtils

fun StartedWork.messageAt(location: WorkLocation, transportation: Transport? = session.transportation): String =
    "Eingestempelt: ${location.nameWith(transportation)}" + shortenedMessages()

fun StartedWork.shortenedMessages(): String = shortened.joinToString("") { entry ->
    "\nEintrag ab ${TimeUtils.formatTime(entry.startTimeMillis)} Uhr endet jetzt um ${TimeUtils.formatTime(session.startTimeMillis)} Uhr" +
        entry.endTimeMillis?.let { " statt um ${TimeUtils.formatTime(it)} Uhr" }.orEmpty()
}

fun StoppedWork.movedMessages(): String = moved.joinToString("") { "\n" + movedMessage(it, end) }

private fun movedMessage(entry: WorkSession, end: Long): String {
    val start = TimeUtils.formatTime(entry.startTimeMillis)
    val entryEnd = entry.endTimeMillis
    return if (entryEnd != null && entryEnd > end) "Eintrag ab $start Uhr beginnt jetzt um ${TimeUtils.formatTime(end)} Uhr"
    else "Eintrag von $start bis ${entryEnd?.let(TimeUtils::formatTime)} Uhr zählt nicht mehr, du warst eingestempelt"
}

fun overlapMessage(other: WorkSession): String {
    val end = other.endTimeMillis?.let { "bis ${TimeUtils.formatTime(it)} Uhr" } ?: "Uhr, läuft noch"
    return "Überschneidet sich mit einem anderen Eintrag (${TimeUtils.formatDateAndTime(other.startTimeMillis)} $end)"
}
