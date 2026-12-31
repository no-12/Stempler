package net.no_12.stempler.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import net.no_12.stempler.util.TimeUtils
import java.io.Serializable
import java.time.Year
import java.util.Locale

/**
 * How to get to work when not working from home, sorted by name. The tax return separates [CAR] from all others.
 *
 * @property displayName is also stored in the database, so it must not change without a migration
 */
enum class Transport(val displayName: String, val emoji: String, val description: String) {
    CAR("Auto", "🚗", "Eigenes Auto / Dienstwagen"),
    BICYCLE("Fahrrad", "🚲", "Fahrrad / E-Bike"),
    PASSENGER("Mitfahrt", "👥", "Bei anderen mitgefahren"),
    MOTORCYCLE("Motorrad", "🏍️", "Motorrad / Roller"),
    PUBLIC("Öffentliche Verkehrsmittel", "🚆", "Bahn, Bus, Tram"),
    WALK("Zu Fuß", "🚶", "Den ganzen Weg gelaufen");

    val label: String get() = "$emoji $displayName"
}

/** Ways between home and workplace on days that differ from the usual way there and back. */
enum class CommuteTrips(val label: String) {
    OUTBOUND("Nur Hinweg"),
    RETURN("Nur Rückweg"),
    NONE("Kein Weg ab Zuhause")
}

/** Shown wherever a session has no location. */
const val UNKNOWN_PLACE = "Arbeitsort unbekannt"

/**
 * Represents a single work shift/session.
 */
@Entity(
    tableName = "work_sessions",
    // Used locations are archived instead of deleted, so every session keeps its location
    foreignKeys = [
        ForeignKey(entity = WorkLocation::class, parentColumns = ["id"], childColumns = ["locationId"]),
        ForeignKey(entity = WorkLocation::class, parentColumns = ["id"], childColumns = ["homeId"])
    ],
    indices = [Index("locationId"), Index("homeId")]
)
data class WorkSession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: String, // format: "yyyy-MM-dd"
    val startTimeMillis: Long,
    val endTimeMillis: Long? = null, // null if currently ongoing
    val pauseDurationMinutes: Int = 0, // accumulated completed pauses
    val currentPauseStartMillis: Long? = null, // non-null if currently on pause
    val locationId: Long? = null, // null = unknown, the position did not match any location when clocking in
    val transportation: Transport? = null, // only when not from home
    val notes: String = "",
    val triggeredByTagUid: String? = null, // RFID/NFC tag UID if stamped via RFID
    val homeId: Long? = null, // the home that applied, null at home or if there was none
    val commuteTrips: CommuteTrips? = null, // null = from home and back
    val isEndEstimated: Boolean = false // clocking out was forgotten and the user has not checked the end yet
) : Serializable { // so that open dialogs survive a rotation

    /** Length of the pause that is still running at [now], 0 if there is none. */
    fun openPauseMillis(now: Long): Long =
        currentPauseStartMillis?.let { (now - it).coerceAtLeast(0) } ?: 0

    /** All pauses up to [now] in full minutes, including one that is still running. */
    fun pauseMinutes(now: Long): Int = pauseDurationMinutes + (openPauseMillis(now) / 60_000L).toInt()

    /** Adds a running pause to the completed ones. */
    fun withPauseEnded(now: Long): WorkSession =
        copy(pauseDurationMinutes = pauseMinutes(now), currentPauseStartMillis = null)

    /**
     * Applies only what the user changed from [before] to [after]. Everything else keeps its value, because
     * it can have changed meanwhile, e.g. by clocking out with a tag while the entry was being edited.
     */
    fun withChanges(before: WorkSession, after: WorkSession): WorkSession {
        fun <T> pick(field: (WorkSession) -> T): T = field(if (field(before) == field(after)) this else after)
        return copy(
            startTimeMillis = pick { it.startTimeMillis },
            endTimeMillis = pick { it.endTimeMillis },
            pauseDurationMinutes = pick { it.pauseDurationMinutes },
            currentPauseStartMillis = pick { it.currentPauseStartMillis },
            locationId = pick { it.locationId },
            homeId = pick { it.homeId },
            transportation = pick { it.transportation },
            commuteTrips = pick { it.commuteTrips },
            notes = pick { it.notes },
            isEndEstimated = pick { it.isEndEstimated }
        )
    }

    /** Whether the session has been running for so long that clocking out was probably forgotten. */
    fun isForgotten(now: Long): Boolean = endTimeMillis == null && now - startTimeMillis >= FORGOTTEN_AFTER_MILLIS

    /** Ends a forgotten session when its last pause began, or else after [targetHours] of work. */
    fun withEstimatedEnd(targetHours: Double, now: Long): WorkSession {
        val end = currentPauseStartMillis
            ?: (startTimeMillis + (targetHours * 3_600_000L).toLong() + pauseDurationMinutes * 60_000L)
        return copy(endTimeMillis = end.coerceAtMost(now), currentPauseStartMillis = null, isEndEstimated = true)
    }

    private companion object {
        /** Longer than any usual shift, but short enough for a late shift that is followed by an early one. */
        const val FORGOTTEN_AFTER_MILLIS = 16 * 3_600_000L
    }
}

