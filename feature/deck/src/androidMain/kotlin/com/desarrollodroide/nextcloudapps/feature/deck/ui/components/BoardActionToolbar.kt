package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.desarrollodroide.nextcloudapps.model.deck.userColorHex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape

/**
 * Floating action bar of the board.
 *
 * It uses the native [HorizontalFloatingToolbar] with its FAB slot instead of a custom shell, so
 * the colors, the FAB fit and its behavior come from the library and are not reinvented.
 *
 * It is the **only** surface for board actions on mobile: it replaces the actions of the top bar,
 * which keeps only back, the title and the avatars. The search is NOT done here: it appears above,
 * animated (see `BoardSearchInputBar`). Morphing the bar itself into a search field was tried, but
 * that needs an animated width and this component cannot do it.
 *
 * It lives in the `bottomBar` of the `Scaffold` instead of floating in a `Box`: that way the
 * Scaffold reserves its height and **each column** (its own scrolling list) gets the gap at the
 * bottom. If it floated, the last card of each column would end up underneath.
 *
 * Warning: no `fillMaxWidth` here. With a FAB the component measures the bar minus the FAB width,
 * and when forced to full width that subtraction goes negative and crashes with "maxWidth must be
 * >= than minWidth".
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
                        Icon(Icons.Outlined.Add, contentDescription = "Add list")
                    }
                }
            },
        ) {
            ToolbarAction(
                icon = Icons.Outlined.Search,
                label = "Search cards and lists",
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
                    label = "Filters",
                    onClick = onFilterClick,
                    modifier = Modifier.testTag("board_action_filter"),
                )
            }
            if (onDetailsClick != null) {
                ToolbarAction(
                    icon = Icons.Outlined.Info,
                    label = "Board details",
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
    // 46 dp was **below** the Material 3 minimum touch target (48 dp), and the accessibility
    // scanner flagged two small-target warnings on the board.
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
 * They come from `Board.users`, which already arrives with the board. There is no photo: Deck
 * returns `displayName` and `uid`, so the initial is drawn. At most [max] are shown and the rest
 * go in a "+N", because on a heavily shared board the row of avatars would eat the title width.
 */
@Composable
fun BoardMemberAvatars(
    names: List<String>,
    modifier: Modifier = Modifier,
    max: Int = 3,
    /**
     * The uid of each name, to draw each person in THEIR color (`userColorHex`), the same one used
     * for their cards, comments and on iOS. Without it every avatar used `secondaryContainer` and
     * the same person changed color from one screen to another.
     */
    uids: List<String> = names,
) {
    if (names.isEmpty()) return
    val shown = names.take(max)
    val rest = names.size - shown.size

    Row(modifier = modifier) {
        shown.forEachIndexed { index, name ->
            Box(
                modifier = Modifier
                    .then(if (index == 0) Modifier else Modifier.padding(start = 0.dp))
                    .offset(x = (-9 * index).dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Color(("FF" + userColorHex(uids.getOrElse(index) { name })).toLong(16))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
            }
        }
        if (rest > 0) {
            Box(
                modifier = Modifier
                    .offset(x = (-9 * shown.size).dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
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
