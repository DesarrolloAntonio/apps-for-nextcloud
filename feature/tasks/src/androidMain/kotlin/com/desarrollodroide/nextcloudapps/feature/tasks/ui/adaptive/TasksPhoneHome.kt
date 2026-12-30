package com.desarrollodroide.nextcloudapps.feature.tasks.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.SearchAndSort
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.SearchField
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TaskActions
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.TasksPane
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.components.dayWith
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs.TagFilterSheet
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TaskListsViewModel
import com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel.TasksViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.FloatingTab
import com.desarrollodroide.nextcloudapps.feature.ui.components.FloatingTabs
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The places of the bar at the bottom of a phone. */
internal enum class Tab(val view: TasksView?) { TODAY(TasksView.TODAY), WEEK(TasksView.WEEK), LISTS(null) }

@Composable
internal fun PhoneHome(
    state: TasksUiState,
    viewModel: TasksViewModel,
    actions: TaskActions,
    doing: ListsDoing,
    listsViewModel: TaskListsViewModel,
    tab: Tab,
    onTabClick: (Tab) -> Unit,
    onBackClick: () -> Unit,
    onPlaceClick: (Long) -> Unit,
    onTaskClick: (Long) -> Unit,
    onNewListClick: () -> Unit,
    onNewTaskClick: () -> Unit,
    onProblemsClick: () -> Unit
) {
    // From another tab, back goes to the first one, as in any app with a bar at the bottom.
    if (tab != Tab.TODAY) BackHandler { onTabClick(Tab.TODAY) }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var isFiltering by rememberSaveable { mutableStateOf(false) }
    val closeSearch = { isSearching = false; viewModel.search("") }
    TasksPane(
        title = when (tab) {
            Tab.TODAY -> stringResource(UiR.string.common_today)
            Tab.WEEK -> stringResource(R.string.tasks_next_7_days)
            Tab.LISTS -> stringResource(R.string.tasks_lists)
        },
        subtitle = when (tab) {
            Tab.TODAY -> state.now.dayWith("EEEEMMMMd")
            Tab.WEEK -> state.now.weekText()
            Tab.LISTS -> null
        },
        onBackClick = onBackClick,
        actions = {
            SearchAndSort(
                isSearching, onSearchClick = { isSearching = true }, state, viewModel::sortBy,
                viewModel::setSortAscending, onFilterClick = { isFiltering = true }
            )
        },
        belowTitle = { if (isSearching) SearchField(state.searchQuery, viewModel::search, closeSearch) },
        isRefreshing = state.isRefreshing,
        onRefresh = viewModel::refresh,
        floating = {
            TabsBar(
                tab,
                onTabClick = { isSearching = false; viewModel.search(""); onTabClick(it) },
                onNewTaskClick = onNewTaskClick.takeIf { state.writableLists.isNotEmpty() },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    ) { padding ->
        if (tab == Tab.LISTS && state.searchQuery.isBlank()) {
            TaskListsContent(
                state = state,
                // The ones of the bar at the bottom are always there.
                views = state.views - Tab.entries.mapNotNull { it.view }.toSet(),
                showsSelected = false,
                contentPadding = padding,
                onViewClick = { onPlaceClick(it.asPlace()) },
                onListClick = { onPlaceClick(it.id) },
                onNewListClick = onNewListClick,
                doing = doing,
                listsViewModel = listsViewModel
            )
        } else {
            Tasks(
                state, viewModel, actions, padding, onTaskClick,
                onTodayClick = { onTabClick(Tab.TODAY) },
                onProblemsClick = onProblemsClick
            )
        }
    }
    if (isFiltering) {
        TagFilterSheet(state.tags, state.tagFilter, viewModel::filterBy, onDismiss = { isFiltering = false })
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TabsBar(
    selected: Tab,
    onTabClick: (Tab) -> Unit,
    onNewTaskClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    @Composable
    fun tab(tab: Tab, icon: ImageVector, name: Int, testTag: String) =
        FloatingTab(icon, stringResource(name), selected == tab, { onTabClick(tab) }, testTag)

    FloatingTabs(
        tabs = listOf(
            tab(Tab.TODAY, Icons.Outlined.EventAvailable, UiR.string.common_today, "tasks_tab_today"),
            tab(Tab.WEEK, Icons.Outlined.CalendarMonth, R.string.tasks_next_7_days, "tasks_tab_week"),
            tab(Tab.LISTS, Icons.AutoMirrored.Outlined.FormatListBulleted, R.string.tasks_lists, "tasks_tab_lists")
        ),
        modifier = modifier.navigationBarsPadding().padding(bottom = 12.dp),
        floatingActionButton = onNewTaskClick?.let { onClick ->
            {
                FloatingToolbarDefaults.StandardFloatingActionButton(
                    onClick = onClick,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("tasks_new_task")
                ) { Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.tasks_new_task)) }
            }
        }
    )
}
