package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PeopleOutline
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

/** What a view of Bookmarks says when there is nothing in it. */
@Composable
fun EmptyBookmarksContent(
    onCreateBookmark: () -> Unit,
    modifier: Modifier = Modifier,
    activeFilter: BookmarkFilter = BookmarkFilter.ALL,
    searchQuery: String = ""
) {
    val reason = if (searchQuery.isNotBlank()) NOTHING_FOUND else activeFilter.whyEmpty
    EmptyContent(
        icon = reason.icon,
        title = stringResource(reason.title),
        subtitle = stringResource(reason.subtitle),
        modifier = modifier,
        actionText = if (reason.canAdd) stringResource(R.string.bookmarks_add_your_first_bookmark) else null,
        onAction = onCreateBookmark
    )
}

private class EmptyReason(
    val icon: ImageVector,
    @param:StringRes val title: Int,
    @param:StringRes val subtitle: Int,
    val canAdd: Boolean = false
)

private val NOTHING_FOUND = EmptyReason(
    icon = Icons.Default.SearchOff,
    title = R.string.bookmarks_no_results_found,
    subtitle = R.string.bookmarks_try_a_different_search_term
)

private val BookmarkFilter.whyEmpty: EmptyReason
    get() = when (this) {
        BookmarkFilter.BROKEN_LINKS -> EmptyReason(
            icon = Icons.Default.BrokenImage,
            title = R.string.bookmarks_no_broken_links,
            subtitle = R.string.bookmarks_all_your_bookmarks_are_healthy
        )
        BookmarkFilter.SHARED_WITH_YOU -> EmptyReason(
            icon = Icons.Default.PeopleOutline,
            title = R.string.bookmarks_nothing_shared_yet,
            subtitle = R.string.bookmarks_no_bookmarks_have_been_shared_with_you
        )
        BookmarkFilter.ARCHIVED -> EmptyReason(
            icon = Icons.Default.Archive,
            title = R.string.bookmarks_no_archived_bookmarks,
            subtitle = R.string.bookmarks_bookmarks_with_a_saved_page_archive_show_up
        )
        BookmarkFilter.DUPLICATED -> EmptyReason(
            icon = Icons.Default.ContentCopy,
            title = R.string.bookmarks_no_duplicated_bookmarks,
            subtitle = R.string.bookmarks_no_bookmarks_are_in_multiple_folders
        )
        // A bookmark added from here would have no tags and would appear in this very list,
        // which confuses more than it helps.
        BookmarkFilter.UNTAGGED -> EmptyReason(
            icon = Icons.AutoMirrored.Filled.Label,
            title = R.string.bookmarks_no_untagged_bookmarks,
            subtitle = R.string.bookmarks_every_bookmark_has_at_least_one_tag
        )
        BookmarkFilter.TRASH -> EmptyReason(
            icon = Icons.Default.DeleteOutline,
            title = R.string.bookmarks_the_trash_is_empty,
            subtitle = R.string.bookmarks_deleted_bookmarks_and_folders_show_up_here
        )
        BookmarkFilter.ALL,
        BookmarkFilter.ROOT,
        BookmarkFilter.RECENT,
        BookmarkFilter.FREQUENTLY_CLICKED -> EmptyReason(
            icon = Icons.Default.BookmarkBorder,
            title = R.string.bookmarks_no_bookmarks_yet,
            subtitle = R.string.bookmarks_start_saving_your_favorite_websites_and,
            canAdd = true
        )
    }

// region Previews. Each needs a server in a different state, so they are hard to see in the app.

@ThemePreviews
@Composable
private fun NoneAtAllPreview() {
    AppTheme { EmptyBookmarksContent(onCreateBookmark = {}) }
}

@ThemePreviews
@Composable
private fun NoSearchResultsPreview() {
    AppTheme { EmptyBookmarksContent(onCreateBookmark = {}, searchQuery = "a search with no results") }
}

@ThemePreviews
@Composable
private fun NothingSharedPreview() {
    AppTheme { EmptyBookmarksContent(onCreateBookmark = {}, activeFilter = BookmarkFilter.SHARED_WITH_YOU) }
}

// endregion