/**
 * Represents a configurable workplace location.
 * Home has a special status as the home-base reference point.
 * Every other location calculates its distance in km to Home.
 */
@Entity(tableName = "work_locations")
data class WorkLocation(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isHome: Boolean = false, // no commute; reference point for distances
    val tagUid: String = "", // scanning this tag clocks in at this location, empty = no tag
    val isArchived: Boolean = false // only kept for recorded sessions, no longer selectable
) : Serializable {
    /** Tells an archived location apart from an active one with the same name. */
    val label: String get() = if (isArchived) "$name (archiviert)" else name

    /** Where and how, e.g. "Office (🚗 Auto)". */
    fun nameWith(transport: Transport?): String = if (transport == null) name else "$name (${transport.label})"
}

fun List<WorkLocation>.currentHome(): WorkLocation? = firstOrNull { it.isHome && !it.isArchived }

/**
 * Shortest road connection (one way) between a home and a workplace, entered by the user for the tax return.
 * It belongs to both, so that recorded sessions stay right after moving.
 */
@Entity(
    tableName = "road_distances",
    primaryKeys = ["homeId", "locationId"],
    foreignKeys = [
        ForeignKey(entity = WorkLocation::class, parentColumns = ["id"], childColumns = ["homeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = WorkLocation::class, parentColumns = ["id"], childColumns = ["locationId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("locationId")]
)
data class RoadDistance(
    val homeId: Long,
    val locationId: Long,
    val km: Double
)

/** @property isRoad false for the straight line, which is only used until a road distance is entered. */
data class CommuteDistance(val km: Double, val isRoad: Boolean) {
    /** "23,4 km", or "11,1 km Luftlinie" as long as no road distance is entered. */
    val text: String
        get() = if (isRoad) "${TimeUtils.formatKm(km)} km" else String.format(Locale.GERMAN, "%.1f km Luftlinie", km)
}

fun WorkLocation.commuteDistance(home: WorkLocation, roads: List<RoadDistance>): CommuteDistance? =
    roads.firstOrNull { it.homeId == home.id && it.locationId == id }?.let { CommuteDistance(it.km, isRoad = true) }
        ?: distanceKmTo(home)?.let { CommuteDistance(it, isRoad = false) }

/** Distance between the location and the home of [session], null at home or if nothing is known. */
fun List<WorkLocation>.commuteDistance(session: WorkSession, roads: List<RoadDistance>): CommuteDistance? {
    val location = firstOrNull { it.id == session.locationId }?.takeIf { !it.isHome } ?: return null
    return firstOrNull { it.id == session.homeId }?.let { location.commuteDistance(it, roads) }
}

/** Straight line. */
fun WorkLocation.distanceKmTo(other: WorkLocation): Double? =
    TimeUtils.calculateDistanceKm(latitude, longitude, other.latitude, other.longitude)

enum class AbsenceType(val displayName: String) {
    URLAUB("Urlaub"),
    KRANKHEIT("Krankheit"),
    SONDERURLAUB("Sonderurlaub")
}

/**
 * Vacation, sickness or special leave on a single day. Longer ones have an entry for every day.
 */
@Entity(tableName = "absences")
data class Absence(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: String, // "yyyy-MM-dd"
    val type: AbsenceType,
    val isHalfDay: Boolean = false,
    val notes: String = ""
) : Serializable {
    val label: String get() = if (isHalfDay) "${type.displayName} (halber Tag)" else type.displayName
}

enum class RoundingMode(val minutes: Int, val displayName: String) {
    EXACT(1, "Minutengenau (keine Rundung)"),
    FIVE_MIN(5, "Auf 5 Minuten runden"),
    FIFTEEN_MIN(15, "Auf 15 Minuten runden"),
    THIRTY_MIN(30, "Auf 30 Minuten runden")
}

enum class FederalState(val displayName: String) {
    BW("Baden-Württemberg"),
    BY("Bayern"),
    BE("Berlin"),
    BB("Brandenburg"),
    HB("Bremen"),
    HH("Hamburg"),
    HE("Hessen"),
    MV("Mecklenburg-Vorpommern"),
    NI("Niedersachsen"),
    NW("Nordrhein-Westfalen"),
    RP("Rheinland-Pfalz"),
    SL("Saarland"),
    SN("Sachsen"),
    ST("Sachsen-Anhalt"),
    SH("Schleswig-Holstein"),
    TH("Thüringen")
}

/**
 * Settings that only affect new entries. Everything that is used for calculations belongs to
 * [WorkPeriod], because a change must not alter the past.
 */
@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey
    val id: Int = 1,
    val defaultTransportation: Transport = Transport.CAR,
    val registeredTagUid: String = ""
)

/**
 * Working time agreement that applies from [validFrom] until the next period starts.
 * [validFrom] is null for a first period without a known start: it applies to all days before too.
 */
@Entity(
    tableName = "work_periods",
    foreignKeys = [
        // Only locations without sessions are deleted, then nothing depends on it
        ForeignKey(entity = WorkLocation::class, parentColumns = ["id"], childColumns = ["primaryWorkplaceId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("primaryWorkplaceId")]
)
data class WorkPeriod(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val validFrom: String? = null, // "yyyy-MM-dd"
    val dailyTargetHours: Double = 8.0,
    // Comma-separated DayOfWeek values (1=Monday .. 7=Sunday)
    val regularWorkDaysCsv: String = "1,2,3,4,5",
    val roundingMode: RoundingMode = RoundingMode.FIFTEEN_MIN,
    // Decides which regional public holidays apply, null = nationwide holidays only
    val federalState: FederalState? = null,
    val yearlyVacationAllowance: Int = 30, // earned month by month
    // Last day to take leftover vacation in the next year as "MM-dd", or LeftoverExpiry.YEAR_END; null = never expires
    val leftoverExpiry: String? = LeftoverExpiry.DEFAULT,
    // "Erste Tätigkeitsstätte": the workplace the employer assigned permanently, which decides how commutes are taxed. Null = none
    val primaryWorkplaceId: Long? = null
) : Serializable

object LeftoverExpiry {
    const val DEFAULT = "03-31"

    /** Nothing is carried over to the next year. */
    const val YEAR_END = "YEAR_END"

    /** The last day in [year], or null if there is none. February 29th is the 28th in other years. */
    fun dateIn(year: Int, expiry: String?): String? = when {
        expiry == null || expiry == YEAR_END -> null
        expiry == "02-29" && !Year.isLeap(year.toLong()) -> "$year-02-28"
        else -> "$year-$expiry"
    }

    /** E.g. "31.03." */
    fun format(expiry: String): String = TimeUtils.formatDayAndMonth("2024-$expiry") // a leap year, which has all days
}

/** Days added to (or taken from) the calculated vacation of a year, e.g. left over from the last one. */
@Entity(tableName = "vacation_adjustments")
data class VacationAdjustment(
    @PrimaryKey
    val year: Int,
    val days: Double
)

/** Makes "04:5b:3a", "04-5B-3A" and "045B3A" comparable. Empty if there is no usable UID. */
fun normalizeTagUid(uid: String): String =
    uid.filter { it.isLetterOrDigit() }.uppercase(Locale.ROOT)

/** The location a tag belongs to, or null for the tag without a fixed place and unknown tags. */
fun List<WorkLocation>.findByTag(uid: String): WorkLocation? {
    val normalized = normalizeTagUid(uid)
    return if (normalized.isEmpty()) null else firstOrNull { normalizeTagUid(it.tagUid) == normalized }
}

/** All tags that stamp. Without any the app ignores NFC completely. */
fun registeredTags(profile: UserProfile, locations: List<WorkLocation>): List<String> =
    (listOf(profile.registeredTagUid) + locations.map { it.tagUid }).filter { normalizeTagUid(it).isNotEmpty() }
