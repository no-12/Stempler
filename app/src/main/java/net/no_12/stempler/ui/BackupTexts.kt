package net.no_12.stempler.ui

import net.no_12.stempler.R
import net.no_12.stempler.data.backup.AutoBackupFailure
import net.no_12.stempler.data.backup.BackupProblem
import net.no_12.stempler.data.backup.BackupWarning
import net.no_12.stempler.data.backup.EntryProblem
import net.no_12.stempler.data.model.BackupData
import net.no_12.stempler.util.TimeUtils

val BackupProblem.text: UiText
    get() = when (this) {
        BackupProblem.NotABackup -> textOf(R.string.import_not_a_backup)
        BackupProblem.Incomplete -> textOf(R.string.import_incomplete)
        BackupProblem.Damaged -> textOf(R.string.import_damaged)
        BackupProblem.Unreadable -> textOf(R.string.import_unreadable)
        BackupProblem.TooLarge -> textOf(R.string.import_too_large)
        BackupProblem.NewerVersion -> textOf(R.string.import_newer_version)
        BackupProblem.TestVersion -> textOf(R.string.import_test_version)
        BackupProblem.WrongStructure -> textOf(R.string.import_wrong_structure)
        BackupProblem.SeveralRunningSessions -> textOf(R.string.import_several_running)
        BackupProblem.SamePeriodStart -> textOf(R.string.import_same_period_start)
        BackupProblem.SeveralHomes -> textOf(R.string.import_several_homes)
        BackupProblem.SameLocationName -> textOf(R.string.import_same_place_name)
        is BackupProblem.InEntry -> textOf(R.string.import_entry_problem, table, id, problem.text)
    }

private val EntryProblem.text: UiText
    get() = when (this) {
        is EntryProblem.InvalidValue -> textOf(R.string.entry_invalid_value, column)
        is EntryProblem.UnknownValue -> textOf(R.string.entry_unknown_value, column)
        EntryProblem.InvalidDate -> textOf(R.string.entry_invalid_date)
        EntryProblem.EndBeforeStart -> textOf(R.string.entry_end_before_start)
        EntryProblem.InvalidPaidOutHours -> textOf(R.string.entry_invalid_paid_out)
        EntryProblem.InvalidExpiry -> textOf(R.string.entry_invalid_expiry)
        EntryProblem.InvalidWorkDays -> textOf(R.string.entry_invalid_work_days)
        EntryProblem.MissingPeriod -> textOf(R.string.entry_missing_period)
        EntryProblem.MissingLocation -> textOf(R.string.entry_missing_place)
    }

val BackupWarning.text: UiText
    get() = textOf(
        when (kind) {
            BackupWarning.Kind.OVERLAP -> R.string.import_overlaps
            BackupWarning.Kind.END_BEFORE_START -> R.string.import_end_before_start
            BackupWarning.Kind.PAUSE_TOO_LONG -> R.string.import_pause_too_long
            BackupWarning.Kind.DATE_MISMATCH -> R.string.import_date_mismatch
        },
        count
    )

val AutoBackupFailure.text: UiText
    get() = textOf(
        when (this) {
            AutoBackupFailure.FOLDER_UNREACHABLE -> R.string.backup_folder_unreachable
            AutoBackupFailure.PASSWORD_UNREADABLE -> R.string.backup_password_unreadable
            AutoBackupFailure.TOO_LARGE -> R.string.backup_too_large
            AutoBackupFailure.NOT_WRITTEN -> R.string.backup_not_written
            AutoBackupFailure.NOT_READ -> R.string.backup_not_read
        }
    )

fun summaryOf(data: BackupData): UiText {
    val dates = data.sessions.map { it.date }
    val sessions =
        if (dates.isEmpty()) textOf(R.string.import_sessions, 0)
        else textOf(R.string.import_sessions_in_range, dates.size, TimeUtils.formatShortDate(dates.min()), TimeUtils.formatShortDate(dates.max()))
    return listOf(
        sessions, textOf(R.string.import_absences, data.absences.size), textOf(R.string.import_places, data.locations.size)
    ).joined("\n")
}
