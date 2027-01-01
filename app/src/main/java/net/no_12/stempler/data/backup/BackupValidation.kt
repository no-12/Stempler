package net.no_12.stempler.data.backup

import androidx.room.RoomDatabase
import java.util.Locale
import kotlin.math.abs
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
import net.no_12.stempler.domain.findOverlap
import net.no_12.stempler.util.Dates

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
                ?.let { invalid(table, it, EntryProblem.InvalidValue(name)) }
        }
    }

    val transports = Transport.entries.map(Converters()::fromTransport)
    fun checkEnum(table: String, column: String, values: List<String?>) {
        val marks = values.joinToString { "?" }
        firstId("SELECT id FROM `$table` WHERE `$column` NOT IN ($marks)", *values.filterNotNull().toTypedArray())
            ?.let { invalid(table, it, EntryProblem.UnknownValue(column)) }
    }
    checkEnum("absences", "type", AbsenceType.entries.map(AbsenceType::name))
    checkEnum("work_periods", "roundingMode", RoundingMode.entries.map(RoundingMode::name))
    checkEnum("work_periods", "federalState", FederalState.entries.map(FederalState::name))
    checkEnum("work_sessions", "transportation", transports)
    checkEnum("user_profile", "defaultTransportation", transports)
    checkEnum("work_sessions", "commuteTrips", CommuteTrips.entries.map(CommuteTrips::name))

    db.query("PRAGMA foreign_key_check", null).use {
        if (it.moveToFirst()) invalid(it.getString(0), it.getString(1), if (it.getString(2) == "work_periods") EntryProblem.MissingPeriod else EntryProblem.MissingLocation)
    }
}

internal fun BackupData.check() {
    sessions.forEach { if (!isPlausible(it.date)) invalid("work_sessions", it.id, EntryProblem.InvalidDate) }
    absences.forEach { if (!isPlausible(it.date)) invalid("absences", it.id, EntryProblem.InvalidDate) }
    periods.forEach { period ->
        if (period.validFrom?.let(::isPlausible) == false) invalid("work_periods", period.id, EntryProblem.InvalidDate)
        period.validUntil?.let {
            if (!isPlausible(it)) invalid("work_periods", period.id, EntryProblem.InvalidDate)
            if (it < period.validFrom.orEmpty()) invalid("work_periods", period.id, EntryProblem.EndBeforeStart)
        }
        if (period.paidOutHours !in 0.0..MAX_PAID_OUT_HOURS) invalid("work_periods", period.id, EntryProblem.InvalidPaidOutHours)
        val expiry = period.leftoverExpiry
        // A leap year, so that February 29th is accepted
        if (expiry != null && expiry != LeftoverExpiry.YEAR_END && !Dates.isValid("2024-$expiry")) {
            invalid("work_periods", period.id, EntryProblem.InvalidExpiry)
        }
        if (!period.regularWorkDaysCsv.matches(Regex("([1-7](,[1-7])*)?"))) {
            invalid("work_periods", period.id, EntryProblem.InvalidWorkDays)
        }
    }
    if (sessions.count { it.endTimeMillis == null } > 1) throw InvalidBackupException(BackupProblem.SeveralRunningSessions)
    if (periods.distinctBy { it.validFrom }.size < periods.size) {
        throw InvalidBackupException(BackupProblem.SamePeriodStart)
    }
    val active = locations.filter { !it.isArchived }
    if (active.count { it.isHome } > 1) throw InvalidBackupException(BackupProblem.SeveralHomes)
    if (active.distinctBy { it.name.lowercase(Locale.ROOT) }.size < active.size) {
        throw InvalidBackupException(BackupProblem.SameLocationName)
    }
}

/** @property count of the sessions concerned */
data class BackupWarning(val kind: Kind, val count: Int) {
    enum class Kind { OVERLAP, END_BEFORE_START, PAUSE_TOO_LONG, DATE_MISMATCH }
}

/** Suspicious, but possible: older versions accepted overlaps, and the clock or time zone may have changed. */
fun BackupData.warnings(now: Long): List<BackupWarning> {
    fun warning(kind: BackupWarning.Kind, isWrong: (WorkSession) -> Boolean): BackupWarning? =
        sessions.count(isWrong).takeIf { it > 0 }?.let { BackupWarning(kind, it) }

    return listOfNotNull(
        warning(BackupWarning.Kind.OVERLAP) { it.findOverlap(sessions, now) != null },
        warning(BackupWarning.Kind.END_BEFORE_START) { session -> session.endTimeMillis?.let { it < session.startTimeMillis } == true },
        warning(BackupWarning.Kind.PAUSE_TOO_LONG) {
            val minutes = ((it.endTimeMillis ?: now) - it.startTimeMillis) / 60_000L
            minutes >= 0 && it.pauseDurationSeconds / 60 > minutes
        },
        warning(BackupWarning.Kind.DATE_MISMATCH) {
            abs(it.startTimeMillis - Dates.toUtcMillis(it.date) - NOON) > 36 * 3_600_000L
        }
    )
}

private const val NOON = 12 * 3_600_000L

/** The calendar lists every day between the entries, so a mistyped year must not get through. */
private val YEARS = 1900..2100

private fun isPlausible(date: String) = Dates.isValid(date) && Dates.yearOf(date) in YEARS

private fun invalid(table: String, id: Any, problem: EntryProblem): Nothing =
    throw InvalidBackupException(BackupProblem.InEntry(table, id.toString(), problem))
