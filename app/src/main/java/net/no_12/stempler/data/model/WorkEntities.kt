package net.no_12.stempler.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import net.no_12.stempler.util.TimeUtils
import java.io.Serializable
import java.time.Year
import java.util.Locale

/** @property displayName is stored in the database, changing it needs a migration */
enum class Transport(val displayName: String, val emoji: String) {
    CAR("Auto", "🚗"),
    BICYCLE("Fahrrad", "🚲"),
    PASSENGER("Mitfahrt", "👥"),
    MOTORCYCLE("Motorrad", "🏍️"),
    PUBLIC("Öffentliche Verkehrsmittel", "🚆"),
    WALK("Zu Fuß", "🚶");

    val label: String get() = "$emoji $displayName"
}

enum class CommuteTrips(val label: String) {
    OUTBOUND("Nur Hinweg"),
    RETURN("Nur Rückweg"),
    NONE("Kein Weg ab Zuhause")
}

const val UNKNOWN_PLACE = "Arbeitsort unbekannt"

@Entity(
    tableName = "work_sessions",
    foreignKeys = [
        ForeignKey(entity = WorkLocation::class, parentColumns = ["id"], childColumns = ["locationId"]),
        ForeignKey(entity = WorkLocation::class, parentColumns = ["id"], childColumns = ["homeId"])
    ],
    indices = [Index("locationId"), Index("homeId")]
)
data class WorkSession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: String, // yyyy-MM-dd
    val startTimeMillis: Long,
    val endTimeMillis: Long? = null, // null while running
    val pauseDurationSeconds: Int = 0,
    val currentPauseStartMillis: Long? = null,
    val locationId: Long? = null, // null = unknown
    val transportation: Transport? = null,
    val notes: String = "",
    val triggeredByTagUid: String? = null,
    val homeId: Long? = null, // home at that time
    val commuteTrips: CommuteTrips? = null, // null = from home and back
    val isEndEstimated: Boolean = false // forgotten clock-out, not checked yet
) : Serializable { // dialogs survive a rotation

    fun openPauseMillis(now: Long): Long =
        currentPauseStartMillis?.let { (now - it).coerceAtLeast(0) } ?: 0

    fun pauseSeconds(now: Long): Int = pauseDurationSeconds + (openPauseMillis(now) / 1000L).toInt()

    fun withPauseEnded(now: Long): WorkSession =
        copy(pauseDurationSeconds = pauseSeconds(now), currentPauseStartMillis = null)

    /** Keeps everything the user did not edit: a tag scan may have changed the session meanwhile. */
    fun withChanges(before: WorkSession, after: WorkSession): WorkSession {
        fun <T> pick(field: (WorkSession) -> T): T = field(if (field(before) == field(after)) this else after)
        return copy(
            startTimeMillis = pick { it.startTimeMillis },
            endTimeMillis = pick { it.endTimeMillis },
            pauseDurationSeconds = pick { it.pauseDurationSeconds },
            currentPauseStartMillis = pick { it.currentPauseStartMillis },
            locationId = pick { it.locationId },
            homeId = pick { it.homeId },
            transportation = pick { it.transportation },
            commuteTrips = pick { it.commuteTrips },
            notes = pick { it.notes },
            isEndEstimated = pick { it.isEndEstimated }
        )
    }

    fun isForgotten(now: Long): Boolean = endTimeMillis == null && now - startTimeMillis >= FORGOTTEN_AFTER_MILLIS

    fun withEstimatedEnd(targetHours: Double, now: Long): WorkSession {
        val end = currentPauseStartMillis
            ?: (startTimeMillis + (targetHours * 3_600_000L).toLong() + pauseDurationSeconds * 1000L)
        return copy(endTimeMillis = end.coerceAtMost(now), currentPauseStartMillis = null, isEndEstimated = true)
    }

    private companion object {
        const val FORGOTTEN_AFTER_MILLIS = 16 * 3_600_000L
    }
}

@Entity(tableName = "work_locations")
data class WorkLocation(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isHome: Boolean = false,
    val tagUid: String = "", // empty = no tag
    val isArchived: Boolean = false // kept for old sessions, not selectable
) : Serializable {
    val coordinates: Coordinates? get() = if (latitude != null && longitude != null) Coordinates(latitude, longitude) else null

    val label: String get() = if (isArchived) "$name (archiviert)" else name

    fun nameWith(transport: Transport?): String = if (transport == null) name else "$name (${transport.label})"
}

fun List<WorkLocation>.currentHome(): WorkLocation? = firstOrNull { it.isHome && !it.isArchived }

