package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.components.previewNews
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.NewsFeedsContent
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.SyncIconButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done in the list of feeds. */
data class NewsFeedsActions(
    val onFeedClick: (NewsFeed) -> Unit,
    val onFolderClick: (NewsFolder) -> Unit,
    val onToggleFolder: (Long) -> Unit,
    /** Unread or Starred, of the whole account. */
    val onFilterClick: (NewsFilter) -> Unit,
    val onQueryChange: (String) -> Unit,
    val onRefresh: () -> Unit,
    val onSync: () -> Unit,
    val onDismissError: () -> Unit,
    val onSettingsClick: () -> Unit,
    val subscriptions: NewsSubscriptionActions
)

/** What can be done with the feeds themselves and with their folders. */
data class NewsSubscriptionActions(
    val onCreateFeed: (url: String, folderId: Long?) -> Unit,
    val onRenameFeed: (feedId: Long, name: String) -> Unit,
    /** Without a folder it is left outside all of them. */
    val onMoveFeed: (feedId: Long, folderId: Long?) -> Unit,
    val onDeleteFeed: (Long) -> Unit,
    val onCreateFolder: (String) -> Unit,
    val onRenameFolder: (folderId: Long, name: String) -> Unit,
    val onDeleteFolder: (Long) -> Unit
)

/**
 * The feeds and their folders: the sidebar of News on a tablet, and its first screen on a phone.
 *
 * @param isExpanded the articles are beside it. Then it says which feed is open, and leaves to them the button to sync
 *   and the refresh wheel, which would be twice on screen.
 * @param expandedFolders the folders that show their feeds.
 */
@Composable
fun NewsFeedsPaneContent(
    state: NewsUiState,
    actions: NewsFeedsActions,
    expandedFolders: Set<Long>,
    isExpanded: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val blur = rememberBackdropBlurState()
    // Which dialog is open, and the id of the feed or folder it is about: with them it comes back after rotating.
    var dialog by rememberSaveable { mutableStateOf<NewsFeedsDialog?>(null) }
    var dialogTarget by rememberSaveable { mutableStateOf<Long?>(null) }
    val openDialog = { which: NewsFeedsDialog, id: Long? ->
        dialog = which
        dialogTarget = id
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackdropBlurTopBar(state = blur) {
                FeedsTopBar(state, actions, isExpanded, onBackClick, onAdd = { openDialog(it, null) })
            }
        },
        floatingActionButton = {
            // On a tablet it would cover rows of this pane: there it is a button of the bar.
            if (!isExpanded) {
                AppCreateFab(contentDescription = stringResource(UiR.string.common_add)) { isOpen, close ->
                    AddMenu(isOpen, close, onAdd = { openDialog(it, null) })
                }
            }
        }
    ) { insets ->
        val top = insets.calculateTopPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (blur.isSupported) 0.dp else top)
                .backdropBlurSource(blur)
        ) {
            NewsFeedsContent(
                state = state,
                actions = actions,
                expandedFolders = expandedFolders,
                isExpanded = isExpanded,
                onOpenDialog = openDialog,
                // Below, room for the FAB, or it covers the last folder.
                room = PaddingValues(top = if (blur.isSupported) top else 0.dp, bottom = 88.dp),
                listState = listState
            )
        }
    }

    dialog?.let {
        NewsFeedsDialogs(
            dialog = it,
            targetId = dialogTarget,
            feeds = state.feeds,
            folders = state.folders,
            actions = actions.subscriptions,
            onDismiss = { dialog = null }
        )
    }
}

@Composable
private fun FeedsTopBar(
    state: NewsUiState,
    actions: NewsFeedsActions,
    isExpanded: Boolean,
    onBackClick: () -> Unit,
    onAdd: (NewsFeedsDialog) -> Unit
) {
    var isAddMenuOpen by remember { mutableStateOf(false) }
    AppPaneBar(
        title = stringResource(UiR.string.common_news),
        onBackClick = onBackClick,
        actions = {
            // `|| isSyncing`: otherwise the button vanishes halfway through the spin when the counter reaches 0.
            if (!isExpanded && (state.pendingSyncCount > 0 || state.isSyncing)) {
                SyncIconButton(
                    isSyncing = state.isSyncing,
                    onClick = actions.onSync,
                    icon = Icons.Outlined.Sync,
                    contentDescription = stringResource(UiR.string.common_sync_pending_changes),
                    count = state.pendingSyncCount
                )
            }
            if (isExpanded) {
                Box {
                    TopBarButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = stringResource(UiR.string.common_add),
                        onClick = { isAddMenuOpen = true }
                    )
                    AddMenu(isAddMenuOpen, onDismiss = { isAddMenuOpen = false }, onAdd = onAdd)
                }
            }
            TopBarButton(
                icon = Icons.Outlined.Settings,
                contentDescription = stringResource(UiR.string.common_settings),
                onClick = actions.onSettingsClick
            )
        }
    )
}

/** The menu of the "+": the one of the bar on a tablet, and the one of the FAB on a phone. */
@Composable
private fun AddMenu(isOpen: Boolean, onDismiss: () -> Unit, onAdd: (NewsFeedsDialog) -> Unit) {
    AppDropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
        AppDropdownMenuItem(
            text = stringResource(R.string.news_new_feed),
            icon = Icons.Outlined.RssFeed,
            accent = AppMenuAccent.Orange,
            onClick = { onDismiss(); onAdd(NewsFeedsDialog.NEW_FEED) }
        )
        AppDropdownMenuItem(
            text = stringResource(UiR.string.common_new_folder),
            icon = Icons.Outlined.CreateNewFolder,
            accent = AppMenuAccent.Blue,
            onClick = { onDismiss(); onAdd(NewsFeedsDialog.NEW_FOLDER) }
        )
    }
}

private val previewActions = NewsFeedsActions(
    onFeedClick = {}, onFolderClick = {}, onToggleFolder = {}, onFilterClick = {}, onQueryChange = {}, onRefresh = {},
    onSync = {}, onDismissError = {}, onSettingsClick = {},
    subscriptions = NewsSubscriptionActions(
        onCreateFeed = { _, _ -> }, onRenameFeed = { _, _ -> }, onMoveFeed = { _, _ -> }, onDeleteFeed = {},
        onCreateFolder = {}, onRenameFolder = { _, _ -> }, onDeleteFolder = {}
    )
)

@Composable
private fun PanePreview(state: NewsUiState, isExpanded: Boolean = false) {
    AppTheme {
        NewsFeedsPaneContent(
            state = state,
            actions = previewActions,
            expandedFolders = setOf(1),
            isExpanded = isExpanded,
            onBackClick = {}
        )
    }
}

@ThemePreviews
@Composable
private fun NewsFeedsPreview() = PanePreview(previewNews.copy(pendingSyncCount = 2))

@ThemePreviews
@Composable
private fun NewsFeedsOnTabletPreview() =
    PanePreview(previewNews.copy(selectedFeed = previewNews.feeds.first()), isExpanded = true)

@ThemePreviews
@Composable
private fun NewsFeedsOfflinePreview() = PanePreview(previewNews.copy(showingSavedArticles = true))

@ThemePreviews
@Composable
private fun NewsFeedsEmptyPreview() = PanePreview(NewsUiState(isLoading = false))

@ThemePreviews
@Composable
private fun NewsFeedsErrorPreview() =
    PanePreview(NewsUiState(isLoading = false, error = UiMessage.NEWS_NOT_SYNCED.text()))

@ThemePreviews
@Composable
private fun NewsFeedsLoadingPreview() = PanePreview(NewsUiState(initialSyncProgress = 120))
