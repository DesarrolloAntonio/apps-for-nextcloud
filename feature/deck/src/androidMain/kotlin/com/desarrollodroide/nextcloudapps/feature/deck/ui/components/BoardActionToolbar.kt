package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Owner

/**
 * Floating action bar of the board.
 *
 * It uses the native [HorizontalFloatingToolbar] with its FAB slot, so the colors, the FAB fit and its behavior come
 * from the library.
 *
 * It is the **only** surface for board actions on a phone; the top bar keeps only back, the title and the avatars.
 * The search appears above it, animated (see `BoardSearchInputBar`): morphing the bar itself into a search field
 * needs an animated width, and this component cannot do it.
 *
 * It lives in the `bottomBar` of the `Scaffold` and not floating in a `Box`: that way the Scaffold reserves its
 * height and **each column** (its own scrolling list) gets the gap at the bottom. Otherwise the last card of each
 * column would end up underneath.
 *
 * Warning: no `fillMaxWidth` here. With a FAB the component measures the bar minus the FAB width, and when forced to
 * full width that subtraction goes negative and crashes with "maxWidth must be >= than minWidth".
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BoardActionToolbar(
    onSearchClick: () -> Unit,
    onFilterClick: () -> Unit,
    activeFiltersCount: Int,
    onAddClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onDetailsClick: (() -> Unit)? = null,
    /** The ⋮ with the view options; it brings its own dropdown menu. */
    overflow: @Composable (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            floatingActionButton = {
                // The FAB is "add list", not "add card": every column already has its own "Add card" at the
                // bottom, and a card FAB would not know which column to add to. Creating a list needs the
                // `manage` permission, so without it there is no FAB.
                if (onAddClick != null) {
                    FloatingToolbarDefaults.StandardFloatingActionButton(
                        onClick = onAddClick,
                        modifier = Modifier.testTag("board_action_add_stack"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.deck_add_list))
                    }
                }
            },
        ) {
            ToolbarAction(
                icon = Icons.Outlined.Search,
                label = stringResource(R.string.deck_search_cards_and_lists),
                onClick = onSearchClick,
                modifier = Modifier.testTag("board_action_search"),
            )
            BadgedBox(
                badge = {
                    if (activeFiltersCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) { Text(activeFiltersCount.toString()) }
                    }
                }
            ) {
                ToolbarAction(
                    icon = Icons.Outlined.FilterList,
                    label = stringResource(R.string.deck_filters),
                    onClick = onFilterClick,
                    modifier = Modifier.testTag("board_action_filter"),
                )
            }
            if (onDetailsClick != null) {
                ToolbarAction(
                    icon = Icons.Outlined.Info,
                    label = stringResource(R.string.deck_board_details),
                    onClick = onDetailsClick,
                    modifier = Modifier.testTag("board_action_details"),
                )
            }
            overflow?.invoke()
        }
    }
}

@Composable
private fun ToolbarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 48 dp is the Material 3 minimum touch target.
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The board members, stacked, in the top bar.
 *
 * They come from `Board.users`, which already arrives with the board. There is no photo: Deck returns the name and the
 * `uid`, so the initial is drawn. At most [max] are shown and the rest go in a "+N", because on a heavily shared board
 * the row of avatars would eat the title width.
 */
@Composable
fun BoardMemberAvatars(members: List<Owner>, modifier: Modifier = Modifier, max: Int = 3) {
    if (members.isEmpty()) return
    val shown = members.take(max)
    val rest = members.size - shown.size
    val ring = MaterialTheme.colorScheme.surface

    Row(modifier = modifier) {
        shown.forEachIndexed { index, member ->
            UserAvatar(
                uid = member.uid,
                name = member.displayname,
                size = 28.dp,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.offset(x = (-9 * index).dp).avatarRing(ring, 2.dp)
            )
        }
        if (rest > 0) {
            Box(
                modifier = Modifier
                    .offset(x = (-9 * shown.size).dp)
                    .avatarRing(ring, 2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$rest",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun BoardActionToolbarPreview() {
    AppTheme {
        BoardActionToolbar(
            onSearchClick = {},
            onFilterClick = {},
            activeFiltersCount = 2,
            onAddClick = {},
            onDetailsClick = {}
        )
    }
}

@ThemePreviews
@Composable
private fun BoardMemberAvatarsPreview() {
    AppTheme { BoardMemberAvatars(DeckPreviewData.owners + DeckPreviewData.owners, Modifier.padding(16.dp)) }
}
