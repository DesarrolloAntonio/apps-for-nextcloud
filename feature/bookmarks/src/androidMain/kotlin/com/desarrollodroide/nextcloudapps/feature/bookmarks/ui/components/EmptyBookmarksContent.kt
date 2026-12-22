package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.PeopleOutline
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter

@Composable
fun EmptyBookmarksContent(
    onCreateBookmark: () -> Unit,
    activeFilter: BookmarkFilter? = null,
    searchQuery: String = ""
) {
    val isSearching = searchQuery.isNotBlank()

    val icon = when {
        isSearching -> Icons.Default.SearchOff
        activeFilter == BookmarkFilter.BROKEN_LINKS -> Icons.Default.BrokenImage
        activeFilter == BookmarkFilter.SHARED_WITH_YOU -> Icons.Default.PeopleOutline
        activeFilter == BookmarkFilter.ARCHIVED -> Icons.Default.Archive
        activeFilter == BookmarkFilter.DUPLICATED -> Icons.Default.ContentCopy
        activeFilter == BookmarkFilter.UNTAGGED -> Icons.AutoMirrored.Filled.Label
        activeFilter == BookmarkFilter.TRASH -> Icons.Default.DeleteOutline
        else -> Icons.Default.BookmarkBorder
    }
    val title = when {
        isSearching -> stringResource(R.string.bookmarks_no_results_found)
        activeFilter == BookmarkFilter.BROKEN_LINKS -> stringResource(R.string.bookmarks_no_broken_links)
        activeFilter == BookmarkFilter.SHARED_WITH_YOU -> stringResource(R.string.bookmarks_nothing_shared_yet)
        activeFilter == BookmarkFilter.ARCHIVED -> stringResource(R.string.bookmarks_no_archived_bookmarks)
        activeFilter == BookmarkFilter.DUPLICATED -> stringResource(R.string.bookmarks_no_duplicated_bookmarks)
        activeFilter == BookmarkFilter.UNTAGGED -> stringResource(R.string.bookmarks_no_untagged_bookmarks)
        activeFilter == BookmarkFilter.TRASH -> stringResource(R.string.bookmarks_the_trash_is_empty)
        else -> stringResource(R.string.bookmarks_no_bookmarks_yet)
    }
    val subtitle = when {
        isSearching -> stringResource(R.string.bookmarks_try_a_different_search_term)
        activeFilter == BookmarkFilter.BROKEN_LINKS -> stringResource(R.string.bookmarks_all_your_bookmarks_are_healthy)
        activeFilter == BookmarkFilter.SHARED_WITH_YOU ->
            stringResource(R.string.bookmarks_no_bookmarks_have_been_shared_with_you)
        activeFilter == BookmarkFilter.ARCHIVED ->
            stringResource(R.string.bookmarks_bookmarks_with_a_saved_page_archive_show_up)
        activeFilter == BookmarkFilter.DUPLICATED ->
            stringResource(R.string.bookmarks_no_bookmarks_are_in_multiple_folders)
        activeFilter == BookmarkFilter.UNTAGGED ->
            stringResource(R.string.bookmarks_every_bookmark_has_at_least_one_tag)
        activeFilter == BookmarkFilter.TRASH ->
            stringResource(R.string.bookmarks_deleted_bookmarks_and_folders_show_up_here)
        else -> stringResource(R.string.bookmarks_start_saving_your_favorite_websites_and)
    }
    val showAddButton = !isSearching &&
            activeFilter != BookmarkFilter.BROKEN_LINKS &&
            activeFilter != BookmarkFilter.SHARED_WITH_YOU &&
            activeFilter != BookmarkFilter.ARCHIVED &&
            activeFilter != BookmarkFilter.DUPLICATED &&
            // A bookmark added from here would have no tags and would appear in this very list,
            // which confuses more than it helps.
            activeFilter != BookmarkFilter.UNTAGGED &&
            activeFilter != BookmarkFilter.TRASH

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (showAddButton) {
                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = onCreateBookmark,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(stringResource(R.string.bookmarks_add_your_first_bookmark))
                }
            }
        }
    }
}

// The empty states: each needs a server in a different state, so they are hard to see in the app.

@Preview
@Composable
fun EmptyBookmarksNoneAtAllPreview() {
    MaterialTheme { EmptyBookmarksContent(onCreateBookmark = {}) }
}

@Preview
@Composable
fun EmptyBookmarksNoSearchResultsPreview() {
    MaterialTheme {
        EmptyBookmarksContent(onCreateBookmark = {}, searchQuery = "a search with no results")
    }
}

@Preview
@Composable
fun EmptyBookmarksArchivedPreview() {
    MaterialTheme {
        EmptyBookmarksContent(onCreateBookmark = {}, activeFilter = BookmarkFilter.ARCHIVED)
    }
}

@Preview
@Composable
fun EmptyBookmarksSharedWithYouPreview() {
    MaterialTheme {
        EmptyBookmarksContent(onCreateBookmark = {}, activeFilter = BookmarkFilter.SHARED_WITH_YOU)
    }
}