/** One way. Depends on both places, so old sessions stay right after moving. */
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

data class CommuteDistance(val km: Double, val isRoad: Boolean) {
    val text: String
        get() = if (isRoad) "${TimeUtils.formatNumber(km)} km" else String.format(Locale.GERMAN, "%.1f km Luftlinie", km)
}

fun WorkLocation.commuteDistance(home: WorkLocation, roads: List<RoadDistance>): CommuteDistance? =
    roads.firstOrNull { it.homeId == home.id && it.locationId == id }?.let { CommuteDistance(it.km, isRoad = true) }
        ?: distanceKmTo(home)?.let { CommuteDistance(it, isRoad = false) }

fun WorkLocation.distanceKmTo(other: WorkLocation): Double? =
    coordinates?.let { here -> other.coordinates?.let(here::distanceKmTo) }

enum class AbsenceType(val displayName: String, val canBeHalfDay: Boolean = true) {
    URLAUB("Urlaub"),
    KRANKHEIT("Krankheit", canBeHalfDay = false),
    SONDERURLAUB("Sonderurlaub")
}

@Entity(tableName = "absences")
data class Absence(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: String, // yyyy-MM-dd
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

/** Only affects new entries. Anything used for calculations belongs to [WorkPeriod]. */
@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey
    val id: Int = 1,
    val defaultTransportation: Transport = Transport.CAR,
    val registeredTagUid: String = ""
)

const val MAX_PAID_OUT_HOURS = 10_000.0

/** Applies until [validUntil], at most until the next period starts. [validFrom] null = since ever. */
@Entity(
    tableName = "work_periods",
    foreignKeys = [
        ForeignKey(entity = WorkLocation::class, parentColumns = ["id"], childColumns = ["primaryWorkplaceId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("primaryWorkplaceId")]
)
data class WorkPeriod(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val validFrom: String? = null, // yyyy-MM-dd
    val dailyTargetHours: Double = 8.0,
    // 1 = Monday .. 7 = Sunday
    val regularWorkDaysCsv: String = "1,2,3,4,5",
    val roundingMode: RoundingMode = RoundingMode.FIFTEEN_MIN,
    // null = nationwide holidays only
    val federalState: FederalState? = null,
    val yearlyVacationAllowance: Int = 30, // earned month by month
    // "MM-dd" or LeftoverExpiry.YEAR_END, null = never
    val leftoverExpiry: String? = LeftoverExpiry.DEFAULT,
    // "Erste Tätigkeitsstätte"
    val primaryWorkplaceId: Long? = null,
    @ColumnInfo(defaultValue = "")
    val name: String = "",
    // Vacation starts from zero. Without effect on the first period
    @ColumnInfo(defaultValue = "0")
    val isNewEmployer: Boolean = false,
    // Last day, null = until the next period
    val validUntil: String? = null,
    // Overtime paid out by the employer
    @ColumnInfo(defaultValue = "0")
    val paidOutHours: Double = 0.0
) : Serializable

object LeftoverExpiry {
    const val DEFAULT = "03-31"

    const val YEAR_END = "YEAR_END"

    /** February 29th becomes the 28th in other years. */
    fun dateIn(year: Int, expiry: String?): String? = when {
        expiry == null || expiry == YEAR_END -> null
        expiry == "02-29" && !Year.isLeap(year.toLong()) -> "$year-02-28"
        else -> "$year-$expiry"
    }

    fun format(expiry: String): String = TimeUtils.formatDayAndMonth("2024-$expiry") // leap year
}

@Entity(
    tableName = "vacation_adjustments",
    primaryKeys = ["periodId", "year"],
    foreignKeys = [
        ForeignKey(entity = WorkPeriod::class, parentColumns = ["id"], childColumns = ["periodId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class VacationAdjustment(
    val periodId: Long,
    val year: Int,
    val days: Double
)

fun normalizeTagUid(uid: String): String =
    uid.filter { it.isLetterOrDigit() }.uppercase(Locale.ROOT)

fun List<WorkLocation>.findByTag(uid: String): WorkLocation? {
    val normalized = normalizeTagUid(uid)
    return if (normalized.isEmpty()) null else firstOrNull { normalizeTagUid(it.tagUid) == normalized }
}

fun registeredTags(profile: UserProfile, locations: List<WorkLocation>): List<String> =
    (listOf(profile.registeredTagUid) + locations.map { it.tagUid }).filter { normalizeTagUid(it).isNotEmpty() }
