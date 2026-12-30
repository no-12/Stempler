package com.example.util

import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession

/**
 * @property days days that count for the home office allowance ("Homeoffice-Pauschale")
 * @property otherDays days with work at home that do not count
 */
data class HomeOfficeSummary(val days: Int, val otherDays: Int) {
    val totalDays: Int get() = days + otherDays

    /** Only if not all days count. */
    val detail: String? get() = "Für die Homeoffice-Pauschale: ${formatDays(days)}".takeIf { otherDays > 0 }
}

object HomeOffice {
    /** The allowance is limited to this many days a year. */
    const val MAX_DAYS_PER_YEAR = 210

    /**
     * A day counts if more than half of its working time was at home and the primary workplace was not visited.
     * Other places, e.g. a customer, may be visited.
     */
    fun summarize(
        sessions: List<WorkSession>,
        locations: List<WorkLocation>,
        schedule: WorkSchedule,
        from: String,
        to: String
    ): HomeOfficeSummary {
        val homeIds = locations.filter { it.isHome }.map { it.id }.toSet()
        val daysAtHome = sessions.filter { it.date in from..to }
            .groupBy { it.date }
            .filterValues { day -> day.any { it.locationId in homeIds } }
        val counting = daysAtHome.count { (date, day) ->
            val atHome = day.filter { it.locationId in homeIds }.sumOf { TimeUtils.calculateNetMinutes(it) }
            val total = day.sumOf { TimeUtils.calculateNetMinutes(it) }
            val primaryId = schedule.settingsAt(date).primaryWorkplaceId
            atHome * 2 > total && day.none { it.locationId == primaryId }
        }
        return HomeOfficeSummary(days = counting, otherDays = daysAtHome.size - counting)
    }
}
