package com.example.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.WorkLocation
import com.example.data.model.currentHome
import com.example.data.model.distanceKmTo
import com.example.data.model.distanceToHomeKm
import com.example.util.TimeUtils
import com.example.util.WorkBalance

/**
 * Migrations to schema version 4.
 *
 * The exact schemas of versions 2 and 3 were never recorded, so the migration inspects which
 * columns actually exist and carries over everything that version 4 still knows.
 *
 * For every future version, add a dedicated [Migration] based on the exported files in app/schemas.
 */
val MIGRATIONS_TO_V4: Array<Migration> = arrayOf(1, 2, 3).map { from ->
    object : Migration(from, 4) {
        override fun migrate(db: SupportSQLiteDatabase) = migrateToV4(db)
    }
}.toTypedArray()

/** Adds the federal state for regional public holidays. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `federalState` TEXT")
    }
}

/**
 * Marks home locations explicitly instead of guessing by name, drops the unused `workDaysPerWeek`
 * and repairs values that older versions accepted without validation.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        rebuildTable(
            db, "work_locations", ID_AUTOINCREMENT,
            listOf(
                Column("name", "TEXT", "''"),
                Column("latitude", "REAL", null),
                Column("longitude", "REAL", null),
                Column("isHome", "INTEGER", "0")
            )
        )
        readStrings(db, "work_locations", "name")
            .filterValues { TimeUtils.isHomeWorkplace(it) }
            .keys.forEach { db.execSQL("UPDATE `work_locations` SET `isHome` = 1 WHERE `id` = $it") }

        rebuildTable(
            db, "user_profile", "`id` INTEGER NOT NULL",
            listOf(
                Column("dailyTargetHours", "REAL", "8.0"),
                Column("regularWorkDaysCsv", "TEXT", "'1,2,3,4,5'"),
                Column("defaultTransportation", "TEXT", "'Auto'"),
                Column("roundingMode", "TEXT", "'FIFTEEN_MIN'"),
                Column("registeredTagUid", "TEXT", "''"),
                Column("yearlyVacationAllowance", "INTEGER", "30"),
                Column("federalState", "TEXT", null)
            ),
            tableConstraint = ", PRIMARY KEY(`id`)"
        )

        db.execSQL("UPDATE `work_sessions` SET `pauseDurationMinutes` = 0 WHERE `pauseDurationMinutes` < 0")
        // Dates like "2026-1-5" were missing in all statistics
        listOf("work_sessions" to "date", "absences" to "startDate", "absences" to "endDate").forEach { (table, column) ->
            readStrings(db, table, column).forEach { (id, date) ->
                val normalized = WorkBalance.normalizeDate(date)
                if (normalized != null && normalized != date) {
                    db.execSQL("UPDATE `$table` SET `$column` = ? WHERE `id` = ?", arrayOf<Any>(normalized, id))
                }
            }
        }
    }
}

private fun readStrings(db: SupportSQLiteDatabase, table: String, column: String): Map<Long, String> =
    db.query("SELECT `id`, `$column` FROM `$table`").use { cursor ->
        buildMap { while (cursor.moveToNext()) put(cursor.getLong(0), cursor.getString(1)) }
    }

/** @property fallback SQL literal used where the old table has no value, null for nullable columns. */
private class Column(val name: String, val type: String, val fallback: String?)

private const val ID_AUTOINCREMENT = "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"

