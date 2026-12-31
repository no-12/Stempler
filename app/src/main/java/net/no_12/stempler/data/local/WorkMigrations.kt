package net.no_12.stempler.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Absences had a first and a last day, now every day has its own entry. Days of the week that are
 * free anyway never counted and are left out, unless the absence only lasted that one day.
 * Impossible dates of an imported backup become one entry with an invalid date, so that its check finds them.
 */
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE `absences_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, " +
                "`type` TEXT NOT NULL, `isHalfDay` INTEGER NOT NULL, `notes` TEXT NOT NULL)"
        )
        // The modifier makes SQLite check the date instead of just returning it
        val isValid = "startDate IS date(startDate, '+0 days') AND endDate IS date(endDate, '+0 days') AND startDate <= endDate"
        // The period that applies on the day, or else the first one
        val workDays = """
            COALESCE(
                (SELECT regularWorkDaysCsv FROM work_periods WHERE IFNULL(validFrom, '') <= day ORDER BY IFNULL(validFrom, '') DESC LIMIT 1),
                (SELECT regularWorkDaysCsv FROM work_periods ORDER BY IFNULL(validFrom, '') LIMIT 1),
                '1,2,3,4,5'
            )
        """
        db.execSQL(
            """
            INSERT INTO absences_new (date, type, isHalfDay, notes)
            WITH RECURSIVE days(id, day, lastDay) AS (
                SELECT id, startDate, endDate FROM absences WHERE $isValid
                UNION ALL
                SELECT id, date(day, '+1 day'), lastDay FROM days WHERE day < lastDay
            )
            SELECT day, type, isHalfDay, notes FROM (
                SELECT id, day FROM days
                UNION ALL
                SELECT id, startDate || '/' || endDate FROM absences WHERE NOT ($isValid)
            ) JOIN absences USING (id)
            WHERE startDate = endDate OR NOT ($isValid)
                OR instr($workDays, (strftime('%w', day) + 6) % 7 + 1) > 0
            ORDER BY day, id
            """
        )
        db.execSQL("DROP TABLE absences")
        db.execSQL("ALTER TABLE absences_new RENAME TO absences")
    }
}

internal val MIGRATIONS = arrayOf(MIGRATION_1_2)
