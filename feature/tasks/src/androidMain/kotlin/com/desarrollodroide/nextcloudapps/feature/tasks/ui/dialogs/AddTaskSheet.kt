package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.fullText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.priorityText
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.shownColor
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDraft
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull

internal val TaskDraftSaver = listSaver<TaskDraft, Any?>(
    save = { listOf(it.text, it.listId, it.priority, it.parentId) + it.dates.toSaved() },
    restore = { TaskDraft(it[0] as String, it[1] as Long?, it.drop(4).toDates(), it[2] as Int, it[3] as Long?) }
)

/**
 * Writes a task down in one go. Everything but its title has something already, which is seen and changed here.
 *
 * @param parentTitle the task it goes inside of, whose list is the only one it can be in.
 * @param onAdd with `opens`, to go on with what is not here.
 * @param onAddEach one for each line, when several are pasted.
 */
@Composable
internal fun AddTaskSheet(
    initial: TaskDraft,
    lists: List<TaskList>,
    parentTitle: String?,
    now: TaskDate,
    onAdd: (draft: TaskDraft, opens: Boolean) -> Unit,
    onAddEach: (draft: TaskDraft) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by rememberSaveable(stateSaver = TaskDraftSaver) { mutableStateOf(initial) }
    var isEach by rememberSaveable { mutableStateOf(true) }
    val lines = draft.lines
    val isSeveral = lines.size > 1
    fun add(opens: Boolean) {
        when {
            isSeveral && isEach -> onAddEach(draft)
            draft.isReady -> onAdd(draft.copy(text = draft.text.replace('\n', ' ')), opens)
        }
    }
    TasksSheet(onDismiss) {
        TitleField(
            label = parentTitle?.let { stringResource(R.string.tasks_new_task_inside, it) }
                ?: stringResource(R.string.tasks_new_task),
            text = draft.text,
            onTextChange = { draft = draft.copy(text = it) },
            onDone = { add(opens = false) }
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val ink = MaterialTheme.colorScheme.onSurfaceVariant
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Label,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = draft.tags.joinToString(", ").ifEmpty { stringResource(R.string.tasks_tags_hint) },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (draft.tags.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
                color = ink
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateChip(draft, now) { draft = it }
            if (parentTitle == null) ListChip(draft, lists) { draft = it }
            PriorityChip(draft) { draft = it }
        }
        if (isSeveral) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .toggleable(value = isEach, role = Role.Switch, onValueChange = { isEach = it })
                    .testTag("tasks_each_line")
            ) {
                Text(
                    stringResource(R.string.tasks_one_for_each_line), Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold
                )
                Switch(checked = isEach, onCheckedChange = null)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
            if (!isSeveral || !isEach) {
                TextButton(onClick = { add(opens = true) }, enabled = draft.isReady) {
                    Text(stringResource(R.string.tasks_more_details))
                }
            }
            Button(
                onClick = { add(opens = false) },
                enabled = draft.isReady,
                modifier = Modifier.testTag("tasks_add")
            ) {
                Text(
                    if (isSeveral && isEach) pluralStringResource(R.plurals.tasks_add_several, lines.size, lines.size)
                    else stringResource(UiR.string.common_add)
                )
            }
        }
    }
}

@Composable
private fun TitleField(label: String, text: String, onTextChange: (String) -> Unit, onDone: () -> Unit) {
    val focus = rememberFirstFocus()
    TextField(
        value = text,
        // A line of its own only comes with what is pasted: the key for it is the one to finish.
        onValueChange = { new -> if (new == "$text\n") onDone() else onTextChange(new) },
        label = { Text(label) },
        placeholder = { Text(stringResource(R.string.tasks_new_task_hint)) },
        textStyle = MaterialTheme.typography.titleLarge,
        maxLines = 8,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("tasks_new_task_title")
    )
}

