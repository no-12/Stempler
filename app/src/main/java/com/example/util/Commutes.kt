package com.example.util

import com.example.data.model.CommuteDistance
import com.example.data.model.RoadDistance
import com.example.data.model.TransportOptions
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.data.model.commuteDistance
import kotlin.math.floor

/**
 * Commutes from [home] to [location], null if there was no home.
 *
 * @property isPrimary whether it was the primary workplace on these days; only then the commuter allowance applies
 * @property daysByTransport every day counts once, null = not recorded
 */
data class CommuteSummary(
    val location: WorkLocation,
    val home: WorkLocation?,
    val isPrimary: Boolean,
    val daysByTransport: Map<String?, Int>,
    val distance: CommuteDistance?
) {
    val days: Int get() = daysByTransport.values.sum()

    val label: String get() = location.label + home?.let { ", ab ${it.label}" }.orEmpty()

    /** One way, null if no road distance is entered. Only full kilometers count for the commuter allowance. */
    val roadText: String?
        get() = distance?.takeIf { it.isRoad }?.let {
            TimeUtils.formatDistance(if (isPrimary) it.copy(km = floor(it.km)) else it)
        }

    val transportText: String
        get() = (TransportOptions.OPTIONS + (daysByTransport.keys - TransportOptions.OPTIONS.toSet())).mapNotNull { transport ->
            daysByTransport[transport]?.let { days ->
                val name = transport?.let { "${TimeUtils.getTransportEmoji(it)} $it".trim() } ?: "Ohne Transportmittel"
                "$name: $days"
            }
        }.joinToString(" • ")
}

object Commutes {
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
                CommuteSummary(
                    location = location,
                    home = home,
                    isPrimary = isPrimary,
                    // Several sessions a day are one commute, the way there decides
                    daysByTransport = group.groupBy { it.date }.values
                        .map { day -> day.sortedBy { it.startTimeMillis }.firstNotNullOfOrNull { it.transportation?.ifBlank { null } } }
                        .groupingBy { it }.eachCount(),
                    distance = home?.let { location.commuteDistance(it, roadDistances) }
                )
            }
            .sortedWith(compareByDescending<CommuteSummary> { it.isPrimary }.thenByDescending { it.days }.thenBy { it.label })
    }
}
