package net.no_12.stempler.domain

import kotlin.math.floor
import net.no_12.stempler.data.model.CommuteDistance
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.commuteDistance

/** Every day counts in only one of the groups. Transport null = not recorded. */
data class CommuteSummary(
    val location: WorkLocation,
    val home: WorkLocation?,
    val isPrimary: Boolean,
    val daysByTransport: Map<Transport?, Int>,
    val oneWayByTransport: Map<Transport?, Int>,
    val daysWithoutTrip: Int,
    val distance: CommuteDistance?
) {
    val days: Int get() = daysByTransport.values.sum()

    val oneWayDays: Int get() = oneWayByTransport.values.sum()

    val totalDays: Int get() = days + oneWayDays + daysWithoutTrip

    /** Only full kilometers count for the commuter allowance. */
    val roadKm: Double? get() = distance?.takeIf { it.isRoad }?.let { if (isPrimary) floor(it.km) else it.km }

    val needsRoad: Boolean get() = days + oneWayDays > 0

    val isRoadMissing: Boolean get() = needsRoad && roadKm == null
}

fun unknownPlaceDays(sessions: List<WorkSession>, from: String, to: String): Int =
    sessions.filter { it.date in from..to && it.locationId == null }.distinctBy { it.date }.size

object Commutes {
    private class Day(sessions: List<WorkSession>) {
        val transport = sessions.sortedBy { it.startTimeMillis }.firstNotNullOfOrNull { it.transportation }

        /** 2 = there and back */
        val trips = sessions.flatMap {
            when (it.commuteTrips) {
                null -> listOf(CommuteTrips.OUTBOUND, CommuteTrips.RETURN)
                CommuteTrips.NONE -> emptyList()
                else -> listOf(it.commuteTrips)
            }
        }.distinct().size
    }

    fun summarize(
        sessions: List<WorkSession>,
        locations: List<WorkLocation>,
        roadDistances: List<RoadDistance>,
        schedule: WorkSchedule,
        from: String,
        to: String
    ): List<CommuteSummary> {
        val locationsById = locations.associateBy { it.id }
        return sessions.filter { it.date in from..to && it.locationId != null }
            .groupBy { Triple(it.locationId, it.homeId, schedule.settingsAt(it.date).primaryWorkplaceId == it.locationId) }
            .mapNotNull { (key, group) ->
                val (locationId, homeId, isPrimary) = key
                val location = locationsById[locationId]?.takeIf { !it.isHome } ?: return@mapNotNull null
                val home = homeId?.let { locationsById[it] }
                val commuteDays = group.groupBy { it.date }.values.map(::Day)
                fun byTransport(trips: Int) = commuteDays.filter { it.trips == trips }.groupingBy { it.transport }.eachCount()
                CommuteSummary(
                    location = location,
                    home = home,
                    isPrimary = isPrimary,
                    daysByTransport = byTransport(2),
                    oneWayByTransport = byTransport(1),
                    daysWithoutTrip = commuteDays.count { it.trips == 0 },
                    distance = home?.let { location.commuteDistance(it, roadDistances) }
                )
            }
            .sortedWith(compareByDescending<CommuteSummary> { it.isPrimary }.thenByDescending { it.days }.thenBy { it.location.name }.thenBy { it.home?.name })
    }
}
