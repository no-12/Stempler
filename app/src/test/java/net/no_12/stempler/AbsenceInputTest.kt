package net.no_12.stempler

import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.domain.AbsenceInput
import net.no_12.stempler.domain.WorkSchedule
import org.junit.Assert.assertEquals
import org.junit.Test

class AbsenceInputTest {

    @Test
    fun `every work day gets its own entry, once per type`() {
        val bavaria = WorkSchedule(listOf(WorkPeriod(federalState = FederalState.BY)))
        val input = AbsenceInput("2026-06-03", "2026-06-09", AbsenceType.URLAUB, isHalfDay = true, notes = "See")
        val all = input.toAbsences(bavaria, emptyList())
        assertEquals(
            listOf("2026-06-03", "2026-06-05", "2026-06-08", "2026-06-09").map { Absence(0, it, AbsenceType.URLAUB, true, "See") }, all
        )

        val existing = absences("2026-06-05", type = AbsenceType.KRANKHEIT) + absences("2026-06-08")
        assertEquals(listOf("2026-06-03", "2026-06-05", "2026-06-09"), input.toAbsences(bavaria, existing).map { it.date })
        assertEquals(emptyList<Absence>(), input.copy(from = "2026-06-06", to = "2026-06-07").toAbsences(bavaria, emptyList()))
    }

    @Test
    fun `sickness always takes the whole day`() {
        val input = AbsenceInput("2026-06-08", "2026-06-08", AbsenceType.KRANKHEIT, isHalfDay = true, notes = "")
        assertEquals(listOf(false), input.toAbsences(WorkSchedule(), emptyList()).map { it.isHalfDay })
    }
}
