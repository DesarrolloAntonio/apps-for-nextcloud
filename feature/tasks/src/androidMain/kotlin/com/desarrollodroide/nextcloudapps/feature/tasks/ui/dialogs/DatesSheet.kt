package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive.Tab
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.fullText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.timeText
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The days that are one touch away, by how many are left for them. */
internal val QUICK_DAYS = listOf(
    UiR.string.common_today to 0,
    R.string.tasks_tomorrow to 1,
    R.string.tasks_next_week to 7
)

internal fun TaskDates.toSaved(): List<Any?> =
    listOf(start?.epochDay, start?.minuteOfDay, due?.epochDay, due?.minuteOfDay)

internal fun List<Any?>.toDates(): TaskDates {
    fun date(at: Int) = (this[at] as Long?)?.let { TaskDate(it, this[at + 1] as Int?) }
    return TaskDates(date(0), date(2))
}

private val DatesSaver = listSaver<TaskDates, Any?>(save = { it.toSaved() }, restore = { it.toDates() })

/** The calendar counts in universal time, whatever the zone of the device is. */
private const val DAY = 24 * 60 * 60 * 1_000L
private val TaskDate.millis: Long get() = epochDay * DAY

/**
 * When a task starts and when it is due. Both together, because one cannot be told in a way and the other in another:
 * see [TaskDates].
 *
 * @param startsWithStart which of the two is changed first.
 * @param onSave with the ones there were when it was opened, because there may be others by now.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatesSheet(
    initial: TaskDates,
    startsWithStart: Boolean,
    now: TaskDate,
    onSave: (dates: TaskDates, from: TaskDates) -> Unit,
    onDismiss: () -> Unit
) {
    val from by rememberSaveable(stateSaver = DatesSaver) { mutableStateOf(initial) }
    var dates by rememberSaveable(stateSaver = DatesSaver) { mutableStateOf(initial) }
    var isStart by rememberSaveable { mutableStateOf(startsWithStart) }
    var isPickingTime by rememberSaveable { mutableStateOf(false) }
    val date = if (isStart) dates.start else dates.due

    val calendar = rememberDatePickerState(
        initialSelectedDateMillis = date?.millis,
        initialDisplayedMonthMillis = (date ?: now).millis
    )
    fun set(new: TaskDate?) { dates = if (isStart) dates.withStart(new) else dates.withDue(new) }
    fun setDay(day: Long) = set(TaskDate(day, (date ?: dates.due ?: dates.start)?.minuteOfDay))

    // The calendar follows what is chosen outside it: the other date, one of the quick ones, or none.
    LaunchedEffect(date?.epochDay, isStart) {
        if (calendar.selectedDateMillis != date?.millis) calendar.selectedDateMillis = date?.millis
        date?.let { calendar.displayedMonthMillis = it.millis }
    }
    LaunchedEffect(calendar.selectedDateMillis) {
        val day = calendar.selectedDateMillis?.div(DAY)
        if (day != null && day != date?.epochDay) setDay(day)
    }

    TasksSheet(onDismiss, title = null, sidePadding = 16.dp) {
        Text(
            text = stringResource(R.string.tasks_dates),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
            Side(R.string.tasks_start, dates.start, now, isStart, Modifier.weight(1f)) { isStart = true }
            Side(R.string.tasks_due, dates.due, now, !isStart, Modifier.weight(1f)) { isStart = false }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, days) in QUICK_DAYS) {
                val day = now.epochDay + days
                FilterChip(
                    selected = date?.epochDay == day,
                    onClick = { setDay(day) },
                    label = { Text(stringResource(name)) }
                )
            }
        }
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.background) {
            DatePicker(
                state = calendar,
                title = null,
                headline = null,
                showModeToggle = false,
                colors = DatePickerDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        val hasDate = dates.start != null || dates.due != null
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .toggleable(
                    value = dates.isAllDay,
                    enabled = hasDate,
                    role = Role.Switch,
                    onValueChange = { dates = dates.withTime(if (it) null else MORNING) }
                )
                .heightIn(min = 48.dp).padding(horizontal = 4.dp).testTag("tasks_all_day")
        ) {
            Text(stringResource(R.string.tasks_all_day), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Switch(checked = dates.isAllDay, onCheckedChange = null, enabled = hasDate)
        }
        date?.timeText()?.let { time ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(stringResource(R.string.tasks_time), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { isPickingTime = true }, modifier = Modifier.testTag("tasks_time")) {
                    Text(time, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Row {
            TextButton(onClick = { set(null) }, enabled = date != null) {
                Text(stringResource(R.string.tasks_remove_date))
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = { onSave(dates, from) }, modifier = Modifier.testTag("tasks_save_dates")) {
                Text(stringResource(UiR.string.common_save))
            }
        }
    }

    if (isPickingTime && date != null) {
        TimeDialog(
            initial = date.minuteOfDay ?: MORNING,
            onPick = { set(date.copy(minuteOfDay = it)) },
            onDismiss = { isPickingTime = false }
        )
    }
}

/** What a date that gets a time starts with: nine in the morning. */
private const val MORNING = 9 * 60

@Composable
private fun Side(
    name: Int,
    date: TaskDate?,
    now: TaskDate,
    isSelected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) colors.primaryContainer else colors.background,
        contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        modifier = modifier
    ) {
        Column(
            Modifier.selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(stringResource(name), style = MaterialTheme.typography.labelMedium)
            Text(
                text = date?.fullText(now) ?: stringResource(R.string.tasks_none),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Only a day, for the whole of it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDialog(initial: TaskDate, onPick: (TaskDate) -> Unit, onDismiss: () -> Unit) {
    val calendar = rememberDatePickerState(initialSelectedDateMillis = initial.millis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    calendar.selectedDateMillis?.let { onPick(TaskDate(it / DAY)) }
                    onDismiss()
                }
            ) { Text(stringResource(UiR.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    ) { DatePicker(calendar) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(initial: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val clock = rememberTimePickerState(
        initialHour = initial / 60,
        initialMinute = initial % 60,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tasks_time)) },
        text = { TimePicker(clock) },
        confirmButton = {
            TextButton(onClick = { onPick(clock.hour * 60 + clock.minute); onDismiss() }) {
                Text(stringResource(UiR.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    )
}
