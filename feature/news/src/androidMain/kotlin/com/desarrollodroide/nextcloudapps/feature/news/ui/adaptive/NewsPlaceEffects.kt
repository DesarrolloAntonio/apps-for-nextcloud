package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import kotlinx.coroutines.flow.drop

/** What the ViewModel has selected, as a place to go back to. */
private val NewsUiState.place: NewsDestination.Articles
    get() = NewsDestination.Articles(selectedFeed?.id, selectedFolder?.id, currentFilter)

/**
 * Another feed, folder or filter of the account starts from the top.
 *
 * It is in the screen, which never leaves the composition: the pane of the articles does when one of them is opened,
 * and coming back would take the list to the top.
 */
@Composable
internal fun ScrollToTopOfNewPlace(listState: LazyListState, state: () -> NewsUiState) {
    val currentState by rememberUpdatedState(state)
    LaunchedEffect(listState) {
        snapshotFlow { currentState().place }
            .drop(1) // The one where the screen opens.
            .collect { listState.scrollToItem(0) }
    }
}

/**
 * With "All", the ViewModel only loads the articles of the whole account while they are needed: the entry screen only
 * shows the feeds. An open article needs them too, for its arrows and for the list behind it.
 */
@Composable
internal fun LoadArticlesWhileShown(viewModel: NewsViewModel, panes: NewsPanes) {
    val areShown = panes.destination.let { it is NewsDestination.Articles || it is NewsDestination.Article }
    DisposableEffect(areShown) {
        viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(areShown))
        onDispose { viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(false)) }
    }
}

/**
 * The scaffold remembers its destination when the system kills the app, and the ViewModel starts from scratch: the pane
 * would come back empty. What was selected is saved here and asked for again as soon as there are feeds.
 */
@Composable
internal fun RestorePlace(viewModel: NewsViewModel, state: NewsUiState, panes: NewsPanes) {
    var savedPlace by rememberSaveable { mutableStateOf<NewsDestination.Articles?>(null) }
    var isRestored by remember { mutableStateOf(false) }
    LaunchedEffect(state.feeds, state.place) {
        if (!isRestored) {
            if (state.feeds.isEmpty()) return@LaunchedEffect
            isRestored = true
            val destination = panes.destination
            val saved = savedPlace
            if (destination != null && saved != null) {
                viewModel.onAction(
                    NewsUiAction.RestorePlace(
                        feedId = saved.feedId,
                        folderId = saved.folderId,
                        filter = saved.filter,
                        itemId = (destination as? NewsDestination.Article)?.itemId
                    )
                )
                return@LaunchedEffect
            }
        }
        savedPlace = state.place
    }
}

/**
 * On a tablet, where the pane of the articles would be empty on entry, opens the first feed with something to read as
 * soon as they are loaded.
 *
 * @param onOpened to leave it in sight in the sidebar.
 */
@Composable
internal fun OpenFirstUnreadFeed(
    viewModel: NewsViewModel,
    state: NewsUiState,
    panes: NewsPanes,
    isExpanded: Boolean,
    onOpened: (NewsFeed) -> Unit
) {
    // `rememberSaveable`, because rotating recreates the Activity: with plain `remember` it would open again, taking
    // away the open article and the active filter.
    var isDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isExpanded, state.isLoading, state.feeds) {
        if (!isExpanded || isDone || state.isLoading || state.feeds.isEmpty()) return@LaunchedEffect
        isDone = true
        // Not when the user is already looking at something: on a phone that opens in portrait, the screen becomes
        // expanded for the first time on rotating it, and this would take away the open article.
        //
        // The pane's own destination and not the ViewModel's selection: the ViewModel is a Koin `single` and keeps
        // the last one after leaving News, so nothing would open on re-entry. The destination survives rotation and
        // starts empty on a new entry.
        if (panes.destination != null) return@LaunchedEffect
        val feed = viewModel.autoSelectFirstUnreadFeed()
        if (feed != null) {
            onOpened(feed)
            panes.goTo(NewsDestination.Articles(feedId = feed.id))
        } else {
            // Nothing to read: the pane says so.
            panes.goTo(NewsDestination.Articles(filter = NewsFilter.UNREAD))
        }
    }
}
