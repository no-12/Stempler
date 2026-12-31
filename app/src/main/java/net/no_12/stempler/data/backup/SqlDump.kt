package net.no_12.stempler.data.backup

import android.database.Cursor
import androidx.room.withTransaction
import net.no_12.stempler.data.local.DATABASE_VERSION
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.UNKNOWN_PLACE
import net.no_12.stempler.data.model.WorkLocation
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils

/** Why a file cannot be imported, as a message for the user. */
class InvalidBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The whole database as SQL text, which can be read with any editor and loaded with any SQLite program.
 *
 * @property version of the database structure
 * @property statements create and fill the tables
 */
class SqlDump private constructor(val version: Int, val statements: List<String>) {

    companion object {
        /** Restored in this order. The others refer to the locations. */
        val TABLES = listOf(
            "work_locations", "road_distances", "work_periods", "work_sessions",
            "absences", "vacation_adjustments", "user_profile"
        )

        /** What the sqlite3 command line tool adds to its own dumps; not needed here. */
        private val INTERNAL_TABLES = listOf("android_metadata", "room_master_table", "sqlite_sequence")

        private val IGNORED = Regex("PRAGMA\\s+foreign_keys\\s*=\\s*\\w+|DELETE\\s+FROM\\s+[\"`]?sqlite_sequence[\"`]?", RegexOption.IGNORE_CASE)
        private val BEGIN = Regex("BEGIN(\\s+TRANSACTION)?", RegexOption.IGNORE_CASE)
        private val COMMIT = Regex("COMMIT(\\s+TRANSACTION)?|END(\\s+TRANSACTION)?", RegexOption.IGNORE_CASE)
        private val VERSION = Regex("PRAGMA\\s+user_version\\s*=\\s*(\\d{1,9})", RegexOption.IGNORE_CASE)
        private val TABLE_STATEMENT = Regex(
            "(?:CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?|INSERT\\s+INTO\\s+|" +
                "CREATE\\s+INDEX\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?[\"`]?\\w+[\"`]?\\s+ON\\s+)" +
                "[\"`]?(\\w+)[\"`]?\\s*(?:\\(|VALUES\\b).*",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        /** A backslash, followed by another one or the code of a character. Any other backslash is an error. */
        private val UNISTR_ESCAPE = Regex("\\\\(?:\\\\|u([0-9a-fA-F]{4})|U([0-9a-fA-F]{8})|\\+([0-9a-fA-F]{6})|([0-9a-fA-F]{4}))?")

        /** @param date of the export, for the reader */
        suspend fun write(db: WorkDatabase, date: String): String = db.withTransaction {
            val data = db.backupDao().readAll()
            val comments = data.sessions.associate { it.id to describe(it, data.locations) }
            buildString {
                append(header(date))
                append("PRAGMA user_version = $DATABASE_VERSION;\nBEGIN TRANSACTION;\n")
                TABLES.forEach { table ->
                    append("\n")
                    db.query("SELECT sql FROM sqlite_master WHERE tbl_name = ? AND sql IS NOT NULL ORDER BY type DESC, name", arrayOf(table))
                        .use { while (it.moveToNext()) append(it.getString(0)).append(";\n") }
                    db.query("SELECT * FROM `$table`", null).use { rows ->
                        val columns = rows.columnNames.joinToString { "`$it`" }
                        val idColumn = rows.getColumnIndex("id")
                        while (rows.moveToNext()) {
                            val values = (0 until rows.columnCount).joinToString { literal(rows, it) }
                            append("INSERT INTO `$table` ($columns) VALUES ($values);")
                            if (table == "work_sessions") append(" -- ").append(comments[rows.getLong(idColumn)])
                            append("\n")
                        }
                    }
                }
                append("\nCOMMIT;\n")
            }
        }

        private fun header(date: String) = """
            -- Stempler: alle Daten, exportiert am ${TimeUtils.formatDateDisplay(date)}
            -- Zum Wiederherstellen in der App: Einstellungen > Datensicherung > Importieren
            --
            -- work_locations        Arbeitsorte und Zuhause (isHome = 1)
            -- road_distances        Straßenstrecke zwischen Zuhause und Arbeitsort in km
            -- work_periods          Vereinbarte Arbeitszeit, Urlaub und Bundesland ab einem Datum (validFrom)
            -- work_sessions         Arbeitszeiten. Zeiten (...Millis) in Millisekunden seit 1.1.1970 UTC,
            --                       hinter jedem Eintrag steht die Ortszeit. Ohne locationId ist der Ort unbekannt.
            -- absences              Urlaub, Krankheit und Sonderurlaub
            -- vacation_adjustments  Zusätzliche Urlaubstage je Jahr
            -- user_profile          Einstellungen für neue Einträge
            -- Wochentage: 1 = Montag bis 7 = Sonntag. Ja/Nein: 1/0.


        """.trimIndent()

        private fun describe(session: WorkSession, locations: List<WorkLocation>): String {
            fun time(millis: Long) = "${TimeUtils.formatDate(millis)} ${TimeUtils.formatTime(millis)}"
            val end = session.endTimeMillis
            val endText = when {
                end == null -> "läuft"
                TimeUtils.formatDate(end) == TimeUtils.formatDate(session.startTimeMillis) -> "bis ${TimeUtils.formatTime(end)}"
                else -> "bis ${time(end)}"
            }
            val place = locations.firstOrNull { it.id == session.locationId }?.label ?: UNKNOWN_PLACE
            // A line break would end the comment
            return "${time(session.startTimeMillis)} $endText, $place".replace(Regex("[\\r\\n]+"), " ")
        }

        private fun literal(row: Cursor, column: Int): String = when (row.getType(column)) {
            Cursor.FIELD_TYPE_NULL -> "NULL"
            Cursor.FIELD_TYPE_INTEGER -> row.getLong(column).toString()
            Cursor.FIELD_TYPE_FLOAT -> row.getDouble(column).toString()
            else -> "'" + row.getString(column).replace("'", "''") + "'"
        }

        /** Accepts only statements that fill the known tables. */
        fun parse(text: String): SqlDump {
            var version: Int? = null
            var isOpen = false
            val accepted = mutableListOf<String>()
            split(text.removePrefix("\uFEFF")).forEach { statement ->
                val table = TABLE_STATEMENT.matchEntire(statement)?.groupValues?.get(1)?.lowercase()
                when {
                    table in TABLES -> accepted += statement
                    table in INTERNAL_TABLES || IGNORED.matches(statement) -> Unit
                    BEGIN.matches(statement) -> isOpen = true
                    COMMIT.matches(statement) -> isOpen = false
                    else -> version = VERSION.matchEntire(statement)?.groupValues?.get(1)?.toInt()
                        ?: throw InvalidBackupException("Das ist keine Sicherung von Stempler.")
                }
            }
            if (isOpen) throw InvalidBackupException("Die Sicherung ist unvollständig.")
            if (accepted.isEmpty()) throw InvalidBackupException("Das ist keine Sicherung von Stempler.")
            // Dumps of other programs lack the version. Then the structure decides whether it fits.
            return SqlDump(version ?: DATABASE_VERSION, accepted)
        }

        /** Index of the quote that closes the text literal whose content begins at [start]. */
        private fun literalEnd(text: String, start: Int): Int {
            var end = text.indexOf('\'', start)
            while (end >= 0 && text.getOrNull(end + 1) == '\'') end = text.indexOf('\'', end + 2)
            if (end < 0) throw InvalidBackupException("Die Sicherung ist unvollständig.")
            return end
        }

        /**
         * SQLite 3.50 and later writes text with line breaks as unistr('...\u000a...'), which Android does not know.
         * Takes and returns the content of the literal, so quotes in it are doubled.
         */
        private fun decodeUnistr(content: String): String = UNISTR_ESCAPE.replace(content) { match ->
            val code = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toLongOrNull(16)
            when {
                match.value == "\\\\" -> "\\"
                code == null || code !in 1..Character.MAX_CODE_POINT -> throw InvalidBackupException("Die Sicherung ist beschädigt.")
                else -> String(Character.toChars(code.toInt())).replace("'", "''")
            }
        }

        /** Statements without the comments between them. Semicolons and comment signs inside of quotes are text. */
        private fun split(text: String): List<String> {
            val statements = mutableListOf<String>()
            val current = StringBuilder()
            fun skipTo(end: Int, length: Int) = if (end < 0) text.length else end + length
            var i = 0
            while (i < text.length) {
                val c = text[i]
                when {
                    text.startsWith("unistr('", i, ignoreCase = true) -> {
                        val start = i + "unistr('".length
                        val end = literalEnd(text, start)
                        if (text.getOrNull(end + 1) != ')') throw InvalidBackupException("Die Sicherung ist beschädigt.")
                        current.append('\'').append(decodeUnistr(text.substring(start, end))).append('\'')
                        i = end + 2
                    }
                    c == '\'' || c == '"' || c == '`' -> {
                        // A doubled quote stands for itself and is read as the end and a new start
                        val end = text.indexOf(c, i + 1)
                        if (end < 0) throw InvalidBackupException("Die Sicherung ist unvollständig.")
                        current.append(text, i, end + 1)
                        i = end + 1
                    }
                    text.startsWith("--", i) -> i = skipTo(text.indexOf('\n', i), 0)
                    text.startsWith("/*", i) -> i = skipTo(text.indexOf("*/", i), 2)
                    c == ';' -> {
                        statements += current.trim().toString()
                        current.clear()
                        i++
                    }
                    else -> {
                        current.append(c)
                        i++
                    }
                }
            }
            if (current.isNotBlank()) {
                throw InvalidBackupException(
                    if (statements.isEmpty()) "Das ist keine Sicherung von Stempler." else "Die Sicherung ist unvollständig."
                )
            }
            return statements.filter { it.isNotEmpty() }
        }
    }
}
