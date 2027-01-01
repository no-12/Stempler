package net.no_12.stempler

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.backup.InvalidBackupException
import net.no_12.stempler.data.backup.checkRawValues
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.VacationAdjustment
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.ui.text
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkDatabaseMigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration_test"

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    private fun create(version: Int, vararg inserts: String) {
        val schema = JSONObject(File("schemas/${WorkDatabase::class.java.name}/$version.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val indices = entity.optJSONArray("indices")
                val statements = listOf(entity) + (0 until (indices?.length() ?: 0)).map { indices!!.getJSONObject(it) }
                statements.forEach { db.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName"))) }
            }
            inserts.forEach(db::execSQL)
            db.version = version
        }
    }

    private fun absencesAfterMigration(): List<Absence> {
        val db = WorkDatabase.buildDatabase(context, name)
        return try {
            runBlocking { db.backupDao().readAll().absences }
        } finally {
            db.close()
        }
    }

    private fun period(id: Int, validFrom: String?, days: String) =
        "INSERT INTO work_periods (id, validFrom, dailyTargetHours, regularWorkDaysCsv, roundingMode, yearlyVacationAllowance) " +
            "VALUES ($id, ${validFrom?.let { "'$it'" }}, 8.0, '$days', 'EXACT', 30)"

    private fun absence(id: Int, from: String, to: String, type: String = "URLAUB", half: Int = 0, notes: String = "") =
        "INSERT INTO absences VALUES ($id, '$from', '$to', '$type', $half, '$notes')"

    @Test
    fun `an absence becomes one entry for every day`() {
        create(
            1,
            period(1, null, "1,2,3,4,5"),
            period(2, "2027-01-04", "1,3"),
            // Christmas is on a Friday. From January 4th only Mondays and Wednesdays are work days.
            absence(1, "2026-12-24", "2026-12-29", notes = "It''s ä"),
            absence(2, "2026-12-31", "2027-01-08"),
            absence(3, "2026-12-28", "2026-12-28", "KRANKHEIT", half = 1),
            absence(4, "2026-11-01", "2026-11-01", "SONDERURLAUB")
        )
        val result = absencesAfterMigration()
        assertEquals((1L..result.size).toList(), result.map { it.id })
        fun days(type: AbsenceType, notes: String) = result.filter { it.type == type && it.notes == notes }.map { it.date }
        assertEquals(listOf("2026-12-24", "2026-12-25", "2026-12-28", "2026-12-29"), days(AbsenceType.URLAUB, "It's ä"))
        assertEquals(listOf("2026-12-31", "2027-01-01", "2027-01-04", "2027-01-06"), days(AbsenceType.URLAUB, ""))
        assertEquals(listOf("2026-11-01"), days(AbsenceType.SONDERURLAUB, ""))
        assertEquals("2026-12-28", result.single { it.isHalfDay }.date)
        assertEquals(10, result.size)
    }

    @Test
    fun `impossible dates stay invalid for the check of a backup`() {
        create(
            1, absence(1, "2026-07-32", "2026-07-32"), absence(2, "2026-02-27", "2026-02-30"), absence(3, "2026-06-05", "2026-06-09"),
            absence(4, "2026-05-05", "2026-05-04"), absence(5, "x", "2026-05-04")
        )
        assertEquals(
            listOf(
                "2026-02-27/2026-02-30", "2026-05-05/2026-05-04", "2026-06-05", "2026-06-08", "2026-06-09", "2026-07-32/2026-07-32", "x/2026-05-04"
            ),
            absencesAfterMigration().map { it.date }
        )
    }

    @Test
    fun `sessions keep everything when their location may be unknown`() {
        fun location(id: Int, isHome: Int) = "INSERT INTO work_locations VALUES ($id, 'L$id', 50.0, 8.0, $isHome, '', 0)"
        create(
            2, location(1, 1), location(2, 0),
            "INSERT INTO work_sessions VALUES (3, '2026-06-01', 10, 20, 30, 40, 2, 'Auto', 'It''s ä', '04:5B', 1, 'RETURN', 1)",
            "INSERT INTO work_sessions VALUES (7, '2026-06-02', 50, NULL, 0, NULL, 1, NULL, '', NULL, NULL, NULL, 0)"
        )
        val db = WorkDatabase.buildDatabase(context, name)
        try {
            runBlocking {
                assertEquals(
                    listOf(
                        WorkSession(3, "2026-06-01", 10, 20, 30 * 60, 40, 2, Transport.CAR, "It's ä", "04:5B", 1, CommuteTrips.RETURN, true),
                        WorkSession(7, "2026-06-02", 50, locationId = 1)
                    ),
                    db.backupDao().readAll().sessions
                )
                assertEquals(8, db.workSessionDao().insertSession(WorkSession(date = "2026-06-03", startTimeMillis = 60)))
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `pauses become seconds and nothing else changes`() {
        create(
            3, "INSERT INTO work_locations VALUES (1, 'L1', 50.0, 8.0, 1, '', 0)", "INSERT INTO work_locations VALUES (2, 'L2', 50.0, 8.0, 0, '', 0)",
            "INSERT INTO work_sessions VALUES (3, '2026-06-01', 10, 20, 45, 40, 2, 'Auto', 'x', '04:5B', 1, 'RETURN', 1)",
            "INSERT INTO work_sessions VALUES (7, '2026-06-02', 50, NULL, 0, NULL, NULL, NULL, '', NULL, NULL, NULL, 0)"
        )
        val db = WorkDatabase.buildDatabase(context, name)
        try {
            assertEquals(
                listOf(
                    WorkSession(3, "2026-06-01", 10, 20, 45 * 60, 40, 2, Transport.CAR, "x", "04:5B", 1, CommuteTrips.RETURN, true),
                    WorkSession(7, "2026-06-02", 50)
                ),
                runBlocking { db.backupDao().readAll().sessions }
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `periods get an empty name, no change of employer, no end and no payout`() {
        create(4, period(1, null, "1,2"), period(2, "2026-03-01", "1,2,3"))
        val db = WorkDatabase.buildDatabase(context, name)
        try {
            val periods = runBlocking { db.backupDao().readAll().periods }
            assertEquals(listOf(null, "2026-03-01"), periods.map { it.validFrom })
            assertEquals(listOf("" to false, "" to false), periods.map { it.name to it.isNewEmployer })
            assertEquals(listOf(null, null), periods.map { it.validUntil })
            assertEquals(listOf(0.0, 0.0), periods.map { it.paidOutHours })
        } finally {
            db.close()
        }
    }

    @Test
    fun `extra vacation moves to the last period of its year`() {
        create(
            6, period(1, "2024-06-01", "1,2"), period(2, "2026-03-01", "1,2,3"),
            "INSERT INTO vacation_adjustments VALUES (2023, 9.0), (2025, -1.5), (2026, 2.0), (2027, 3.0)"
        )
        val db = WorkDatabase.buildDatabase(context, name)
        try {
            assertEquals(
                listOf(VacationAdjustment(1, 2025, -1.5), VacationAdjustment(2, 2026, 2.0), VacationAdjustment(2, 2027, 3.0)),
                runBlocking { db.backupDao().readAll().vacationAdjustments }
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `an invalid pause of a backup stays invalid for its check`() {
        create(3, "INSERT INTO work_sessions VALUES (7, '2026-06-02', 50, NULL, 'abc', NULL, NULL, NULL, '', NULL, NULL, NULL, 0)")
        val db = WorkDatabase.buildDatabase(context, name)
        try {
            val error = assertThrows(InvalidBackupException::class.java) { runBlocking(Dispatchers.IO) { checkRawValues(db) } }
            assertEquals("work_sessions, Nummer 7: ungültiger Wert in pauseDurationSeconds.", error.problem.text.string)
        } finally {
            db.close()
        }
    }
}
