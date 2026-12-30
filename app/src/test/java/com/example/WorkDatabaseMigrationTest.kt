package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Transport
import com.example.data.local.WorkDatabase
import com.example.data.model.FederalState
import com.example.data.model.RoundingMode
import com.example.data.model.WorkPeriod
import com.example.data.model.CommuteTrips
import com.example.data.model.WorkSession
import com.example.data.model.commuteDistance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.json.JSONObject
import com.example.util.TimeUtils
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkDatabaseMigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun createTables(old: SQLiteDatabase, version: Int) {
        val schema = JSONObject(File("schemas/com.example.data.local.WorkDatabase/$version.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
        }
    }

    @Test
    fun `version 1 data survives the update`() = runBlocking {
        val file = context.getDatabasePath("migration_test").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("CREATE TABLE work_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, date TEXT NOT NULL, startTimeMillis INTEGER NOT NULL, endTimeMillis INTEGER, pauseDurationMinutes INTEGER NOT NULL, currentPauseStartMillis INTEGER, workplace TEXT NOT NULL, notes TEXT NOT NULL, triggeredByTagUid TEXT)")
            old.execSQL("CREATE TABLE absences (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startDate TEXT NOT NULL, endDate TEXT NOT NULL, type TEXT NOT NULL, isHalfDay INTEGER NOT NULL, notes TEXT NOT NULL)")
            old.execSQL("CREATE TABLE user_profile (id INTEGER NOT NULL, dailyTargetHours REAL NOT NULL, workDaysPerWeek INTEGER NOT NULL, regularWorkDaysCsv TEXT NOT NULL, primaryWorkplace TEXT NOT NULL, roundingMode TEXT NOT NULL, registeredTagUid TEXT NOT NULL, yearlyVacationAllowance INTEGER NOT NULL, officeLatitude REAL, officeLongitude REAL, homeLatitude REAL, homeLongitude REAL, PRIMARY KEY(id))")
            old.execSQL("INSERT INTO work_sessions VALUES (7, '2026-10-14', 1000, 2000, 30, NULL, 'Büro', 'Notiz', 'AA:BB')")
            old.execSQL("INSERT INTO absences VALUES (3, '2026-10-01', '2026-10-02', 'KRANKHEIT', 0, 'Attest')")
            old.execSQL("INSERT INTO user_profile VALUES (1, 7.5, 5, '1,2,3', 'Büro', 'FIVE_MIN', 'AA:BB', 28, 50.1, 8.6, 50.2, 8.7)")
            old.version = 1
        }

        val db = WorkDatabase.buildDatabase(context, "migration_test")
        try {
            val session = db.workSessionDao().getAllSessions().first().single()
            assertEquals(7L, session.id)
            // Its location never existed, so it is kept as an archived one
            val used = db.workLocationDao().getLocationById(session.locationId)!!
            assertEquals("Büro" to true, used.name to used.isArchived)
            assertEquals("Notiz", session.notes)
            assertEquals(30, session.pauseDurationMinutes)
            assertNull(session.transportation)

            assertEquals("Attest", db.absenceDao().getAllAbsences().first().single().notes)

            val profile = db.userProfileDao().getProfile()!!
            assertEquals("AA:BB", profile.registeredTagUid)
            // The old settings apply to everything recorded so far
            val period = db.workPeriodDao().getPeriods().single()
            assertEquals(WorkPeriod(period.id, null, 7.5, "1,2,3", RoundingMode.FIVE_MIN, null, 28), period)
            val withState = period.copy(federalState = FederalState.SN)
            db.workPeriodDao().savePeriod(withState)
            assertEquals(withState, db.workPeriodDao().getPeriods().single())

            val locations = db.workLocationDao().getAllLocationsList()
            assertEquals(listOf("Home", "Office", "Büro"), locations.map { it.name })
            assertEquals(50.2, locations.first().latitude!!, 0.0)
            assertEquals(listOf(true, false, false), locations.map { it.isHome })
        } finally {
            db.close()
        }
    }

    @Test
    fun `version 5 is repaired and home locations are marked`() = runBlocking {
        val file = context.getDatabasePath("migration_test_5").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            createTables(old, 5)
            old.execSQL("INSERT INTO work_sessions (id, date, startTimeMillis, endTimeMillis, pauseDurationMinutes, workplace, transportation, notes) VALUES (1, '2026-1-5', 1000, 2000, -60, 'Office', 'Fahrrad', '')")
            old.execSQL("INSERT INTO absences VALUES (1, '2026-6-1', '2026-06-02', 'URLAUB', 0, '')")
            old.execSQL("INSERT INTO work_locations VALUES (1, 'Home-Office', 50.0, 8.0), (2, 'Office', NULL, NULL)")
            old.execSQL("INSERT INTO user_profile (id, dailyTargetHours, workDaysPerWeek, regularWorkDaysCsv, defaultTransportation, roundingMode, registeredTagUid, yearlyVacationAllowance, federalState) VALUES (1, 6.0, 3, '1,2,3', 'Fahrrad', 'EXACT', 'AA', 20, 'BY')")
            old.version = 5
        }

        val db = WorkDatabase.buildDatabase(context, "migration_test_5")
        try {
            val session = db.workSessionDao().getAllSessions().first().single()
            assertEquals("2026-01-05", session.date)
            assertEquals(0, session.pauseDurationMinutes)
            assertEquals(Transport.BICYCLE, session.transportation)
            assertEquals("2026-06-01", db.absenceDao().getAllAbsences().first().single().startDate)
            assertEquals(listOf(true, false), db.workLocationDao().getAllLocationsList().map { it.isHome })
            assertEquals(listOf("", ""), db.workLocationDao().getAllLocationsList().map { it.tagUid })

            val profile = db.userProfileDao().getProfile()!!
            assertEquals(Transport.BICYCLE, profile.defaultTransportation)
            assertEquals("AA", profile.registeredTagUid)
            val period = db.workPeriodDao().getPeriods().single()
            assertEquals(WorkPeriod(period.id, null, 6.0, "1,2,3", RoundingMode.EXACT, FederalState.BY, 20, "03-31"), period)
        } finally {
            db.close()
        }
    }

    @Test
    fun `sessions of version 8 are linked to their location`() = runBlocking {
        val file = context.getDatabasePath("migration_test_8").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            createTables(old, 8)
            old.execSQL("INSERT INTO work_locations VALUES (4, 'Daheim', 50.0, 8.0, 1, ''), (5, 'Office', 50.1, 8.0, 0, 'AA')")
            listOf("Office", "Daheim", "Kunde", "Office", "Home Office").forEachIndexed { i, name ->
                old.execSQL("INSERT INTO work_sessions VALUES (${i + 1}, '2026-10-14', 1000, 2000, 5, NULL, '$name', 'Auto', 'N$i', 'T$i')")
            }
            old.version = 8
        }

        val db = WorkDatabase.buildDatabase(context, "migration_test_8")
        try {
            val locations = db.workLocationDao().getAllLocationsList().associateBy { it.id }
            val sessions = db.workSessionDao().getAllSessions().first().sortedBy { it.id }
            val places = sessions.map { locations.getValue(it.locationId) }
            assertEquals(listOf("Office", "Daheim", "Kunde", "Office", "Home Office"), places.map { it.name })
            assertEquals(listOf(5L, 4L), places.take(2).map { it.id })
            assertEquals(listOf(false, false, true, false, true), places.map { it.isArchived })
            assertEquals(listOf(false, true, false, false, true), places.map { it.isHome })
            assertEquals("AA", places[0].tagUid)
            assertEquals(listOf(4L, null, 4L, 4L, null), sessions.map { it.homeId })
            assertEquals(11.1, locations.values.toList().commuteDistance(sessions[0], db.roadDistanceDao().observeRoadDistances().first())!!.km, 0.1)
            assertEquals(
                WorkSession(4, "2026-10-14", 1000, 2000, 5, null, 5, Transport.CAR, "N3", "T3", homeId = 4),
                sessions[3]
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `only the first home of version 9 stays active`() = runBlocking {
        val file = context.getDatabasePath("migration_test_9").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            createTables(old, 9)
            listOf("1, 'Alt', 1, 1, ''", "2, 'Home', 1, 0, 'AA'", "3, 'Office', 0, 0, 'BB'", "4, 'Neu', 1, 0, 'CC'").forEach {
                old.execSQL("INSERT INTO work_locations (id, name, isHome, isArchived, tagUid) VALUES ($it)")
            }
            old.execSQL("CREATE INDEX `index_work_sessions_locationId` ON `work_sessions` (`locationId`)")
            old.version = 9
        }

        val db = WorkDatabase.buildDatabase(context, "migration_test_9")
        try {
            val locations = db.workLocationDao().getAllLocationsList()
            assertEquals(listOf(true, false, false, true), locations.map { it.isArchived })
            assertEquals(listOf("", "AA", "BB", ""), locations.map { it.tagUid })
        } finally {
            db.close()
        }
    }

    @Test
    fun `sessions of version 10 get the home that matches their distance`() = runBlocking {
        val file = context.getDatabasePath("migration_test_10").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            createTables(old, 10)
            listOf("1, 'Alt', 50.0, 1, 1", "2, 'Home', 50.05, 1, 0", "3, 'Office', 50.1, 0, 0").forEach {
                old.execSQL("INSERT INTO work_locations (id, name, latitude, isHome, isArchived, longitude, tagUid) VALUES ($it, 8.0, '')")
            }
            fun distance(from: Double) = TimeUtils.calculateDistanceKm(50.1, 8.0, from, 8.0)
            listOf(3 to distance(50.0), 3 to distance(50.05), 3 to 99.0, 3 to null, 1 to null).forEach { (location, km) ->
                old.execSQL("INSERT INTO work_sessions (date, startTimeMillis, pauseDurationMinutes, locationId, distanceKm, notes) VALUES ('2026-10-14', 1000, 0, $location, $km, '')")
            }
            old.execSQL("CREATE INDEX `index_work_sessions_locationId` ON `work_sessions` (`locationId`)")
            old.version = 10
        }

        val db = WorkDatabase.buildDatabase(context, "migration_test_10")
        try {
            val sessions = db.workSessionDao().getAllSessions().first().sortedBy { it.id }
            assertEquals(listOf(1L, 2L, 2L, 2L, null), sessions.map { it.homeId })
            assertEquals(listOf(3L, 3L, 3L, 3L, 1L), sessions.map { it.locationId })
        } finally {
            db.close()
        }
    }

    @Test
    fun `sessions of version 16 keep their ways`() = runBlocking {
        val file = context.getDatabasePath("migration_test_16").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            createTables(old, 16)
            old.execSQL("INSERT INTO work_locations (id, name, isHome, isArchived, tagUid) VALUES (1, 'Home', 1, 0, ''), (2, 'Office', 0, 0, '')")
            old.execSQL(
                "INSERT INTO work_sessions (id, date, startTimeMillis, endTimeMillis, pauseDurationMinutes, locationId, transportation, notes, triggeredByTagUid, homeId, commuteTrips, drivenKm) " +
                    "VALUES (7, '2026-12-30', 1000, 2000, 5, 2, 'Mitfahrt', 'N', 'T', 1, 'OUTBOUND', 41.6)"
            )
            listOf("work_sessions" to "locationId", "work_sessions" to "homeId", "work_periods" to "primaryWorkplaceId", "road_distances" to "locationId").forEach { (table, column) ->
                old.execSQL("CREATE INDEX `index_${table}_$column` ON `$table` (`$column`)")
            }
            old.version = 16
        }

        val db = WorkDatabase.buildDatabase(context, "migration_test_16")
        try {
            assertEquals(
                WorkSession(7, "2026-12-30", 1000, 2000, 5, null, 2, Transport.PASSENGER, "N", "T", 1, CommuteTrips.OUTBOUND),
                db.workSessionDao().getAllSessions().first().single()
            )
        } finally {
            db.close()
        }
    }
}
