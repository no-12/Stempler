package net.no_12.stempler

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import net.no_12.stempler.data.StoredTexts
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.Absence
import net.no_12.stempler.data.model.AbsenceType
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.ui.UiText
import net.no_12.stempler.ui.components.EntryActions
import net.no_12.stempler.ui.resolve
import net.no_12.stempler.util.Dates

fun absences(from: String, to: String = from, type: AbsenceType = AbsenceType.URLAUB, half: Boolean = false): List<Absence> =
    Dates.daysBetween(from, to).mapIndexed { index, day -> Absence(index + 1L, day, type, half) }

fun entryActions(
    onUpdateSession: (before: WorkSession, after: WorkSession) -> Unit = { _, _ -> },
    onUpdateAbsence: (Absence) -> Unit = {},
    onDeleteAbsence: (Long) -> Unit = {}
) = EntryActions(onUpdateSession, onDeleteSession = {}, onUpdateAbsence, onDeleteAbsence)

private val resources get() = ApplicationProvider.getApplicationContext<Context>().resources

val UiText.string: String get() = resolve(resources)

fun testRepository(db: WorkDatabase) = WorkRepository(db, StoredTexts(resources))