private fun migrateToV4(db: SupportSQLiteDatabase) {
    val hadLocations = columnsOf(db, "work_locations").isNotEmpty()

    rebuildTable(
        db, "work_sessions", ID_AUTOINCREMENT,
        listOf(
            Column("date", "TEXT", "''"),
            Column("startTimeMillis", "INTEGER", "0"),
            Column("endTimeMillis", "INTEGER", null),
            Column("pauseDurationMinutes", "INTEGER", "0"),
            Column("currentPauseStartMillis", "INTEGER", null),
            Column("workplace", "TEXT", "'Office'"),
            Column("transportation", "TEXT", null),
            Column("notes", "TEXT", "''"),
            Column("triggeredByTagUid", "TEXT", null)
        )
    )
    rebuildTable(
        db, "absences", ID_AUTOINCREMENT,
        listOf(
            Column("startDate", "TEXT", "''"),
            Column("endDate", "TEXT", "''"),
            Column("type", "TEXT", "'URLAUB'"),
            Column("isHalfDay", "INTEGER", "0"),
            Column("notes", "TEXT", "''")
        )
    )
    rebuildTable(
        db, "work_locations", ID_AUTOINCREMENT,
        listOf(
            Column("name", "TEXT", "''"),
            Column("latitude", "REAL", null),
            Column("longitude", "REAL", null)
        )
    )

    // Version 1 kept the two fixed locations as columns of the profile.
    val profileColumns = columnsOf(db, "user_profile")
    if (!hadLocations) {
        listOf("Home" to "home", "Office" to "office").forEach { (name, prefix) ->
            if ("${prefix}Latitude" in profileColumns && "${prefix}Longitude" in profileColumns) {
                db.execSQL(
                    "INSERT INTO `work_locations` (`name`, `latitude`, `longitude`) " +
                        "SELECT '$name', `${prefix}Latitude`, `${prefix}Longitude` FROM `user_profile` WHERE `id` = 1"
                )
            }
        }
    }

    rebuildTable(
        db, "user_profile", "`id` INTEGER NOT NULL",
        listOf(
            Column("dailyTargetHours", "REAL", "8.0"),
            Column("workDaysPerWeek", "INTEGER", "5"),
            Column("regularWorkDaysCsv", "TEXT", "'1,2,3,4,5'"),
            Column("defaultTransportation", "TEXT", "'Auto'"),
            Column("roundingMode", "TEXT", "'FIFTEEN_MIN'"),
            Column("registeredTagUid", "TEXT", "''"),
            Column("yearlyVacationAllowance", "INTEGER", "30")
        ),
        tableConstraint = ", PRIMARY KEY(`id`)"
    )
}

private fun rebuildTable(
    db: SupportSQLiteDatabase,
    table: String,
    idDefinition: String,
    columns: List<Column>,
    tableConstraint: String = ""
) {
    val existing = columnsOf(db, table)
    val old = "${table}_old"
    if (existing.isNotEmpty()) db.execSQL("ALTER TABLE `$table` RENAME TO `$old`")

    val definitions = columns.joinToString(", ") {
        "`${it.name}` ${it.type}" + if (it.fallback != null) " NOT NULL" else ""
    }
    db.execSQL("CREATE TABLE `$table` ($idDefinition, $definitions$tableConstraint)")

    if (existing.isNotEmpty()) {
        val targets = columns.joinToString(", ") { "`${it.name}`" }
        val sources = columns.joinToString(", ") {
            when {
                it.name !in existing -> it.fallback ?: "NULL"
                it.fallback != null -> "COALESCE(`${it.name}`, ${it.fallback})"
                else -> "`${it.name}`"
            }
        }
        db.execSQL("INSERT INTO `$table` (`id`, $targets) SELECT `id`, $sources FROM `$old`")
        db.execSQL("DROP TABLE `$old`")
    }
}

/** Column names of [table], empty if the table does not exist. */
private fun columnsOf(db: SupportSQLiteDatabase, table: String): Set<String> =
    db.query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndexOrThrow("name")
        buildSet { while (cursor.moveToNext()) add(cursor.getString(nameIndex)) }
    }

/** Adds the NFC tag of a location. */
internal val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE work_locations ADD COLUMN tagUid TEXT NOT NULL DEFAULT ''")
    }
}

/** The working time settings of the profile become the first period, which applies to all days so far. */
internal val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE `work_periods` ($ID_AUTOINCREMENT, `validFrom` TEXT, " +
                "`dailyTargetHours` REAL NOT NULL, `regularWorkDaysCsv` TEXT NOT NULL, `roundingMode` TEXT NOT NULL, " +
                "`federalState` TEXT, `yearlyVacationAllowance` INTEGER NOT NULL)"
        )
        val settings = "`dailyTargetHours`, `regularWorkDaysCsv`, `roundingMode`, `federalState`, `yearlyVacationAllowance`"
        db.execSQL("INSERT INTO `work_periods` ($settings) SELECT $settings FROM `user_profile` WHERE `id` = 1")
        db.execSQL("CREATE TABLE `vacation_adjustments` (`year` INTEGER NOT NULL, `days` REAL NOT NULL, PRIMARY KEY(`year`))")

        rebuildTable(
            db, "user_profile", "`id` INTEGER NOT NULL",
            listOf(
                Column("defaultTransportation", "TEXT", "'Auto'"),
                Column("registeredTagUid", "TEXT", "''")
            ),
            tableConstraint = ", PRIMARY KEY(`id`)"
        )
    }
}

/**
 * Sessions refer to their location by id instead of by name and keep the distance to home.
 * Names without a location, e.g. of deleted ones, get an archived location.
 */
