package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.DAY
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.HOUR
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.WEEK
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

private val RemindersSaver = listSaver<List<TaskReminder>, Any?>(
    save = { all -> all.flatMap { listOf(it.minutesBefore, it.isFromStart, it.at?.epochDay, it.at?.minuteOfDay) } },
    restore = { saved ->
        saved.chunked(4).map { (minutes, isFromStart, day, minute) ->
            TaskReminder(minutes as Int?, isFromStart as Boolean, (day as Long?)?.let { TaskDate(it, minute as Int?) })
        }
    }
)

/** The usual ones, as on the web. For a whole day, at nine in the morning. */
private val USUAL = listOf(0, 10, 30, HOUR, 2 * HOUR, DAY, 2 * DAY)
private val USUAL_FOR_A_DAY = listOf(0, 1, 2, 7).map { it * DAY - 9 * HOUR }

/**
 * @param dates the ones of the task: a reminder is counted from one of them.
 * @param onSave with the ones there were when it was opened, because there may be others by now.
 */
@Composable
internal fun RemindersSheet(
    initial: List<TaskReminder>,
    dates: TaskDates,
    now: TaskDate,
    onSave: (reminders: List<TaskReminder>, from: List<TaskReminder>) -> Unit,
    onDismiss: () -> Unit
) {
    val from by rememberSaveable(stateSaver = RemindersSaver) { mutableStateOf(initial) }
    var reminders by rememberSaveable(stateSaver = RemindersSaver) { mutableStateOf(initial) }
    var isFromStart by rememberSaveable { mutableStateOf(dates.due == null) }
    var isCustom by rememberSaveable { mutableStateOf(false) }
    var isMoment by rememberSaveable { mutableStateOf(false) }
    fun add(reminder: TaskReminder) { if (reminder !in reminders) reminders = reminders + reminder }

    TasksSheet(onDismiss, title = stringResource(R.string.tasks_reminders)) {
        Text(
            text = stringResource(R.string.tasks_reminders_who),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (reminders.isEmpty()) {
            Text(stringResource(R.string.tasks_reminder_none), fontWeight = FontWeight.SemiBold)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (reminder in reminders) {
                    val text = reminder.text(now, dates)
                    val name = stringResource(R.string.tasks_reminder_remove, text)
                    InputChip(
                        selected = true,
                        onClick = { reminders = reminders - reminder },
                        label = { Text(text) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null, Modifier.size(18.dp)) },
                        modifier = Modifier.semantics { contentDescription = name }
                    )
                }
            }
        }
        Text(stringResource(R.string.tasks_reminder_add), fontWeight = FontWeight.SemiBold)
        if (dates.start != null && dates.due != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(isFromStart, { isFromStart = true }, { Text(stringResource(R.string.tasks_start)) })
                FilterChip(!isFromStart, { isFromStart = false }, { Text(stringResource(R.string.tasks_due)) })
            }
        }
        val date = if (isFromStart) dates.start else dates.due
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (date != null) {
                // The one the text is for is chosen above already.
                val only = if (isFromStart) TaskDates(start = date) else TaskDates(due = date)
                for (minutes in if (date.minuteOfDay == null) USUAL_FOR_A_DAY else USUAL) {
                    val reminder = TaskReminder(minutes, isFromStart)
                    if (reminder !in reminders) {
                        SuggestionChip(
                            onClick = { add(reminder) },
                            label = { Text(reminder.text(now, only)) },
                            modifier = Modifier.testTag("tasks_reminder_$minutes")
                        )
                    }
                }
                SuggestionChip({ isCustom = true }, { Text(stringResource(R.string.tasks_reminder_custom)) })
            }
            SuggestionChip({ isMoment = true }, { Text(stringResource(R.string.tasks_reminder_at_moment)) })
        }
        if (isCustom && date != null) {
            CustomReminder { minutes -> isCustom = false; add(TaskReminder(minutes, isFromStart)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
            Button(onClick = { onSave(reminders, from) }, modifier = Modifier.testTag("tasks_reminders_save")) {
                Text(stringResource(UiR.string.common_save))
            }
        }
    }
    if (isMoment) {
        MomentDialogs(
            // Tomorrow at nine, as on the web.
            initial = TaskDate(now.epochDay + 1, 9 * HOUR),
            onPick = { add(TaskReminder(at = it)) },
            onDismiss = { isMoment = false }
        )
    }
}

/** So many hours before, or days after. */
@Composable
private fun CustomReminder(onAdd: (minutesBefore: Int) -> Unit) {
    var amount by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableStateOf(1) }
    var isAfter by rememberSaveable { mutableStateOf(false) }
    val units = listOf(
        1 to R.string.tasks_unit_minutes, HOUR to R.string.tasks_unit_hours, DAY to R.string.tasks_unit_days,
        WEEK to R.string.tasks_unit_weeks
    ).map { (minutes, name) -> minutes to stringResource(name) }
    val sides = listOf(false to R.string.tasks_reminder_before, true to R.string.tasks_reminder_after)
        .map { (after, name) -> after to stringResource(name) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = amount,
            onValueChange = { text -> amount = text.filter { it.isDigit() }.take(3) },
            label = { Text(stringResource(R.string.tasks_reminder_how_much)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(110.dp)
        )
        Choice(units.first { it.first == unit }.second, units, unit) { unit = it }
        Choice(sides.first { it.first == isAfter }.second, sides, isAfter) { isAfter = it }
    }
    val minutes = amount.toIntOrNull()?.let { it * unit }
    TextButton(onClick = { minutes?.let { onAdd(if (isAfter) -it else it) } }, enabled = minutes != null) {
        Text(stringResource(UiR.string.common_add))
    }
}

/** The day, and after it the time. */
@Composable
internal fun MomentDialogs(initial: TaskDate, onPick: (TaskDate) -> Unit, onDismiss: () -> Unit) {
    var day by rememberSaveable { mutableStateOf<Long?>(null) }
    val chosen = day
    if (chosen == null) {
        DayDialog(initial, onPick = { day = it.epochDay }, onDismiss = { if (day == null) onDismiss() })
    } else {
        TimeDialog(
            initial = initial.minuteOfDay ?: (9 * HOUR),
            onPick = { onPick(TaskDate(chosen, it)) },
            onDismiss = onDismiss
        )
    }
}
