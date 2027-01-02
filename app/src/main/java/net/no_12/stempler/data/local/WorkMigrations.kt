package net.no_12.stempler.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Versions 2 to 7 only existed in test builds. Invalid values of an imported backup stay invalid, so that its check
 * finds them.
 */
private val MIGRATION_1_8 = object : Migration(1, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        splitAbsences(db)
        allowUnknownLocations(db)
        extendPeriods(db)
        assignExtraVacation(db)
    }
}

/** One entry per absence day instead of ranges. Ranges skip free days. */
private fun splitAbsences(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE TABLE `absences_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, " +
            "`type` TEXT NOT NULL, `isHalfDay` INTEGER NOT NULL, `notes` TEXT NOT NULL)"
    )
    // The modifier makes SQLite validate the date
    val isValid = "startDate IS date(startDate, '+0 days') AND endDate IS date(endDate, '+0 days') AND startDate <= endDate"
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

/** Also stores pauses in seconds. */
private fun allowUnknownLocations(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE TABLE `work_sessions_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` TEXT NOT NULL, " +
            "`startTimeMillis` INTEGER NOT NULL, `endTimeMillis` INTEGER, `pauseDurationSeconds` INTEGER NOT NULL, " +
            "`currentPauseStartMillis` INTEGER, `locationId` INTEGER, `transportation` TEXT, `notes` TEXT NOT NULL, " +
            "`triggeredByTagUid` TEXT, `homeId` INTEGER, `commuteTrips` TEXT, `isEndEstimated` INTEGER NOT NULL, " +
            "FOREIGN KEY(`locationId`) REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , " +
            "FOREIGN KEY(`homeId`) REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )"
    )
    val others = "id, date, startTimeMillis, endTimeMillis, currentPauseStartMillis, locationId, " +
        "transportation, notes, triggeredByTagUid, homeId, commuteTrips, isEndEstimated"
    val seconds = "CASE typeof(pauseDurationMinutes) WHEN 'integer' THEN pauseDurationMinutes * 60 ELSE pauseDurationMinutes END"
    db.execSQL("INSERT INTO work_sessions_new ($others, pauseDurationSeconds) SELECT $others, $seconds FROM work_sessions")
    db.execSQL("DROP TABLE work_sessions")
    db.execSQL("ALTER TABLE work_sessions_new RENAME TO work_sessions")
    db.execSQL("CREATE INDEX `index_work_sessions_locationId` ON `work_sessions` (`locationId`)")
    db.execSQL("CREATE INDEX `index_work_sessions_homeId` ON `work_sessions` (`homeId`)")
}

/** Name, change of employer, end and overtime paid out. */
private fun extendPeriods(db: SupportSQLiteDatabase) {
    db.execSQL("ALTER TABLE `work_periods` ADD COLUMN `name` TEXT NOT NULL DEFAULT ''")
    db.execSQL("ALTER TABLE `work_periods` ADD COLUMN `isNewEmployer` INTEGER NOT NULL DEFAULT 0")
    db.execSQL("ALTER TABLE `work_periods` ADD COLUMN `validUntil` TEXT")
    db.execSQL("ALTER TABLE `work_periods` ADD COLUMN `paidOutHours` REAL NOT NULL DEFAULT 0")
}

/** Extra vacation belongs to a period: the last one that started by the end of the year. */
private fun assignExtraVacation(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE TABLE `vacation_adjustments_new` (`periodId` INTEGER NOT NULL, `year` INTEGER NOT NULL, `days` REAL NOT NULL, " +
            "PRIMARY KEY(`periodId`, `year`), " +
            "FOREIGN KEY(`periodId`) REFERENCES `work_periods`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    db.execSQL(
        """
        INSERT INTO vacation_adjustments_new (periodId, year, days)
        SELECT p.id, a.year, a.days FROM vacation_adjustments a JOIN work_periods p ON p.id = (
            SELECT id FROM work_periods WHERE IFNULL(validFrom, '') <= a.year || '-12-31' ORDER BY IFNULL(validFrom, '') DESC LIMIT 1
        )
        """
    )
    db.execSQL("DROP TABLE vacation_adjustments")
    db.execSQL("ALTER TABLE vacation_adjustments_new RENAME TO vacation_adjustments")
}

/** Address of a location. */
private val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `work_locations` ADD COLUMN `address` TEXT NOT NULL DEFAULT ''")
    }
}

internal val MIGRATIONS = arrayOf(MIGRATION_1_8, MIGRATION_8_9)