@Composable
private fun DateChip(draft: TaskDraft, now: TaskDate, onChange: (TaskDraft) -> Unit) {
    var isPicking by rememberSaveable { mutableStateOf(false) }
    val due = draft.dates.due
    val text = due?.fullText(now) ?: stringResource(R.string.tasks_no_date)
    MenuChip(
        text = text,
        description = stringResource(R.string.tasks_choose_date, text),
        isSet = due != null,
        testTag = "tasks_new_task_date",
        icon = { Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp)) }
    ) { close ->
        for ((name, days) in QUICK_DAYS) {
            val day = TaskDate(now.epochDay + days)
            AppDropdownMenuSelectableItem(
                text = stringResource(name),
                selected = due == day,
                onClick = { onChange(draft.copy(dates = draft.dates.withDue(day))); close() }
            )
        }
        AppDropdownMenuSelectableItem(
            text = stringResource(R.string.tasks_no_date),
            selected = due == null,
            onClick = { onChange(draft.copy(dates = draft.dates.withDue(null))); close() }
        )
        AppDropdownMenuSelectableItem(
            text = stringResource(R.string.tasks_pick_a_date),
            selected = false,
            onClick = { isPicking = true; close() }
        )
    }
    if (isPicking) {
        DayDialog(
            initial = due ?: now,
            onPick = { onChange(draft.copy(dates = draft.dates.withDue(it))) },
            onDismiss = { isPicking = false }
        )
    }
}

@Composable
private fun ListChip(draft: TaskDraft, lists: List<TaskList>, onChange: (TaskDraft) -> Unit) {
    val list = lists.firstOrNull { it.id == draft.listId }
    val text = list?.name ?: stringResource(R.string.tasks_lists)
    MenuChip(
        text = text,
        description = stringResource(R.string.tasks_choose_list, text),
        isSet = false,
        testTag = "tasks_new_task_list",
        icon = list?.let { { Box(Modifier.size(12.dp).background(it.shownColor(), CircleShape)) } }
    ) { close ->
        for (option in lists) {
            AppDropdownMenuSelectableItem(
                text = option.ownerName?.let { "${option.name} · $it" } ?: option.name,
                selected = option.id == draft.listId,
                onClick = { onChange(draft.copy(listId = option.id)); close() }
            )
        }
    }
}

@Composable
private fun PriorityChip(draft: TaskDraft, onChange: (TaskDraft) -> Unit) {
    val name = stringResource(R.string.tasks_priority)
    val value = if (draft.priority == 0) stringResource(R.string.tasks_none) else priorityText(draft.priority)
    MenuChip(
        text = if (draft.priority == 0) name else value,
        description = stringResource(R.string.tasks_choose_priority, value),
        isSet = draft.priority != 0,
        testTag = "tasks_new_task_priority",
        icon = { Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(18.dp)) }
    ) { close ->
        PriorityOptions(draft.priority) { onChange(draft.copy(priority = it)); close() }
    }
}

/** @param isSet whether it has something that a task does not have by itself. */
@Composable
private fun MenuChip(
    text: String,
    description: String,
    isSet: Boolean,
    testTag: String,
    icon: (@Composable () -> Unit)?,
    menu: @Composable (close: () -> Unit) -> Unit
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = isSet,
            onClick = { isOpen = true },
            label = { Text(text) },
            leadingIcon = icon,
            modifier = Modifier.testTag(testTag).semantics { contentDescription = description }
        )
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) { menu { isOpen = false } }
    }
}

/** The ones the web can choose. Another one that comes from outside is shown as the closest of them. */
@Composable
internal fun PriorityOptions(priority: Int, onPick: (Int) -> Unit) {
    for (option in listOf(1, 5, 9)) {
        AppDropdownMenuSelectableItem(
            text = priorityText(option),
            selected = priority != 0 && priorityText(priority) == priorityText(option),
            onClick = { onPick(option) }
        )
    }
    AppDropdownMenuSelectableItem(
        text = stringResource(R.string.tasks_none),
        selected = priority == 0,
        onClick = { onPick(0) }
    )
}
