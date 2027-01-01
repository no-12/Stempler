package net.no_12.stempler.ui.components

import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import net.no_12.stempler.R
import net.no_12.stempler.data.model.WorkSession
import net.no_12.stempler.util.TimeUtils

@Composable
fun ForgottenWorkCard(session: WorkSession, onEnd: () -> Unit) = WarningCard(
    testTag = "forgotten_work_card",
    title = stringResource(R.string.forgotten_question),
    text = stringResource(R.string.forgotten_running, TimeUtils.formatDateAndTime(session.startTimeMillis))
) {
    Button(onClick = onEnd, modifier = Modifier.testTag("end_forgotten_work")) { Text(stringResource(R.string.forgotten_add_end)) }
}

@Composable
fun EstimatedEndCard(session: WorkSession, onEdit: () -> Unit, onConfirm: () -> Unit) = WarningCard(
    testTag = "estimated_end_card_${session.id}",
    title = stringResource(R.string.forgotten_title),
    text = stringResource(
            R.string.forgotten_estimate,
            TimeUtils.formatDateAndTime(session.startTimeMillis),
            session.endTimeMillis?.let(TimeUtils::formatDateAndTime).orEmpty()
        )
) {
    Button(onClick = onEdit, modifier = Modifier.testTag("edit_estimated_end_${session.id}")) { Text(stringResource(R.string.correct)) }
    OutlinedButton(onClick = onConfirm, modifier = Modifier.testTag("confirm_estimated_end_${session.id}")) { Text(stringResource(R.string.confirm_estimate)) }
}
