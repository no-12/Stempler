package net.no_12.stempler.domain

import net.no_12.stempler.util.TimeUtils
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession

/** @property days that count for the "Homeoffice-Pauschale" */
data class HomeOfficeSummary(val days: Int, val otherDays: Int) {
    val totalDays: Int get() = days + otherDays

    val detail: String? get() = "Für die Homeoffice-Pauschale: ${TimeUtils.formatDays(days)}".takeIf { otherDays > 0 }
}

object HomeOffice {
    const val MAX_DAYS_PER_YEAR = 210

    /** More than half of the working time at home and no visit to the primary workplace. */
    fun summarize(
        sessions: List<WorkSession>,
        locations: List<WorkLocation>,
        schedule: WorkSchedule,
        from: String,
        to: String,
        now: Long
    ): HomeOfficeSummary {
        val homeIds = locations.filter { it.isHome }.map { it.id }.toSet()
        val daysAtHome = sessions.filter { it.date in from..to }
            .groupBy { it.date }
            .filterValues { day -> day.any { it.locationId in homeIds } }
        val counting = daysAtHome.count { (date, day) ->
            val atHome = day.filter { it.locationId in homeIds }.sumOf { it.netMinutes(now) }
            val total = day.sumOf { it.netMinutes(now) }
            val primaryId = schedule.settingsAt(date).primaryWorkplaceId
            atHome * 2 > total && (primaryId == null || day.none { it.locationId == primaryId })
        }
        return HomeOfficeSummary(days = counting, otherDays = daysAtHome.size - counting)
    }
}
