package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BookmarkGridCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.BulkEditingBar
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.EmptyBookmarksContent
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.FolderCard
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.StayAtTop
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Content pane for the bookmarks adaptive layout.
 * Shows the bookmarks list/grid with search, tag chips, and folder navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksListPaneContent(
    bookmarks: List<Bookmark>,
    /** Bookmarks not uploaded yet ("Pending" label). */
    pendingBookmarkIds: Set<Int> = emptySet(),
    currentFolderChildren: List<Folder>,
    tags: List<String>,
    selectedFolder: Folder?,
    selectedTags: Set<String>,
    folderStack: List<Folder>,
    activeFilter: BookmarkFilter,
    searchQuery: String,
    sortBy: BookmarkSortBy,
    viewMode: BookmarkViewMode,
    isLoading: Boolean,
    isRefreshing: Boolean,
    error: String?,
    /** Number of bookmark/folder mutations queued offline — drives the sync badge. */
    pendingSyncCount: Int = 0,
    isBulkMode: Boolean,
    selectedBookmarks: Set<Int>,
    onSearchQueryChange: (String) -> Unit,
    onSortByChange: (BookmarkSortBy) -> Unit,
    onViewModeChange: (BookmarkViewMode) -> Unit,
    onBookmarkClick: (Bookmark) -> Unit,
    onBookmarkLongClick: (Int) -> Unit,
    onFolderClick: (Folder) -> Unit,
    onNavigateUp: () -> Boolean,
    onRefresh: () -> Unit,
    onCreateBookmark: () -> Unit,
    onTagToggled: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onBulkDelete: () -> Unit,
    onBulkMove: () -> Unit,
    onBulkTag: () -> Unit,
    /** The arrow when there is no folder to go up to. Null where there is nothing to go back to. */
    onBackClick: (() -> Unit)?,
    /** The same for the system back, which always has somewhere to go. */
    onSystemBack: () -> Unit,
    onActionClick: (BookmarkAction) -> Unit,
    /** Invoked when a folder card is tapped while on the TRASH filter. */
    onRestoreFolder: (Folder) -> Unit = {},
    /** Invoked when the user confirms emptying the trash. */
    onEmptyTrash: () -> Unit = {},
    /** Pending snackbar message, or null. See [onSnackbarShown]. */
    snackbarMessage: String? = null,
    /** Called once the snackbar has been shown, so the VM clears the message. */
    onSnackbarShown: () -> Unit = {},
    /** Monotonic counter; when it changes, the list scrolls to the first item. */
    scrollToTopEvent: Int = 0
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showFab by remember { mutableStateOf(true) }
    var previousScrollOffset by remember { mutableIntStateOf(0) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    // Show the pull spinner only when the pull started in THIS pane — both panes
    // share uiState.isRefreshing, so the sidebar pull must not light up the list.
    var refreshStartedHere by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) { if (!isRefreshing) refreshStartedHere = false }
    val backdropBlur = rememberBackdropBlurState()

    // In bulk-selection mode, system back exits the selection instead of navigating away. Composed inside the scaffold
    // so it takes priority over the scaffold's own back handling.
    BackHandler(enabled = isBulkMode) {
        onClearSelection()
    }

    // The system back does the same as the arrow: up one folder and, if there is no parent, it leaves. The scaffold on
    // its own would change the pane without the ViewModel knowing, and on a tablet it would leave it empty.
    BackHandler(enabled = !isBulkMode) {
        if (!onNavigateUp()) onSystemBack()
    }

    // When inside a folder, show only tags from bookmarks in that folder
    val displayTags = remember(bookmarks, selectedFolder, tags) {
        if (selectedFolder != null) {
            bookmarks.flatMap { it.tags }.distinct().sorted()
        } else {
            tags
        }
    }

    // Snackbar
    val snackbarHostState = remember { SnackbarHostState() }

    // Feed the SnackbarHost from the ViewModel's snackbar messages, including every action error
    // and the notice that the server did not empty the trash, then clear the message in the VM.
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            onSnackbarShown()
        }
    }


    val screenTitle = when {
        activeFilter == BookmarkFilter.ROOT -> stringResource(UiR.string.common_no_folder)
        activeFilter == BookmarkFilter.RECENT -> stringResource(R.string.bookmarks_recent)
        activeFilter == BookmarkFilter.FREQUENTLY_CLICKED ->
            stringResource(R.string.bookmarks_frequently_clicked_title_case)
        activeFilter == BookmarkFilter.SHARED_WITH_YOU -> stringResource(R.string.bookmarks_shared_with_you_title_case)
        activeFilter == BookmarkFilter.ARCHIVED -> stringResource(R.string.bookmarks_archived)
        activeFilter == BookmarkFilter.DUPLICATED -> stringResource(R.string.bookmarks_duplicated)
        activeFilter == BookmarkFilter.BROKEN_LINKS -> stringResource(R.string.bookmarks_broken_links_title_case)
        // Every filter needs its own title, otherwise the bar says "Bookmarks" and there is no way
        // to tell you are in a filtered view.
        activeFilter == BookmarkFilter.UNTAGGED -> stringResource(R.string.bookmarks_untagged)
        activeFilter == BookmarkFilter.TRASH -> stringResource(R.string.bookmarks_trash)
        selectedFolder != null -> selectedFolder.title
        else -> stringResource(UiR.string.common_bookmarks)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                Column {
                    // FIRST on purpose: the automatic focus on entry lands here instead of on the search field, so the
                    // keyboard does not open by itself.
                    FocusSink()
                    if (isBulkMode) {
                        BulkEditingBar(
                            selectedCount = selectedBookmarks.size,
                            onSelectAll = onSelectAll,
                            onClearSelection = onClearSelection,
                            onDelete = onBulkDelete,
                            onMoveToFolder = onBulkMove,
                            onAddTags = onBulkTag,
                            allowsEditing = activeFilter != BookmarkFilter.TRASH
                        )
                    } else {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = screenTitle,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    // Breadcrumb for folder navigation (only shown when nested)
                                    if (selectedFolder != null && folderStack.isNotEmpty()) {
                                        val breadcrumb = folderStack.joinToString(" > ") { it.title }
                                        Text(
                                            text = breadcrumb,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            },
                            navigationIcon = {
                                // The arrow goes up the folder hierarchy and, when there is no parent, falls
                                // back to `onBackClick`, which is null on tablets because both panes are
                                // already visible. A top-level folder leaves the stack empty, so the arrow is
                                // shown only if it has somewhere to go.
                                val canGoUp = selectedFolder != null &&
                                    (folderStack.isNotEmpty() || onBackClick != null)
                                if (canGoUp) {
                                    // With a background circle, as in Notes, Deck and News.
                                    FilledIconButton(
                                        onClick = {
                                            if (!onNavigateUp()) {
                                                onBackClick?.invoke()
                                            }
                                        },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(UiR.string.common_back)
                                        )
                                    }
                                } else if (selectedFolder == null && onBackClick != null) {
                                    FilledIconButton(
                                        onClick = onBackClick,
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(UiR.string.common_back)
                                        )
                                    }
                                }
                            },
                            actions = {
                                // Pending offline changes: tap to push them now and refresh. Bookmarks have no
                                // conflicts, so there is no separate warning badge, unlike in Notes.
                                if (pendingSyncCount > 0) {
                                    BadgedBox(
                                        badge = { Badge { Text(pendingSyncCount.toString()) } },
                                        modifier = Modifier.padding(end = 4.dp)
                                    ) {
                                        val syncText = stringResource(UiR.string.common_sync_pending_changes)
                                        FilledIconButton(
                                            onClick = onRefresh,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            modifier = Modifier.semantics {
                                                contentDescription = syncText
                                                role = Role.Button
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Sync,
                                                contentDescription = null
                                            )
                                        }
                                    }
                                }
                                // Empty trash button — only visible inside the trash filter
                                // when there's at least one item to delete.
                                if (activeFilter == BookmarkFilter.TRASH &&
                                    (bookmarks.isNotEmpty() || currentFolderChildren.isNotEmpty())
                                ) {
                                    val emptyTrashText = stringResource(R.string.bookmarks_empty_trash_permanently)
                                    FilledIconButton(
                                        onClick = { showEmptyTrashConfirm = true },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        ),
                                        // The description goes on the button so that TalkBack announces "Empty trash,
                                        // button" even if the inner Icon's description is not merged.
                                        modifier = Modifier.testTag("bm_empty_trash").semantics {
                                            contentDescription = emptyTrashText
                                            role = Role.Button
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = null
                                        )
                                    }
                                }
                                // View mode toggle — description reflects the action (what the
                                // tap will DO), not the current state, which is standard a11y
                                // practice for toggle buttons.
                                val viewToggleDescription = if (viewMode == BookmarkViewMode.GRID) {
                                    stringResource(R.string.bookmarks_switch_to_list_view)
                                } else {
                                    stringResource(R.string.bookmarks_switch_to_grid_view)
                                }
                                FilledIconButton(
                                    onClick = {
                                        onViewModeChange(
                                            if (viewMode == BookmarkViewMode.GRID)
                                                BookmarkViewMode.LIST
                                            else
                                                BookmarkViewMode.GRID
                                        )
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier
                                        .testTag("bm_viewmode_toggle")
                                        .semantics {
                                            contentDescription = viewToggleDescription
                                            role = Role.Button
                                        }
                                ) {
                                    Icon(
                                        imageVector = if (viewMode == BookmarkViewMode.GRID)
                                            Icons.AutoMirrored.Filled.ViewList
                                        else
                                            Icons.Default.GridView,
                                        contentDescription = null
                                    )
                                }

                                // Sort button (opens a dropdown)
                                // Only where the sort order really applies. In Recent, Frequently
                                // clicked and the views that come straight from the server the menu
                                // would open and the list would not change.
                                if (activeFilter.supportsSorting) {
                                val sortText = stringResource(R.string.bookmarks_sort_options)
                                FilledIconButton(
                                    onClick = { showSortMenu = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("bm_sort_menu").semantics {
                                        contentDescription = sortText
                                        role = Role.Button
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = null
                                    )
                                }

                                val effectiveSortBy = when (activeFilter) {
                                    BookmarkFilter.FREQUENTLY_CLICKED -> BookmarkSortBy.CLICK_COUNT
                                    BookmarkFilter.RECENT -> BookmarkSortBy.ADDED
                                    else -> sortBy
                                }

                                AppDropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    BookmarkSortBy.entries.forEach { sort ->
                                        AppDropdownMenuSelectableItem(
                                            text = when (sort) {
                                                BookmarkSortBy.LAST_MODIFIED ->
                                                    stringResource(UiR.string.common_last_modified)
                                                BookmarkSortBy.TITLE -> stringResource(R.string.bookmarks_title)
                                                BookmarkSortBy.URL -> "URL"
                                                BookmarkSortBy.CLICK_COUNT ->
                                                    stringResource(R.string.bookmarks_most_visited)
                                                BookmarkSortBy.ADDED -> stringResource(R.string.bookmarks_date_added)
                                            },
                                            selected = effectiveSortBy == sort,
                                            onClick = {
                                                onSortByChange(sort)
                                                showSortMenu = false
                                            },
                                            // The tag comes from the enum: if a sort order is added later,
                                            // it is tagged automatically and no test is left blind.
                                            modifier = Modifier.testTag(
                                                "bm_sort_option_" + sort.name.lowercase()
                                            )
                                        )
                                    }
                                }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent
                            )
                        )
                    }

                    // Search bar
                    if (!isBulkMode) {
                        TextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 8.dp),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.bookmarks_search_bookmarks),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = stringResource(UiR.string.common_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") }
                                    ) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = stringResource(UiR.string.common_clear_search),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            colors = TextFieldDefaults.colors(
                                // `surfaceContainer`: `surface` with some alpha is nearly indistinguishable from the
                                // `background` behind it, and the bar would disappear.
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            shape = RoundedCornerShape(28.dp),
                            singleLine = true
                        )

                        // Tags filter (horizontal scrollable) — shows only local tags when in a folder
                        if (displayTags.isNotEmpty() && activeFilter == BookmarkFilter.ALL) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(displayTags) { tag ->
                                    val on = selectedTags.contains(tag)
                                    // Default colors (`secondaryContainer`) and a checkmark, like the category
                                    // chips in Notes. With `primary` a selected tag would weigh more on screen
                                    // than the bookmarks themselves.
                                    FilterChip(
                                        selected = on,
                                        onClick = { onTagToggled(tag) },
                                        label = { Text(tag) },
                                        leadingIcon = if (on) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }
                }
            },
            floatingActionButton = {
                AnimatedVisibility(
                    // Not in the trash: the bookmark would be created in the root and would not be visible from here.
                    // `EmptyBookmarksContent` follows the same rule in the computed views.
                    visible = showFab && !isLoading && error == null && !isBulkMode &&
                        activeFilter != BookmarkFilter.TRASH,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it * 2 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it * 2 })
                ) {
                    // The shared `AppCreateFab`, so that the button does not change color from screen to screen.
                    AppCreateFab(
                        modifier = Modifier.testTag("bm_fab_add"),
                        contentDescription = stringResource(R.string.bookmarks_add_bookmark),
                        onClick = onCreateBookmark
                    )
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = if (backdropBlur.isSupported) 0.dp else topInset,
                        bottom = paddingValues.calculateBottomPadding()
                    )
                    .backdropBlurSource(backdropBlur)
            ) {
                // When the backdrop-blur source consumes the TopBar space, the outer
                // Box has top=0 so content can render under the blur. Loading / empty /
                // error overlays need their own top-inset padding to stay visible
                // instead of sitting hidden behind the TopAppBar + search bar.
                val overlayTopPadding = if (backdropBlur.isSupported) topInset else 0.dp
                // Searching narrows the folder cards too. Otherwise, in the trash and in *Shared with you*, the folders
                // that do not match would cover the bookmarks that do.
                val visibleFolders = if (searchQuery.isBlank()) currentFolderChildren
                    else currentFolderChildren.filter { it.title.contains(searchQuery, ignoreCase = true) }
                when {
                    isLoading && bookmarks.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = overlayTopPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    error != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = overlayTopPadding)
                        ) {
                            ErrorContent(
                                error = error,
                                onRetry = onRefresh
                            )
                        }
                    }

                    // Empty only when BOTH lists are: `Shared with you` leaves `bookmarks` empty on
                    // purpose and fills the folder cards.
                    //
                    // `visibleFolders` and not the whole list, so that a search with no matches says "no results".
                    bookmarks.isEmpty() && visibleFolders.isEmpty() && !isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = overlayTopPadding)
                        ) {
                            EmptyBookmarksContent(
                                onCreateBookmark = onCreateBookmark,
                                activeFilter = activeFilter,
                                searchQuery = searchQuery
                            )
                        }
                    }

                    else -> {
                        val pullToRefreshState = rememberPullToRefreshState()

                        PullToRefreshBox(
                            isRefreshing = isRefreshing && refreshStartedHere,
                            onRefresh = {
                                refreshStartedHere = true
                                onRefresh()
                            },
                            state = pullToRefreshState,
                            modifier = Modifier.fillMaxSize(),
                            // Push the spinner below the (blurred) top bar so it
                            // isn't hidden/blurred behind it while pulling.
                            indicator = {
                                PullToRefreshDefaults.Indicator(
                                    state = pullToRefreshState,
                                    isRefreshing = isRefreshing && refreshStartedHere,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = overlayTopPadding)
                                )
                            }
                        ) {
                            // Folder cards appear when browsing inside a folder with no tag or search applied, and in
                            // the filters where folders ARE the content:
                            // - SHARED_WITH_YOU → folders other users shared with me
                            // - TRASH → deleted folders awaiting restore/permanent delete
                            val showFolders = visibleFolders.isNotEmpty() && when (activeFilter) {
                                // These folders are not in the sidebar, so they have to be drawn here on tablets too.
                                BookmarkFilter.SHARED_WITH_YOU,
                                BookmarkFilter.TRASH -> true
                                // Inside a folder, its subfolders are cards on phone and tablet. At the root they are
                                // omitted: the sidebar already shows them, and the flat list includes their bookmarks.
                                BookmarkFilter.ALL -> selectedFolder != null && selectedTags.isEmpty()
                                else -> false
                            }
                            // The scroll goes back to the top whenever the view changes (filter, folder, tag or search):
                            // the old offset would land on a random spot of the new list.
                            val scrollKey = listOf(
                                activeFilter,
                                selectedFolder?.id ?: -1,
                                selectedTags,
                                searchQuery
                            )
                            val firstKey = visibleFolders.firstOrNull()?.id?.takeIf { showFolders }
                                ?: bookmarks.firstOrNull()?.id
                            // A new bookmark takes the list to its top, once: coming back to this pane must not.
                            var handledScrollToTop by rememberSaveable { mutableIntStateOf(scrollToTopEvent) }

                            if (viewMode == BookmarkViewMode.GRID) {
                                val gridState = rememberSaveable(scrollKey, saver = LazyGridState.Saver) { LazyGridState() }
                                StayAtTop(gridState, firstKey)
                                LaunchedEffect(scrollToTopEvent) {
                                    val isNew = scrollToTopEvent > handledScrollToTop
                                    handledScrollToTop = scrollToTopEvent
                                    if (isNew) gridState.animateScrollToItem(0)
                                }

                                LazyVerticalGrid(
                                    state = gridState,
                                    columns = GridCells.Adaptive(minSize = 160.dp),
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                                        bottom = 80.dp
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (showFolders) {
                                        items(
                                            items = visibleFolders,
                                            key = { "folder_${it.id}" }
                                        ) { folder ->
                                            FolderCard(
                                                folder = folder,
                                                // Inside trash the folder can't be browsed, tap restores it.
                                                onClick = if (activeFilter == BookmarkFilter.TRASH) {
                                                    { onRestoreFolder(folder) }
                                                } else {
                                                    { onFolderClick(folder) }
                                                }
                                            )
                                        }
                                    }

                                    items(
                                        items = bookmarks,
                                        key = { it.id }
                                    ) { bookmark ->
                                        BookmarkGridCard(
                                            bookmark = bookmark,
                                            isSelected = selectedBookmarks.contains(bookmark.id),
                                            isBulkMode = isBulkMode,
                                            onClick = { onBookmarkClick(bookmark) },
                                            onLongClick = { onBookmarkLongClick(bookmark.id) },
                                            onActionClick = { onActionClick(it) },
                                            inTrash = activeFilter == BookmarkFilter.TRASH
                                        )
                                    }
                                }
                            } else {
                                val listState = rememberSaveable(scrollKey, saver = LazyListState.Saver) { LazyListState() }
                                StayAtTop(listState, firstKey)

                                LaunchedEffect(listState.firstVisibleItemScrollOffset) {
                                    val currentOffset = listState.firstVisibleItemScrollOffset
                                    if (kotlin.math.abs(currentOffset - previousScrollOffset) > 10) {
                                        showFab = currentOffset < previousScrollOffset ||
                                                listState.firstVisibleItemIndex == 0
                                        previousScrollOffset = currentOffset
                                    }
                                }

                                LaunchedEffect(scrollToTopEvent) {
                                    val isNew = scrollToTopEvent > handledScrollToTop
                                    handledScrollToTop = scrollToTopEvent
                                    if (isNew) listState.animateScrollToItem(0)
                                }

                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = if (backdropBlur.isSupported) topInset + 16.dp else 16.dp,
                                        bottom = 80.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (showFolders) {
                                        items(
                                            items = visibleFolders,
                                            key = { "folder_${it.id}" }
                                        ) { folder ->
                                            FolderCard(
                                                folder = folder,
                                                // Inside trash the folder can't be browsed, tap restores it.
                                                onClick = if (activeFilter == BookmarkFilter.TRASH) {
                                                    { onRestoreFolder(folder) }
                                                } else {
                                                    { onFolderClick(folder) }
                                                }
                                            )
                                        }
                                    }

                                    items(
                                        items = bookmarks,
                                        key = { it.id }
                                    ) { bookmark ->
                                        BookmarkCard(
                                            isPending = bookmark.id in pendingBookmarkIds,
                                            bookmark = bookmark,
                                            isSelected = selectedBookmarks.contains(bookmark.id),
                                            isBulkMode = isBulkMode,
                                            onClick = { onBookmarkClick(bookmark) },
                                            onLongClick = { onBookmarkLongClick(bookmark.id) },
                                            onActionClick = { onActionClick(it) },
                                            inTrash = activeFilter == BookmarkFilter.TRASH,
                                            // Same action as the chips above: it toggles the tag in the filter.
                                            onTagClick = onTagToggled
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text(stringResource(R.string.bookmarks_empty_trash_question)) },
            text = {
                Text(stringResource(R.string.bookmarks_this_will_permanently_delete_all_items))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmptyTrashConfirm = false
                        onEmptyTrash()
                    }
                ) { Text(stringResource(R.string.bookmarks_empty_trash), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) {
                    Text(stringResource(UiR.string.common_cancel))
                }
            }
        )
    }
}
