package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.sp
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
        // The empty trash used to say "No bookmarks yet" and offer "Add your first bookmark", a
        // button that creates in the ROOT and would not be visible from here.
        activeFilter == BookmarkFilter.TRASH -> Icons.Default.DeleteOutline
        else -> Icons.Default.BookmarkBorder
    }
    val title = when {
        isSearching -> "No results found"
        activeFilter == BookmarkFilter.BROKEN_LINKS -> "No broken links"
        activeFilter == BookmarkFilter.SHARED_WITH_YOU -> "Nothing shared yet"
        activeFilter == BookmarkFilter.ARCHIVED -> "No archived bookmarks"
        activeFilter == BookmarkFilter.DUPLICATED -> "No duplicated bookmarks"
        activeFilter == BookmarkFilter.UNTAGGED -> "No untagged bookmarks"
        activeFilter == BookmarkFilter.TRASH -> "The trash is empty"
        else -> "No bookmarks yet"
    }
    val subtitle = when {
        isSearching -> "Try a different search term"
        activeFilter == BookmarkFilter.BROKEN_LINKS -> "All your bookmarks are healthy"
        activeFilter == BookmarkFilter.SHARED_WITH_YOU -> "No bookmarks have been shared with you"
        activeFilter == BookmarkFilter.ARCHIVED -> "Bookmarks with a saved page archive show up here"
        activeFilter == BookmarkFilter.DUPLICATED -> "No bookmarks are in multiple folders"
        activeFilter == BookmarkFilter.UNTAGGED -> "Every bookmark has at least one tag"
        activeFilter == BookmarkFilter.TRASH -> "Deleted bookmarks and folders show up here"
        else -> "Start saving your favorite websites and articles"
    }
    val showAddButton = !isSearching &&
            activeFilter != BookmarkFilter.BROKEN_LINKS &&
            activeFilter != BookmarkFilter.SHARED_WITH_YOU &&
            activeFilter != BookmarkFilter.ARCHIVED &&
            activeFilter != BookmarkFilter.DUPLICATED &&
            // Adding a bookmark from here would create it WITHOUT tags, so it would appear in this very list.
            // That confuses more than it helps.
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
                    Text("Add your first bookmark")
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
