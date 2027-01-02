package net.no_12.stempler

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import net.no_12.stempler.data.backup.BackupFile
import net.no_12.stempler.data.backup.BackupFolder
import net.no_12.stempler.data.backup.BackupProblem
import net.no_12.stempler.data.backup.InvalidBackupException
import net.no_12.stempler.data.backup.SqlDump
import net.no_12.stempler.data.backup.warnings
import net.no_12.stempler.data.local.DATABASE_VERSION
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.BackupData
import net.no_12.stempler.data.model.CommuteTrips
import net.no_12.stempler.data.model.FederalState
import net.no_12.stempler.data.model.RoadDistance
import net.no_12.stempler.data.model.RoundingMode
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.model.VacationAdjustment
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkPeriod
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.domain.SessionInput
import net.no_12.stempler.ui.text
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkDatabase::class.java).build()
    private val repository = testRepository(db)
    private val backupFile = BackupFile(context)
    private val file = File(context.cacheDir, "backup.sql")
    private val uri = Uri.fromFile(file)

    @After
    fun tearDown() = db.close()

    private fun session(id: Long, date: String, change: (WorkSession) -> WorkSession = { it }) =
        change(SessionInput(date, "08:00", null, "16:30", "30").toSession(locationId = 2).copy(id = id))

    /** Every field differs from its default, every enum value is used. */
    private val everything = BackupData(
        locations = listOf(
            WorkLocation(1, "Altes Zuhause", 50.123456789012345, -8.1E-7, isHome = true, isArchived = true),
            WorkLocation(2, "Büro 🏢 'Mitte';\n-- DROP", 50.1, 8.0, tagUid = "04:5B", address = "Straße 1, 76133 Karlsruhe"),
            WorkLocation(5, "Zuhause", isHome = true)
        ),
        roadDistances = listOf(RoadDistance(1, 2, 6.0), RoadDistance(5, 2, 23.45)),
        sessions = Transport.entries.mapIndexed { i, transport ->
            session(i + 1L, "2026-06-0${i + 1}") {
                it.copy(transportation = transport, homeId = 1, commuteTrips = (listOf(null) + CommuteTrips.entries).getOrNull(i))
            }
        } + session(20, "2026-06-10") {
            it.copy(
                notes = "It's; -- /* \"a\" `b`\r\n\n=1+1 äöü 😀", triggeredByTagUid = "04:5B",
                isEndEstimated = true, startTimeMillis = it.startTimeMillis + 1234
            )
        } + session(21, "2026-06-11") {
            it.copy(endTimeMillis = null, currentPauseStartMillis = it.startTimeMillis + 60_000)
        } + session(22, "2026-06-12") { it.copy(locationId = null) },
        absences = AbsenceType.entries.mapIndexed { i, type -> Absence(i + 1L, "2026-07-0${i + 1}", type, i == 0, "n$i") },
        periods = FederalState.entries.mapIndexed { i, state ->
            WorkPeriod(
                i + 1L, if (i == 0) null else "20${10 + i}-01-01", 7.6666666666666667, "1,3", RoundingMode.entries[i % 4], state, 28,
                listOf(null, "02-29", "YEAR_END")[i % 3], 2L.takeIf { i % 2 == 0 },
                name = "It's $i", isNewEmployer = i % 2 == 1,
                validUntil = "20${10 + i}-08-31".takeIf { i % 3 == 0 },
                paidOutHours = if (i == 0) 40.25 else 0.0
            )
        },
        vacationAdjustments = listOf(VacationAdjustment(2, 2025, -1.5), VacationAdjustment(1, 2026, 3.0), VacationAdjustment(2, 2026, 1.0)),
        profile = UserProfile(defaultTransportation = Transport.WALK, registeredTagUid = "AA:BB")
    )

    private fun stored() = runBlocking { db.backupDao().readAll() }

    private fun read(text: String): BackupData {
        file.writeText(text)
        return runBlocking { backupFile.read(uri) }
    }

    private fun assertRejected(message: String, text: String) {
        val error = assertThrows(message, InvalidBackupException::class.java) { read(text) }
        assertTrue(error.problem.text.string, message in error.problem.text.string)
    }

    @Test
    fun `an exported backup restores everything`() = runBlocking {
        repository.replaceAll(everything)
        assertEquals(everything, stored())
        file.writeText("x".repeat(1_000_000))
        backupFile.write(uri, repository.exportDump())

        repository.replaceAll(everything.copy(sessions = listOf(session(1, "2020-01-01")), absences = emptyList(), roadDistances = emptyList()))
        val read = backupFile.read(uri)
        assertEquals(1, stored().sessions.size)
        repository.replaceAll(read)
        assertEquals(everything, stored())
        assertEquals(emptyList<String>(), context.cacheDir.list()!!.filter { it.startsWith("import") })

        val id = repository.insertManualSession(session(0, "2026-08-01"))
        assertTrue("$id", id > 21)
    }

    @Test
    fun `the dump covers all tables and tells the local time`() = runBlocking {
        val tables = db.withTransaction {
            db.query("SELECT name FROM sqlite_master WHERE type = 'table'", null).use {
                buildList { while (it.moveToNext()) add(it.getString(0)) }
            }
        }.filterNot { it.startsWith("sqlite_") || it.startsWith("android_") || it.startsWith("room_") }
        assertEquals(tables.toSet(), SqlDump.TABLES.toSet())

        repository.replaceAll(everything)
        val lines = repository.exportDump().lines()
        assertTrue(lines.any { it.startsWith("INSERT INTO `work_sessions`") && it.endsWith(" -- 01.06.2026 08:00 bis 16:30, Büro 🏢 'Mitte'; -- DROP") })
        assertTrue(lines.any { it.endsWith(" -- 11.06.2026 08:00 läuft, Büro 🏢 'Mitte'; -- DROP") })
    }

    private fun dump(): String {
        runBlocking { repository.replaceAll(everything) }
        return runBlocking { repository.exportDump() }
    }

    @Test
    fun `files that are no complete backup are rejected`() {
        val dump = dump()
        assertRejected("keine Sicherung", "")
        assertRejected("keine Sicherung", "Hallo Welt")
        assertRejected("keine Sicherung", "CREATE TABLE notes (id INTEGER);")
        assertRejected("keine Sicherung", "ATTACH DATABASE 'x' AS y;$dump")
        assertRejected("keine Sicherung", dump.replace("COMMIT;", "DROP TABLE absences; COMMIT;"))
        assertRejected("neueren Version", dump.replace("user_version = $DATABASE_VERSION;", "user_version = ${DATABASE_VERSION + 1};"))
        assertRejected("alten Testversion", dump.replace("user_version = $DATABASE_VERSION;", "user_version = 5;"))
        assertRejected("Aufbau", dump.replace("`isHalfDay` INTEGER NOT NULL, ", "").lines().filterNot { "`absences` (`id`" in it && "INSERT" in it }.joinToString("\n"))
        assertRejected("beschädigt", dump.replace("VALUES (20, '2026-06-10', ", "VALUES (20, NULL, "))
        listOf(dump.length / 2, dump.length - 10, dump.indexOf("INSERT INTO `absences`")).forEach {
            assertRejected("unvollständig", dump.take(it))
        }
        assertEquals(everything, stored())
    }

    @Test
    fun `contents the app cannot handle are rejected with their place`() {
        val dump = dump()
        fun check(message: String, old: String, new: String) {
            assertTrue(old, old in dump)
            assertRejected(message, dump.replace(old, new))
        }
        check("work_sessions, Nummer 1: unbekannter Wert in transportation", "'Auto'", "'Bus'")
        check("work_sessions, Nummer 2: unbekannter Wert in commuteTrips", "'OUTBOUND'", "'HIN'")
        check("absences, Nummer 1: unbekannter Wert in type", "'URLAUB'", "'Ferien'")
        check("work_sessions, Nummer 20: ungültiges Datum", "(20, '2026-06-10'", "(20, '10.06.2026'")
        check("absences, Nummer 1: ungültiges Datum", "'2026-07-01'", "'2026-07-32'")
        check("absences, Nummer 1: ungültiges Datum", "'2026-07-01'", "'9026-07-01'")
        check("work_sessions, Nummer 20: ungültiges Datum", "(20, '2026-06-10'", "(20, '0026-06-10'")
        check("work_periods, Nummer 2: ungültiges Datum", "'2011-01-01'", "'0001-01-01'")
        check("work_periods, Nummer 2: ungültiger Verfall", "'02-29'", "'31.03.'")
        check("work_periods, Nummer 4: ungültiges Datum", "'2013-08-31'", "'2013-08-32'")
        check("work_periods, Nummer 4: Ende liegt vor dem Beginn", "'2013-08-31'", "'2012-08-31'")
        check("work_periods, Nummer 1: ungültige ausgezahlte Überstunden", "40.25", "-40.25")
        check("work_periods, Nummer 1: ungültige Wochentage", "'1,3'", "'Mo,Mi'")
        check("vacation_adjustments, Nummer 1: ungültiger Wert in days", "(2, 2025, -1.5)", "(2, 2025, 'viel')")
        check("vacation_adjustments, Nummer 1: der Zeitraum dazu fehlt", "(2, 2025, -1.5)", "(99, 2025, -1.5)")
        check("der Ort dazu fehlt", "(5, 2, 23.45)", "(5, 9, 23.45)")
    }

    @Test
    fun `rules between several rows are checked`() {
        fun rejected(message: String, data: BackupData) {
            runBlocking { repository.replaceAll(data) }
            assertRejected(message, runBlocking { repository.exportDump() })
        }
        rejected("ohne Ende", everything.copy(sessions = listOf(1L, 2L).map { id -> session(id, "2026-06-0$id") { it.copy(endTimeMillis = null) } }))
        rejected("Zuhause", everything.copy(locations = everything.locations.map { it.copy(isArchived = false) }))
        rejected("heißen gleich", everything.copy(locations = everything.locations + WorkLocation(8, "ZUHAUSE")))
        rejected("selben Tag", everything.copy(periods = listOf(WorkPeriod(1), WorkPeriod(2))))
    }

    @Test
    fun `dumps of other programs are accepted`() {
        val dump = dump()
        val other = "PRAGMA foreign_keys=OFF;\r\n" + dump
            .replace("PRAGMA user_version = $DATABASE_VERSION;", "/* no version; */")
            .replace("BEGIN TRANSACTION;", "BEGIN TRANSACTION;\nCREATE TABLE android_metadata (locale TEXT);\nINSERT INTO android_metadata VALUES('de_DE');")
            .replace("COMMIT;", "DELETE FROM sqlite_sequence;\nINSERT INTO sqlite_sequence VALUES('absences',3);\nCOMMIT;")
        assertEquals(everything, read("\uFEFF$other"))
    }

    @Test
    fun `text that newer programs write with escapes is decoded`() {
        val dump = dump()
        fun withNote(old: String, new: String) = dump.also { assertTrue(old, old in it) }.replace(old, new)
        fun note(literal: String) = read(withNote("'n1'", literal)).absences.single { it.id == 2L }.notes
        assertEquals("It's\r\na \\ 'b' 😀 ä", note("unistr('It''s\\u000d\\u000aa \\\\ \\u0027b'' \\U0001f600 \\00e4')"))
        assertEquals("unistr('\\u000a')", note("'unistr(''\\u000a'')'"))
        listOf("unistr('\\x')", "unistr('\\U00110000')", "unistr('\\u0000')", "unistr('a'").forEach {
            assertRejected("beschädigt", withNote("'n1'", it))
        }
    }

    @Test
    fun `suspicious entries are reported but accepted`() {
        fun warnings(vararg sessions: WorkSession) = everything.copy(sessions = sessions.toList()).warnings(System.currentTimeMillis()).map { it.text.string }
        assertEquals(emptyList<String>(), warnings(session(1, "2026-06-01"), session(2, "2026-06-02")))
        assertEquals(listOf("Überschneidungen mit anderen Einträgen: 2"), warnings(session(1, "2026-06-01"), session(2, "2026-06-01")))
        assertEquals(listOf("Ende liegt vor dem Beginn: 1"), warnings(session(1, "2026-06-01") { it.copy(endTimeMillis = it.startTimeMillis - 3_600_000) }))
        assertEquals(listOf("Pause länger als die Arbeitszeit: 1"), warnings(session(1, "2026-06-01") { it.copy(pauseDurationSeconds = 600 * 60) }))
        assertEquals(listOf("Datum passt nicht zum Beginn: 1"), warnings(session(1, "2026-06-01") { it.copy(date = "2026-06-03") }))
        assertEquals(emptyList<String>(), warnings(session(1, "2026-06-01") { it.copy(date = "2026-06-02") }))
    }

    @Test
    fun `a file in another encoding is rejected instead of losing umlauts`() {
        file.writeBytes(dump().toByteArray(Charsets.ISO_8859_1))
        val error = assertThrows(InvalidBackupException::class.java) { runBlocking { backupFile.read(uri) } }
        assertEquals(BackupProblem.Unreadable, error.problem)
    }

    @Test
    fun `a failed export leaves nothing useless behind`() = runBlocking {
        val folder = TestFolder(File(context.cacheDir, "Export"))
        val target = BackupFolder(context).create(folder.uri, "stempler.sql")
        backupFile.write(target, "old export")
        FolderProvider.maxBytes = 20
        assertThrows(IOException::class.java) { runBlocking { backupFile.write(target, "x".repeat(100)) } }
        assertEquals("old export", File(folder.directory, "stempler.sql").readText())

        val new = BackupFolder(context).create(folder.uri, "new.sql")
        assertThrows(IOException::class.java) { runBlocking { backupFile.write(new, "x".repeat(100)) } }
        assertEquals(listOf("stempler.sql"), folder.names)
    }

    @Test
    fun `an old export that cannot be read is not touched`() = runBlocking {
        val folder = TestFolder(File(context.cacheDir, "Export"))
        val target = BackupFolder(context).create(folder.uri, "stempler.sql")
        backupFile.write(target, "old export")
        FolderProvider.isUnreadable = true
        assertThrows(IOException::class.java) { runBlocking { backupFile.write(target, "new export") } }
        FolderProvider.isUnreadable = false
        assertEquals("old export", File(folder.directory, "stempler.sql").readText())
    }
}
