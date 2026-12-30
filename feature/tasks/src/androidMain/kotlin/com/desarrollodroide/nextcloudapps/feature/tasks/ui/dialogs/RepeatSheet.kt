package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.EVERY_DAY
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.WEEKEND
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.WORKDAYS
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.dayWith
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.daysName
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.monthName
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.positionText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.weekDayName
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat.Frequency
import com.desarrollodroide.nextcloudapps.tasks.R
import java.time.LocalDate
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Suppress("UNCHECKED_CAST")
private val RepeatSaver = listSaver<TaskRepeat, Any?>(
    save = {
        listOf(it.every.name, it.interval, it.weekDays, it.monthDays, it.months, it.position, it.count, it.until)
    },
    restore = {
        TaskRepeat(
            Frequency.valueOf(it[0] as String), it[1] as Int, it[2] as List<Int>, it[3] as List<Int>,
            it[4] as List<Int>, it[5] as Int?, it[6] as Int?, it[7] as Long?
        )
    }
)

/**
 * On which days a task comes back, and until when.
 *
 * @param initial null if it does not repeat yet.
 * @param day the one of the task, from which the rest is counted.
 * @param onSave null for it not to repeat.
 */
@Composable
internal fun RepeatSheet(
    initial: TaskRepeat?,
    day: TaskDate,
    onSave: (TaskRepeat?) -> Unit,
    onDismiss: () -> Unit
) {
    val start = LocalDate.ofEpochDay(day.epochDay)
    var repeat by rememberSaveable(stateSaver = RepeatSaver) {
        // Of one that is only understood in part, what is not would be saved as if it had been chosen.
        mutableStateOf(initial?.takeIf { it.isWhole } ?: TaskRepeat(Frequency.WEEK, interval = initial?.interval ?: 1))
    }
    TasksSheet(onDismiss, title = stringResource(R.string.tasks_repeat)) {
        if (initial?.isWhole == false) {
            Text(
                text = stringResource(R.string.tasks_repeat_partly),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HowOften(repeat) { repeat = it }
        when (repeat.every) {
            Frequency.WEEK -> WeekDays(repeat, start.dayOfWeek.value) { repeat = it }
            Frequency.MONTH -> DaysOfMonth(repeat, start) { repeat = it }
            Frequency.YEAR -> {
                Months(repeat, start.monthValue) { repeat = it }
                DaysOfMonth(repeat, start) { repeat = it }
            }
            else -> Unit
        }
        End(repeat, day) { repeat = it }
        Text(repeat.text(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            if (initial != null) {
                TextButton(onClick = { onSave(null) }, modifier = Modifier.testTag("tasks_repeat_stop")) {
                    Text(stringResource(R.string.tasks_repeat_stop))
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
            Button(onClick = { onSave(repeat) }, modifier = Modifier.testTag("tasks_repeat_save")) {
                Text(stringResource(UiR.string.common_save))
            }
        }
    }
}

@Composable
private fun HowOften(repeat: TaskRepeat, onChange: (TaskRepeat) -> Unit) {
    val options = listOf(
        Frequency.DAY to R.string.tasks_repeat_day, Frequency.WEEK to R.string.tasks_repeat_week,
        Frequency.MONTH to R.string.tasks_repeat_month, Frequency.YEAR to R.string.tasks_repeat_year
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (every, name) ->
            SegmentedButton(
                selected = repeat.every == every,
                // On which days it is of no use for another one.
                onClick = { onChange(TaskRepeat(every, repeat.interval, count = repeat.count, until = repeat.until)) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
                modifier = Modifier.testTag("tasks_repeat_${every.name.lowercase()}")
            ) { Text(stringResource(name), maxLines = 1) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.tasks_repeat_every), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Stepper(repeat.interval, 1..MOST) { onChange(repeat.copy(interval = it)) }
    }
}

@Composable
internal fun Stepper(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    IconButton(onClick = { onChange(value - 1) }, enabled = value > range.first) {
        Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.tasks_repeat_less))
    }
    Text(
        text = value.toString(),
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(min = 32.dp)
    )
    IconButton(
        onClick = { onChange(value + 1) },
        enabled = value < range.last,
        modifier = Modifier.testTag("tasks_stepper_more")
    ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.tasks_repeat_more)) }
}

/** @param own the day of the week of the task, which is the one if none is chosen. */
@Composable
private fun WeekDays(repeat: TaskRepeat, own: Int, onChange: (TaskRepeat) -> Unit) {
    val chosen = repeat.weekDays.ifEmpty { listOf(own) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (day in EVERY_DAY) {
            FilterChip(
                selected = day in chosen,
                onClick = {
                    val left = if (day in chosen) chosen - day else chosen + day
                    if (left.isNotEmpty()) onChange(repeat.copy(weekDays = left.sorted()))
                },
                label = { Text(weekDayName(day)) },
                modifier = Modifier.testTag("tasks_repeat_day_$day")
            )
        }
    }
}

@Composable
private fun Months(repeat: TaskRepeat, own: Int, onChange: (TaskRepeat) -> Unit) {
    val chosen = repeat.months.ifEmpty { listOf(own) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (month in 1..12) {
            FilterChip(
                selected = month in chosen,
                onClick = {
                    val left = if (month in chosen) chosen - month else chosen + month
                    if (left.isNotEmpty()) onChange(repeat.copy(months = left.sorted()))
                },
                label = { Text(monthName(month)) }
            )
        }
    }
}

/** The same day as the task, some days of the month, or one like "the first Monday". */
@Composable
private fun DaysOfMonth(repeat: TaskRepeat, start: LocalDate, onChange: (TaskRepeat) -> Unit) {
    // Without its months, a day of the month would be of all of them.
    fun months() =
        if (repeat.every == Frequency.YEAR) repeat.months.ifEmpty { listOf(start.monthValue) } else emptyList()
    val isOnThe = repeat.position != null
    val isOnDays = !isOnThe && repeat.monthDays.isNotEmpty()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !isOnThe && !isOnDays,
            onClick = { onChange(repeat.copy(monthDays = emptyList(), weekDays = emptyList(), position = null)) },
            label = { Text(stringResource(R.string.tasks_repeat_same_day)) }
        )
        FilterChip(
            selected = isOnDays,
            onClick = {
                onChange(
                    repeat.copy(
                        monthDays = listOf(start.dayOfMonth), weekDays = emptyList(), position = null, months = months()
                    )
                )
            },
            label = { Text(stringResource(R.string.tasks_repeat_on_days)) },
            modifier = Modifier.testTag("tasks_repeat_on_days")
        )
        FilterChip(
            selected = isOnThe,
            onClick = {
                onChange(
                    repeat.copy(
                        monthDays = emptyList(), weekDays = listOf(start.dayOfWeek.value),
                        position = (start.dayOfMonth - 1) / 7 + 1, months = months()
                    )
                )
            },
            label = { Text(stringResource(R.string.tasks_repeat_on_the)) },
            modifier = Modifier.testTag("tasks_repeat_on_the")
        )
    }
    if (isOnDays) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (day in 1..31) {
                FilterChip(
                    selected = day in repeat.monthDays,
                    onClick = {
                        val left = if (day in repeat.monthDays) repeat.monthDays - day else repeat.monthDays + day
                        if (left.isNotEmpty()) onChange(repeat.copy(monthDays = left.sorted()))
                    },
                    label = { Text(day.toString()) }
                )
            }
        }
    }
    repeat.position?.let { position ->
        val days = daysName(repeat.weekDays)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(
                text = positionText(position, "").trim(),
                options = listOf(1, 2, 3, 4, 5, -2, -1).map { it to positionText(it, "").trim() },
                chosen = position
            ) { onChange(repeat.copy(position = it)) }
            val sets = EVERY_DAY.map { listOf(it) } + listOf(EVERY_DAY, WORKDAYS, WEEKEND)
            Choice(
                text = days,
                options = sets.map { it to daysName(it) },
                chosen = repeat.weekDays
            ) { onChange(repeat.copy(weekDays = it)) }
        }
    }
}

