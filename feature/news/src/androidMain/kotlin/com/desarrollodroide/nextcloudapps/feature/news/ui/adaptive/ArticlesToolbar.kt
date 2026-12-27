package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.compactCount
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.label
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.FloatingTab
import com.desarrollodroide.nextcloudapps.feature.ui.components.FloatingTabs
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch

/**
 * The three filters, the order and "Mark all as read".
 *
 * It has no blur of its own: [FloatingTabs] brings its container, and a blurred bar behind would paint it twice.
 *
 * @param onMarkAll null when there is nothing to mark.
 */
@Composable
internal fun ArticlesToolbar(
    state: NewsUiState,
    activeFilter: NewsFilter,
    actions: NewsArticlesActions,
    listState: LazyListState,
    onMarkAll: (() -> Unit)?
) {
    val scope = rememberCoroutineScope()
    val scrollToTop: () -> Unit = { scope.launch { listState.scrollToItem(0) } }
    val unreadCount = state.unreadInList
    val starredCount = state.starredInList
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        FloatingTabs(
            tabs = NewsFilter.entries.map { filter ->
                FloatingTab(
                    icon = filter.icon,
                    label = filter.tabLabel(unreadCount, starredCount),
                    selected = filter == activeFilter,
                    onClick = {
                        actions.onFilterChange(filter)
                        // Over the whole account it is another list, and the screen already takes it to the top.
                        if (!state.isWholeAccount) scrollToTop()
                    }
                )
            },
            actions = {
                SortButton(
                    selected = state.settings.sortOption,
                    onSelect = {
                        actions.onSortChange(it)
                        scrollToTop()
                    }
                )
                IconButton(onClick = { onMarkAll?.invoke() }, enabled = onMarkAll != null) {
                    Icon(
                        imageVector = Icons.Outlined.DoneAll,
                        contentDescription = stringResource(R.string.news_mark_all_as_read)
                    )
                }
            }
        )
    }
}

private val NewsFilter.icon
    get() = when (this) {
        NewsFilter.ALL -> Icons.Outlined.Inbox
        NewsFilter.UNREAD -> Icons.Outlined.MarkEmailUnread
        NewsFilter.STARRED -> Icons.Outlined.StarOutline
    }

/** The name of the filter, with how many articles it has if there are any. */
@Composable
private fun NewsFilter.tabLabel(unreadCount: Int, starredCount: Int): String = when (this) {
    NewsFilter.ALL -> stringResource(R.string.news_all)
    NewsFilter.UNREAD -> if (unreadCount > 0) {
        stringResource(R.string.news_unread_with_count, compactCount(unreadCount))
    } else {
        stringResource(R.string.news_unread)
    }
    NewsFilter.STARRED -> if (starredCount > 0) {
        stringResource(R.string.news_starred_with_count, compactCount(starredCount))
    } else {
        stringResource(R.string.news_starred)
    }
}

@Composable
private fun SortButton(selected: NewsSortOption, onSelect: (NewsSortOption) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }) {
            Icon(imageVector = Icons.Outlined.SwapVert, contentDescription = stringResource(UiR.string.common_sort))
        }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            NewsSortOption.entries.forEach { option ->
                AppDropdownMenuSelectableItem(
                    text = stringResource(option.label),
                    selected = option == selected,
                    onClick = {
                        isOpen = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}