internal val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `work_locations` ADD COLUMN `isArchived` INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "INSERT INTO `work_locations` (`name`, `isHome`, `tagUid`, `isArchived`) SELECT DISTINCT `workplace`, 0, '', 1 " +
                "FROM `work_sessions` WHERE `workplace` NOT IN (SELECT `name` FROM `work_locations`)"
        )
        readStrings(db, "work_locations", "name").filterValues { TimeUtils.isHomeWorkplace(it) }.keys.forEach {
            db.execSQL("UPDATE `work_locations` SET `isHome` = 1 WHERE `isArchived` = 1 AND `id` = $it")
        }

        db.execSQL("ALTER TABLE `work_sessions` RENAME TO `work_sessions_old`")
        db.execSQL(
            "CREATE TABLE `work_sessions` ($ID_AUTOINCREMENT, `date` TEXT NOT NULL, `startTimeMillis` INTEGER NOT NULL, " +
                "`endTimeMillis` INTEGER, `pauseDurationMinutes` INTEGER NOT NULL, `currentPauseStartMillis` INTEGER, " +
                "`locationId` INTEGER NOT NULL, `distanceKm` REAL, `transportation` TEXT, `notes` TEXT NOT NULL, " +
                "`triggeredByTagUid` TEXT, FOREIGN KEY(`locationId`) REFERENCES `work_locations`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE NO ACTION )"
        )
        val unchanged = "`id`, `date`, `startTimeMillis`, `endTimeMillis`, `pauseDurationMinutes`, " +
            "`currentPauseStartMillis`, `transportation`, `notes`, `triggeredByTagUid`"
        db.execSQL(
            "INSERT INTO `work_sessions` ($unchanged, `locationId`) SELECT $unchanged, " +
                "(SELECT MIN(l.`id`) FROM `work_locations` l WHERE l.`name` = `workplace`) FROM `work_sessions_old`"
        )
        db.execSQL("DROP TABLE `work_sessions_old`")
        db.execSQL("CREATE INDEX `index_work_sessions_locationId` ON `work_sessions` (`locationId`)")

        val locations = readLocations(db)
        locations.forEach { location ->
            locations.distanceToHomeKm(location)?.let {
                db.execSQL("UPDATE `work_sessions` SET `distanceKm` = ? WHERE `locationId` = ?", arrayOf<Any>(it, location.id))
            }
        }
    }
}

/** There is only one home. The first one stays because distances were always calculated from it. */
internal val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "UPDATE `work_locations` SET `isArchived` = 1, `tagUid` = '' WHERE `isHome` = 1 AND `isArchived` = 0 " +
                "AND `id` > (SELECT MIN(`id`) FROM `work_locations` WHERE `isHome` = 1 AND `isArchived` = 0)"
        )
    }
}

/** Sessions remember the home that applied. It is recognized by the distance, otherwise it is the current one. */
internal val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `work_sessions` ADD COLUMN `homeId` INTEGER REFERENCES `work_locations`(`id`)")
        db.execSQL("CREATE INDEX `index_work_sessions_homeId` ON `work_sessions` (`homeId`)")

        val (homes, others) = readLocations(db).partition { it.isHome }
        others.forEach { location ->
            homes.sortedBy { it.isArchived }.forEach { home ->
                location.distanceKmTo(home)?.let { distance ->
                    db.execSQL(
                        "UPDATE `work_sessions` SET `homeId` = ? WHERE `locationId` = ? AND `homeId` IS NULL " +
                            "AND ABS(`distanceKm` - ?) < 0.001",
                        arrayOf<Any>(home.id, location.id, distance)
                    )
                }
            }
            homes.currentHome()?.let {
                db.execSQL("UPDATE `work_sessions` SET `homeId` = ${it.id} WHERE `locationId` = ${location.id} AND `homeId` IS NULL")
            }
        }
    }
}

/** For the schema of version 9 and later. */
private fun readLocations(db: SupportSQLiteDatabase): List<WorkLocation> =
    db.query("SELECT `id`, `name`, `latitude`, `longitude`, `isHome`, `isArchived` FROM `work_locations` ORDER BY `id`").use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(
                WorkLocation(
                    id = cursor.getLong(0),
                    name = cursor.getString(1),
                    latitude = if (cursor.isNull(2)) null else cursor.getDouble(2),
                    longitude = if (cursor.isNull(3)) null else cursor.getDouble(3),
                    isHome = cursor.getInt(4) == 1,
                    isArchived = cursor.getInt(5) == 1
                )
            )
        }
    }

