package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Locale

/**
 * Alphabetically sorted transport options when not working from home:
 * 1. Auto
 * 2. Fahrrad
 * 3. Öffentliche Verkehrsmittel
 */
object TransportOptions {
    val OPTIONS = listOf("Auto", "Fahrrad", "Öffentliche Verkehrsmittel")
}

/**
 * Represents a single work shift/session.
 */
@Entity(tableName = "work_sessions")
data class WorkSession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: String, // format: "yyyy-MM-dd"
    val startTimeMillis: Long,
    val endTimeMillis: Long? = null, // null if currently ongoing
    val pauseDurationMinutes: Int = 0, // accumulated completed pauses
    val currentPauseStartMillis: Long? = null, // non-null if currently on pause
    val workplace: String = "Office", // e.g. "Office", "Home", etc.
    val transportation: String? = null, // "Auto", "Fahrrad", "Öffentliche Verkehrsmittel" (only when not from home)
    val notes: String = "",
    val triggeredByTagUid: String? = null // RFID/NFC tag UID if stamped via RFID
)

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
    val tagUid: String = "" // scanning this tag clocks in at this location, empty = no tag
)

enum class AbsenceType(val displayName: String) {
    URLAUB("Urlaub"),
    KRANKHEIT("Krankheit"),
    SONDERURLAUB("Sonderurlaub")
}

/**
 * Represents an absence period (Vacation or Sick leave).
 */
@Entity(tableName = "absences")
data class Absence(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val startDate: String, // "yyyy-MM-dd"
    val endDate: String,   // "yyyy-MM-dd"
    val type: AbsenceType,
    val isHalfDay: Boolean = false,
    val notes: String = ""
)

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
 * User work profile configuration.
 */
@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey
    val id: Int = 1,
    val dailyTargetHours: Double = 8.0,
    // Comma-separated DayOfWeek values (1=Monday .. 7=Sunday)
    val regularWorkDaysCsv: String = "1,2,3,4,5",
    val defaultTransportation: String = "Auto",
    val roundingMode: RoundingMode = RoundingMode.FIFTEEN_MIN,
    val registeredTagUid: String = "",
    val yearlyVacationAllowance: Int = 30,
    // Decides which regional public holidays apply, null = nationwide holidays only
    val federalState: FederalState? = null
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
