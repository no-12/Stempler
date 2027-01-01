package net.no_12.stempler.ui

import net.no_12.stempler.R
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.StartedWork
import net.no_12.stempler.data.repository.StoppedWork
import net.no_12.stempler.util.TimeUtils

/** The first line says what happened, the others what it changed. */
fun UiText.withLines(lines: List<UiText>): UiText = (listOf(this) + lines).joined("\n")

fun StartedWork.messageAt(location: WorkLocation, transportation: Transport? = session.transportation): UiText =
    textOf(R.string.clocked_in_at, location.nameWith(transportation)).withLines(shortenedMessages())

fun StartedWork.shortenedMessages(): List<UiText> = shortened.map { entry ->
    val start = TimeUtils.formatTime(entry.startTimeMillis)
    val newEnd = TimeUtils.formatTime(session.startTimeMillis)
    entry.endTimeMillis?.let { textOf(R.string.entry_shortened, start, newEnd, TimeUtils.formatTime(it)) }
        ?: textOf(R.string.entry_ended, start, newEnd)
}

fun StoppedWork.movedMessages(): List<UiText> = moved.map { entry ->
    val start = TimeUtils.formatTime(entry.startTimeMillis)
    val entryEnd = checkNotNull(entry.endTimeMillis)
    if (entryEnd > end) textOf(R.string.entry_moved, start, TimeUtils.formatTime(end))
    else textOf(R.string.entry_ignored, start, TimeUtils.formatTime(entryEnd))
}

fun overlapMessage(other: WorkSession): UiText {
    val start = TimeUtils.formatDateAndTime(other.startTimeMillis)
    return other.endTimeMillis?.let { textOf(R.string.overlap, start, TimeUtils.formatTime(it)) } ?: textOf(R.string.overlap_running, start)
}
