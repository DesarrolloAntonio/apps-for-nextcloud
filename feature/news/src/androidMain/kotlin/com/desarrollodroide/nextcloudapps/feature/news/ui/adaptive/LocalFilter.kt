package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState

/**
 * The filter inside a feed or a folder.
 *
 * What is read with "Unread" on stays in the list until the next refresh, or it would shrink under the finger, and the
 * article that is open would be left out of it.
 */
@Stable
internal class LocalFilter(filter: MutableState<NewsFilter>, keptIds: MutableState<Set<Long>>) {

    var filter: NewsFilter by filter

    var keptIds: Set<Long> by keptIds
        private set

    fun keepUnread(state: NewsUiState) = keep(state, before = keptIds)

    fun forgetRead(state: NewsUiState) = keep(state, before = emptySet())

    /** Only what is read is kept: an article does leave "Starred" when its star is taken off. */
    private fun keep(state: NewsUiState, before: Set<Long>) {
        keptIds = if (filter == NewsFilter.UNREAD) state.idsToKeep(filter, before) else emptySet()
    }
}

/** It starts again in each feed and in each folder. */
@Composable
internal fun rememberLocalFilter(state: NewsUiState): LocalFilter {
    val feedId = state.selectedFeed?.id
    val folderId = state.selectedFolder?.id
    val filter = rememberSaveable(feedId, folderId) { mutableStateOf(NewsFilter.ALL) }
    val keptIds = rememberSaveable(feedId, folderId, filter.value, stateSaver = IdsSaver) { mutableStateOf(emptySet()) }
    val localFilter = remember(filter, keptIds) { LocalFilter(filter, keptIds) }
    LaunchedEffect(localFilter, state.items) { localFilter.keepUnread(state) }
    return localFilter
}

private val IdsSaver = Saver<Set<Long>, LongArray>(save = { it.toLongArray() }, restore = { it.toSet() })
