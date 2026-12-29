package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSortBy
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The frame of every screen with tasks: a bar with its name, the content passing under it and what floats at the
 * bottom, which leaves room by itself for the navigation bar of the system.
 *
 * @param content gets the room to leave free around it.
 */
@Composable
internal fun TasksPane(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    hasBlur: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    belowTitle: @Composable () -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    floating: @Composable BoxScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) = AppPane(
    bar = {
        AppPaneBar(
            title = { PaneTitle(title, subtitle) },
            onBackClick = onBackClick,
            actions = actions,
            below = { belowTitle() }
        )
    },
    modifier = modifier,
    hasBlur = hasBlur,
    isUnderSystemBar = true
) { room ->
    val inner = PaddingValues(
        start = 16.dp, end = 16.dp,
        top = room.calculateTopPadding() + 8.dp, bottom = room.calculateBottomPadding() + 104.dp
    )
    Box(Modifier.fillMaxSize()) {
        if (onRefresh == null) content(inner) else PullToRefresh(isRefreshing, onRefresh, room) { content(inner) }
        floating()
    }
}

/** On one line each: the name of a list can be as long as its owner wants. */
@Composable
private fun PaneTitle(title: String, subtitle: String?) = Column {
    Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    subtitle?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** How the tasks of a screen are looked for and put in order. The search only takes room while it is being used. */
@Composable
internal fun SearchAndSort(
    isSearching: Boolean,
    onSearchClick: () -> Unit,
    state: TasksUiState,
    onSortBy: (TasksSortBy) -> Unit,
    onFilterClick: () -> Unit
) {
    if (!isSearching) {
        TopBarButton(
            Icons.Filled.Search, stringResource(UiR.string.common_search), onSearchClick,
            Modifier.testTag("tasks_search")
        )
    }
    if (state.tags.isNotEmpty()) {
        val isActive = state.tagFilter.isNotEmpty()
        TopBarButton(
            Icons.Outlined.FilterAlt, stringResource(R.string.tasks_filter_by_tags), onFilterClick,
            Modifier.testTag("tasks_filter"),
            count = state.tagFilter.size,
            contentColor = MaterialTheme.colorScheme.run { if (isActive) primary else onSurfaceVariant }
        )
    }
    Box {
        var isOpen by remember { mutableStateOf(false) }
        TopBarButton(
            Icons.AutoMirrored.Filled.Sort, stringResource(UiR.string.common_sort), { isOpen = true },
            Modifier.testTag("tasks_sort")
        )
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            TasksSortBy.entries.forEach { option ->
                val isChosen = option == state.sortBy
                val name = sortName(option)
                val reversed = stringResource(R.string.tasks_sort_reversed)
                AppDropdownMenuSelectableItem(
                    text = if (isChosen && state.isSortReversed) "$name · $reversed" else name,
                    selected = isChosen,
                    // The chosen one turns around, and stays open to see it.
                    onClick = { onSortBy(option); if (!isChosen) isOpen = false },
                    modifier = Modifier.testTag("tasks_sort_${option.name.lowercase()}")
                )
            }
            AppDropdownMenuDivider()
            Text(
                text = stringResource(R.string.tasks_sort_again),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun sortName(sortBy: TasksSortBy): String = stringResource(
    when (sortBy) {
        TasksSortBy.SMART -> R.string.tasks_sort_smart
        TasksSortBy.DUE -> R.string.tasks_sort_due
        TasksSortBy.START -> R.string.tasks_sort_start
        TasksSortBy.PRIORITY -> R.string.tasks_sort_priority
        TasksSortBy.CREATED -> R.string.tasks_sort_created
        TasksSortBy.MODIFIED -> R.string.tasks_sort_modified
        TasksSortBy.COMPLETED -> R.string.tasks_sort_completed
        TasksSortBy.TAGS -> R.string.tasks_sort_tags
        TasksSortBy.TITLE -> R.string.tasks_sort_title
        TasksSortBy.MANUAL -> R.string.tasks_sort_manual
    }
)

@Composable
internal fun SearchField(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    // Only when it is opened: coming back from a task must not bring the keyboard again.
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!hasAsked) { hasAsked = true; focus.requestFocus() } }
    BackHandler(onBack = onClose)
    TextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.tasks_search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(UiR.string.common_clear_search))
            }
        },
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .focusRequester(focus).testTag("tasks_search_field")
    )
}
