package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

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
    val workplace: String = "Büro", // e.g. "Büro", "Home Office", "Kunde", "Unterwegs"
    val notes: String = "",
    val triggeredByTagUid: String? = null // RFID/NFC tag UID if stamped via RFID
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

/**
 * User work profile configuration.
 */
@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey
    val id: Int = 1,
    val dailyTargetHours: Double = 8.0,
    val workDaysPerWeek: Int = 5,
    // Comma-separated DayOfWeek values (1=Monday .. 7=Sunday)
    val regularWorkDaysCsv: String = "1,2,3,4,5",
    val primaryWorkplace: String = "Büro",
    val roundingMode: RoundingMode = RoundingMode.FIFTEEN_MIN,
    val registeredTagUid: String = "",
    val yearlyVacationAllowance: Int = 30,
    // GPS Coordinates for automatic location detection
    val officeLatitude: Double? = null,
    val officeLongitude: Double? = null,
    val homeLatitude: Double? = null,
    val homeLongitude: Double? = null
)