/** Distances are calculated from the locations instead of being stored. */
internal val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `work_sessions` RENAME TO `work_sessions_old`")
        db.execSQL(
            "CREATE TABLE `work_sessions` ($ID_AUTOINCREMENT, `date` TEXT NOT NULL, `startTimeMillis` INTEGER NOT NULL, " +
                "`endTimeMillis` INTEGER, `pauseDurationMinutes` INTEGER NOT NULL, `currentPauseStartMillis` INTEGER, " +
                "`locationId` INTEGER NOT NULL, `transportation` TEXT, `notes` TEXT NOT NULL, `triggeredByTagUid` TEXT, `homeId` INTEGER, " +
                "FOREIGN KEY(`locationId`) REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , " +
                "FOREIGN KEY(`homeId`) REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )"
        )
        val columns = "`id`, `date`, `startTimeMillis`, `endTimeMillis`, `pauseDurationMinutes`, `currentPauseStartMillis`, " +
            "`locationId`, `transportation`, `notes`, `triggeredByTagUid`, `homeId`"
        db.execSQL("INSERT INTO `work_sessions` ($columns) SELECT $columns FROM `work_sessions_old`")
        db.execSQL("DROP TABLE `work_sessions_old`")
        db.execSQL("CREATE INDEX `index_work_sessions_locationId` ON `work_sessions` (`locationId`)")
        db.execSQL("CREATE INDEX `index_work_sessions_homeId` ON `work_sessions` (`homeId`)")
    }
}

/** Leftover vacation is carried over until the end of March, the usual rule in Germany. */
internal val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `work_periods` ADD COLUMN `leftoverExpiry` TEXT")
        db.execSQL("UPDATE `work_periods` SET `leftoverExpiry` = '03-31'")
    }
}

internal val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE `road_distances` (`homeId` INTEGER NOT NULL, `locationId` INTEGER NOT NULL, `km` REAL NOT NULL, " +
                "PRIMARY KEY(`homeId`, `locationId`), " +
                "FOREIGN KEY(`homeId`) REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`locationId`) REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX `index_road_distances_locationId` ON `road_distances` (`locationId`)")
    }
}

/** Which workplace is the "erste Tätigkeitsstätte" cannot be derived from the sessions, so the user chooses it. */
internal val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `work_periods` ADD COLUMN `primaryWorkplaceId` INTEGER " +
                "REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL"
        )
        db.execSQL("CREATE INDEX `index_work_periods_primaryWorkplaceId` ON `work_periods` (`primaryWorkplaceId`)")
    }
}

internal val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `work_sessions` ADD COLUMN `commuteTrips` TEXT")
        db.execSQL("ALTER TABLE `work_sessions` ADD COLUMN `drivenKm` REAL")
    }
}

/** Removes `drivenKm`. */
internal val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `work_sessions` RENAME TO `work_sessions_old`")
        db.execSQL(
            "CREATE TABLE `work_sessions` ($ID_AUTOINCREMENT, `date` TEXT NOT NULL, `startTimeMillis` INTEGER NOT NULL, " +
                "`endTimeMillis` INTEGER, `pauseDurationMinutes` INTEGER NOT NULL, `currentPauseStartMillis` INTEGER, " +
                "`locationId` INTEGER NOT NULL, `transportation` TEXT, `notes` TEXT NOT NULL, `triggeredByTagUid` TEXT, `homeId` INTEGER, `commuteTrips` TEXT, " +
                "FOREIGN KEY(`locationId`) REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , " +
                "FOREIGN KEY(`homeId`) REFERENCES `work_locations`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )"
        )
        val columns = "`id`, `date`, `startTimeMillis`, `endTimeMillis`, `pauseDurationMinutes`, `currentPauseStartMillis`, " +
            "`locationId`, `transportation`, `notes`, `triggeredByTagUid`, `homeId`, `commuteTrips`"
        db.execSQL("INSERT INTO `work_sessions` ($columns) SELECT $columns FROM `work_sessions_old`")
        db.execSQL("DROP TABLE `work_sessions_old`")
        db.execSQL("CREATE INDEX `index_work_sessions_locationId` ON `work_sessions` (`locationId`)")
        db.execSQL("CREATE INDEX `index_work_sessions_homeId` ON `work_sessions` (`homeId`)")
    }
}

internal val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `work_sessions` ADD COLUMN `isEndEstimated` INTEGER NOT NULL DEFAULT 0")
    }
}
