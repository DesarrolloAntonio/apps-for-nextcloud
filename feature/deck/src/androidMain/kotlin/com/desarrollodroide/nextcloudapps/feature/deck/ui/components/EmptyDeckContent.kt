package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

/** There are no boards yet. */
@Composable
fun EmptyBoardsContent(onCreateBoard: () -> Unit) {
    EmptyDeckContent(
        icon = Icons.Outlined.Dashboard,
        title = stringResource(R.string.deck_no_boards_yet),
        text = stringResource(R.string.deck_create_your_first_board_to_start_organizing),
        actionText = stringResource(R.string.deck_create_board),
        onAction = onCreateBoard
    )
}

/** @param onAddStack null without `manage` on the board: the server would answer 403, so it is not offered. */
@Composable
fun EmptyListsContent(onAddStack: (() -> Unit)?) {
    EmptyDeckContent(
        icon = Icons.Outlined.ViewColumn,
        title = stringResource(R.string.deck_no_lists_yet),
        text = stringResource(
            if (onAddStack != null) {
                R.string.deck_create_your_first_list_to_start_adding
            } else {
                R.string.deck_this_board_has_no_lists_yet_and_you_dont
            }
        ),
        actionText = stringResource(R.string.deck_add_list_title_case),
        onAction = onAddStack
    )
}

/**
 * A board that has no columns **because the search finds nothing** is not an empty board.
 * Showing "No lists yet" + "Add List" there is wrong and invites creating a column that is not
 * needed: the board has its columns, they are just filtered out.
 */
@Composable
fun NoSearchResultsContent(query: String) {
    EmptyDeckContent(
        icon = Icons.Outlined.SearchOff,
        title = stringResource(R.string.deck_no_matches),
        text = stringResource(R.string.deck_nothing_on_this_board_matches, query),
        textAlign = TextAlign.Center
    )
}

/** @param onAction null if there is nothing to do about it, and then there is no button. */
@Composable
private fun EmptyDeckContent(
    icon: ImageVector,
    title: String,
    text: String,
    textAlign: TextAlign? = null,
    actionText: String = "",
    onAction: (() -> Unit)? = null
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(64.dp), tint = muted)
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = title, style = MaterialTheme.typography.headlineSmall, color = muted)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = muted, textAlign = textAlign)
            if (onAction != null) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = onAction) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(actionText)
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun EmptyBoardsPreview() {
    AppTheme { EmptyBoardsContent(onCreateBoard = {}) }
}

@ThemePreviews
@Composable
private fun EmptyListsPreview() {
    AppTheme { EmptyListsContent(onAddStack = null) }
}

@ThemePreviews
@Composable
private fun NoSearchResultsPreview() {
    AppTheme { NoSearchResultsContent(query = "invoice") }
}