@Composable
internal fun <T> Choice(text: String, options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected = true, onClick = { isOpen = true }, label = { Text(text) })
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            for ((option, name) in options) {
                AppDropdownMenuSelectableItem(name, selected = option == chosen, onClick = {
                    isOpen = false
                    onChoose(option)
                })
            }
        }
    }
}

@Composable
private fun End(repeat: TaskRepeat, day: TaskDate, onChange: (TaskRepeat) -> Unit) = Column {
    var isPicking by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.tasks_repeat_ends), fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = repeat.until == null && repeat.count == null,
            onClick = { onChange(repeat.copy(until = null, count = null)) },
            label = { Text(stringResource(R.string.tasks_repeat_never)) }
        )
        FilterChip(
            selected = repeat.until != null,
            onClick = { isPicking = true },
            label = {
                Text(
                    repeat.until?.let { TaskDate(it).dayWith("yMMMd") }
                        ?: stringResource(R.string.tasks_repeat_on_date)
                )
            }
        )
        FilterChip(
            selected = repeat.count != null,
            onClick = { onChange(repeat.copy(until = null, count = repeat.count ?: USUAL_TIMES)) },
            label = {
                Text(
                    repeat.count?.let { pluralStringResource(R.plurals.tasks_repeat_times, it, it) }
                        ?: stringResource(R.string.tasks_repeat_after)
                )
            },
            modifier = Modifier.testTag("tasks_repeat_count")
        )
    }
    repeat.count?.let { count ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stepper(count, 1..MOST) { onChange(repeat.copy(count = it)) }
        }
    }
    if (isPicking) {
        DayDialog(
            initial = repeat.until?.let { TaskDate(it) } ?: day,
            onPick = { onChange(repeat.copy(until = it.epochDay, count = null)) },
            onDismiss = { isPicking = false }
        )
    }
}

private const val MOST = 366
private const val USUAL_TIMES = 10
