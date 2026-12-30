package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.SearchAndSort
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.SearchField
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskActions
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TasksPane
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TasksSections
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.dayWith
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.text
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.TagFilterSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.tasks.R

/** What is open from the lists: one of them, or a view of all. */
@Composable
internal fun TasksOfPlace(
    state: TasksUiState,
    viewModel: TasksViewModel,
    actions: TaskActions,
    doing: ListsDoing,
    listsViewModel: TaskListsViewModel,
    onBackClick: (() -> Unit)?,
    onTaskClick: (Long) -> Unit,
    onTodayClick: () -> Unit,
    onNewTaskClick: () -> Unit,
    onProblemsClick: () -> Unit
) {
    var isSearching by rememberSaveable(state.view, state.listId) { mutableStateOf(false) }
    var isFiltering by rememberSaveable { mutableStateOf(false) }
    val closeSearch = { isSearching = false; viewModel.search("") }
    val list = state.list.takeIf { state.view == TasksView.LIST }
    TasksPane(
        title = list?.name ?: viewName(state.view),
        subtitle = when {
            list != null -> {
                val open = state.listCounts[list.id] ?: 0
                val count = pluralStringResource(R.plurals.tasks_open_count, open, open)
                listOfNotNull(list.ownerName, count).joinToString(" · ")
            }
            state.view == TasksView.TODAY -> state.now.dayWith("EEEEMMMMd")
            state.view == TasksView.WEEK -> state.now.weekText()
            else -> null
        },
        onBackClick = onBackClick,
        actions = {
            SearchAndSort(
                isSearching, onSearchClick = { isSearching = true }, state, viewModel::sortBy,
                viewModel::setSortAscending, onFilterClick = { isFiltering = true }
            )
            list?.let { ListMenuButton(it, doing, listsViewModel) }
        },
        belowTitle = { if (isSearching) SearchField(state.searchQuery, viewModel::search, closeSearch) },
        isRefreshing = state.isRefreshing,
        onRefresh = viewModel::refresh,
        floating = {
            // Nothing new is already done, and a list to read only takes nothing.
            val takesNew = state.view != TasksView.COMPLETED && list?.canWrite != false
            if (takesNew && state.writableLists.isNotEmpty()) {
                AppCreateFab(
                    contentDescription = stringResource(R.string.tasks_new_task),
                    onClick = onNewTaskClick,
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp)
                        .testTag("tasks_new_task")
                )
            }
        }
    ) { padding ->
        val locked = list?.takeIf { !it.canWrite }
        Tasks(state, viewModel, actions, padding, onTaskClick, onTodayClick, onProblemsClick, locked)
    }
    if (isFiltering) {
        TagFilterSheet(state.tags, state.tagFilter, viewModel::filterBy, onDismiss = { isFiltering = false })
    }
}

@Composable
private fun ListMenuButton(list: TaskList, doing: ListsDoing, viewModel: TaskListsViewModel) = Box {
    var isOpen by remember { mutableStateOf(false) }
    TopBarButton(
        Icons.Filled.MoreVert, stringResource(R.string.tasks_list_options, list.name), { isOpen = true },
        Modifier.testTag("tasks_list_menu")
    )
    ListMenu(isOpen, list, doing, viewModel) { isOpen = false }
}

