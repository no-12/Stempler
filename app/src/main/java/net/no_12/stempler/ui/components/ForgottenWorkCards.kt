package net.no_12.stempler.ui.components

import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils

private fun dateAndTime(millis: Long) =
    TimeUtils.formatDate(millis) + ", " + TimeUtils.formatTime(millis)

/** For a session that is still running although the user has probably gone home long ago. */
@Composable
fun ForgottenWorkCard(session: WorkSession, onEnd: () -> Unit) = WarningCard(
    testTag = "forgotten_work_card",
    title = "Ausstempeln vergessen?",
    text = "Du bist seit ${dateAndTime(session.startTimeMillis)} Uhr eingestempelt."
) {
    Button(onClick = onEnd, modifier = Modifier.testTag("end_forgotten_work")) { Text("Ende nachtragen") }
}

/** Asks to check the end of [session], which the app had to estimate. */
@Composable
fun EstimatedEndCard(session: WorkSession, onEdit: () -> Unit, onConfirm: () -> Unit) = WarningCard(
    testTag = "estimated_end_card_${session.id}",
    title = "Ausstempeln vergessen",
    text = "Beginn: ${dateAndTime(session.startTimeMillis)} Uhr\n" +
        "Geschätztes Ende: ${session.endTimeMillis?.let(::dateAndTime)} Uhr"
) {
    Button(onClick = onEdit, modifier = Modifier.testTag("edit_estimated_end_${session.id}")) { Text("Korrigieren") }
    OutlinedButton(onClick = onConfirm, modifier = Modifier.testTag("confirm_estimated_end_${session.id}")) { Text("Stimmt so") }
}
