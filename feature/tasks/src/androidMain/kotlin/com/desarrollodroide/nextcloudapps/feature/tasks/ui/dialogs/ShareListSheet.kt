package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.groupShape
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskListsUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Who sees a list, and who can write in it. */
@Composable
internal fun ShareListSheet(
    list: TaskList,
    state: TaskListsUiState,
    viewModel: TaskListsViewModel,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(list.id) { viewModel.openSharing(list.id) }
    // Whoever was looked for sees it now, and there is nobody else with that name.
    LaunchedEffect(state.sharees) { if (state.people.isEmpty()) query = "" }
    TasksSheet(onDismiss, title = list.name) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; viewModel.findPeople(it) },
            label = { Text(stringResource(R.string.tasks_share_search)) },
            singleLine = true,
            trailingIcon = if (state.isSearching) ({ Busy() }) else null,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("tasks_share_search")
        )
        if (query.isNotBlank()) {
            People(state.people) { index, person ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = !state.isBusy) { viewModel.share(list.id, person) }
                        .testTag("tasks_share_found_$index").padding(horizontal = 14.dp)
                ) { Person(person, Modifier.weight(1f)) }
            }
            if (state.people.isEmpty() && !state.isSearching) Text(stringResource(R.string.tasks_share_nobody_found))
        }
        state.error?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
        Text(stringResource(R.string.tasks_shared_with), fontWeight = FontWeight.SemiBold)
        val sharees = state.sharees
        when {
            sharees == null -> if (state.error == null) Busy()
            sharees.isEmpty() -> Text(stringResource(R.string.tasks_shared_with_nobody))
            else -> People(sharees) { _, person ->
                val canEdit = stringResource(R.string.tasks_share_can_edit, person.name)
                val remove = stringResource(R.string.tasks_share_remove, person.name)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp)) {
                    Person(person, Modifier.weight(1f))
                    Text(stringResource(UiR.string.common_can_edit), style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = person.canWrite,
                        onCheckedChange = { viewModel.share(list.id, person.copy(canWrite = it)) },
                        enabled = !state.isBusy,
                        modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = canEdit }
                    )
                    IconButton(onClick = { viewModel.stopSharing(list.id, person) }, enabled = !state.isBusy) {
                        Icon(Icons.Filled.Close, contentDescription = remove)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Busy() = CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)

@Composable
private fun People(people: List<ListSharee>, row: @Composable (index: Int, person: ListSharee) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        people.forEachIndexed { index, person ->
            val shape: Shape = groupShape(index, people.size)
            Surface(shape = shape, color = MaterialTheme.colorScheme.background) { row(index, person) }
        }
    }
}

@Composable
private fun Person(person: ListSharee, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.heightIn(min = 56.dp)
    ) {
        Icon(
            imageVector = when (person.kind) {
                ListSharee.Kind.PERSON -> Icons.Outlined.Person
                ListSharee.Kind.GROUP -> Icons.Outlined.Group
                ListSharee.Kind.TEAM -> Icons.Outlined.Groups
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column {
            Text(person.name, fontWeight = FontWeight.SemiBold)
            val kind = when (person.kind) {
                ListSharee.Kind.PERSON -> null
                ListSharee.Kind.GROUP -> R.string.tasks_group
                ListSharee.Kind.TEAM -> R.string.tasks_team
            }
            kind?.let {
                Text(
                    text = stringResource(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
