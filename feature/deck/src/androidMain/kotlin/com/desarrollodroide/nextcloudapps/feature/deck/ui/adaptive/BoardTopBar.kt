package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardDisplayOptionsMenu
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardMemberAvatars
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The bar of an open board. On a phone it only says which one it is and who is on it; the rest is at the bottom.
 *
 * It is not an `AppPaneBar`: the name is cut to one line, and the progress bar goes over it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardTopBar(
    state: BoardUiState,
    actions: BoardActions,
    isWide: Boolean,
    searchField: TextFieldState,
    isRefreshing: Boolean,
    pendingCount: Int,
    blur: BackdropBlurState,
    onBackClick: (() -> Unit)?,
    onBoardDetailsClick: () -> Unit
) {
    BackdropBlurTopBar(state = blur) {
        Column {
            // The progress bar is OVERLAID in a Box, not stacked in a Column: that way appearing and
            // disappearing does not change the top bar height and the board does not jump 4dp on every
            // refresh.
            Box {
                TopAppBar(
                    title = {
                        Text(
                            text = state.board?.title ?: stringResource(R.string.deck_board),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        onBackClick?.let {
                            TopBarButton(
                                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(UiR.string.common_back),
                                onClick = it
                            )
                        }
                    },
                    actions = {
                        // Who is on the board, without opening the details.
                        BoardMemberAvatars(state.board?.users.orEmpty(), modifier = Modifier.padding(end = 4.dp))
                        // With both panes visible (no "back") the board list already draws it, with the pending count
                        // of the whole account: a second one would show here.
                        if (pendingCount > 0 && onBackClick != null) {
                            TopBarButton(
                                icon = Icons.Outlined.CloudSync,
                                contentDescription = stringResource(UiR.string.common_sync_pending_changes),
                                onClick = actions.onOpenPending,
                                count = pendingCount
                            )
                        }
                        if (isWide) WidePaneActions(state, actions, onBoardDetailsClick)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
                if (isRefreshing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter))
                }
            }
            // In a wide pane the search is docked at the top, as Material asks for large screens: the full-screen
            // expansion of `SearchBar` makes no sense here. The list pane also has its search at the top.
            //
            // On a phone it stays at the bottom on purpose: that is where the thumb reaches, and it is what iOS
            // does with `.searchable` on the iPhone.
            if (isWide) {
                BoardDockedSearch(
                    state = searchField,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                )
            }
        }
    }
}

/** What on a phone is in the floating bar. */
@Composable
private fun WidePaneActions(state: BoardUiState, actions: BoardActions, onBoardDetailsClick: () -> Unit) {
    // Creating a column needs `manage`, `edit` is not enough: on a shared board without that
    // permission the server returns 403, so the button is hidden instead of offering something
    // that will fail.
    if (state.board?.permissions?.manage == true) {
        TopBarButton(
            icon = Icons.Outlined.Add,
            contentDescription = stringResource(R.string.deck_add_stack),
            onClick = actions.lists.onAdd
        )
    }
    TopBarButton(
        icon = Icons.Outlined.Info,
        contentDescription = stringResource(R.string.deck_board_details),
        onClick = onBoardDetailsClick
    )
    BadgedBox(
        badge = {
            if (state.activeFiltersCount > 0) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) { Text(text = state.activeFiltersCount.toString()) }
            }
        }
    ) {
        TopBarButton(
            icon = Icons.Outlined.FilterList,
            contentDescription = stringResource(R.string.deck_filters),
            onClick = actions.onOpenFilters
        )
    }
    BoardDisplayOptionsMenu(state, actions.view)
}
