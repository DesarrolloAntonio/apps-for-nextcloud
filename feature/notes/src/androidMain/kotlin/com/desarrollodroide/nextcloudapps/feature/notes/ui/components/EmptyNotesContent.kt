package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.outlined.Note
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.notes.R

enum class EmptyNotesReason {
    NO_NOTES,
    NO_SEARCH_RESULTS,
    NO_CATEGORY_NOTES,
    NO_FAVORITES
}

@Composable
fun EmptyNotesContent(
    reason: EmptyNotesReason,
    categoryName: String = "",
    onCreateNote: (() -> Unit)? = null
) {
    val icon = when (reason) {
        EmptyNotesReason.NO_NOTES -> Icons.AutoMirrored.Outlined.Note
        EmptyNotesReason.NO_SEARCH_RESULTS -> Icons.Default.SearchOff
        EmptyNotesReason.NO_CATEGORY_NOTES -> Icons.AutoMirrored.Outlined.Note
        EmptyNotesReason.NO_FAVORITES -> Icons.Default.Star
    }

    val title = when (reason) {
        EmptyNotesReason.NO_NOTES -> stringResource(R.string.notes_no_notes_yet)
        EmptyNotesReason.NO_SEARCH_RESULTS -> stringResource(R.string.notes_no_results)
        EmptyNotesReason.NO_CATEGORY_NOTES -> stringResource(R.string.notes_no_notes_in, categoryName)
        EmptyNotesReason.NO_FAVORITES -> stringResource(R.string.notes_no_favorites_yet)
    }

    val subtitle = when (reason) {
        EmptyNotesReason.NO_NOTES -> stringResource(R.string.notes_create_your_first_note)
        EmptyNotesReason.NO_SEARCH_RESULTS -> stringResource(R.string.notes_try_a_different_search)
        EmptyNotesReason.NO_CATEGORY_NOTES -> stringResource(R.string.notes_notes_in_this_category_will_appear_here)
        EmptyNotesReason.NO_FAVORITES -> stringResource(R.string.notes_mark_notes_as_favorite_to_see_them_here)
    }

    val canCreate = reason == EmptyNotesReason.NO_NOTES && onCreateNote != null
    EmptyContent(
        icon = icon,
        title = title,
        subtitle = subtitle,
        actionText = if (canCreate) stringResource(R.string.notes_create_your_first_note) else null,
        actionIcon = Icons.AutoMirrored.Filled.NoteAdd,
        onAction = onCreateNote
    )
}

// The four reasons. In the app you would need four different servers to see them all.

@Preview
@Composable
fun EmptyNotesContentNoNotesPreview() {
    MaterialTheme {
        EmptyNotesContent(reason = EmptyNotesReason.NO_NOTES, onCreateNote = {})
    }
}

@Preview
@Composable
fun EmptyNotesContentNoSearchResultsPreview() {
    MaterialTheme {
        EmptyNotesContent(reason = EmptyNotesReason.NO_SEARCH_RESULTS)
    }
}

@Preview
@Composable
fun EmptyNotesContentNoCategoryNotesPreview() {
    MaterialTheme {
        // Long name on purpose: it is the one that overflows first.
        EmptyNotesContent(
            reason = EmptyNotesReason.NO_CATEGORY_NOTES,
            categoryName = "Projects / Nextcloud / Migration",
            onCreateNote = {}
        )
    }
}

@Preview
@Composable
fun EmptyNotesContentNoFavoritesPreview() {
    MaterialTheme {
        EmptyNotesContent(reason = EmptyNotesReason.NO_FAVORITES)
    }
}