@Composable
internal fun Tasks(
    state: TasksUiState,
    viewModel: TasksViewModel,
    actions: TaskActions,
    padding: PaddingValues,
    onTaskClick: (Long) -> Unit,
    onTodayClick: () -> Unit,
    onProblemsClick: () -> Unit,
    /** The list that is being looked at, if it cannot be changed. */
    locked: TaskList? = null
) {
    val isSearch = state.searchQuery.isNotBlank()
    val hasHeader = state.problems.isNotEmpty() || locked != null || state.tagFilter.isNotEmpty()
    val header: (@Composable () -> Unit)? = if (!hasHeader) null else ({
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
            if (state.tagFilter.isNotEmpty()) FilteringBy(state.tagFilter, viewModel::filterBy)
            if (state.problems.isNotEmpty()) ProblemsNotice(state.problems.size, onProblemsClick)
            locked?.let { ReadOnlyNotice(it) }
        }
    })
    if (state.sections.isEmpty()) {
        // It scrolls although there is nothing, so that it can be pulled to refresh.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)
        ) {
            header?.invoke()
            // With nothing on the device yet, it is not known that there is nothing.
            if (state.isLoading && !isSearch && (state.counts[TasksView.ALL] ?: 0) == 0) {
                CircularProgressIndicator(Modifier.padding(top = 160.dp))
                return@Column
            }
            Text(
                text = stringResource(
                    when {
                        isSearch -> R.string.tasks_nothing_found
                        state.tagFilter.isNotEmpty() -> R.string.tasks_nothing_with_tags
                        state.view == TasksView.TODAY -> R.string.tasks_nothing_today
                        state.view == TasksView.WEEK -> R.string.tasks_nothing_this_week
                        state.view == TasksView.IMPORTANT -> R.string.tasks_nothing_important
                        state.view == TasksView.CURRENT -> R.string.tasks_nothing_current
                        state.view == TasksView.COMPLETED -> R.string.tasks_nothing_completed
                        else -> R.string.tasks_nothing_here
                    }
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 160.dp)
            )
        }
        return
    }
    // Each place has its own height. The results of a search begin again with each letter.
    val scroll = key(state.view, state.listId, isSearch) { rememberLazyListState() }
    var lastQuery by rememberSaveable { mutableStateOf(state.searchQuery) }
    LaunchedEffect(state.searchQuery) {
        if (isSearch && state.searchQuery != lastQuery) scroll.scrollToItem(0)
        lastQuery = state.searchQuery
    }
    TasksSections(
        sections = state.sections,
        state = scroll,
        view = if (isSearch) TasksView.ALL else state.view,
        now = state.now,
        contentPadding = padding,
        onTaskClick = onTaskClick,
        actions = actions,
        selectedTaskId = state.openTask?.task?.id,
        onTodayClick = onTodayClick,
        header = header,
        onPutInPlace = (viewModel::putInPlace).takeIf { state.canArrange }
    )
}

/** Why there are fewer tasks than there should be. Touching a tag stops filtering by it. */
@Composable
private fun FilteringBy(tags: Set<String>, onChange: (Set<String>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (tag in tags) {
            val name = stringResource(R.string.tasks_remove_tag, tag)
            InputChip(
                selected = true,
                onClick = { onChange(tags - tag) },
                label = { Text(tag) },
                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null, Modifier.size(18.dp)) },
                modifier = Modifier.semantics { contentDescription = name }
            )
        }
    }
}

@Composable
private fun ProblemsNotice(count: Int, onClick: () -> Unit) {
    val accent = ExpressiveAccent.Rose.colors()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = accent.container,
        contentColor = accent.onContainer,
        modifier = Modifier.fillMaxWidth().testTag("tasks_problems")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Icon(Icons.Outlined.CloudOff, contentDescription = null)
            Text(
                text = pluralStringResource(R.plurals.tasks_need_you, count, count),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** Why nothing can be changed: the list is only to read, or the task is private and of somebody else. */
@Composable
internal fun ReadOnlyNotice(list: TaskList?) {
    val accent = ExpressiveAccent.Gold.colors()
    val owner = list?.ownerName.orEmpty()
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = accent.container,
        contentColor = accent.onContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null)
            Text(
                text = when {
                    owner.isEmpty() -> stringResource(R.string.tasks_read_only_own)
                    list?.canWrite == true -> stringResource(R.string.tasks_private_task, owner)
                    else -> stringResource(R.string.tasks_read_only_list, owner)
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

internal fun TaskDate.weekText(): String = "${dayWith("MMMMd")} – ${TaskDate(epochDay + 6).dayWith("MMMMd")}"
