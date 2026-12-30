package com.example.util

import com.example.data.model.CommuteDistance
import com.example.data.model.RoadDistance
import com.example.data.model.WorkLocation
import com.example.data.model.WorkSession
import com.example.data.model.commuteDistance
import kotlin.math.floor

/** Days with a commute from [home] to [location], null if there was no home. */
data class CommuteSummary(
    val location: WorkLocation,
    val home: WorkLocation?,
    val days: Int,
    val distance: CommuteDistance?
) {
    /** One way. Only full kilometers of the road distance count for the tax return, null if it is not entered. */
    val fullRoadKm: Int? get() = distance?.takeIf { it.isRoad }?.let { floor(it.km).toInt() }

    val label: String get() = location.label + home?.let { ", ab ${it.label}" }.orEmpty()
}

object Commutes {
    /** Most frequent first. Several sessions a day at the same place are one commute. */
    fun summarize(
        sessions: List<WorkSession>,
        locations: List<WorkLocation>,
        roadDistances: List<RoadDistance>,
        from: String,
        to: String
    ): List<CommuteSummary> {
        val locationsById = locations.associateBy { it.id }
        return sessions.filter { it.date in from..to }
            .groupBy { it.locationId to it.homeId }
            .mapNotNull { (ids, group) ->
                val location = locationsById[ids.first]?.takeIf { !it.isHome } ?: return@mapNotNull null
                val home = ids.second?.let { locationsById[it] }
                CommuteSummary(
                    location = location,
                    home = home,
                    days = group.distinctBy { it.date }.size,
                    distance = home?.let { location.commuteDistance(it, roadDistances) }
                )
            }
            .sortedWith(compareByDescending<CommuteSummary> { it.days }.thenBy { it.label })
    }
}
