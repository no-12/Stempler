package com.example.util

import com.example.data.model.CommuteDistance
import com.example.data.model.CommuteTrips
import com.example.data.model.RoadDistance
import com.example.data.model.TransportOptions
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.data.model.commuteDistance
import kotlin.math.floor

/**
 * Commutes from [home] to [location], null if there was no home. Every day counts once, in only one of the groups.
 * Transport null = not recorded.
 *
 * @property isPrimary whether it was the primary workplace on these days; only then the commuter allowance applies
 * @property daysByTransport days with the usual way there and back
 * @property oneWayByTransport days with only one of the two ways
 * @property drivenByTransport kilometers entered by hand, one item per day
 * @property daysWithoutTrip days that neither started nor ended at home
 */
data class CommuteSummary(
    val location: WorkLocation,
    val home: WorkLocation?,
    val isPrimary: Boolean,
    val daysByTransport: Map<String?, Int>,
    val oneWayByTransport: Map<String?, Int>,
    val drivenByTransport: Map<String?, List<Double>>,
    val daysWithoutTrip: Int,
    val distance: CommuteDistance?
) {
    val days: Int get() = daysByTransport.values.sum()

    val oneWayDays: Int get() = oneWayByTransport.values.sum()

    val label: String get() = location.label + home?.let { ", ab ${it.label}" }.orEmpty()

    /** One way, null if no road distance is entered. Only full kilometers count for the commuter allowance. */
    val roadText: String?
        get() = distance?.takeIf { it.isRoad }?.let {
            TimeUtils.formatDistance(if (isPrimary) it.copy(km = floor(it.km)) else it)
        }

    /** False if kilometers were entered for all days or there were no ways from home. */
    val needsRoad: Boolean get() = days + oneWayDays > 0

    val isRoadMissing: Boolean get() = needsRoad && roadText == null

    /** Usual days and road distance, null for what does not apply. */
    val daysText: String? get() = formatDays(days).takeIf { days > 0 }
    val distanceText: String? get() = if (needsRoad) roadText ?: "Strecke fehlt" else null

    /** Transport of the usual days, followed by the days that differ. */
    val details: List<String>
        get() = listOfNotNull(
            transportText(daysByTransport) { "$it" }.takeIf { days > 0 },
            "Nur eine Richtung: ${transportText(oneWayByTransport) { formatDays(it) }}".takeIf { oneWayDays > 0 },
            "Gefahrene Kilometer: ${
                transportText(drivenByTransport) { "${formatDays(it.size)}, ${TimeUtils.formatKm(it.sum())} km" }
            }".takeIf { drivenByTransport.isNotEmpty() },
            "Ohne Weg ab Zuhause: ${formatDays(daysWithoutTrip)}".takeIf { daysWithoutTrip > 0 }
        )

    private fun <T> transportText(byTransport: Map<String?, T>, format: (T) -> String): String =
        (TransportOptions.OPTIONS + (byTransport.keys - TransportOptions.OPTIONS.toSet())).mapNotNull { transport ->
            byTransport[transport]?.let {
                val name = transport?.let { "${TimeUtils.getTransportEmoji(it)} $it".trim() } ?: "Ohne Transportmittel"
                "$name: ${format(it)}"
            }
        }.joinToString(" • ")
}

fun formatDays(days: Int): String = if (days == 1) "1 Tag" else "$days Tage"

object Commutes {
    /** All sessions of one day at the same place, they are one commute. */
    private class Day(sessions: List<WorkSession>) {
        /** The way there decides. */
        val transport = sessions.sortedBy { it.startTimeMillis }.firstNotNullOfOrNull { it.transportation?.ifBlank { null } }
        val drivenKm = sessions.mapNotNull { it.drivenKm }.takeIf { it.isNotEmpty() }?.sum()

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
        return sessions.filter { it.date in from..to }
            .groupBy { Triple(it.locationId, it.homeId, schedule.settingsAt(it.date).primaryWorkplaceId == it.locationId) }
            .mapNotNull { (key, group) ->
                val (locationId, homeId, isPrimary) = key
                val location = locationsById[locationId]?.takeIf { !it.isHome } ?: return@mapNotNull null
                val home = homeId?.let { locationsById[it] }
                // Kilometers replace the way from home, but never count for the primary workplace
                val (driven, others) = group.groupBy { it.date }.values.map(::Day).partition { !isPrimary && it.drivenKm != null }
                fun byTransport(trips: Int) = others.filter { it.trips == trips }.groupingBy { it.transport }.eachCount()
                CommuteSummary(
                    location = location,
                    home = home,
                    isPrimary = isPrimary,
                    daysByTransport = byTransport(2),
                    oneWayByTransport = byTransport(1),
                    drivenByTransport = driven.groupBy({ it.transport }, { it.drivenKm ?: 0.0 }),
                    daysWithoutTrip = others.count { it.trips == 0 },
                    distance = home?.let { location.commuteDistance(it, roadDistances) }
                )
            }
            .sortedWith(compareByDescending<CommuteSummary> { it.isPrimary }.thenByDescending { it.days }.thenBy { it.label })
    }
}
