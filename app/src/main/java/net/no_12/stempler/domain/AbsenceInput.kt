package net.no_12.stempler.domain

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.util.Dates

/** An absence as the user enters it, from the first to the last day ("yyyy-MM-dd"). */
data class AbsenceInput(
    val from: String,
    val to: String,
    val type: AbsenceType,
    val isHalfDay: Boolean,
    val notes: String
) {
    /** One entry for every work day that has none of this type in [existing]. */
    fun toAbsences(schedule: WorkSchedule, existing: List<Absence>): List<Absence> {
        val taken = existing.filter { it.type == type }.map { it.date }.toSet()
        return Dates.daysBetween(from, to)
            .filter { schedule.isWorkDay(it) && it !in taken }
            .map { Absence(date = it, type = type, isHalfDay = isHalfDay, notes = notes) }
    }
}
