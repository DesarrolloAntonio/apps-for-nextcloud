package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.outlined.Note
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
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

            if (reason == EmptyNotesReason.NO_NOTES && onCreateNote != null) {
                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = onCreateNote,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NoteAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.notes_create_your_first_note))
                }
            }
        }
    }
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
