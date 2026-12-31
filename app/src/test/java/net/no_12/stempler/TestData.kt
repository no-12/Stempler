package net.no_12.stempler

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.util.Dates

/** An absence on every day from [from] to [to], also on days off. */
fun absences(from: String, to: String = from, type: AbsenceType = AbsenceType.URLAUB, half: Boolean = false): List<Absence> =
    Dates.daysBetween(from, to).mapIndexed { index, day -> Absence(index + 1L, day, type, half) }
