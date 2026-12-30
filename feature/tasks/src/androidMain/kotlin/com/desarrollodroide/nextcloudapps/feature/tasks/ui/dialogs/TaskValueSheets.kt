package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.ListName
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.groupShape
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.shownTitle
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskRow
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlin.math.roundToInt

@Composable
internal fun SheetButtons(onSave: () -> Unit, onDismiss: () -> Unit, saveTag: String, canSave: Boolean = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        Button(onClick = onSave, enabled = canSave, modifier = Modifier.testTag(saveTag)) {
            Text(stringResource(UiR.string.common_save))
        }
    }
}

/** How much of the task is done. With all of it, it is done. */
@Composable
internal fun ProgressSheet(initial: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var percent by rememberSaveable { mutableFloatStateOf(initial.toFloat()) }
    val name = stringResource(R.string.tasks_progress)
    TasksSheet(onDismiss, title = name) {
        Text(
            text = stringResource(R.string.tasks_percent, percent.roundToInt()),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Slider(
            value = percent,
            onValueChange = { percent = it },
            valueRange = 0f..100f,
            modifier = Modifier.semantics { contentDescription = name }.testTag("tasks_progress_slider")
        )
        SheetButtons({ onSave(percent.roundToInt()) }, onDismiss, "tasks_progress_save")
    }
}

/** One line of the task: where it is, or its page. Empty takes it away. */
@Composable
internal fun LineSheet(
    title: String,
    hint: String,
    initial: String,
    isAddress: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    TasksSheet(onDismiss, title = title) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.replace('\n', ' ') },
            label = { Text(hint) },
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (isAddress) KeyboardType.Uri else KeyboardType.Text, imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSave(text) }),
            modifier = Modifier.fillMaxWidth().focusRequester(rememberFirstFocus()).testTag("tasks_line")
        )
        SheetButtons({ onSave(text) }, onDismiss, "tasks_line_save")
    }
}

/** Which task to put another one in. @param options see `TasksViewModel.parentsFor`. */
@Composable
internal fun ParentSheet(options: List<TaskRow>, onPick: (taskId: Long) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    TasksSheet(onDismiss, title = stringResource(R.string.tasks_put_inside), isScrollable = false) {
        if (options.isEmpty()) {
            Text(stringResource(R.string.tasks_no_other_task))
            return@TasksSheet
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.tasks_search_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("tasks_parent_search")
        )
        val shown = options.filter { it.task.title.contains(query.trim(), ignoreCase = true) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.heightIn(max = 460.dp)) {
            itemsIndexed(shown, key = { _, row -> row.task.id }) { index, row ->
                Surface(shape = groupShape(index, shown.size), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.fillMaxWidth().clickable { onPick(row.task.id) }
                            .testTag("tasks_parent_${row.task.id}")
                            // Looking for one, the ones it is inside of may not be there.
                            .padding(start = (16 + if (query.isBlank()) 20 * row.depth else 0).dp, end = 16.dp)
                            .padding(vertical = 12.dp)
                    ) {
                        Text(row.task.shownTitle(), fontWeight = FontWeight.SemiBold)
                        row.list?.let { ListName(it) }
                    }
                }
            }
        }
    }
}

/** The tasks that have all of them are the ones that are seen. */
@Composable
internal fun TagFilterSheet(
    tags: List<String>,
    chosen: Set<String>,
    onChange: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) = TasksSheet(onDismiss, title = stringResource(R.string.tasks_filter_by_tags)) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (tag in tags) {
            FilterChip(
                selected = tag in chosen,
                onClick = { onChange(if (tag in chosen) chosen - tag else chosen + tag) },
                label = { Text(tag) },
                modifier = Modifier.testTag("tasks_filter_$tag")
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = { onChange(emptySet()) }, enabled = chosen.isNotEmpty()) {
            Text(stringResource(R.string.tasks_filter_clear))
        }
        Button(onClick = onDismiss, modifier = Modifier.testTag("tasks_filter_close")) {
            Text(stringResource(UiR.string.common_close))
        }
    }
}
