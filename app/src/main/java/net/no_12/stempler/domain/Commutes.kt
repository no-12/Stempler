package net.no_12.stempler.domain

import net.no_12.stempler.data.model.CommuteDistance
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.model.commuteDistance
import kotlin.math.floor

/**
 * Commutes from [home] to [location], null if there was no home. Every day counts once, in only one of the groups.
 * Transport null = not recorded.
 *
 * @property isPrimary whether it was the primary workplace on these days; only then the commuter allowance applies
 * @property daysByTransport days with the usual way there and back
 * @property oneWayByTransport days with only one of the two ways
 * @property daysWithoutTrip days that neither started nor ended at home
 */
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

    /** All days with work there. */
    val totalDays: Int get() = days + oneWayDays + daysWithoutTrip

    val label: String get() = location.label + home?.let { ", ab ${it.label}" }.orEmpty()

    /** One way, null if no road distance is entered. Only full kilometers count for the commuter allowance. */
    val roadText: String?
        get() = distance?.takeIf { it.isRoad }?.let {
            (if (isPrimary) it.copy(km = floor(it.km)) else it).text
        }

    /** False if there were no ways from or to home. */
    val needsRoad: Boolean get() = days + oneWayDays > 0

    val isRoadMissing: Boolean get() = needsRoad && roadText == null

    /** Null if it does not apply. */
    val distanceText: String? get() = if (needsRoad) roadText ?: "Strecke fehlt" else null

    /** Transport of the usual days, followed by the days that differ. Only then the usual ones are named. */
    val details: List<String>
        get() = listOfNotNull(
            when (days) {
                0 -> null
                totalDays -> transportText(daysByTransport) { "$it" }
                else -> "Hin und zurück: ${transportText(daysByTransport) { formatDays(it) }}"
            },
            "Nur eine Richtung: ${transportText(oneWayByTransport) { formatDays(it) }}".takeIf { oneWayDays > 0 },
            "Ohne Weg ab Zuhause: ${formatDays(daysWithoutTrip)}".takeIf { daysWithoutTrip > 0 }
        )

    private fun transportText(byTransport: Map<Transport?, Int>, format: (Int) -> String): String =
        (Transport.entries + null).mapNotNull { transport ->
            byTransport[transport]?.let { "${transport?.label ?: "Ohne Transportmittel"}: ${format(it)}" }
        }.joinToString(" • ")
}

fun formatDays(days: Int): String = if (days == 1) "1 Tag" else "$days Tage"

/** On how many days the location of some work is unknown. */
fun unknownPlaceDays(sessions: List<WorkSession>, from: String, to: String): Int =
    sessions.filter { it.date in from..to && it.locationId == null }.distinctBy { it.date }.size

object Commutes {
    /** All sessions of one day at the same place, they are one commute. */
    private class Day(sessions: List<WorkSession>) {
        /** The way there decides. */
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

    /** The primary workplace first, then by days. */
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
            .sortedWith(compareByDescending<CommuteSummary> { it.isPrimary }.thenByDescending { it.days }.thenBy { it.label })
    }
}
