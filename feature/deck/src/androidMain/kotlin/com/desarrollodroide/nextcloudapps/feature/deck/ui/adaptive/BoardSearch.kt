package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The search bar of a wide pane, docked at the top and always visible. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardDockedSearch(state: TextFieldState, modifier: Modifier = Modifier) {
    // `expanded` fixed to false and empty content: the search filters the board LIVE, it does not
    // open a list of suggestions. What we want from the component is its docked shape and its
    // contained width, not the results panel.
    DockedSearchBar(
        inputField = {
            BoardSearchField(
                state = state,
                trailingIcon = {
                    if (state.text.isNotEmpty()) {
                        CloseButton(stringResource(UiR.string.common_clear_search), onClick = { state.clearText() })
                    }
                }
            )
        },
        expanded = false,
        onExpandedChange = {},
        modifier = modifier,
        content = {}
    )
}

/**
 * The search bar of a phone, at the bottom, where the thumb reaches.
 *
 * It uses the Material 3 search field (`SearchBarDefaults.InputField`) and not the whole `SearchBar` on purpose:
 * `SearchBar` expands into a suggestions surface that would cover exactly what we want to see here, the board
 * narrowing as you type.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardSearchInputBar(state: TextFieldState, isVisible: Boolean, onClose: () -> Unit) {
    AnimatedVisibility(
        visible = isVisible,
        // It enters growing from the bottom and leaves the way it came, so it reads as coming out of
        // the action bar itself and not as a bar appearing out of nowhere on top.
        enter = expandVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            expandFrom = Alignment.Bottom
        ) + fadeIn(),
        exit = shrinkVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            shrinkTowards = Alignment.Bottom
        ) + fadeOut()
    ) {
        // The M3 `InputField` comes with a TRANSPARENT container because, inside a `SearchBar`, the surface is
        // supplied by the parent. On its own it looks flat against the background, so it gets the wrapper the
        // `SearchBar` would give it: its shape and its container color.
        Surface(
            shape = SearchBarDefaults.inputFieldShape,
            color = SearchBarDefaults.colors().containerColor,
            tonalElevation = SearchBarDefaults.TonalElevation,
            shadowElevation = SearchBarDefaults.ShadowElevation,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            BoardSearchField(
                state = state,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    CloseButton(
                        description = stringResource(R.string.deck_close_search),
                        onClick = {
                            state.clearText()
                            onClose()
                        }
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardSearchField(
    state: TextFieldState,
    trailingIcon: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    SearchBarDefaults.InputField(
        state = state,
        onSearch = {},
        expanded = false,
        onExpandedChange = {},
        modifier = modifier,
        placeholder = { Text(stringResource(R.string.deck_search_cards_and_lists)) },
        leadingIcon = { Icon(imageVector = Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = trailingIcon
    )
}

@Composable
private fun CloseButton(description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag("board_search_close")) {
        Icon(imageVector = Icons.Outlined.Close, contentDescription = description)
    }
}
