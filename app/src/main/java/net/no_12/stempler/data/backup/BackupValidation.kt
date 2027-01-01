package net.no_12.stempler.data.backup

import androidx.room.RoomDatabase
import net.no_12.stempler.data.local.Converters
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.BackupData
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.LeftoverExpiry
import net.no_12.stempler.data.model.MAX_PAID_OUT_HOURS
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.Dates
import net.no_12.stempler.domain.findOverlap
import java.util.Locale
import kotlin.math.abs

// Dumps may be edited by hand. Everything the app itself can store must be accepted.

internal fun checkRawValues(db: RoomDatabase) {
    fun firstId(sql: String, vararg args: String): String? =
        db.query(sql, args).use { if (it.moveToFirst()) it.getString(0) else null }

    SqlDump.TABLES.forEach { table ->
        val columns = db.query("PRAGMA table_info(`$table`)", null).use {
            buildList { while (it.moveToNext()) add(it.getString(1) to it.getString(2)) }
        }
        val key = if (columns.any { it.first == "id" }) "id" else "rowid"
        // SQLite stores any value in any column
        columns.forEach { (name, type) ->
            val allowed = when (type) {
                "INTEGER" -> "'integer', 'null'"
                "REAL" -> "'real', 'integer', 'null'"
                else -> "'text', 'null'"
            }
            firstId("SELECT `$key` FROM `$table` WHERE typeof(`$name`) NOT IN ($allowed)")
                ?.let { invalid(table, it, "ungültiger Wert in $name") }
        }
    }

    val converters = Converters()
    fun checkEnum(table: String, column: String, values: List<String?>) {
        val marks = values.joinToString { "?" }
        firstId("SELECT id FROM `$table` WHERE `$column` NOT IN ($marks)", *values.filterNotNull().toTypedArray())
            ?.let { invalid(table, it, "unbekannter Wert in $column") }
    }
    checkEnum("absences", "type", AbsenceType.entries.map(converters::fromAbsenceType))
    checkEnum("work_periods", "roundingMode", RoundingMode.entries.map(converters::fromRoundingMode))
    checkEnum("work_periods", "federalState", FederalState.entries.map(converters::fromFederalState))
    checkEnum("work_sessions", "transportation", Transport.entries.map(converters::fromTransport))
    checkEnum("user_profile", "defaultTransportation", Transport.entries.map(converters::fromTransport))
    checkEnum("work_sessions", "commuteTrips", CommuteTrips.entries.map { it.name })

    db.query("PRAGMA foreign_key_check", null).use {
        if (it.moveToFirst()) invalid(it.getString(0), it.getString(1), if (it.getString(2) == "work_periods") "der Zeitraum dazu fehlt" else "der Ort dazu fehlt")
    }
}

internal fun BackupData.check() {
    sessions.forEach { if (!isPlausible(it.date)) invalid("work_sessions", it.id, "ungültiges Datum") }
    absences.forEach { if (!isPlausible(it.date)) invalid("absences", it.id, "ungültiges Datum") }
    periods.forEach { period ->
        if (period.validFrom?.let(::isPlausible) == false) invalid("work_periods", period.id, "ungültiges Datum")
        period.validUntil?.let {
            if (!isPlausible(it)) invalid("work_periods", period.id, "ungültiges Datum")
            if (it < period.validFrom.orEmpty()) invalid("work_periods", period.id, "Ende liegt vor dem Beginn")
        }
        if (period.paidOutHours !in 0.0..MAX_PAID_OUT_HOURS) invalid("work_periods", period.id, "ungültige ausgezahlte Überstunden")
        val expiry = period.leftoverExpiry
        // A leap year, so that February 29th is accepted
        if (expiry != null && expiry != LeftoverExpiry.YEAR_END && !Dates.isValid("2024-$expiry")) {
            invalid("work_periods", period.id, "ungültiger Verfall")
        }
        if (!period.regularWorkDaysCsv.matches(Regex("([1-7](,[1-7])*)?"))) {
            invalid("work_periods", period.id, "ungültige Wochentage")
        }
    }
    if (sessions.count { it.endTimeMillis == null } > 1) throw InvalidBackupException("Mehrere Arbeitszeiten ohne Ende.")
    if (periods.distinctBy { it.validFrom }.size < periods.size) {
        throw InvalidBackupException("Mehrere Zeiträume beginnen am selben Tag.")
    }
    val active = locations.filter { !it.isArchived }
    if (active.count { it.isHome } > 1) throw InvalidBackupException("Mehrere Orte sind das aktive Zuhause.")
    if (active.distinctBy { it.name.lowercase(Locale.ROOT) }.size < active.size) {
        throw InvalidBackupException("Mehrere aktive Arbeitsorte heißen gleich.")
    }
}

/** Suspicious, but possible: older versions accepted overlaps, and the clock or time zone may have changed. */
fun BackupData.warnings(now: Long): List<String> {
    fun warning(text: String, isWrong: (WorkSession) -> Boolean): String? =
        sessions.count(isWrong).takeIf { it > 0 }?.let { "$text: $it" }

    return listOfNotNull(
        warning("Überschneidungen mit anderen Einträgen") { it.findOverlap(sessions, now) != null },
        warning("Ende liegt vor dem Beginn") { session -> session.endTimeMillis?.let { it < session.startTimeMillis } == true },
        warning("Pause länger als die Arbeitszeit") {
            val minutes = ((it.endTimeMillis ?: now) - it.startTimeMillis) / 60_000L
            minutes >= 0 && it.pauseDurationSeconds / 60 > minutes
        },
        warning("Datum passt nicht zum Beginn") {
            abs(it.startTimeMillis - Dates.toUtcMillis(it.date) - NOON) > 36 * 3_600_000L
        }
    )
}

private const val NOON = 12 * 3_600_000L

/** The calendar lists every day between the entries, so a mistyped year must not get through. */
private val YEARS = 1900..2100

private fun isPlausible(date: String) = Dates.isValid(date) && Dates.yearOf(date) in YEARS

private fun invalid(table: String, id: Any, problem: String): Nothing =
    throw InvalidBackupException("$table, Nummer $id: $problem.")
